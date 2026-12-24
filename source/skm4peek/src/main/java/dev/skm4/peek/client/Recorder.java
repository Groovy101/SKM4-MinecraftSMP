package dev.skm4.peek.client;

import dev.skm4.peek.PanelLayout;
import dev.skm4.peek.PanelLayout.Op;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

/**
 * Writes down what a container screen draws, for one frame, about five times a second, and only while somebody is looking.
 * No picture is taken and nothing is drawn twice.
 */
public final class Recorder {
    private static final long EVERY = 200;
    private static final ResourceLocation ARROW = ResourceLocation.withDefaultNamespace("container/villager/trade_arrow"), NO_ARROW = ResourceLocation.withDefaultNamespace("container/villager/trade_arrow_out_of_stock");
    /** How far tabs and the like may stick out of the panel. More only if the menu itself has slots out there, as Curios does. */
    private static final int SIDE = 36;
    private static int side;
    /** Checked first by every hook, so that they cost nothing the rest of the time. */
    public static boolean on;
    private static int inside;
    private static PanelLayout layout;
    private static float left, top;
    private static long last;
    private static Screen lastScreen;
    private static PanelLayout ready;
    private static String title, titleKey, pockets;
    private static final String POCKETS = "container.inventory";

    private Recorder() {}

    /** The newest finished recording, once. */
    static PanelLayout take() {
        PanelLayout out = ready;
        ready = null;
        return out;
    }

    static void again() {
        last = 0;
    }

    public static boolean begin(AbstractContainerScreen<?> screen) {
        on = false;
        long now = System.currentTimeMillis();
        if (!Reporter.wanted(screen) || (screen == lastScreen && now - last < EVERY)) return false;
        last = now;
        lastScreen = screen;
        left = screen.getGuiLeft();
        top = screen.getGuiTop();
        layout = new PanelLayout();
        layout.menu = screen.getMenu().containerId;
        layout.width = Math.clamp(screen.getXSize(), 8, PanelLayout.MAX_SIZE);
        layout.height = Math.clamp(screen.getYSize(), 8, PanelLayout.MAX_SIZE);
        side = SIDE;
        for (Slot slot : screen.getMenu().slots) {
            if (!slot.isActive()) continue;
            int out = Math.max(-slot.x, slot.x + 16 - layout.width) + 10;
            if (out > side && out <= PanelLayout.MARGIN) side = out;
        }
        titleKey = key(screen.getTitle());
        title = titleKey == null ? null : screen.getTitle().getString();
        pockets = Component.translatable(POCKETS).getString();
        inside = 0;
        on = true;
        return true;
    }

    /** A title may name its owner, or, on a locked safe, the key. Only a fixed word of the language file goes out. */
    private static String key(Component title) {
        return title.getContents() instanceof TranslatableContents t && t.getArgs().length == 0 && title.getSiblings().isEmpty() && t.getKey().length() <= PanelLayout.MAX_LABEL ? t.getKey() : null;
    }

    /** After the background: the slots, which the server fills. */
    public static void finish(AbstractContainerScreen<?> screen) {
        on = false;
        final PanelLayout done = layout;
        layout = null;
        if (done == null) return;
        var slots = screen.getMenu().slots;
        int n = Math.min(slots.size(), PanelLayout.MAX_SLOTS);
        done.slots = new short[n * 2];
        for (int i = 0; i < n; i++) {
            Slot slot = slots.get(i);
            boolean out = !slot.isActive() || slot.x < -side || slot.y < -side || slot.x > done.width + side - 16 || slot.y > done.height + side - 16;
            done.slots[i * 2] = out ? PanelLayout.HIDDEN : (short) slot.x;
            done.slots[i * 2 + 1] = out ? 0 : (short) slot.y;
        }
        if (screen instanceof CreativeModeInventoryScreen) {
            done.own = new ItemStack[n];
            for (int i = 0; i < n; i++) done.own[i] = slots.get(i).getItem();
        }
        // Items a screen draws by itself, such as the choices of a stonecutter; what lies in a slot comes from the server.
        done.drawn.removeIf(d -> {
            for (Slot slot : slots) if (slot.isActive() && Math.abs(slot.x - d.x()) < 2 && Math.abs(slot.y - d.y()) < 2) return true;
            return false;
        });
        if (screen instanceof MerchantScreen shop) offers(shop, done);
        ready = done;
    }

    /** The villager's offers are drawn after everything else, together with what other mods hang beside the panel; so they are written down from the list. */
    private static void offers(MerchantScreen screen, PanelLayout out) {
        var offers = screen.getMenu().getOffers();
        if (offers.isEmpty()) return;
        int arrow = out.textures.size();
        out.textures.add(ARROW);
        out.textures.add(NO_ARROW);
        for (int row = 0; row < 7 && screen.scrollOff + row < offers.size(); row++) {
            var offer = offers.get(screen.scrollOff + row);
            short y = (short) (19 + 20 * row);
            out.drawn.add(new PanelLayout.Drawn(offer.getCostA(), (short) 10, y));
            if (!offer.getCostB().isEmpty()) out.drawn.add(new PanelLayout.Drawn(offer.getCostB(), (short) 40, y));
            out.drawn.add(new PanelLayout.Drawn(offer.getResult(), (short) 73, y));
            out.ops.add(new Op(Op.SPRITE, offer.isOutOfStock() ? arrow + 1 : arrow, q(60), q(y + 3), q(10), q(9), 0, 0, 1, 1, -1, 0));
        }
    }

    // ---- called by the hooks in GuiGraphics ----

    /** A sprite is drawn in many pieces; only the sprite itself is written down. */
    public static void leave() {
        inside = 0;
    }

    public static void sprite(GuiGraphics g, ResourceLocation sprite, int x, int y, int w, int h) {
        inside = 1;
        add(g, Op.SPRITE, sprite, x, y, w, h, 0, 0, 1, 1, tint(1, 1, 1, 1), 0);
    }

    public static void spritePart(GuiGraphics g, ResourceLocation sprite, int tw, int th, int u, int v, int x, int y, int w, int h) {
        inside = 1;
        if (tw > 0 && th > 0) add(g, Op.SPRITE_PART, sprite, x, y, w, h, u / (float) tw, v / (float) th, (u + w) / (float) tw, (v + h) / (float) th, tint(1, 1, 1, 1), 0);
    }

    public static void blockSprite(GuiGraphics g, TextureAtlasSprite sprite, int x, int y, int w, int h, float r, float gr, float b, float a) {
        inside = 1;
        if (sprite.atlasLocation().equals(TextureAtlas.LOCATION_BLOCKS)) add(g, Op.BLOCK_SPRITE, sprite.contents().name(), x, y, w, h, 0, 0, 1, 1, tint(r, gr, b, a), 0);
    }

    public static void texture(GuiGraphics g, ResourceLocation texture, int x1, int x2, int y1, int y2, float u0, float u1, float v0, float v1, float r, float gr, float b, float a) {
        // A texture without a file is something only this computer has, such as a map or a downloaded picture.
        if (inside > 0 || !texture.getPath().endsWith(".png") || texture.getPath().startsWith("textures/atlas/")) return;
        add(g, Op.TEXTURE, texture, x1, y1, x2 - x1, y2 - y1, u0, v0, u1, v1, tint(r, gr, b, a), 0);
    }

    public static void fill(GuiGraphics g, int x1, int y1, int x2, int y2, int from, int to) {
        if (inside > 0) return;
        if ((from >>> 24) == 0 && (to >>> 24) == 0) return;
        add(g, Op.FILL, null, Math.min(x1, x2), Math.min(y1, y2), Math.abs(x2 - x1), Math.abs(y2 - y1), 0, 0, 1, 1, from, to);
    }

    /** Only the title and the word "Inventory" are ever written down; all other text on a screen stays private. */
    public static void text(GuiGraphics g, String text, float x, float y, int colour, boolean shadow) {
        if (layout.labels.size() >= PanelLayout.MAX_LABELS || text.isBlank() || !(text.equals(title) || text.equals(pockets))) return;
        Matrix4f m = g.pose().last().pose();
        int px = Math.round(m.m00() * x + m.m10() * y + m.m30() - left), py = Math.round(m.m01() * x + m.m11() * y + m.m31() - top);
        if (px < -side || py < -side || px > layout.width || py > layout.height + side) return;
        layout.labels.add(new PanelLayout.Label(text.equals(title) ? titleKey : POCKETS, (short) px, (short) py, colour, shadow));
    }

    public static void text(GuiGraphics g, FormattedCharSequence text, float x, float y, int colour, boolean shadow) {
        StringBuilder s = new StringBuilder();
        text.accept((i, style, point) -> {
            s.appendCodePoint(point);
            return s.length() < 80;
        });
        text(g, s.toString(), x, y, colour, shadow);
    }

    public static void item(GuiGraphics g, ItemStack stack, int x, int y) {
        if (layout.drawn.size() >= PanelLayout.MAX_DRAWN || stack.isEmpty()) return;
        Matrix4f m = g.pose().last().pose();
        int px = Math.round(m.m00() * x + m.m30() - left), py = Math.round(m.m11() * y + m.m31() - top);
        if (px < -side || py < -side || px > layout.width + side - 16 || py > layout.height + side - 16) return;
        layout.drawn.add(new PanelLayout.Drawn(stack.copyWithCount(1), (short) px, (short) py));
    }

    public static void doll(int x1, int y1, int x2, int y2, int scale) {
        if (layout == null || layout.doll != null) return;
        layout.doll = new PanelLayout.Doll((short) (x1 - left), (short) (y1 - top), (short) (x2 - x1), (short) (y2 - y1), (short) scale);
    }

    private static int tint(float r, float g, float b, float a) {
        float[] c = com.mojang.blaze3d.systems.RenderSystem.getShaderColor();
        int out = byteOf(a * c[3]) << 24 | byteOf(r * c[0]) << 16 | byteOf(g * c[1]) << 8 | byteOf(b * c[2]);
        return out;
    }

    private static int byteOf(float v) {
        return Math.clamp(Math.round(v * 255F), 0, 255);
    }

    private static void add(GuiGraphics g, byte type, ResourceLocation texture, float x, float y, float w, float h, float u0, float v0, float u1, float v1, int colour, int colour2) {
        if (layout.ops.size() >= PanelLayout.MAX_OPS - 7 || w == 0 || h == 0) return;
        Matrix4f m = g.pose().last().pose();
        float x0 = m.m00() * x + m.m10() * y + m.m30() - left, y0 = m.m01() * x + m.m11() * y + m.m31() - top;
        float x1 = m.m00() * (x + w) + m.m10() * (y + h) + m.m30() - left, y1 = m.m01() * (x + w) + m.m11() * (y + h) + m.m31() - top;
        float pw = x1 - x0, ph = y1 - y0;
        // What reaches further out is a backdrop, a recipe book or a list of another mod beside the panel.
        if (Math.min(x0, x1) < -side || Math.min(y0, y1) < -side || Math.max(x0, x1) > layout.width + side || Math.max(y0, y1) > layout.height + side) return;
        int index = 0;
        if (texture != null) {
            index = layout.textures.indexOf(texture);
            if (index < 0) {
                if (layout.textures.size() >= PanelLayout.MAX_TEXTURES - 2 || !PanelLayout.writable(texture)) return;
                index = layout.textures.size();
                layout.textures.add(texture);
            }
        }
        layout.ops.add(new Op(type, index, q(x0), q(y0), q(pw), q(ph), u0, v0, u1, v1, colour, colour2));
    }

    private static short q(float v) {
        return (short) Math.clamp(Math.round(v * PanelLayout.Q), -8000, 8000);
    }
}
