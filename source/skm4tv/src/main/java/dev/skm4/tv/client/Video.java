package dev.skm4.tv.client;

import dev.skm4.tv.BigTvBlock;
import dev.skm4.tv.Channel;
import dev.skm4.tv.Clock;
import dev.skm4.tv.SKM4Tv;
import dev.skm4.tv.TvEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.neoforged.fml.ModList;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** YouTube and Twitch on the glass. One browser for each video, however many TVs show it, and {@link Slots#MOST} at once. Render thread only. */
final class Video {
    private Video() {}
    private static final boolean MCEF = ModList.get().isLoaded("mcef");
    /** A video that did not play gets another try after this time; one that only takes long is given up after PATIENCE. */
    private static final long AGAIN = 60_000, PATIENCE = 30_000, SEND = 500;

    private static final Slots<TvEntity> SLOTS = new Slots<>();
    private static final class Screen {
        final String key;
        final Channel channel;
        final Shot shot;
        final Mcef.Page page;
        final int place;
        boolean big, played;
        long opened = Clock.now(), sent;
        float loud = -1;
        Screen(String key, Channel channel, int place, Mcef.Page page, boolean big) {
            this.key = key; this.channel = channel; this.place = place; this.page = page; this.big = big;
            // Made when it is first needed: this class is already there while the game starts, before drawing is.
            if (SHOTS[place] == null) SHOTS[place] = new Shot("video/" + place, () -> PLACES[place] == null ? 0 : PLACES[place].texture());
            shot = SHOTS[place];
        }
    }
    private static final Map<String, Screen> OPEN = new HashMap<>();
    private static final Mcef.Page[] PLACES = new Mcef.Page[Slots.MOST];
    private static final Shot[] SHOTS = new Shot[Slots.MOST];
    private static final Map<String, Long> FAILED = new HashMap<>();
    /** How often a video did not play: the wait grows, and it no longer pushes others out. */
    private static final Map<String, Integer> FAILS = new HashMap<>();
    private static String script;

    /** -1 idle, 0 to 100 while the browser is loading. */
    private static volatile int loading = -1;
    private static volatile boolean loadFailed;
    private static boolean broken, present;
    private static long looked = Long.MIN_VALUE / 2;

    /** While the game starts. */
    static void prepare() {
        if (!MCEF) return;
        boolean other = ModList.get().getMods().stream().anyMatch(m -> !m.getModId().equals(SKM4Tv.MODID) && m.getDependencies().stream().anyMatch(d -> d.getModId().equals("mcef")));
        try {
            // Now, and not while a picture is being drawn.
            Mcef.commit();
            // Another mod that is built on MCEF expects it to start as usual. It only can if MCEF loads its browser or has it: else the game would crash.
            if (other && (!com.cinemamod.mcef.MCEF.getSettings().isSkipDownload() || Mcef.present())) return;
            Mcef.sleep();
        } catch (Exception | LinkageError e) { fail(e); }
    }
    private static void fail(Throwable e) { broken = true; SKM4Tv.LOG.warn("[SKM4 TV] The video player cannot be used", e); }

    static boolean installed() { return MCEF; }
    /** Are the files there? Asked often, looked up once in two seconds. */
    private static boolean present() {
        long now = Clock.now();
        if (now - looked > 2000) { looked = now; present = loading < 0 && Mcef.present(); }
        return present;
    }
    private static boolean usable() { return MCEF && !broken && Settings.VIDEO.get() && present(); }

    // ---- the key of the remote ----

    static Component label() {
        if (broken) return tr("play.failed");
        if (loading >= 0) return tr("play.loading", loading);
        if (Mcef.busy()) return tr("play.wait");
        if (!present()) return tr(loadFailed ? "play.retry" : "play.press");
        return tr(Settings.VIDEO.get() ? "play.on" : "play.off");
    }
    private static Component tr(String k, Object... a) { return Component.translatable("gui.skm4tv." + k, a); }
    static boolean on() { return usable(); }
    static boolean canPress() { return !broken && loading < 0 && !Mcef.busy(); }

    /** PLAY ON THE TV: loads the browser the first time, after that it switches the video of this game on and off. */
    static void press() {
        if (!MCEF || !canPress()) return;
        boolean there = present();
        Settings.VIDEO.set(!there || !Settings.VIDEO.get());
        Settings.VIDEO.save();
        FAILED.clear();
        FAILS.clear();
        if (!Settings.VIDEO.get()) { close(); return; }
        if (there) return;
        loading = 0;
        loadFailed = false;
        Thread t = new Thread(() -> {
            try { Mcef.download(p -> loading = p); }
            catch (Throwable e) { loadFailed = true; SKM4Tv.LOG.warn("[SKM4 TV] The browser could not be loaded", e); }
            finally {
                loading = -1;
                looked = Long.MIN_VALUE / 2;
            }
        }, "SKM4 TV browser download");
        t.setDaemon(true);
        t.start();
    }

    // ---- the picture ----

    static String key(TvEntity tv) { return tv.channel() + ":" + tv.link(tv.channel()); }

    /** A TV with a video is being drawn from nearby. The browser's picture, or null as long as there is none to show. */
    static Shot of(TvEntity tv, View view) {
        if (tv.link(tv.channel()).isEmpty() || !usable()) return null;
        String key = key(tv);
        SLOTS.see(key, tv, view.far, tv.getBlockState().getBlock() instanceof BigTvBlock, Clock.now());
        Screen s = OPEN.get(key);
        return s != null && s.played && s.page.painted() ? s.shot.shown() : null;
    }

    /**
     * Once per tick: opens and closes browsers and sets how loud they are. The squared distance of the one that is heard, or a huge number.
     * film: the squared distance of the trailer TV that could be heard; a video further away stays silent.
     */
    static double tick(Minecraft mc, double film) {
        if (SLOTS.isEmpty() && OPEN.isEmpty()) return Double.MAX_VALUE;
        try { return run(mc, film); }
        catch (Exception | LinkageError e) { fail(e); close(); return Double.MAX_VALUE; }
    }

    private static double run(Minecraft mc, double film) {
        long now = Clock.now();
        for (String key : SLOTS.keys()) {
            Slots.Want<TvEntity> w = SLOTS.get(key);
            // Another world, for example through a door: what was there is gone at once.
            if (w.tv.getLevel() != mc.level) SLOTS.drop(key);
            else if (!w.tv.isRemoved() && w.tv.on() && key(w.tv).equals(key)) w.off = 0;
            else {
                // This TV has been switched over, off or broken. Maybe another one still shows that video.
                TvEntity other = Sets.nearest(key, false);
                if (other != null) {
                    w.tv = other;
                    w.far = View.of(other).far;
                    w.big = other.getBlockState().getBlock() instanceof BigTvBlock;
                    w.off = 0;
                } else if (!OPEN.containsKey(key)) SLOTS.drop(key);
                else if (w.off == 0) w.off = now;
                else if (now - w.off > Slots.OFF) SLOTS.drop(key);
            }
        }
        FAILED.values().removeIf(t -> now > t);
        Set<String> chosen = usable() ? SLOTS.choose(OPEN.keySet(), FAILED.keySet(), FAILS.keySet(), now) : Set.of();
        for (var i = OPEN.values().iterator(); i.hasNext(); ) {
            Screen s = i.next();
            if (!chosen.contains(s.key)) { shut(s); i.remove(); }
        }
        for (String key : chosen) if (!OPEN.containsKey(key)) open(key, SLOTS.get(key));
        if (OPEN.isEmpty()) return Double.MAX_VALUE;

        for (var i = OPEN.values().iterator(); i.hasNext(); ) {
            Screen s = i.next();
            String state = s.page.state;
            if (state.equals("playing") || state.equals("ad")) { s.played = true; FAILS.remove(s.key); }
            // Not live, an error, a page that wants a click, or nothing at all: the still picture stays and there is no browser for a while.
            if (state.equals("error") || state.equals("offline") || state.equals("gate") || !s.played && now - s.opened > PATIENCE) {
                SKM4Tv.LOG.info("[SKM4 TV] {} does not play: {}", s.key, state);
                FAILED.put(s.key, now + AGAIN * Math.min(5, FAILS.merge(s.key, 1, Integer::sum)));
                shut(s);
                i.remove();
            }
        }
        // Only the nearest one is heard: the nearest TV, whether it is looked at or not. A video that does not play yet silences nothing.
        Screen heard = null;
        TvEntity from = null;
        double near = film;
        for (Screen s : OPEN.values()) {
            TvEntity t = s.played ? Sets.nearest(s.key, true) : null;
            if (t != null && View.of(t).far < near) { near = View.of(t).far; heard = s; from = t; }
        }
        boolean quiet = mc.isPaused() || mc.options.pauseOnLostFocus && !mc.isWindowActive() || mc.player == null;
        float master = mc.options.getSoundSourceVolume(SoundSource.MASTER), records = mc.options.getSoundSourceVolume(SoundSource.RECORDS);
        float loudest = 0;
        for (Screen s : OPEN.values()) {
            Slots.Want<TvEntity> w = SLOTS.get(s.key);
            if (w.big != s.big) { s.big = w.big; s.page.resize(wide(s.big), high(s.big)); }
            float would = s == heard ? Slots.loudness(near, from.volume(), master, records) : 0, loud = quiet ? 0 : would;
            // Also while it is quiet: the film must not take over because the player looks at another window.
            loudest = Math.max(loudest, would);
            if (now - s.sent >= SEND || Math.abs(loud - s.loud) > 0.02F || (loud == 0) != (s.loud == 0)) {
                s.sent = now;
                s.loud = loud;
                s.page.run(script + String.format(Locale.ROOT, "(%.3f, %.2f, %d);", loud, Math.max(0, Clock.server() - w.tv.start()) / 1000.0, high(s.big)));
            }
        }
        return loudest > 0 ? near : Double.MAX_VALUE;
    }

    private static int wide(boolean big) { return big ? 854 : 640; }
    private static int high(boolean big) { return big ? 480 : 360; }

    private static void open(String key, Slots.Want<TvEntity> w) {
        if (!Mcef.start()) { broken = true; SKM4Tv.LOG.warn("[SKM4 TV] MCEF could not start its browser"); return; }
        if (script == null) try (var in = Video.class.getResourceAsStream("/skm4tv/player.js")) { script = new String(in.readAllBytes(), StandardCharsets.UTF_8); }
        catch (IOException e) { fail(e); return; }
        int place = 0;
        while (place < PLACES.length && PLACES[place] != null) place++;
        if (place == PLACES.length) return;
        Channel c = w.tv.channel();
        String address = Fence.embed(c == Channel.TWITCH, w.tv.link(c), (Clock.server() - w.tv.start()) / 1000);
        Mcef.Page page = PLACES[place] = new Mcef.Page(address, wide(w.big), high(w.big));
        OPEN.put(key, new Screen(key, c, place, page, w.big));
    }
    private static void shut(Screen s) {
        s.page.close();
        PLACES[s.place] = null;
    }
    private static void close() {
        OPEN.values().forEach(Video::shut);
        OPEN.clear();
    }
    /** The player has left the world. */
    static void end() {
        if (SLOTS.isEmpty() && OPEN.isEmpty()) return;
        close();
        SLOTS.clear();
        FAILED.clear();
        FAILS.clear();
    }
}
