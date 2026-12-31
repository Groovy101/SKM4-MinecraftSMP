package dev.skm4.sound;

import de.maxhenkel.voicechat.api.VoicechatApi;
import de.maxhenkel.voicechat.api.mp3.Mp3Decoder;
import de.maxhenkel.voicechat.api.opus.OpusEncoder;
import de.maxhenkel.voicechat.api.opus.OpusEncoderMode;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;

/** Turns a song into the pieces of 20 ms that the voice chat plays. The server does it for its folder, the game for a song that is added at the console. */
public final class Pieces {
    private Pieces() {}
    /** Samples of one piece; pieces in a second; the longest song in seconds; the largest piece in bytes. */
    public static final int FRAME = 960, SECOND = 50, LONGEST = 15 * 60, LARGEST = 1275;

    /** An mp3 or a wav file. */
    public static byte[][] read(Path f) throws Exception {
        VoicechatApi api = Voice.api;
        if (api == null) throw new IOException("the voice chat does not run");
        if (Files.size(f) > 60_000_000) throw new IOException("larger than 60 MB");
        if (f.toString().toLowerCase(Locale.ROOT).endsWith(".mp3")) {
            Mp3Decoder d = api.createMp3Decoder(new ByteArrayInputStream(Files.readAllBytes(f)));
            if (d == null) throw new IOException("mp3 does not work here, use wav");
            short[] s = d.decode();
            return of(s, s.length, d.getAudioFormat().getChannels(), d.getAudioFormat().getSampleRate());
        }
        try (AudioInputStream in = AudioSystem.getAudioInputStream(new BufferedInputStream(Files.newInputStream(f)))) {
            AudioFormat a = in.getFormat();
            if (a.getEncoding() != AudioFormat.Encoding.PCM_SIGNED || a.getSampleSizeInBits() != 16 || a.isBigEndian()) throw new IOException("only wav with 16 bit");
            short[] s = api.getAudioConverter().bytesToShorts(in.readAllBytes());
            return of(s, s.length, a.getChannels(), a.getSampleRate());
        }
    }

    public static byte[][] of(short[] sound, int length, int channels, float rate) throws IOException {
        if (length / channels / rate > LONGEST) throw new IOException("longer than " + LONGEST / 60 + " minutes");
        short[] mono = Sound.mono48(sound, length, channels, rate);
        if (mono.length < FRAME * SECOND) throw new IOException("shorter than a second");
        byte[][] all = new byte[(mono.length + FRAME - 1) / FRAME][];
        OpusEncoder e = Voice.api.createEncoder(OpusEncoderMode.AUDIO);
        try { for (int i = 0; i < all.length; i++) all[i] = e.encode(Arrays.copyOfRange(mono, i * FRAME, (i + 1) * FRAME)); } finally { e.close(); }
        return all;
    }

    /** What may be in the name of a song: letters of any language, numbers and a few signs. Never a path. */
    public static String name(String s) {
        String n = s.replaceAll("[^\\p{L}\\p{M}\\p{N} _.,'&()!+-]", " ").replaceAll("\\s+", " ").replaceAll("^[ .]+|[ .]+$", "");
        return n.length() > 60 ? n.substring(0, 60).strip() : n;
    }
}
