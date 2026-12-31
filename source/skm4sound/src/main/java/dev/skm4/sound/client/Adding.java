package dev.skm4.sound.client;

import dev.skm4.sound.Net;
import dev.skm4.sound.Pieces;
import dev.skm4.sound.SKM4Sound;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Songs from this computer on their way to the server. This game turns the file into the small pieces of the voice chat first, so a song of four minutes is
 * about 2 MB to send and the server has little work with it. Everything here happens on the game's own thread, except reading a file and the file window.
 */
final class Adding {
    private Adding() {}
    /** Messages that may be under way at once. Without it a slow line would need minutes for a song. */
    private static final int AHEAD = 24;
    private static final ArrayDeque<Path> WAITING = new ArrayDeque<>();
    private static String name = "";
    private static byte[][] pieces;
    private static int sent, there, job, run;                          // run: counts up when everything is thrown away, so that late answers of threads are ignored
    private static boolean busy, choosing;
    static Component news = Component.empty();
    static boolean bad;

    static boolean busy() { return busy; }
    static void forget() { run++; WAITING.clear(); pieces = null; busy = false; news = Component.empty(); bad = false; }

    private static boolean song(Path p) { String n = p.getFileName().toString().toLowerCase(Locale.ROOT); return (n.endsWith(".mp3") || n.endsWith(".wav")) && Files.isRegularFile(p); }

    static void take(List<Path> files) {
        List<Path> good = files.stream().filter(Adding::song).toList();
        if (good.isEmpty()) { if (!busy) say(Net.msg("only_sound"), true); return; }
        WAITING.addAll(good);
        if (!busy) { bad = false; next(); }
    }

    /** The computer's own window for choosing files. It waits for the user, so it must not run on the game's thread. */
    static void choose() {
        if (choosing) return;
        choosing = true;
        int mine = run;
        String title = Net.msg("add").getString(), kind = Net.msg("sound_files").getString();
        Thread t = new Thread(() -> {
            String got = null;
            try (MemoryStack s = MemoryStack.stackPush()) {
                PointerBuffer kinds = s.mallocPointer(2);
                kinds.put(s.UTF8("*.mp3")).put(s.UTF8("*.wav")).flip();
                got = TinyFileDialogs.tinyfd_openFileDialog(title, "", kinds, kind, true);
            } catch (Throwable x) { SKM4Sound.LOG.warn("[SKM4 sound] The window for files does not open", x); }
            String files = got;
            Minecraft.getInstance().execute(() -> { choosing = false; if (files != null && mine == run) take(Arrays.stream(files.split("\\|")).map(Path::of).toList()); });
        }, "SKM4 Sound file window");
        t.setDaemon(true);
        t.start();
    }

    private static void next() {
        Path f = WAITING.poll();
        if (f == null) { busy = false; return; }
        busy = true;
        name = Pieces.name(f.getFileName().toString().replaceFirst("\\.[^.]+$", ""));
        if (name.isEmpty()) name = "Song";
        String n = name;
        say(Net.msg("reading", n), false);
        int mine = run;
        Thread t = new Thread(() -> {
            byte[][] all = null; String why = "";
            try { all = Pieces.read(f); } catch (Throwable x) { why = x instanceof java.io.IOException && x.getMessage() != null ? x.getMessage() : "this file can't be read"; SKM4Sound.LOG.warn("[SKM4 sound] {} can't be added", f.getFileName(), x); }
            byte[][] done = all; String problem = why;
            Minecraft.getInstance().execute(() -> {
                if (mine != run) return;
                if (done == null) { failed(problem); return; }
                pieces = done; sent = 0; there = 0; job++;
                send();
            });
        }, "SKM4 Sound reading");
        t.setDaemon(true); t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    private static void send() {
        while (sent < pieces.length && sent - there < AHEAD * Net.ADD) {
            int to = Math.min(pieces.length, sent + Net.ADD);
            PacketDistributor.sendToServer(new Net.Add(job, name, pieces.length, sent, List.of(Arrays.copyOfRange(pieces, sent, to))));
            sent = to;
        }
        say(Net.msg("sending", name, there * 100 / pieces.length), false);
    }
    static void answer(Net.Added m) {
        if (pieces == null || m.job() != job) return;             // an answer to messages that were still under way when it broke off
        if (!m.problem().isEmpty()) { failed(m.problem()); return; }
        there = m.got();
        if (there < pieces.length) { send(); return; }
        pieces = null;
        say(Net.msg("added", name), false);
        next();
    }
    private static void failed(String why) { pieces = null; say(Net.msg("not_added", name, why), true); next(); }
    private static void say(Component c, boolean problem) {
        // With several files the news of a broken one stays until the user has seen it: the good ones appear in the list anyway.
        if (bad && busy && !problem) return;
        news = c; bad = problem;
    }
    static void seen() { if (!busy) { news = Component.empty(); bad = false; } }
}
