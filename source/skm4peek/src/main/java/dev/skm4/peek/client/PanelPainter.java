package dev.skm4.peek.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import dev.skm4.peek.Board;
import dev.skm4.peek.Kind;
import dev.skm4.peek.PanelLayout;
import dev.skm4.peek.PanelLayout.Op;
import dev.skm4.peek.SKM4Peek;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.metadata.gui.GuiSpriteScaling;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.ClientHooks;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Draws a panel into its own picture, and only when something on it changed. In the world it is then one flat square per player, however many items
 * are on it.
 */
final class PanelPainter {
    /** Room around the panel for the rim and for tabs that stick out. */
    static final int RIM = 5;
    private static final int CARD = 40;
    /**
     * Below the panel, outside what is shown, are the things that hang in front of it: the item on the mouse, the light on a slot, the mouse, and the
     * ring of a click. Being pieces of the same picture they are drawn in one go with the panel, and always after it.
     */
    static final int STRIP = 20, STRIP_WIDTH = 76, LIGHT_X = 22, MOUSE_X = 42, RING_X = 58;
    /** Some interface pictures are laid like tiles. One bad size must not become a million of them. */
    private static final int MOST_TILES = 600;
    private static int tiles;
    /** True while a little player figure is drawn onto a panel: no pose, no hologram, no name for that one. */
    static boolean drawingDoll;
    private static final Map<ResourceLocation, Boolean> EXISTS = new HashMap<>();
    private static long complained;
    // for the tests
    static int composed;
    static long composeNanos;

    private PanelPainter() {}

    static void forget() {
        EXISTS.clear();
        Peers.readAgain();
        PanelTexture.forgetAll();
    }

    /** At most one or two per frame, so that a full spawn does not stutter when everybody opens a chest at once. */
    static void compose(List<Figure> seen) {
        Minecraft mc = Minecraft.getInstance();
        int left = 2, shown = 0, most = PeekSettings.MOST.get();
        for (Figure f : seen) {
            if (f.show <= 0) continue;
            if (++shown > most) {
                PanelTexture.free(f);
                continue;
            }
            boolean behind = WorldView.cameraBehind(f);
            if (behind != f.behind) {
                f.behind = behind;
                f.dirty = true;
            }
            // While it folds up, the last picture stays.
            if (f.layout == null && !f.card) continue;
            if (f.pictured != (f.layout != null)) f.dirty = true;
            int detail = detail(f);
            if (f.panel != null && f.panel.scale < detail) f.dirty = true;
            if ((!f.dirty && f.panel != null) || left <= 0) continue;
            PanelTexture texture = PanelTexture.take(f);
            if (texture == null) continue;
            f.dirty = false;
            f.pictured = f.layout != null;
            left--;
            long t = System.nanoTime();
            try {
                paint(f, texture, detail);
            } catch (RuntimeException e) {
                // Somebody else's modded screen must never take our game down with it. After a moment they get an icon instead.
                f.layout(null);
                mc.getEntityRenderDispatcher().setRenderShadow(true); // the little figure turns it off while it is drawn
                if (System.currentTimeMillis() - complained > 60000) {
                    complained = System.currentTimeMillis();
                    SKM4Peek.LOG.warn("Could not draw a panel, skipping it", e);
                }
            }
            composed++;
            composeNanos += System.nanoTime() - t;
        }
    }

    /** From further away fewer pixels do; a panel is painted again in more detail when somebody walks up to it. */
    private static int detail(Figure f) {
        double pixels = Minecraft.getInstance().getMainRenderTarget().height / 2.0 * WorldView.zoom / Math.max(0.5, f.distance - 0.6) * f.unit;
        return pixels > 2.4 ? 4 : pixels > 1.4 ? 3 : 2;
    }

    private static void paint(Figure f, PanelTexture texture, int detail) {
        Minecraft mc = Minecraft.getInstance();
        PanelLayout layout = f.layout;
        Font font = mc.font;
        int left = RIM, top = RIM, right = RIM, bottom = RIM;
        int w, h;
        Component label = null;
        if (layout != null) {
            w = layout.width;
            h = layout.height;
            // Tabs, side pockets and the like
            for (Op op : layout.ops) {
                left = Math.max(left, RIM - Math.round(Math.min(op.x(), op.x() + op.w()) / PanelLayout.Q));
                top = Math.max(top, RIM - Math.round(Math.min(op.y(), op.y() + op.h()) / PanelLayout.Q));
                right = Math.max(right, RIM + Math.round(Math.max(op.x(), op.x() + op.w()) / PanelLayout.Q) - w);
                bottom = Math.max(bottom, RIM + Math.round(Math.max(op.y(), op.y() + op.h()) / PanelLayout.Q) - h);
            }
            for (int i = 0; i < layout.slotCount(); i++) {
                if (!layout.shown(i)) continue;
                left = Math.max(left, RIM - layout.slots[i * 2]);
                right = Math.max(right, RIM + layout.slots[i * 2] + 16 - w);
            }
            left = right = Math.min(PanelLayout.MARGIN, Math.max(left, right)); // the same on both sides, so that the panel stays in the middle
            top = bottom = Math.min(PanelLayout.MARGIN, Math.max(top, bottom));
        } else {
            label = f.icon == f.kind.icon() || f.icon.isEmpty() ? f.kind.label() : f.icon.getHoverName();
            w = Math.max(CARD, Math.min(120, font.width(label)) + 10);
            h = CARD + 11;
        }
        int fullW = w + left + right, fullH = h + top + bottom, tall = fullH + (layout != null ? STRIP : 0), wide = layout != null ? Math.max(fullW, STRIP_WIDTH) : fullW;
        int scale = Math.clamp(700 / Math.max(wide, tall), 1, detail);
        texture.scale = detail;
        texture.width = fullW;
        texture.height = fullH;
        texture.wide = wide;
        texture.tall = tall;
        tiles = 0;
        boolean done = false;
        var buffers = mc.renderBuffers().bufferSource();

        // Mods that draw something into a picture of their own go back to "the main one" afterwards. While we paint, that has to be ours.
        RenderTarget main = mc.mainRenderTarget;
        RenderSystem.backupProjectionMatrix();
        Matrix4fStack stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        try {
            texture.size(wide * scale, tall * scale);
            int rgb = f.kind.colour;
            texture.target.setClearColor((rgb >> 16 & 255) / 255F, (rgb >> 8 & 255) / 255F, (rgb & 255) / 255F, 0);
            texture.target.clear(Minecraft.ON_OSX);
            mc.mainRenderTarget = texture.target;
            texture.target.bindWrite(true);
            RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0, wide, tall, 0, 1000, ClientHooks.getGuiFarPlane()), VertexSorting.ORTHOGRAPHIC_Z);
            stack.identity().translation(0, 0, 10000 - ClientHooks.getGuiFarPlane());
            RenderSystem.applyModelViewMatrix();
            Lighting.setupFor3DItems();
            RenderSystem.setShaderColor(1, 1, 1, 1);
            RenderSystem.disableCull();
            RenderSystem.enableDepthTest();
            RenderSystem.enableBlend();
            GuiGraphics g = new GuiGraphics(mc, buffers);
            if (layout == null) card(g, f, label, fullW, w, h);
            else {
                rim(g, left - RIM + 1, top - RIM + 1, w + 2 * RIM - 2, h + 2 * RIM - 2, rgb, RIM - 1);
                panel(g, f, layout, left, top, fullW);
                RenderSystem.colorMask(true, true, true, true);
                RenderSystem.disableBlend();
                bit(LIGHT_X, fullH + 2, 40, 16, 16, 16);
                bit(MOUSE_X, fullH + 2, 0, 32, 11, 14);
                bit(RING_X, fullH + 2, 40, 0, 16, 16);
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
                if (!f.carried.isEmpty()) {
                    items(g, List.of(new Thing(f.carried, 1, fullH + 2)), true);
                }
            }
            g.flush();
            done = true;
        } finally {
            // What a failed item left behind must not end up in the game's own picture
            for (int i = 0; !done && i < 8; i++) {
                try {
                    buffers.endBatch();
                    done = true;
                } catch (RuntimeException ignored) {}
            }
            mc.mainRenderTarget = main;
            RenderSystem.colorMask(true, true, true, true);
            RenderSystem.enableCull();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShaderColor(1, 1, 1, 1);
            stack.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
            if (texture.target != null) texture.finish();
            main.bindWrite(true);
        }
    }

    /** A soft light around the panel in the colour of the activity. */
    private static void rim(GuiGraphics g, int x, int y, int w, int h, int rgb, int steps) {
        blend();
        for (int i = 0; i < steps; i++) {
            int a = 40 + 175 * i / Math.max(1, steps - 1);
            flat(x + i, y + i, x + w - i, y + i + 1, a << 24 | rgb);
            flat(x + i, y + h - i - 1, x + w - i, y + h - i, a << 24 | rgb);
            flat(x + i, y + i + 1, x + i + 1, y + h - i - 1, a << 24 | rgb);
            flat(x + w - i - 1, y + i + 1, x + w - i, y + h - i - 1, a << 24 | rgb);
        }
    }

    private static void card(GuiGraphics g, Figure f, Component label, int full, int w, int h) {
        int rgb = f.kind.colour, x = (full - CARD) / 2, y = RIM;
        blend();
        flat(x + 1, y, x + CARD - 1, y + CARD, 0xD8181C24);
        flat(x, y + 1, x + 1, y + CARD - 1, 0xD8181C24);
        flat(x + CARD - 1, y + 1, x + CARD, y + CARD - 1, 0xD8181C24);
        rim(g, x - 3, y - 3, CARD + 6, CARD + 6, rgb, 3);
        RenderSystem.colorMask(true, true, true, false);
        g.pose().pushPose();
        g.pose().translate(x + 4, y + 4, 0);
        g.pose().scale(2, 2, 2);
        items(g, List.of(new Thing(f.icon.isEmpty() ? f.kind.icon() : f.icon, 0, 0)), false);
        g.pose().popPose();
        RenderSystem.colorMask(true, true, true, true);
        Font font = Minecraft.getInstance().font;
        String text = font.plainSubstrByWidth(label.getString(), w - 8);
        int tw = font.width(text), tx = (full - tw) / 2, ty = y + CARD + 3;
        blend();
        flat(tx - 3, ty - 1, tx + tw + 3, ty + 9, 0xD8181C24);
        g.drawString(font, text, tx, ty, 0xFFFFFFFF, false);
    }

    private static void panel(GuiGraphics g, Figure f, PanelLayout layout, int left, int top, int full) {
        Minecraft mc = Minecraft.getInstance();
        boolean flip = f.behind;
        if (layout.ops.isEmpty()) plain(layout, left, top);
        // 1. The background. Seen from the far side everything changes sides, as it would on a sheet of glass, so that the hand still points at the right slot.
        for (Op op : layout.ops) {
            blend();
            float x = op.x() / PanelLayout.Q + left, y = op.y() / PanelLayout.Q + top, w = op.w() / PanelLayout.Q, h = op.h() / PanelLayout.Q;
            switch (op.type()) {
                case Op.FILL -> gradient(flip ? full - x - w : x, y, w, h, op.colour(), op.colour2());
                case Op.TEXTURE -> {
                    ResourceLocation id = layout.textures.get(op.texture());
                    if (EXISTS.computeIfAbsent(id, i -> mc.getResourceManager().getResource(i).isPresent())) quad(id, flip, full, x, y, w, h, op.u0(), op.v0(), op.u1(), op.v1(), op.colour());
                }
                case Op.SPRITE_PART -> {
                    TextureAtlasSprite s = mc.getGuiSprites().getSprite(layout.textures.get(op.texture()));
                    quad(s.atlasLocation(), flip, full, x, y, w, h, s.getU(op.u0()), s.getV(op.v0()), s.getU(op.u1()), s.getV(op.v1()), op.colour());
                }
                case Op.BLOCK_SPRITE -> {
                    TextureAtlasSprite s = mc.getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(layout.textures.get(op.texture()));
                    quad(s.atlasLocation(), flip, full, x, y, w, h, s.getU0(), s.getV0(), s.getU1(), s.getV1(), op.colour());
                }
                default -> {
                    TextureAtlasSprite s = mc.getGuiSprites().getSprite(layout.textures.get(op.texture()));
                    if (tooMany(mc.getGuiSprites().getSpriteScaling(s), Math.abs(w), Math.abs(h))) {
                        quad(s.atlasLocation(), flip, full, x, y, w, h, s.getU0(), s.getV0(), s.getU1(), s.getV1(), op.colour());
                        break;
                    }
                    int c = op.colour();
                    RenderSystem.setShaderColor((c >> 16 & 255) / 255F, (c >> 8 & 255) / 255F, (c & 255) / 255F, (c >>> 24) / 255F);
                    g.pose().pushPose();
                    if (flip) {
                        g.pose().translate(full, 0, 0);
                        g.pose().scale(-1, 1, 1);
                    }
                    g.pose().translate(x, y, 0);
                    g.blitSprite(layout.textures.get(op.texture()), 0, 0, Math.round(w), Math.round(h));
                    g.pose().popPose();
                    RenderSystem.setShaderColor(1, 1, 1, 1);
                }
            }
        }
        // 2. Everything on top must not make holes in the panel's own transparency.
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        RenderSystem.colorMask(true, true, true, false);
        if (layout.doll != null) doll(g, f, layout.doll, left, top, full, flip);
        if (layout.look != null) look(layout.look, left, top, full, flip);
        for (PanelLayout.Head h : layout.heads) head(h, left, top, full, flip);
        Font font = mc.font;
        List<Thing> things = new ArrayList<>();
        for (PanelLayout.Drawn d : layout.drawn) things.add(new Thing(d.item(), spot(d.x(), left, full, flip), d.y() + top));
        for (int i = 0; i < f.items.length; i++) {
            ItemStack item = f.items[i];
            if (item.isEmpty() || !layout.shown(i)) continue;
            things.add(new Thing(item, spot(layout.slots[i * 2], left, full, flip), layout.slots[i * 2 + 1] + top));
        }
        items(g, things, false);
        for (PanelLayout.Label l : layout.labels) {
            if (!I18n.exists(l.key())) continue;
            String text = font.plainSubstrByWidth(I18n.get(l.key()), layout.width - Math.max(0, l.x()));
            int x = l.x() + left;
            if (flip) x = full - x - font.width(text);
            g.drawString(font, text, x, l.y() + top, l.colour(), l.shadow());
        }
        for (PanelLayout.Text t : layout.texts) {
            float x = t.x() + left;
            if (flip) x = full - x - font.width(t.text()) * t.scale();
            g.pose().pushPose();
            g.pose().translate(x, t.y() + top, 200);
            g.pose().scale(t.scale(), t.scale(), 1);
            g.drawString(font, t.text(), 0, 0, t.colour(), t.shadow());
            g.pose().popPose();
        }
        g.flush();
    }

    /** The front of a skin that is being tried on, all pixels in one go. */
    private static void look(PanelLayout.Look l, int left, int top, int full, boolean flip) {
        blend();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < Board.LOOK_W * Board.LOOK_H; i++) {
            int argb = Board.pixel(l.pixels(), i);
            if (argb == 0) continue;
            float x = l.x() + left + i % Board.LOOK_W * l.size(), y = l.y() + top + i / Board.LOOK_W * l.size();
            if (flip) x = full - x - l.size();
            b.addVertex(x, y, 0).setColor(argb);
            b.addVertex(x, y + l.size(), 0).setColor(argb);
            b.addVertex(x + l.size(), y + l.size(), 0).setColor(argb);
            b.addVertex(x + l.size(), y, 0).setColor(argb);
        }
        MeshData mesh = b.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
    }

    /** The face of a player and the hat over it. Somebody who has just left has the face the game gives to strangers. */
    private static void head(PanelLayout.Head h, int left, int top, int full, boolean flip) {
        var connection = Minecraft.getInstance().getConnection();
        PlayerInfo info = connection == null ? null : connection.getPlayerInfo(h.who());
        ResourceLocation skin = (info == null ? DefaultPlayerSkin.get(h.who()) : info.getSkin()).texture();
        blend();
        for (int u = 8; u <= 40; u += 32) quad(skin, flip, full, h.x() + left, h.y() + top, h.size(), h.size(), u / 64F, 8 / 64F, (u + 8) / 64F, 16 / 64F, -1);
    }

    private record Thing(ItemStack item, int x, int y) {}

    /**
     * Straight to the game's item renderer, and all at once instead of one by one. Other mods add things to every item of the interface, such as an
     * outline with a picture of its own; on a panel that nobody sees from close by, that would only cost time.
     */
    private static void items(GuiGraphics g, List<Thing> things, boolean solid) {
        if (things.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        var renderer = mc.getItemRenderer();
        BakedModel[] models = new BakedModel[things.size()];
        RenderSystem.enableCull();
        try {
            for (int i = 0; i < models.length; i++) models[i] = renderer.getModel(things.get(i).item, mc.level, mc.player, 0);
            rounds(g, things, models, solid);
            for (Thing t : things) count(g, mc.font, t);
            g.flush();
        } catch (LinkageError | StackOverflowError | AssertionError e) {
            throw new IllegalStateException("An item does not want to be drawn", e); // a broken item of some mod; the caller knows what to do
        }
        RenderSystem.colorMask(true, true, true, solid);
    }

    private static void rounds(GuiGraphics g, List<Thing> things, BakedModel[] models, boolean solid) {
        var renderer = Minecraft.getInstance().getItemRenderer();
        for (int round = 0; round < 2; round++) {
            boolean flat = round == 1, any = false;
            RenderSystem.colorMask(true, true, true, solid);
            for (int i = 0; i < models.length; i++) {
                if (models[i].usesBlockLight() == flat) continue;
                if (!any && flat) Lighting.setupForFlatItems();
                any = true;
                Thing t = things.get(i);
                // Items that draw themselves may do as they like with the light, so they get a turn of their own
                boolean alone = models[i].isCustomRenderer();
                if (alone) g.flush();
                g.pose().pushPose();
                g.pose().translate(t.x + 8, t.y + 8, 150);
                g.pose().scale(16, -16, 16);
                renderer.render(t.item, ItemDisplayContext.GUI, false, g.pose(), g.bufferSource(), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, models[i]);
                g.pose().popPose();
                if (!alone) continue;
                g.flush();
                RenderSystem.enableCull();
                RenderSystem.colorMask(true, true, true, solid);
                if (flat) Lighting.setupForFlatItems();
                else Lighting.setupFor3DItems();
            }
            if (any) g.flush();
            if (any && flat) Lighting.setupFor3DItems();
        }
    }

    /** How many, and how worn. Not what the game draws, which would add the veil of my own cooldown to somebody else's ender pearls. */
    private static void count(GuiGraphics g, Font font, Thing t) {
        if (t.item.getCount() > 1) {
            String n = String.valueOf(t.item.getCount());
            g.pose().pushPose();
            g.pose().translate(0, 0, 200);
            g.drawString(font, n, t.x + 17 - font.width(n), t.y + 9, 0xFFFFFF, true);
            g.pose().popPose();
        }
        if (t.item.isBarVisible()) {
            g.fill(RenderType.guiOverlay(), t.x + 2, t.y + 13, t.x + 15, t.y + 15, 0xFF000000);
            g.fill(RenderType.guiOverlay(), t.x + 2, t.y + 13, t.x + 2 + t.item.getBarWidth(), t.y + 14, t.item.getBarColor() | 0xFF000000);
        }
    }

    private static boolean tooMany(GuiSpriteScaling scaling, float w, float h) {
        int n = switch (scaling) {
            case GuiSpriteScaling.Tile t -> pieces(w, t.width()) * pieces(h, t.height());
            case GuiSpriteScaling.NineSlice s -> 8 + pieces(w, s.width() - s.border().left() - s.border().right()) * pieces(h, s.height() - s.border().top() - s.border().bottom());
            default -> 1;
        };
        if (tiles + n > MOST_TILES) return true;
        tiles += n;
        return false;
    }

    private static int pieces(float length, int tile) {
        return (int) Math.min(1000, length / Math.max(1, tile) + 1);
    }

    /** A piece of bits.png, for the strip. */
    private static void bit(int x, int y, int u, int v, int w, int h) {
        quad(WorldView.BITS, false, 0, x, y, w, h, u / 64F, v / 64F, (u + w) / 64F, (v + h) / 64F, -1);
    }

    private static int spot(int x, int left, int full, boolean flip) {
        return flip ? full - (x + left) - 16 : x + left;
    }

    /** For a screen that draws in a way we could not write down: a simple sheet with slots. */
    private static void plain(PanelLayout layout, int left, int top) {
        blend();
        flat(left, top, left + layout.width, top + layout.height, 0xFFC6C6C6);
        for (int i = 0; i < layout.slotCount(); i++) {
            if (!layout.shown(i)) continue;
            int x = layout.slots[i * 2] + left, y = layout.slots[i * 2 + 1] + top;
            flat(x - 1, y - 1, x + 17, y + 17, 0xFF6B6B6B);
            flat(x, y, x + 16, y + 16, 0xFF8B8B8B);
        }
    }

    private static void doll(GuiGraphics g, Figure f, PanelLayout.Doll d, int left, int top, int full, boolean flip) {
        LivingEntity e = f.player;
        float cx = d.x() + d.w() / 2F + left, cy = d.y() + d.h() / 2F + top;
        if (flip) cx = full - cx;
        float body = e.yBodyRot, bodyO = e.yBodyRotO, yaw = e.getYRot(), pitch = e.getXRot(), pitchO = e.xRotO, head = e.yHeadRot, headO = e.yHeadRotO;
        e.yBodyRot = e.yBodyRotO = 180 + 14;
        e.yHeadRot = e.yHeadRotO = 180 + 20;
        e.setYRot(180 + 20);
        e.setXRot(4);
        e.xRotO = 4;
        drawingDoll = true;
        try {
            float s = Math.clamp(d.scale(), 4, 120) / e.getScale();
            InventoryScreen.renderEntityInInventory(g, cx, cy, s, new Vector3f(0, e.getBbHeight() / 2F + 0.0625F * e.getScale(), 0), new Quaternionf().rotateZ((float) Math.PI), null, e);
        } finally {
            drawingDoll = false;
            e.yBodyRot = body;
            e.yBodyRotO = bodyO;
            e.setYRot(yaw);
            e.setXRot(pitch);
            e.xRotO = pitchO;
            e.yHeadRot = head;
            e.yHeadRotO = headO;
        }
    }

    // ---- plain drawing that keeps the transparency right ----

    private static void blend() {
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.disableCull();
    }

    private static void flat(float x0, float y0, float x1, float y1, int argb) {
        gradient(x0, y0, x1 - x0, y1 - y0, argb, argb);
    }

    private static void gradient(float x, float y, float w, float h, int from, int to) {
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        b.addVertex(x, y, 0).setColor(from);
        b.addVertex(x, y + h, 0).setColor(to);
        b.addVertex(x + w, y + h, 0).setColor(to);
        b.addVertex(x + w, y, 0).setColor(from);
        BufferUploader.drawWithShader(b.buildOrThrow());
    }

    private static void quad(ResourceLocation texture, boolean flip, int full, float x, float y, float w, float h, float u0, float v0, float u1, float v1, int argb) {
        if (flip) {
            x = full - x - w;
            float u = u0;
            u0 = u1;
            u1 = u;
        }
        RenderSystem.setShaderTexture(0, texture);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        b.addVertex(x, y, 0).setUv(u0, v0).setColor(argb);
        b.addVertex(x, y + h, 0).setUv(u0, v1).setColor(argb);
        b.addVertex(x + w, y + h, 0).setUv(u1, v1).setColor(argb);
        b.addVertex(x + w, y, 0).setUv(u1, v0).setColor(argb);
        BufferUploader.drawWithShader(b.buildOrThrow());
    }
}
