package dev.skm4.tv.client;

import dev.skm4.tv.Clock;
import dev.skm4.tv.SKM4Tv;
import dev.skm4.tv.TvEntity;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

import javax.sound.sampled.AudioFormat;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.CompletableFuture;

/** The sound of the trailer. Only the nearest TV is heard; it goes through the sound engine of the game, so its distance and sliders count. */
final class Voice {
    private Voice() {}
    private static final double HEARD = 17 * 17;
    /** Two TVs that began within this time of each other count as the same film, in milliseconds. */
    private static final long SAME = 100;
    private static final SoundEvent EVENT = SoundEvent.createVariableRangeEvent(SKM4Tv.id("trailer"));

    private static Playing now;
    private static long again = Long.MIN_VALUE;
    static volatile boolean broken;
    private static volatile Tape.Ogg ogg;

    static void forget() { end(); ogg = null; broken = false; }
    static void end() {
        if (now == null) return;
        now.end();
        Minecraft.getInstance().getSoundManager().stop(now);
        now = null;
    }

    /** Once per tick. tv: the nearest one that shows the film and is not silent, or null. */
    static void tick(Minecraft mc, TvEntity tv, double far) {
        if (mc.isPaused()) return;
        boolean away = mc.options.pauseOnLostFocus && !mc.isWindowActive();
        if (tv == null || away || far > HEARD || broken || Trailer.broken || !Settings.SOUND.get() || mc.options.getSoundSourceVolume(SoundSource.RECORDS) <= 0 || mc.options.getSoundSourceVolume(SoundSource.MASTER) <= 0) { end(); return; }
        if (now != null) {
            if (now.tv != tv) {
                boolean same = Math.abs(now.tv.start() - tv.start()) <= SAME, gone = now.tv.isRemoved() || !now.tv.on() || now.tv.channel() != tv.channel() || now.tv.volume() == 0;
                // The film goes on from the other TV without a gap. Between two at the same distance it does not jump to and fro.
                if (gone || far < View.of(now.tv).far - 4) { if (same) now.tv = tv; else end(); }
            } else if (Math.abs(now.start - tv.start()) > SAME || now.late()) end();
        }
        // After a change of the sound device, a full engine or an error the sound is simply not there any more.
        if (now != null && ++now.age > 20 && !mc.getSoundManager().isActive(now)) now = null;
        long t = Clock.now();
        if (now == null && t >= again) {
            again = t + 2000;
            now = new Playing(tv);
            mc.getSoundManager().play(now);
        }
    }

    private static final class Playing extends AbstractTickableSoundInstance {
        TvEntity tv;
        final long start;
        /** Ticks since it was started. */
        int age;
        private volatile Stream stream;

        Playing(TvEntity tv) {
            super(EVENT, SoundSource.RECORDS, SoundInstance.createUnseededRandom());
            this.tv = tv;
            start = tv.start();
            move();
        }
        private void move() { Vec3 p = View.of(tv).at; x = p.x; y = p.y; z = p.z; volume = tv.volume() / 100F; }
        @Override public void tick() { move(); }
        void end() { stop(); }
        boolean late() { Stream s = stream; return s != null && s.late; }

        @Override public CompletableFuture<AudioStream> getStream(SoundBufferLibrary library, Sound sound, boolean looping) {
            return CompletableFuture.supplyAsync(() -> {
                try {
                    Tape.Ogg o = ogg;
                    if (o == null) try (var in = Minecraft.getInstance().getResourceManager().open(sound.getPath())) { ogg = o = new Tape.Ogg(in.readAllBytes()); }
                    return stream = new Stream(o, start);
                } catch (Exception | LinkageError e) {
                    SKM4Tv.LOG.warn("[SKM4 TV] The sound of the trailer cannot be played", e);
                    broken = true;
                    // The engine waits for something that it can end.
                    return new Silence();
                }
            }, Util.nonCriticalIoPool());
        }
    }

    /** Feeds the engine, which asks for one second at a time and has four seconds in stock. */
    private static final class Stream implements AudioStream {
        /** How much later than asked for the first sample is heard, in milliseconds. */
        private static final int LEAD = 60;
        private static final int STOCK = 4;
        private final Tape tape;
        private final AudioFormat format;
        private final long start;
        private final int rate;
        private ByteBuffer out;
        /** The sample since the film began that the engine got first. */
        private long first;
        private long given;
        private int reads, wrong;
        /** The sound has got away from the picture, and has to start again. */
        volatile boolean late;

        Stream(Tape.Ogg o, long start) throws java.io.IOException {
            this.start = start;
            rate = o.rate;
            format = new AudioFormat(rate, 16, 1, true, false);
            first = sample();
            tape = new Tape(o, Trailer.round(rate), first);
            // Decoding ahead takes a moment, so the start is corrected by it in the first read.
            tape.prepare(rate * (STOCK + 1));
        }
        private long sample() { return (Clock.server() + LEAD - start) * rate / 1000; }

        @Override public AudioFormat getFormat() { return format; }
        @Override public ByteBuffer read(int size) {
            if (reads == 0) { long s = Math.clamp(sample() - first, 0, rate * 60L); tape.skip(s); first += s; }
            else if (reads >= STOCK) {
                // Another second has just been used up, so this is what is heard now, give or take the tick of the engine.
                long heard = first + given - (STOCK - 1L) * (size / 2) + rate / 40;
                wrong = Math.abs(heard - sample()) > rate * 12L / 100 ? wrong + 1 : 0;
                if (wrong >= 3) late = true;
            }
            reads++;
            given += size / 2;
            if (out == null || out.capacity() < size) out = ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder());
            out.clear();
            tape.read(out, size / 2);
            return out.flip();
        }
        @Override public void close() {}
    }

    /** Nothing to hear, and the end at once. */
    private static final class Silence implements AudioStream {
        @Override public AudioFormat getFormat() { return new AudioFormat(44100, 16, 1, true, false); }
        @Override public ByteBuffer read(int size) { return ByteBuffer.allocateDirect(size); }
        @Override public void close() {}
    }
}
