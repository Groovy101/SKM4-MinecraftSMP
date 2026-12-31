package dev.skm4.intro.client;

import dev.skm4.intro.IntroNet;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

/**
 * The password of players who are not logged in by Mojang, on the same card as "Click to play" instead of /login and /register in the chat. Every letter is a petal.
 * MixAuth on the server still decides, and what it answers in the chat is shown here. A right password is the click, too.
 */
final class Password {
    /** What the server wants to know. */
    static final int NOTHING = 0, LOGIN = 1, REGISTER = 2;
    /** MixAuth doesn't take more. */
    private static final int MOST = 72;
    /** Seconds without an answer until the player may try again. Longer than a bad line hangs: an answer that comes later is not seen on the card, and each wrong try counts. */
    private static final double PATIENCE = 25;
    /** The first request in the chat comes a moment before the word that this card is wanted. */
    private static final double EARLY = 3;
    private static final int RED = 0xFF8A70;

    private static int stage, min;
    private static final StringBuilder TYPED = new StringBuilder();
    /** The new password, while it is typed a second time. */
    private static String first;
    private static String error;
    private static boolean open;
    private static double joined, sent, wrong, pressed;
    /** Where the last picture had its two buttons, in pixels of the screen. */
    private static float mid, eyeX, rowY, goY, reach;

    private Password() {}

    static void clear() {
        stage = NOTHING;
        min = 0;
        forget();
        joined = PlayCard.now();
    }

    static void forget() {
        TYPED.setLength(0);
        first = error = null;
        open = false;
        sent = wrong = pressed = -100;
    }

    static boolean needed() { return stage != NOTHING; }

    /** LOGIN or REGISTER while the server waits for one. */
    static int wanted() { return stage; }

    /** The server's word. */
    static void door(int wanted, int least) {
        if (wanted == NOTHING) {
            if (!needed()) return;
            stage = NOTHING;
            PlayCard.opened();
            return;
        }
        if (!IntroConfig.login() || stage == wanted) return;
        forget();
        stage = wanted;
        min = least;
        PlayCard.ask();
    }

    /** Waiting for the server's answer. */
    static boolean checking() { return needed() && PlayCard.now() - sent < PATIENCE; }

    /** 1 at a key press, and then quickly 0. */
    static float pulse() { return (float) Math.exp(-(PlayCard.now() - pressed) * 9); }

    // ---- typing ----

    static void type(char c) {
        if (checking()) return;
        if (space(c)) {
            // Once, and not again and again while the key is held down.
            if (!noSpace().equals(error)) refuse(noSpace());
        } else if (add(c)) tick(1.5F + 0.02F * Math.min(20, TYPED.length()));
    }

    /** MixAuth refuses a password with a space in it. */
    private static boolean space(int c) { return Character.isWhitespace(c) || Character.isSpaceChar(c); }

    private static String noSpace() { return Component.translatable("skm4intro.password.space").getString(); }

    private static boolean add(char c) {
        if (TYPED.length() >= MOST || Character.isISOControl(c) || c == ChatFormatting.PREFIX_CODE) return false;
        TYPED.append(c);
        error = null;
        return true;
    }

    /** All of it or nothing: a password without its space would be another one, and nobody would know. One sound, not one for each letter. */
    private static void paste(String word) {
        if (word.chars().anyMatch(Password::space)) { refuse(noSpace()); return; }
        boolean any = false;
        for (char c : word.toCharArray()) any |= add(c);
        if (any) tick(1.5F);
    }

    private static void tick(float pitch) {
        pressed = PlayCard.now();
        Score.sound(SoundEvents.CHERRY_LEAVES_PLACE, pitch, 0.35F);
    }

    static void key(int key, int mods) {
        if (checking()) return;
        boolean ctrl = net.minecraft.client.gui.screens.Screen.hasControlDown();
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) send();
        else if (key == GLFW.GLFW_KEY_BACKSPACE && TYPED.length() > 0) {
            TYPED.setLength(ctrl ? 0 : TYPED.offsetByCodePoints(TYPED.length(), -1));
            tick(1.1F);
        } else if (key == GLFW.GLFW_KEY_V && ctrl) {
            paste(Minecraft.getInstance().keyboardHandler.getClipboard().strip());
        }
    }

    static void click(double x, double y) {
        if (checking()) return;
        if (near(x, y, mid, goY, reach * 6)) send();
        else if (near(x, y, eyeX, rowY, reach * 1.6F)) open = !open;
    }

    private static void send() {
        var c = Minecraft.getInstance().getConnection();
        if (c == null || TYPED.isEmpty()) return;
        String word = TYPED.toString();
        if (stage == REGISTER && first == null) {
            if (word.codePointCount(0, word.length()) < min) { fail(Component.translatable("skm4intro.password.short", min).getString()); return; }
            first = word;
            TYPED.setLength(0);
            tick(1.9F);
            return;
        }
        if (stage == REGISTER && !first.equals(word)) { fail(Component.translatable("skm4intro.password.differs").getString()); return; }
        IntroNet.answer(c, word);
        sent = pressed = PlayCard.now();
        Score.sound(SoundEvents.UI_BUTTON_CLICK.value(), 1.2F, 0.2F);
    }

    private static void fail(String why) {
        first = null;
        TYPED.setLength(0);
        sent = -100;
        refuse(why);
    }

    /** What has been typed so far stays. */
    private static void refuse(String why) {
        error = why;
        wrong = PlayCard.now();
        Score.sound(SoundEvents.NOTE_BLOCK_BASS.value(), 0.7F, 0.5F);
    }

    // ---- the chat ----

    /** A message in the chat. True: it belongs to this card and is not to be seen in the chat. */
    static boolean heard(Component message) {
        String raw = message.getString();
        boolean before = !needed() && IntroConfig.login() && PlayCard.now() - joined < EARLY && offers();
        if (!needed() && !before || !raw.startsWith("§")) return false;
        if (checking() && raw.startsWith("§a")) return true;
        if (checking() && raw.startsWith("§c")) { fail(ChatFormatting.stripFormatting(raw)); return true; }
        // "Use /login <password>", again every few seconds.
        String low = raw.toLowerCase(Locale.ROOT);
        return low.contains("/login ") || low.contains("/register ");
    }

    /** The server can ask for this card. */
    private static boolean offers() {
        var c = Minecraft.getInstance().getConnection();
        return c != null && IntroNet.asksHere(c);
    }

    // ---- the picture ----

    /** Below the name. shown: 0 to 1. gone: seconds since the password was right, below 0 before: then the petals fly up into the flower. */
    static void draw(GuiGraphics g, float shown, float gone, float mx, float my, int width, int height) {
        double now = PlayCard.now();
        mid = width / 2F;
        float line = height * 0.79F, half = Math.min(height * 0.25F, width * 0.36F), shake = (float) (Math.exp(-(now - wrong) * 7) * Math.sin((now - wrong) * 48)) * height * 0.016F;
        float a = shown * (gone < 0 ? 1 : 1 - Ease.smooth(gone, 0, 0.2F)), busy = checking() ? 0.45F + 0.25F * Mth.sin((float) now * 7) : 1, x = mid + shake;
        rowY = line - height * 0.022F;
        reach = height * 0.032F;
        goY = height * 0.838F;
        eyeX = mid + half + height * 0.055F;
        boolean bad = now - wrong < 0.6;
        Titles.hair(g, x, line, half * 1.12F, Math.max(1F / (float) Minecraft.getInstance().getWindow().getGuiScale(), height * 0.0022F), bad ? RED : Look.GOLD, a * busy);
        int n = TYPED.codePointCount(0, TYPED.length());
        float room = half * 2, gap = Math.min(height * 0.027F, room / Math.max(1, n)), begin = x - gap * (n - 1) / 2;
        if (n == 0) {
            if (gone < 0) Titles.small(g, Component.translatable(stage == LOGIN ? "skm4intro.password" : first == null ? "skm4intro.password.choose" : "skm4intro.password.again").getString(), x, line - height * 0.016F, height * 0.023F, room, Look.CREAM, 0.5F * a);
        } else if (open && gone < 0) {
            Titles.small(g, TYPED.toString(), x, line - height * 0.016F, height * 0.025F, room, Look.CREAM, a);
        } else for (int i = 0; i < n; i++) {
            // The newest one pops up, and all of them go home when the password was right.
            float pop = i == n - 1 ? Ease.pop(Ease.span((float) (now - pressed), 0, 0.16F)) : 1, k = gone < 0 ? 0 : Ease.in(Ease.span(gone, 0.09F * i / n, 0.22F + 0.06F * i / n));
            Overlay.letter(g, Mth.lerp(k, begin + i * gap, mid), Mth.lerp(k, rowY, height / 2F), Math.min(height * 0.0125F, gap * 0.62F) * Math.max(0.01F, pop) * (1 - 0.5F * k), i * 2.4F + k * 5, i, shown * busy * (1 - Ease.smooth(k, 0.8F, 1)));
        }
        // The caret.
        if (gone < 0 && !checking() && (now - pressed) % 1.1 < 0.6 && n > 0) {
            float at = open ? x + Titles.wide(TYPED.toString(), height * 0.025F, room) / 2 + height * 0.008F : begin + (n - 0.35F) * gap;
            Titles.fill(g, at, line - height * 0.036F, at + Math.max(0.5F, height * 0.002F), line - height * 0.01F, Titles.argb(0.8F * a, Look.GOLD), Titles.argb(0.8F * a, Look.GOLD));
        }
        if (n > 0) {
            float seen = near(mx, my, eyeX, rowY, reach * 1.6F) ? 1 : 0.5F;
            Titles.small(g, Component.translatable(open ? "skm4intro.password.hide" : "skm4intro.password.show").getString(), eyeX, line - height * 0.015F, height * 0.017F, height * 0.08F, Look.CREAM, a * seen);
        }
        boolean hover = n > 0 && !checking() && near(mx, my, mid, goY, reach * 6);
        String hint = error != null ? error : Component.translatable(checking() ? "skm4intro.password.checking" : stage == LOGIN ? "skm4intro.password.enter" : first == null ? "skm4intro.password.keep" : "skm4intro.password.twice", min).getString();
        if (gone < 0) Titles.small(g, hint, mid, height * 0.845F, height * 0.02F, width * 0.84F, error != null ? RED : hover ? Look.GOLD : Look.CREAM, a * (error != null || hover ? 1 : 0.6F));
    }

    private static boolean near(double mx, double my, float x, float y, float far) { return Math.abs(mx - x) < far && Math.abs(my - y) < reach * 0.8F; }
}
