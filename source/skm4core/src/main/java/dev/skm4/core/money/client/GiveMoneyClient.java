package dev.skm4.core.money.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.skm4.core.SKM4Core;
import dev.skm4.core.SkmRegistry;
import dev.skm4.core.money.GiveMoney;
import net.minecraft.Util;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * The give-money prompt and panel. Look at a player for a moment and, when the server says it is safe, "[X] Give money"
 * appears under the crosshair. X opens a small banknote panel over the hotbar: scroll to change the amount (Shift x10,
 * Ctrl x0.1), or type it; left click gives, X cancels. Nothing here moves money; the server checks and does it.
 */
public final class GiveMoneyClient {
    private GiveMoneyClient() {}

    public static final KeyMapping GIVE = new KeyMapping("key.skm4core.give_money", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_X, "key.categories.skm4core");

    /** The client shows the prompt a little closer than the server allows, so walking back half a step doesn't break it. */
    private static final double PROMPT_RANGE = GiveMoney.RANGE - 1;
    private static final int LOOK_TICKS = 12;

    private enum Mode { NONE, WAITING, PICK, SENDING, DONE }

    // looking
    private static int lookId = -1, lookTicks;
    private static boolean allowed;
    private static long askedAt;
    private static float promptAlpha;
    private static String promptName = "";

    // the panel
    private static Mode mode = Mode.NONE;
    private static int target = -1;
    private static String targetName = "";
    private static AbstractClientPlayer targetPlayer;
    private static long balance, amount;
    private static String typed;
    private static float shown, pop, shake;
    private static long modeAt, lastScroll, lastFrame;
    private static int streak;
    private static boolean doneOk;
    private static String doneText = "";
    private static long doneAmount;
    private static String flash = "";
    private static long flashAt;

    // received
    private static String toastFrom = "";
    private static long toastAmount, toastAt;

    // ---- registration -----------------------------------------------------------------------------

    @EventBusSubscriber(modid = SKM4Core.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        private Setup() {}

        @SubscribeEvent
        public static void keys(RegisterKeyMappingsEvent e) {
            e.register(GIVE);
        }

        @SubscribeEvent
        public static void gui(RegisterGuiLayersEvent e) {
            e.registerAbove(VanillaGuiLayers.CROSSHAIR, SKM4Core.id("give_money"), (g, delta) -> render(g));
        }
    }

    // ---- packets ----------------------------------------------------------------------------------

    public static void state(GiveMoney.State s) {
        if (!s.open()) {
            if (s.target() == lookId) allowed = s.ok();
            return;
        }
        if (mode != Mode.WAITING || s.target() != target) return;
        if (!s.ok()) {
            close();
            flash(s.reason());
            low();
            return;
        }
        balance = s.balance();
        amount = Math.min(balance, 100);
        shown = 0;
        typed = null;
        setMode(Mode.PICK);
        sound(SoundEvents.BOOK_PAGE_TURN, 1.3F, 0.6F);
    }

    public static void done(GiveMoney.Done d) {
        if (!d.given()) {
            toastFrom = d.other();
            toastAmount = d.amount();
            toastAt = Util.getMillis();
            return;
        }
        if (mode != Mode.SENDING) return;
        balance = d.balance();
        doneOk = d.ok();
        doneText = d.text();
        doneAmount = d.amount();
        if (d.ok()) {
            setMode(Mode.DONE);
        } else {
            setMode(Mode.PICK);
            amount = Math.min(amount, balance);
            flash(d.text());
            shake = 1;
            low();
        }
    }

    // ---- input ------------------------------------------------------------------------------------

    @EventBusSubscriber(modid = SKM4Core.MODID, value = Dist.CLIENT)
    public static final class Input {
        private Input() {}

        @SubscribeEvent
        public static void tick(ClientTickEvent.Pre e) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.level == null) {
                close();
                lookId = -1;
                return;
            }
            boolean pressed = false;
            while (GIVE.consumeClick()) pressed = true;
            if (mode == Mode.WAITING || mode == Mode.PICK || mode == Mode.SENDING) {
                // While the panel is up the number keys type the amount, not pick a hotbar slot.
                for (KeyMapping k : mc.options.keyHotbarSlots) while (k.consumeClick()) {}
                Entity t = mc.level.getEntity(target);
                if (mc.screen != null) {
                    close();
                } else if (!(t instanceof Player) || !t.isAlive() || t.distanceTo(mc.player) > GiveMoney.RANGE) {
                    close();
                    flash(targetName + " walked away.");
                } else if (pressed && mode != Mode.SENDING) {
                    close();
                    sound(SoundEvents.UI_BUTTON_CLICK.value(), 0.8F, 0.4F);
                } else if (mode == Mode.WAITING && Util.getMillis() - modeAt > 3000) {
                    close();
                } else if (mode == Mode.SENDING && Util.getMillis() - modeAt > 5000) {
                    close();
                    flash("No answer from the server. Nothing was given.");
                }
                return;
            }
            if (mode == Mode.DONE && Util.getMillis() - modeAt > 1800) setMode(Mode.NONE);
            look(mc);
            if (pressed && showPrompt() && mode == Mode.NONE) {
                target = lookId;
                targetPlayer = mc.level.getEntity(target) instanceof AbstractClientPlayer p ? p : null;
                targetName = promptName;
                setMode(Mode.WAITING);
                PacketDistributor.sendToServer(new GiveMoney.Ask(target, true));
            }
        }

        @SubscribeEvent
        public static void scroll(InputEvent.MouseScrollingEvent e) {
            if (mode != Mode.PICK) return;
            e.setCanceled(true);
            double d = e.getScrollDeltaY();
            if (d == 0) return;
            long now = Util.getMillis();
            streak = now - lastScroll < 140 ? streak + 1 : 0;
            lastScroll = now;
            long step = Screen.hasShiftDown() ? 1000 : Screen.hasControlDown() ? 10 : 100;
            // A fast spin speeds up, so big amounts don't take forever.
            if (streak > 12) step *= 5;
            else if (streak > 5) step *= 2;
            long base = amount;
            typed = null;
            long next = Mth.clamp(base + (d > 0 ? step : -step), 0, balance);
            if (next == amount) {
                shake = 0.6F;
                low();
                return;
            }
            amount = next;
            pop = 1;
            detent();
        }

        @SubscribeEvent
        public static void key(InputEvent.Key e) {
            if (mode != Mode.PICK || e.getAction() == GLFW.GLFW_RELEASE || Minecraft.getInstance().screen != null) return;
            int k = e.getKey();
            String add = null;
            if (k >= GLFW.GLFW_KEY_0 && k <= GLFW.GLFW_KEY_9) add = String.valueOf(k - GLFW.GLFW_KEY_0);
            else if (k >= GLFW.GLFW_KEY_KP_0 && k <= GLFW.GLFW_KEY_KP_9) add = String.valueOf(k - GLFW.GLFW_KEY_KP_0);
            else if (k == GLFW.GLFW_KEY_PERIOD || k == GLFW.GLFW_KEY_COMMA || k == GLFW.GLFW_KEY_KP_DECIMAL) add = ".";
            if (add != null) {
                String t = typed == null ? "" : typed;
                if (add.equals(".") && t.contains(".")) return;
                int dot = t.indexOf('.');
                if (dot >= 0 && t.length() - dot > 2) return; // two decimals: sen
                if (dot < 0 && !add.equals(".") && t.replace(".", "").length() >= 9) return;
                typed = (t.isEmpty() && add.equals(".") ? "0" : t) + add;
                applyTyped();
                keyTap(1.0F + (RANDOM.nextFloat() * 2 - 1) * 0.04F);
            } else if (k == GLFW.GLFW_KEY_BACKSPACE && typed != null) {
                typed = typed.isEmpty() ? "" : typed.substring(0, typed.length() - 1);
                applyTyped();
                keyTap(0.82F);
            } else if (k == GLFW.GLFW_KEY_ENTER || k == GLFW.GLFW_KEY_KP_ENTER) {
                confirm();
            }
        }

        @SubscribeEvent
        public static void click(InputEvent.InteractionKeyMappingTriggered e) {
            if (mode == Mode.NONE || mode == Mode.DONE) return;
            e.setCanceled(true);
            e.setSwingHand(false);
            if (e.isAttack() && mode == Mode.PICK) confirm();
        }
    }

    private static void applyTyped() {
        long v;
        try {
            v = typed.isEmpty() ? 0 : Math.round(Double.parseDouble(typed) * 100);
        } catch (NumberFormatException ex) {
            v = 0;
        }
        amount = Math.max(0, v);
        pop = 0.6F;
    }

    private static void confirm() {
        if (amount <= 0) {
            flash("Pick an amount first.");
            shake = 1;
            low();
            return;
        }
        if (amount > balance) {
            flash("You only have " + rm(balance) + ".");
            shake = 1;
            low();
            return;
        }
        PacketDistributor.sendToServer(new GiveMoney.Give(target, amount));
        setMode(Mode.SENDING);
    }

    private static void look(Minecraft mc) {
        Entity e = mc.crosshairPickEntity;
        boolean ok = e instanceof Player p && p != mc.player && p.isAlive() && !p.isSpectator() && !p.isInvisible()
                && p.distanceTo(mc.player) <= PROMPT_RANGE && !mc.player.isPassenger() && !mc.player.isFallFlying()
                && !mc.player.isSpectator() && mc.screen == null;
        if (!ok) {
            lookId = -1;
            lookTicks = 0;
            allowed = false;
            return;
        }
        if (e.getId() != lookId) {
            lookId = e.getId();
            lookTicks = 0;
            allowed = false;
            askedAt = 0;
            promptName = ((Player) e).getGameProfile().getName();
        }
        lookTicks++;
        long now = Util.getMillis();
        if (lookTicks >= LOOK_TICKS && now - askedAt > 1000) {
            askedAt = now;
            PacketDistributor.sendToServer(new GiveMoney.Ask(lookId, false));
        }
    }

    private static boolean showPrompt() {
        return lookId >= 0 && lookTicks >= LOOK_TICKS && allowed;
    }

    private static void setMode(Mode m) {
        mode = m;
        modeAt = Util.getMillis();
    }

    private static void close() {
        if (mode != Mode.NONE && mode != Mode.DONE) setMode(Mode.NONE);
        typed = null;
    }

    private static void flash(String text) {
        flash = text == null ? "" : text;
        flashAt = Util.getMillis();
    }

    // ---- sounds -----------------------------------------------------------------------------------

    private static void sound(net.minecraft.sounds.SoundEvent s, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(s, pitch, volume));
    }

    private static final java.util.Random RANDOM = new java.util.Random();

    /** A scroll-wheel detent click that climbs a little with the amount. */
    private static void detent() {
        float f = balance <= 0 ? 0 : Math.min(1, amount / (float) balance);
        sound(SkmRegistry.UI_DETENT.get(), 1.0F + 0.15F * f + (RANDOM.nextFloat() * 2 - 1) * 0.03F, 0.45F);
    }

    /** A soft key tap for typing. */
    private static void keyTap(float pitch) {
        sound(SkmRegistry.UI_KEY.get(), pitch, 0.5F);
    }

    private static void low() {
        sound(SoundEvents.NOTE_BLOCK_BASS.value(), 0.6F, 0.5F);
    }

    // ---- drawing ----------------------------------------------------------------------------------

    private static final int PANEL = 0x8C101814, GOLD = 0xFFE8C25A, GOLD_DIM = 0xFFB08C3A, CREAM = 0xFFF4EBD0,
            DIM = 0xFFA9BFA9, RED = 0xFFFF8A7A, GREEN = 0xFF8FE07A, HINT = 0xFF7D9480;

    private static void render(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null) return;
        long now = Util.getMillis();
        float dt = lastFrame == 0 ? 0.016F : Math.min(0.1F, (now - lastFrame) / 1000F);
        lastFrame = now;
        Font font = mc.font;
        int w = g.guiWidth(), h = g.guiHeight();

        // Prompt under the crosshair.
        boolean prompt = mode == Mode.NONE && showPrompt();
        promptAlpha = Mth.clamp(promptAlpha + (prompt ? dt * 7 : -dt * 9), 0, 1);
        if (promptAlpha > 0.01F) drawPrompt(g, font, w / 2, h / 2 + 12 + Math.round((1 - ease(promptAlpha)) * 5), promptAlpha);

        // Short message under the crosshair (why not, walked away).
        if (!flash.isEmpty() && now - flashAt < 2200 && mode != Mode.PICK) {
            float a = Mth.clamp((2200 - (now - flashAt)) / 400F, 0, 1);
            int tw = font.width(flash);
            g.drawString(font, flash, w / 2 - tw / 2, h / 2 + 16, alpha(RED, a), true);
        }

        if (mode == Mode.WAITING || mode == Mode.PICK || mode == Mode.SENDING || mode == Mode.DONE) drawPanel(g, font, w, h, now, dt);
        if (toastAt > 0 && now - toastAt < 3800) drawToast(g, font, w, now);
    }

    private static void drawPrompt(GuiGraphics g, Font font, int cx, int y, float a) {
        String key = GIVE.getTranslatedKeyMessage().getString().toUpperCase();
        String text = "Give money to " + promptName;
        int kw = Math.max(12, font.width(key) + 6);
        int tw = font.width(text);
        int total = kw + 6 + 10 + tw + 8;
        int x = cx - total / 2;
        box(g, x, y, total, 16, alpha(0x9A101814, a), alpha(GOLD_DIM, a));
        // keycap
        g.fill(x + 3, y + 2, x + 3 + kw, y + 14, alpha(0xFF2A2A2A, a));
        g.fill(x + 3, y + 2, x + 3 + kw, y + 13, alpha(0xFFE9E4D4, a));
        g.drawString(font, key, x + 3 + (kw - font.width(key)) / 2 + 1, y + 4, alpha(0xFF202020, a), false);
        coin(g, x + kw + 9, y + 4, a);
        g.drawString(font, text, x + kw + 21, y + 4, alpha(CREAM, a), true);
    }

    private static void drawPanel(GuiGraphics g, Font font, int w, int h, long now, float dt) {
        float in = ease(Mth.clamp((now - modeAt) / 180F, 0, 1));
        if (mode != Mode.WAITING && mode != Mode.PICK) in = 1;
        float out = mode == Mode.DONE ? Mth.clamp((now - modeAt - 1300) / 500F, 0, 1) : 0;
        float a = Math.min(mode == Mode.WAITING ? in : 1, 1 - out);
        if (a <= 0.01F) return;
        int pw = 150, ph = 46;
        shake = Math.max(0, shake - dt * 3);
        int sx = shake > 0 ? Math.round((float) Math.sin(now / 18.0) * 4 * shake) : 0;
        int x = (w - pw) / 2 + sx;
        // Above the hotbar, hearts and the action bar line.
        int y = h - 68 - ph + Math.round((1 - in) * 12) + Math.round(out * 10);
        // Small see-through card with a thin gold edge.
        box(g, x, y, pw, ph, alpha(PANEL, a), alpha(GOLD, a * 0.7F));

        // Row 1: who to, and the wallet.
        String wallet = rm(balance);
        int ww = font.width(wallet);
        int nameX = x + 5;
        if (targetPlayer != null) {
            PlayerFaceRenderer.draw(g, targetPlayer.getSkin(), x + 5, y + 5, 8);
            nameX = x + 16;
        }
        String to = font.plainSubstrByWidth("To " + targetName, Math.max(0, x + pw - 5 - ww - 4 - nameX));
        g.drawString(font, to, nameX, y + 5, alpha(GOLD, a), true);
        g.drawString(font, wallet, x + pw - 5 - ww, y + 5, alpha(DIM, a), false);

        // Row 2: the amount. Rolls to the new value and pops a little on each step.
        shown += (amount - shown) * Math.min(1, dt * 16);
        if (Math.abs(amount - shown) < 0.5F) shown = amount;
        pop = Math.max(0, pop - dt * 5);
        long display = mode == Mode.DONE ? doneAmount : Math.round(shown);
        // While rolling to a whole ringgit, show whole ringgit only (no RM13.01 on the way to RM13).
        if (mode != Mode.DONE && amount % 100 == 0) display = Math.round(shown / 100F) * 100L;
        if (mode == Mode.DONE) {
            // Counting up with the machine.
            float c = Mth.clamp((now - modeAt) / 1100F, 0, 1);
            display = Math.round(doneAmount * ease(c));
        }
        String big = rm(display);
        boolean over = amount > balance;
        int colour = mode == Mode.DONE ? GREEN : over ? RED : CREAM;
        float scale = 1.5F + pop * 0.2F;
        var pose = g.pose();
        pose.pushPose();
        pose.translate(x + pw / 2F, y + 21, 0);
        pose.scale(scale, scale, 1);
        int bw = font.width(big);
        g.drawString(font, big, -bw / 2, -4, alpha(colour, a), true);
        if (typed != null && mode == Mode.PICK && (now / 400) % 2 == 0) g.fill(bw / 2 + 1, -5, bw / 2 + 2, 4, alpha(CREAM, a));
        pose.popPose();

        // Row 3: one small status line.
        String line;
        int lc = DIM;
        if (mode == Mode.WAITING) line = "Opening wallet...";
        else if (mode == Mode.SENDING) line = "Counting" + ".".repeat((int) (now / 250 % 4));
        else if (mode == Mode.DONE) { line = "✔ " + doneText; lc = GREEN; }
        else if (!flash.isEmpty() && now - flashAt < 2200) { line = flash; lc = RED; }
        else if (over) { line = "That's more than you have."; lc = RED; }
        else if (typed != null) line = "Typing an amount · Backspace to fix";
        else if (lastScroll >= modeAt) line = "After: " + rm(balance - amount) + " left";
        else {
            // Idle (not scrolled or typed since it opened): how to use it.
            line = "Scroll · type · LMB give · " + GIVE.getTranslatedKeyMessage().getString().toUpperCase() + " cancel";
            lc = HINT;
        }
        small(g, font, line, x + pw / 2F, y + 35, pw - 8, alpha(lc, a));

        // Notes fly off to the receiver when it's done.
        if (mode == Mode.DONE) {
            float t = Mth.clamp((now - modeAt) / 700F, 0, 1);
            for (int i = 0; i < 5; i++) {
                float k = Mth.clamp(t * 1.4F - i * 0.08F, 0, 1);
                if (k <= 0 || k >= 1) continue;
                int nx = x + pw / 2 - 5 + Math.round(k * (40 + i * 9)), ny = y + 14 - Math.round(k * (24 + i * 4)) + Math.round(k * k * 18);
                float na = (1 - k) * a;
                g.fill(nx, ny, nx + 10, ny + 5, alpha(0xFF2F6B45, na));
                g.fill(nx + 1, ny + 1, nx + 9, ny + 4, alpha(0xFF4C9A68, na));
            }
        }
    }

    /** One line of small text centred on cx, shrunk further if it would be wider than maxW. */
    private static void small(GuiGraphics g, Font font, String text, float cx, int y, int maxW, int colour) {
        int tw = font.width(text);
        float s = Math.min(0.75F, tw <= 0 ? 0.75F : maxW / (float) tw);
        var pose = g.pose();
        pose.pushPose();
        pose.translate(cx, y + (9 - 9 * s) / 2F, 0);
        pose.scale(s, s, 1);
        g.drawString(font, text, -tw / 2, 0, colour, false);
        pose.popPose();
    }

    private static void drawToast(GuiGraphics g, Font font, int w, long now) {
        long t = now - toastAt;
        float in = ease(Mth.clamp(t / 250F, 0, 1)), out = Mth.clamp((t - 3300) / 500F, 0, 1);
        float a = 1 - out;
        String head = "+" + rm(Math.round(toastAmount * ease(Mth.clamp(t / 1100F, 0, 1))));
        String from = "from " + toastFrom;
        int tw = Math.max(font.width(head), font.width(from)) + 26;
        int x = (w - tw) / 2, y = Math.round(-24 + in * 32);
        box(g, x, y, tw, 24, alpha(PANEL, a), alpha(GOLD, a * 0.7F));
        coin(g, x + 6, y + 8, a);
        g.drawString(font, head, x + 19, y + 4, alpha(GREEN, a), true);
        g.drawString(font, from, x + 19, y + 13, alpha(DIM, a), false);
    }

    /** A small gold coin. */
    private static void coin(GuiGraphics g, int x, int y, float a) {
        g.fill(x + 1, y, x + 7, y + 8, alpha(0xFF8A6A1E, a));
        g.fill(x, y + 1, x + 8, y + 7, alpha(0xFF8A6A1E, a));
        g.fill(x + 1, y + 1, x + 7, y + 7, alpha(GOLD, a));
        g.fill(x + 3, y + 2, x + 5, y + 6, alpha(0xFFFFF0B0, a));
    }

    /** A box with clipped corners. The fill is drawn once per pixel, so see-through fills stay even. */
    private static void box(GuiGraphics g, int x, int y, int w, int h, int fill, int edge) {
        RenderSystem.enableBlend();
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
        g.fill(x + 1, y, x + w - 1, y + 1, edge);
        g.fill(x + 1, y + h - 1, x + w - 1, y + h, edge);
        g.fill(x, y + 1, x + 1, y + h - 1, edge);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, edge);
    }

    private static int alpha(int argb, float a) {
        int al = Math.round(((argb >>> 24) & 0xFF) * Mth.clamp(a, 0, 1));
        return (al << 24) | (argb & 0xFFFFFF);
    }

    private static float ease(float t) {
        float c = 1 - t;
        return 1 - c * c * c;
    }

    /** RM12, RM12.50 */
    public static String rm(long sen) {
        if (sen < 0) return "-" + rm(-sen);
        return sen % 100 == 0 ? "RM" + (sen / 100) : String.format("RM%d.%02d", sen / 100, sen % 100);
    }
}
