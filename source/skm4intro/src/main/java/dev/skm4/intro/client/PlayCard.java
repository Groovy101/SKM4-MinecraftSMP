package dev.skm4.intro.client;

import dev.skm4.intro.IntroNet;
import dev.skm4.intro.IntroServer;
import dev.skm4.intro.SKM4Intro;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.neoforged.fml.ModList;

/**
 * "Click to play", for everybody who has been here before. The sister of the card in front of the film: whoever is new gets that one, so nobody ever sees two.
 * Whoever has to type a password does it on this card (Password), and a right one opens it. SKM4 Flow's entrance waits behind it, and the server keeps the player from harm (Doorway).
 * On a slow connection the flower is there before the server has said which card it is, and it stays after the click until the game has caught up: nothing of the entrance may play unseen.
 * What comes after what is in Latch.
 */
final class PlayCard {
    /** A click or key that was meant for something before the card doesn't count. */
    private static final double DEAF = 0.35;
    /**
     * So many ticks the card is up before it asks for the click. On a slow connection or a slow computer the server's wish for a password comes after the card,
     * and a click before it would be spent on the wrong one.
     */
    private static final int SETTLE = 20;
    /** A real spectator doesn't get the card. So many ticks for the server to say that they are none. */
    private static final int WATCHER = 100;
    /** So many ticks the card waits for the server to ask for the password on it. */
    private static final int PATIENT = 400;

    /** So many ticks after the loading screen a spectator gets the flower too, if the server hasn't said anything by then. Usually it has. */
    private static final int BLINK = 3;

    private static final Latch LATCH = new Latch();
    /** Between the loading picture and the card, for whoever has to type a password. */
    private static final Threshold THRESHOLD = new Threshold();
    /** Since when the loading picture stays only because of that. Below 0: it doesn't. */
    private static double kept = -1;
    /** The player had to type a password in the chat first, because the server doesn't ask for this card. */
    private static boolean blind;
    private static PlayScreen screen;
    /** When it was first seen, last opened, and when the name came onto it. Below 0: not yet. */
    private static double since, opened, named;
    /** When the game began to look around the player, in a cave. Below 0: not yet. */
    private static double turns;
    /** How much of the line about loading is to be seen. */
    private static float loading;
    /** The server knows that the card is up. */
    private static boolean told;
    private static boolean armed;
    private static int late, settled;
    /** When the card began to ask for the click. Below 0: not yet. */
    private static double calls;
    /** The film for somebody new comes next. It begins with the same flower, so this one doesn't burst. */
    private static boolean film;
    /** Over, but in front for one more tick: SKM4 Flow only begins at its next one, and until then the world would flash up. */
    private static boolean leaving;
    /** The flower turns faster while the server looks at the password. */
    private static float spin;
    private static float leanX, leanY;
    private static double drawn;

    private PlayCard() {}

    /** A new login. The server's word is on its way, but on a slow connection it can take a minute, and until then nobody knows what comes next. */
    static void begin(net.neoforged.neoforge.common.extensions.ICommonPacketListener c) {
        clear();
        LATCH.begin(now(), (IntroConfig.click() || IntroConfig.play()) && IntroNet.speaks(c));
        THRESHOLD.begin(now(), IntroConfig.login() && IntroNet.asksHere(c) && !Minecraft.getInstance().hasSingleplayerServer());
    }

    /** The server's word. film: the player is new, and the film comes instead of this card. */
    static void word(boolean film) {
        // A world of your own needs no door.
        boolean card = !film && IntroConfig.click() && !Minecraft.getInstance().hasSingleplayerServer(), seen = since >= 0;
        if (!LATCH.word(card, seen && !film)) {
            if (card) SKM4Intro.LOG.info("[SKM4 Intro] The server's word came when nobody waited for it any more, so there is no click to play");
            return;
        }
        late = settled = 0;
        if (!film || !seen) return;
        var p = Minecraft.getInstance().player;
        // Somebody new who has to choose a password first: the flower stays for that.
        if (p != null && p.isSpectator()) LATCH.back(); else handOver();
    }

    /** Whatever happens: without it there is no card, and PlayScreen closes itself. */
    static void clear() {
        // Whatever way the card goes, a password that was typed on it is not needed any longer and must not stay in the memory.
        Password.forget();
        LATCH.clear();
        THRESHOLD.clear();
        kept = -1;
        blind = armed = film = leaving = told = false;
        screen = null;
        since = opened = named = calls = turns = -1;
        late = settled = 0;
        leanX = leanY = spin = loading = 0;
    }

    /** The server wants a password. If the player has already clicked, or the card is just going, it is a new card. */
    static void ask() {
        THRESHOLD.clear();
        if (!LATCH.clicked() && !leaving) return;
        SKM4Intro.LOG.info("[SKM4 Intro] The password is asked for after the click, so the card is there again");
        unclick();
    }

    private static void unclick() {
        LATCH.back();
        calls = -1;
        settled = 0;
        armed = film = leaving = told = false;
        since = opened = named = drawn = now();
    }

    static boolean pending() { return LATCH.at() != Latch.At.NONE && !leaving || Password.needed() || due(); }

    /** The server's request for the password may still come. Until then nothing of the world is to be seen: if the loading picture is gone already, the flower is there. */
    private static boolean due() {
        var p = Minecraft.getInstance().player;
        return p != null && THRESHOLD.due(p.isSpectator());
    }

    /** Asked when the game wants to take its loading picture away. */
    static boolean keepsLoading() {
        var p = Minecraft.getInstance().player;
        if (p == null || !THRESHOLD.keeps(now(), p.isSpectator())) return false;
        if (kept < 0) kept = now();
        return true;
    }

    /** Also in its last moment. */
    static boolean busy() { return leaving || pending(); }

    private static boolean up() { return pending() && screen != null && Minecraft.getInstance().screen == screen; }

    private static boolean ready(Minecraft mc) {
        return mc.player != null && mc.level != null && mc.player.isAlive() && mc.screen == null && mc.getOverlay() == null && mc.getCameraEntity() == mc.player && (!mc.player.isSpectator() || Password.needed() || due());
    }

    /** The screen in front has just closed, and the card opens at the next tick. Without this the world would flash up in between. */
    static boolean covers() { return leaving || pending() && !up() && ready(Minecraft.getInstance()); }

    static boolean shows() { return up() || covers(); }

    /** SKM4 Flow's entrance has to wait. Not for a spectator: Flow finds out by itself that a password is missing, and is ready for the moment after it. */
    static boolean holds() {
        var p = Minecraft.getInstance().player;
        return pending() && (p == null || !p.isSpectator());
    }

    /** Down on the land from above, where Flow's entrance begins: the game only prepares what the camera sees, so this is there when the player clicks. */
    static View view() {
        Minecraft mc = Minecraft.getInstance();
        if (!shows()) return null;
        // Inside, two turns around the player: then all that the entrance shows of the cave is there as well, and not only what lies in front of their eyes. Not for longer, because the ears turn too.
        if (Entrance.inside()) {
            if (turns < 0) turns = now();
            double t = now() - turns;
            return new View(mc.player.getEyePosition(), mc.player.getYRot() + (t < 6 ? (float) (t * 120) : 0), 0, 0, 100);
        }
        return new View(mc.player.position().add(0, Math.min(110, mc.options.getEffectiveRenderDistance() * 10), 0), mc.player.getYRot(), 90, 0, 100);
    }

    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (leaving) { if (!film && mc.player != null && !shatter()) Intro.light(); clear(); return; }
        if (mc.player == null || mc.level == null) return;
        THRESHOLD.tick(mc.screen instanceof net.minecraft.client.gui.screens.ReceivingLevelScreen, mc.player.isSpectator(), Stage.here(mc.level, mc.player.chunkPosition().x, mc.player.chunkPosition().z));
        if (kept >= 0 && !due()) {
            SKM4Intro.LOG.info("[SKM4 Intro] The loading picture stayed {} s longer, {}", String.format(java.util.Locale.ROOT, "%.1f", now() - kept), Password.needed() ? "until the server asked for the password" : "but the server did not ask for a password");
            kept = -1;
        }
        if (!pending()) return;
        if (Password.needed() || due()) {
            // The time of the flower counts below too, so that the chat is free soon if no request comes.
            if (up() && !Password.needed()) late++;
            if (!up() && ready(mc)) open(mc);
            return;
        }
        if (mc.screen instanceof net.minecraft.client.gui.screens.ReceivingLevelScreen) return;
        // Whoever is needed in the game is let in at once.
        if (!mc.player.isAlive() || mc.player.hurtTime > 0) { give("the player is needed in the game"); return; }
        // The password was typed in the chat, and the film comes now. Never two cards.
        if (LATCH.at() == Latch.At.ASKS && !mc.player.isSpectator() && Intro.expected()) { if (up()) handOver(); else clear(); return; }
        boolean word = LATCH.at() == Latch.At.WORD;
        if (word) {
            if (!up() && mc.screen == null && mc.getOverlay() == null && (!mc.player.isSpectator() || ++late > BLINK)) {
                if (since < 0) SKM4Intro.LOG.info("[SKM4 Intro] The world is there, but the server hasn't said yet what comes next");
                open(mc);
            }
        } else if (mc.player.isSpectator()) {
            blind |= mc.player.hasEffect(MobEffects.BLINDNESS);
            if (blind && up()) {
                // The server's word that this card is wanted waits behind all that is sent at a login, up to ten seconds on a slow computer. The flower stays until then.
                if (LATCH.clicked()) unclick();
                calls = -1;
                // Or the password is typed in the chat, and the card is in the way.
                if (!asksHere(mc) || ++late > PATIENT) { since = -1; mc.setScreen(null); }
            }
            if (!blind && ++late > (up() ? SETTLE : WATCHER)) give("a spectator");
            return;
        }
        Latch.At before = LATCH.at();
        if (LATCH.tick(now(), up(), Stage.here(mc.level, mc.player.chunkPosition().x, mc.player.chunkPosition().z), Entrance::settled)) { enter(mc); return; }
        if (word && LATCH.clicked()) SKM4Intro.LOG.info("[SKM4 Intro] The server never said what comes next, so the player is let in");
        if (before != Latch.At.OPENS && LATCH.at() == Latch.At.OPENS && !LATCH.typed()) Score.sound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.2F, 0.8F);
        if (word) return;
        if (LATCH.clicked()) {
            // Back from the pause menu, or from whatever else went first.
            if (!up() && ready(mc)) open(mc);
            return;
        }
        if (up()) {
            ask(mc);
            if (++settled >= SETTLE && calls < 0) calls = now();
            return;
        }
        // Anything else that opens goes first, and the card is there again afterwards.
        if (!ready(mc)) return;
        // Out of the blindness: that picture breaks away. After the loading screen it already does, and after a menu nothing should fly about.
        if (blind) shatter();
        blind = false;
        open(mc);
        ask(mc);
    }

    private static void open(Minecraft mc) {
        opened = now();
        armed = false;
        if (since < 0) since = drawn = opened;
        mc.setScreen(screen = new PlayScreen());
    }

    /** The card asks for the click from now on. */
    private static void ask(Minecraft mc) {
        if (told) return;
        waits();
        SKM4Intro.LOG.info("[SKM4 Intro] Click to play");
    }

    private static void waits() { told = true; tell(IntroServer.WAITING); }

    /** The password was right, and that is as good as a click. */
    static void opened() {
        Minecraft mc = Minecraft.getInstance();
        SKM4Intro.LOG.info("[SKM4 Intro] The password was right");
        // An admin who was a spectator before is one again.
        if (since < 0 || mc.player == null || mc.player.isSpectator()) { clear(); return; }
        film = Intro.expected();
        LATCH.password(film);
        if (!film) waits();
        Score.sound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.2F, 0.8F);
    }

    private static boolean asksHere(Minecraft mc) { return IntroConfig.login() && mc.getConnection() != null && IntroNet.asksHere(mc.getConnection()); }

    /** No card after all. */
    private static void give(String why) {
        SKM4Intro.LOG.info("[SKM4 Intro] No click to play: {}", why);
        boolean known = told;
        clear();
        if (known) tell(IntroServer.ENTERED);
    }

    private static void enter(Minecraft mc) {
        if (film) { handOver(); return; }
        if (told) Intro.owes();
        leave(mc);
    }

    /** The film's own card goes on with the same flower. */
    private static void handOver() {
        film = true;
        Intro.goOn((float) (now() - since) + spin);
        leave(Minecraft.getInstance());
    }

    private static void leave(Minecraft mc) {
        leaving = true;
        if (mc.screen == screen) mc.setScreen(null);
    }

    /** A click, Space or Enter. */
    static void go() {
        if (!armed || Password.needed() || !LATCH.click()) return;
        Score.sound(SoundEvents.UI_BUTTON_CLICK.value(), 1, 0.25F);
    }

    /** Escape: the pause menu with its way out. "Back to game" leads back to the card. */
    static void pause() { if (LATCH.at() != Latch.At.OPENS) Minecraft.getInstance().setScreen(new PauseScreen(true)); }

    /** The flower leans towards the mouse. */
    static void draw(GuiGraphics g, float mouseX, float mouseY, int width, int height) {
        float mx = mouseX * 2 / Math.max(1, width) - 1, my = mouseY * 2 / Math.max(1, height) - 1;
        double now = now();
        float step = (float) Mth.clamp(now - drawn, 0, 0.1), k = 1 - (float) Math.exp(-step * 9);
        drawn = now;
        leanX += (Mth.clamp(mx, -1, 1) - leanX) * k;
        leanY += (Mth.clamp(my, -1, 1) - leanY) * k;
        if (!armed && calls >= 0 && opened >= 0 && now - opened > DEAF && !PlayScreen.held()) armed = true;
        LATCH.picture(step);
        // Decided here and nowhere else: whatever way it came to this, whoever has to click or type sees where.
        if (named < 0 && (LATCH.at() == Latch.At.ASKS || Password.needed())) named = now;
        if (Password.checking()) spin += step * 7;
        String name = Minecraft.getInstance().player.getGameProfile().getName();
        boolean typed = LATCH.typed(), waits = !Password.needed() && (LATCH.at() == Latch.At.WORD || LATCH.at() == Latch.At.WAITS || due());
        float t = since < 0 ? 0 : (float) (now - since), name0 = named < 0 ? 0 : (float) (now - named), out = LATCH.out(), burst = LATCH.burst();
        // After the click the flower turns a little faster: it has been heard.
        if (LATCH.at() == Latch.At.WAITS) spin += step * 1.5F * Ease.smooth(out, 0.1F, 0.8F);
        boolean words = !typed && !Password.needed();
        float call = words && calls >= 0 ? Ease.smooth((float) (now - calls), 0, 0.4F) * (LATCH.quick() ? 1 : 1 - Ease.smooth(out, 0, 0.2F)) : 0;
        // Only when it takes long enough to wonder about it.
        float wish = waits && (LATCH.at() == Latch.At.WAITS ? out > 0.7F : t > 1.5F) ? 1 : 0;
        loading += Mth.clamp(wish - loading, -step * 5, step * 2.5F);
        Overlay.play(g, name, t, name0, spin, film ? 0 : burst, typed ? out : burst, call, loading, LATCH.at() != Latch.At.WAITS || Entrance.looks(), 0.09F * Password.pulse(), leanX, leanY, width, height);
        if (Password.needed() || typed) Password.draw(g, Ease.smooth(name0, 0.1F, 0.6F), out, mouseX, mouseY, width, height);
    }

    static double now() { return System.nanoTime() / 1.0e9; }

    private static void tell(int state) {
        var c = Minecraft.getInstance().getConnection();
        if (c != null) IntroNet.report(c, state);
    }

    private static final MethodHandle SHATTER = find();

    private static MethodHandle find() {
        if (!ModList.get().isLoaded("skm4flow")) return null;
        try {
            var m = Class.forName("dev.skm4.flow.Cover").getDeclaredMethod("breakPicture");
            m.setAccessible(true);
            return MethodHandles.lookup().unreflect(m);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            SKM4Intro.LOG.warn("[SKM4 Intro] SKM4 Flow's breaking picture is not there, so the card ends in a flash of light: {}", e.toString());
            return null;
        }
    }

    /** The last picture falls apart into tiles, as SKM4 Flow does it with the loading picture. */
    private static boolean shatter() {
        if (SHATTER == null) return false;
        try {
            SHATTER.invokeExact();
            return true;
        } catch (Throwable t) {
            return false;
        }
    }
}
