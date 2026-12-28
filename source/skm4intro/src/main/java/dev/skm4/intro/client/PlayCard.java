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
 * Whoever has to type a password does it on this card (Password), and a right one opens it. SKM4 Flow's entrance waits behind it, and until the click the server keeps the player from harm (Doorway).
 */
final class PlayCard {
    /** Seconds from the click until the card breaks into the world. */
    private static final double OPENING = 0.45;
    /** After a password the petals of it fly into the flower first. */
    private static final double HOME = 0.24;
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

    /** The card is still to come, or there. */
    private static boolean pending;
    /** The player had to type a password in the chat first, because the server doesn't ask for this card. */
    private static boolean blind;
    private static PlayScreen screen;
    /** When it was first seen, last opened, and clicked. Below 0: not yet. */
    private static double since, opened, clicked;
    private static boolean armed;
    private static int late, settled;
    /** When the card began to ask for the click. Below 0: not yet. */
    private static double calls;
    /** The password was right just now. */
    private static boolean typed;
    /** The film for somebody new comes next. It begins with the same flower, so this one doesn't burst. */
    private static boolean film;
    /** Over, but in front for one more tick: SKM4 Flow only begins at its next one, and until then the world would flash up. */
    private static boolean leaving;
    /** The flower turns faster while the server looks at the password. */
    private static float spin;
    private static float leanX, leanY;
    private static double drawn;

    private PlayCard() {}

    /** The server has said that this player is not new. */
    static void offer() {
        clear();
        // A world of your own needs no door.
        pending = IntroConfig.click() && !Minecraft.getInstance().hasSingleplayerServer();
    }

    /** Whatever happens: without it there is no card, and PlayScreen closes itself. */
    static void clear() {
        pending = blind = armed = typed = film = leaving = false;
        screen = null;
        since = opened = clicked = calls = -1;
        late = settled = 0;
        leanX = leanY = spin = 0;
    }

    /** The server wants a password. If the player has already clicked, or the card is just going, it is a new card. */
    static void ask() {
        if (clicked < 0 && !leaving) return;
        SKM4Intro.LOG.info("[SKM4 Intro] The password is asked for after the click, so the card is there again");
        unclick();
    }

    private static void unclick() {
        clicked = calls = -1;
        settled = 0;
        armed = typed = film = leaving = false;
        since = opened = drawn = now();
    }

    static boolean pending() { return pending && !leaving || Password.needed(); }

    private static boolean up() { return pending() && screen != null && Minecraft.getInstance().screen == screen; }

    private static boolean ready(Minecraft mc) {
        return mc.player != null && mc.level != null && mc.player.isAlive() && mc.screen == null && mc.getOverlay() == null && mc.getCameraEntity() == mc.player && (!mc.player.isSpectator() || Password.needed());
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
        if (!shows() || mc.level.dimensionType().hasCeiling() || !mc.level.dimensionType().hasSkyLight()) return null;
        return new View(mc.player.position().add(0, Math.min(110, mc.options.getEffectiveRenderDistance() * 10), 0), mc.player.getYRot(), 90, 0, 100);
    }

    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (leaving) { if (!film && mc.player != null && !shatter()) Intro.light(); clear(); Password.forget(); return; }
        if (!pending() || mc.player == null || mc.level == null) return;
        if (Password.needed()) {
            if (up() || !ready(mc)) return;
            if (since < 0) since = drawn = now();
            opened = now();
            mc.setScreen(screen = new PlayScreen());
            return;
        }
        // Whoever is needed in the game is let in at once.
        if (!mc.player.isAlive() || mc.player.hurtTime > 0) { give("the player is needed in the game"); return; }
        if (mc.player.isSpectator()) {
            blind |= mc.player.hasEffect(MobEffects.BLINDNESS);
            if (blind && up()) {
                // The server's word that this card is wanted waits behind all that is sent at a login, up to ten seconds on a slow computer. The flower stays until then.
                if (clicked >= 0) unclick();
                calls = -1;
                // Or the password is typed in the chat, and the card is in the way.
                if (!asksHere(mc) || ++late > PATIENT) { since = -1; mc.setScreen(null); }
            }
            if (!blind && ++late > WATCHER) give("a spectator");
            return;
        }
        if (clicked >= 0) { if (now() - clicked >= OPENING + (typed && !film ? HOME : 0)) enter(mc); return; }
        if (up() && ++settled >= SETTLE && calls < 0) calls = now();
        // Anything else that opens goes first, and the card is there again afterwards.
        if (up() || !ready(mc)) return;
        // Out of the blindness: that picture breaks away. After the loading screen it already does, and after a menu nothing should fly about.
        if (blind) shatter();
        blind = false;
        opened = now();
        armed = false;
        if (since < 0) {
            since = drawn = opened;
            tell(IntroServer.WAITING);
            SKM4Intro.LOG.info("[SKM4 Intro] Click to play");
        }
        mc.setScreen(screen = new PlayScreen());
    }

    /** The password was right, and that is as good as a click. */
    static void opened() {
        Minecraft mc = Minecraft.getInstance();
        SKM4Intro.LOG.info("[SKM4 Intro] The password was right");
        // An admin who was a spectator before is one again.
        if (since < 0 || mc.player == null || mc.player.isSpectator()) { clear(); return; }
        film = Intro.expected();
        pending = typed = true;
        clicked = now();
        if (!film) { tell(IntroServer.WAITING); tell(IntroServer.ENTERED); }
        Score.sound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.2F, 0.8F);
    }

    private static boolean asksHere(Minecraft mc) { return IntroConfig.login() && mc.getConnection() != null && IntroNet.asksHere(mc.getConnection()); }

    /** No card after all. */
    private static void give(String why) {
        SKM4Intro.LOG.info("[SKM4 Intro] No click to play: {}", why);
        boolean told = since >= 0;
        clear();
        if (told) tell(IntroServer.ENTERED);
    }

    private static void enter(Minecraft mc) {
        if (film) Intro.goOn((float) (now() - since) + spin);
        leaving = true;
        if (mc.screen == screen) mc.setScreen(null);
    }

    /** A click, Space or Enter. */
    static void go() {
        if (!armed || clicked >= 0 || Password.needed()) return;
        clicked = now();
        tell(IntroServer.ENTERED);
        Score.sound(SoundEvents.UI_BUTTON_CLICK.value(), 1, 0.25F);
        Score.sound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.2F, 0.8F);
    }

    /** Escape: the pause menu with its way out. "Back to game" leads back to the card. */
    static void pause() { if (clicked < 0) Minecraft.getInstance().setScreen(new PauseScreen(true)); }

    /** The flower leans towards the mouse. */
    static void draw(GuiGraphics g, float mouseX, float mouseY, int width, int height) {
        float mx = mouseX * 2 / Math.max(1, width) - 1, my = mouseY * 2 / Math.max(1, height) - 1;
        double now = now();
        float step = (float) Mth.clamp(now - drawn, 0, 0.1), k = 1 - (float) Math.exp(-step * 9);
        drawn = now;
        leanX += (Mth.clamp(mx, -1, 1) - leanX) * k;
        leanY += (Mth.clamp(my, -1, 1) - leanY) * k;
        if (!armed && calls >= 0 && opened >= 0 && now - opened > DEAF && !PlayScreen.held()) armed = true;
        if (Password.checking()) spin += step * 7;
        String name = Minecraft.getInstance().player.getGameProfile().getName();
        float t = since < 0 ? 0 : (float) (now - since), out = clicked < 0 ? -1 : (float) (now - clicked);
        boolean words = !typed && !Password.needed();
        float call = words && calls >= 0 ? Ease.smooth((float) (now - calls), 0, 0.4F) : 0;
        Overlay.play(g, name, t, spin, film ? 0 : out - (typed ? (float) HOME : 0), out, call, 0.09F * Password.pulse(), leanX, leanY, width, height);
        if (!words) Password.draw(g, Ease.smooth(t, 0.1F, 0.6F), out, mouseX, mouseY, width, height);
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
