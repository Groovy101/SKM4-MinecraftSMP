package dev.skm4.intro.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.skm4.intro.SKM4Intro;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * Draws an actor lit by hand and not by the world: a dark figure with a thin edge of light, and light only where the scene wants some.
 * For somebody who doesn't want to be recognised at once. Set the fields, then draw(). The parts are found by their place on the skin.
 */
public final class Lit {
    /** Light from a place, fading out over reach blocks. */
    public record Lamp(Vec3 at, int rgb, float strength, float reach) {}

    /** The edge: its colour, how strong, and the side from which it comes (null: from everywhere). */
    public int rim = 0xFFB45A;
    public float edge = 0.8F;
    public Vec3 from;
    /** Light that is everywhere, and how much of the lamps reaches the front of the face. */
    public float dim = 0.03F, face = 0.12F;
    /** Glimpses, 0 to 1, in this colour. glint: a gleam that runs over the crown from left (0) to right (1). */
    public float crown, beard, chest, right, left, glint = -1;
    public int warm = 0xFFE4B8;
    public final List<Lamp> lamps = new ArrayList<>();

    private final ResourceLocation skin, dark, white;
    private DynamicTexture darkTexture, whiteTexture;
    /** The corners of the crown in the last picture, seen from the camera. */
    private final List<Vector3f> brim = new ArrayList<>();
    private final Vector3f across = new Vector3f();
    private float brimLeft, brimRight;

    public Lit(String name) {
        skin = SKM4Intro.id("textures/actor/" + name + ".png");
        dark = SKM4Intro.id("lit/" + name);
        white = SKM4Intro.id("lit/" + name + "_edge");
        try (var in = Minecraft.getInstance().getResourceManager().open(skin); NativeImage i = NativeImage.read(in)) {
            NativeImage a = new NativeImage(i.getWidth(), i.getHeight(), false), b = new NativeImage(i.getWidth(), i.getHeight(), false);
            for (int x = 0; x < i.getWidth(); x++) for (int y = 0; y < i.getHeight(); y++) {
                int c = i.getPixelRGBA(x, y);
                boolean there = (c >>> 24) > 25;
                // Black cloth would stay black in any light. This much of it can be seen when a lamp comes close.
                a.setPixelRGBA(x, y, there ? 0xFF000000 | Math.max(c >> 16 & 255, 0x2C) << 16 | Math.max(c >> 8 & 255, 0x24) << 8 | Math.max(c & 255, 0x26) : 0);
                b.setPixelRGBA(x, y, there ? -1 : 0);
            }
            Minecraft.getInstance().getTextureManager().register(dark, darkTexture = new DynamicTexture(a));
            Minecraft.getInstance().getTextureManager().register(white, whiteTexture = new DynamicTexture(b));
        } catch (IOException | RuntimeException e) {
            SKM4Intro.LOG.warn("[SKM4 Intro] No light for {}: {}", name, e.toString());
        }
    }

    public void close() {
        if (darkTexture != null) Minecraft.getInstance().getTextureManager().release(dark);
        if (whiteTexture != null) Minecraft.getInstance().getTextureManager().release(white);
        darkTexture = whiteTexture = null;
    }

    /** Only in the pass for solid things. The actor is invisible for the game itself. tall: stretched (above 1) or flat. */
    public void draw(WorldDraw w, Actor who, float tall) {
        if (!w.solid()) return;
        Vec3 at = who.position().subtract(w.cam());
        Vector3f side = new Vector3f(w.camera().getLeftVector()).negate(), up = new Vector3f(w.camera().getUpVector());
        across.set(side);
        float thin = 0.0042F * (float) at.length();
        if (edge > 0.01F && whiteTexture != null) for (float[] d : new float[][] {{-1, 0.1F}, {1, 0.1F}, {0, 1}, {-0.7F, 0.7F}, {0.7F, 0.7F}, {0, -0.6F}}) {
            // The same body in one colour, a hair to each side. Drawn larger and further away it looks the same size but lies behind everything of the real one.
            float k = 1.12F, x = d[0] * thin, y = d[1] * thin;
            body(w, who, at.scale(k).add((side.x * x + up.x * y) * k, (side.y * x + up.y * y) * k, (side.z * x + up.z * y) * k), k, tall, true);
        }
        body(w, who, at, 1, tall, false);
    }

    private void body(WorldDraw w, Actor who, Vec3 at, float scale, float tall, boolean edges) {
        PoseStack pose = w.pose();
        float wide = 1 / Mth.sqrt(tall);
        Vec3 middle = at.add(0, 0.95 * scale, 0);
        Ink ink = new Ink(w.buffers().getBuffer(RenderType.entityCutoutNoCull(edges ? white : darkTexture == null ? skin : dark)), edges, middle, w.cam());
        RenderType[] first = {null};
        // The body is always the first to ask. Whatever other mods hang on players doesn't belong to this one.
        MultiBufferSource only = type -> {
            if (first[0] == null) first[0] = type;
            return type == first[0] ? ink : NOTHING;
        };
        pose.pushPose();
        pose.translate(at.x, at.y, at.z);
        pose.scale(wide * scale, tall * scale, wide * scale);
        who.setInvisible(false);
        try {
            Minecraft.getInstance().getEntityRenderDispatcher().render(who, 0, 0, 0, who.getYRot(), 1, pose, only, LightTexture.FULL_BRIGHT);
        } finally {
            who.setInvisible(true);
            pose.popPose();
        }
    }

    /** A point on the front of the crown, 0 left to 1 right, where it was drawn last. */
    public Vec3 gleam(WorldDraw w, float k) {
        // The corners furthest to the left and right in the picture.
        Vector3f a = null, b = null;
        float top = -1.0e9F;
        for (Vector3f p : brim) {
            if (a == null || p.dot(across) < a.dot(across)) a = p;
            if (b == null || p.dot(across) > b.dot(across)) b = p;
            top = Math.max(top, p.y);
        }
        if (a == null) return null;
        Vector3f p = new Vector3f(a).lerp(b, k);
        p.y = top - 0.12F;
        p.mul(1 - 0.35F / Math.max(1, p.length()));
        return w.cam().add(p.x, p.y, p.z);
    }

    private static final VertexConsumer NOTHING = new VertexConsumer() {
        @Override public VertexConsumer addVertex(float x, float y, float z) { return this; }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer setUv(float u, float v) { return this; }
        @Override public VertexConsumer setUv1(int u, int v) { return this; }
        @Override public VertexConsumer setUv2(int u, int v) { return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { return this; }
    };

    /** Takes the corners from the model, four for each side, and gives each a colour of its own. */
    private final class Ink implements VertexConsumer {
        private final VertexConsumer to;
        private final boolean edges;
        private final Vec3 middle, cam;
        private final float[] v = new float[20];
        private final float[] rgb = new float[3];
        private float nx, ny, nz;
        private int n;

        Ink(VertexConsumer to, boolean edges, Vec3 middle, Vec3 cam) {
            this.to = to;
            this.edges = edges;
            this.middle = middle;
            this.cam = cam;
            if (!edges) brim.clear();
        }

        @Override public void addVertex(float x, float y, float z, int color, float u, float t, int overlay, int light, float a, float b, float c) {
            v[n * 5] = x; v[n * 5 + 1] = y; v[n * 5 + 2] = z; v[n * 5 + 3] = u * 64; v[n * 5 + 4] = t * 64;
            nx = a; ny = b; nz = c;
            if (++n < 4) return;
            n = 0;
            side();
        }

        private void add(int color, float k) {
            rgb[0] += (color >> 16 & 255) / 255F * k;
            rgb[1] += (color >> 8 & 255) / 255F * k;
            rgb[2] += (color & 255) / 255F * k;
        }

        private void side() {
            float mu = (v[3] + v[8] + v[13] + v[18]) / 4, mv = (v[4] + v[9] + v[14] + v[19]) / 4;
            boolean hat = mu > 32 && mv < 16, head = mu < 32 && mv < 16, front = head && mu > 8 && mu < 16 && mv > 8, chin = head && mv > 8 && mu < 24, tie = mu > 20 && mu < 28 && (mv > 20 && mv < 32 || mv > 36 && mv < 48),
                    hisRight = mu > 40 && mu < 56 && mv > 16 && mv < 32, hisLeft = mu > 32 && mu < 48 && mv > 48;
            if (hat && !edges && mv > 8) for (int i = 0; i < 4; i++) {
                Vector3f p = new Vector3f(v[i * 5], v[i * 5 + 1], v[i * 5 + 2]);
                float x = p.dot(across);
                if (brim.isEmpty()) brimLeft = brimRight = x;
                brimLeft = Math.min(brimLeft, x);
                brimRight = Math.max(brimRight, x);
                brim.add(p);
            }
            for (int i = 0; i < 4; i++) {
                float x = v[i * 5], y = v[i * 5 + 1], z = v[i * 5 + 2], pv = v[i * 5 + 4];
                rgb[0] = rgb[1] = rgb[2] = 0;
                if (edges) {
                    float k = from == null ? 1 : Ease.clamp(0.45F + 0.75F * (float) ((x - middle.x) * from.x + (y - middle.y) * from.y + (z - middle.z) * from.z));
                    add(rim, edge * k);
                } else {
                    add(0xB8C8FF, dim * (0.7F + 0.3F * ny));
                    for (Lamp l : lamps) {
                        float dx = (float) (l.at.x - cam.x - x), dy = (float) (l.at.y - cam.y - y), dz = (float) (l.at.z - cam.z - z), far = (float) Math.sqrt(dx * dx + dy * dy + dz * dz) + 0.01F;
                        float k = (dx * nx + dy * ny + dz * nz) / far * 0.9F + 0.1F, out = 1 - far / l.reach;
                        if (k > 0 && out > 0) add(l.rgb, l.strength * k * out * out * (front ? face : 1));
                    }
                    if (hat) add(warm, crown);
                    if (hat && glint >= 0) {
                        float d = (new Vector3f(x, y, z).dot(across) - brimLeft) / Math.max(0.01F, brimRight - brimLeft) - (glint * 1.6F - 0.3F);
                        add(0xFFF6DC, 1.6F * (float) Math.exp(-d * d * 7));
                    }
                    // From below, so that it ends under the eyes.
                    if (chin && pv > 15) add(warm, beard);
                    if (tie) add(warm, chest * (pv < 21 || mv > 36 ? 1 : 0.1F));
                    if (hisRight && (pv > 31 || mu > 48 && mv < 20)) add(warm, right);
                    if (hisLeft && (pv > 63 || mu > 40 && mv < 52)) add(warm, left);
                }
                int c = 0xFF000000 | (int) (Ease.clamp(rgb[0]) * 255) << 16 | (int) (Ease.clamp(rgb[1]) * 255) << 8 | (int) (Ease.clamp(rgb[2]) * 255);
                to.addVertex(x, y, z, c, v[i * 5 + 3] / 64, pv / 64, OverlayTexture.NO_OVERLAY, LightTexture.FULL_BRIGHT, 0, 1, 0);
            }
        }

        // The model only uses the one above; the rest is here because it has to be.
        @Override public VertexConsumer addVertex(float x, float y, float z) { return this; }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer setUv(float u, float v) { return this; }
        @Override public VertexConsumer setUv1(int u, int v) { return this; }
        @Override public VertexConsumer setUv2(int u, int v) { return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { return this; }
    }
}
