package dev.skm4.intro.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.skm4.intro.SKM4Intro;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Petals and light, in the same style as SKM4 Flow. All of it follows from t, nothing is simulated. */
public final class Fx {
    /** Light is added to the picture. The strength is in the colour and not in alpha, because the game's shader drops everything that is faint. */
    static final RenderType LIGHT = soft("light", GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE);
    /** The same picture taken away from it: a soft shadow. */
    static final RenderType SHADE = soft("shade", GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE_MINUS_SRC_COLOR);
    /** Makes brighter what is there, like a lamp does. */
    private static final RenderType LAMP = soft("lamp", GlStateManager.SourceFactor.DST_COLOR, GlStateManager.DestFactor.ONE);
    private static final RenderType PETAL = petals("petal", true);
    static final RenderType FLAT_PETAL = petals("flat_petal", false);

    /** The colours that go with every petal colour. */
    private static final int PINK = 0xFFB3D1, PALE = 0xFFF3E6;
    private static final Vector3f RIGHT = new Vector3f(), UP = new Vector3f();

    private Fx() {}

    private static RenderType soft(String name, GlStateManager.SourceFactor from, GlStateManager.DestFactor to) {
        return RenderType.create("skm4intro_" + name, DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 1536 * 8, false, false, RenderType.CompositeState.builder()
                .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionTexColorShader))
                .setTextureState(new RenderStateShard.TextureStateShard(SKM4Intro.id("textures/fx/light.png"), true, false))
                .setTransparencyState(new RenderStateShard.TransparencyStateShard("skm4intro_" + name, () -> {
                    RenderSystem.enableBlend();
                    RenderSystem.blendFunc(from, to);
                }, () -> {
                    RenderSystem.disableBlend();
                    RenderSystem.defaultBlendFunc();
                }))
                .setLayeringState(name.equals("lamp") ? RenderStateShard.VIEW_OFFSET_Z_LAYERING : RenderStateShard.NO_LAYERING)
                .setCullState(RenderStateShard.NO_CULL).setWriteMaskState(RenderStateShard.COLOR_WRITE).createCompositeState(false));
    }

    /** deep: they hide each other, and count as near things for the soft background. */
    private static RenderType petals(String name, boolean deep) {
        return RenderType.create("skm4intro_" + name, DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 1536 * 32, false, false, RenderType.CompositeState.builder()
                .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionTexColorShader))
                .setTextureState(new RenderStateShard.TextureStateShard(SKM4Intro.id("textures/fx/petal.png"), true, false))
                .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY).setCullState(RenderStateShard.NO_CULL)
                .setWriteMaskState(deep ? RenderStateShard.COLOR_DEPTH_WRITE : RenderStateShard.COLOR_WRITE).createCompositeState(false));
    }

    // ---- for the scenes ----

    /** A whirl of petals that closes around somebody and lets go again. k: 0 to 1; at 0.5 it is closed and the one inside may appear. */
    public static void whirl(WorldDraw w, Vec3 feet, float height, float k, int rgb) {
        if (w.solid() || k <= 0 || k >= 1) return;
        float close = Ease.smooth(k, 0.02F, 0.46F), open = Ease.out(Ease.span(k, 0.52F, 1)), wide = height / 1.9F;
        float x = (float) (feet.x - w.cam().x), y = (float) (feet.y - w.cam().y), z = (float) (feet.z - w.cam().z);
        VertexConsumer vc = w.buffers().getBuffer(PETAL);
        Matrix4f m = w.pose().last().pose();
        int n = 620;
        for (int i = 0; i < n; i++) {
            float a = Ease.noise(i, 1), b = Ease.noise(i, 2), c = Ease.noise(i, 3), d = Ease.noise(i, 4), start = a * 0.24F;
            float size = Ease.smooth(k, start, start + 0.12F) * (1 - Ease.smooth(k, 0.76F + 0.1F * b, 0.88F + 0.12F * b));
            if (size <= 0.02F) continue;
            // From the ground up into a funnel, tight around the body, and out again in all directions.
            float tall = (i + 0.5F) / n, up = Ease.smooth(k, start, start + 0.3F);
            float funnel = (1.9F + 2.4F * b) * (0.55F + 0.7F * tall), body = (0.50F + 0.2F * c) * (1.12F - 0.3F * Math.abs(tall - 0.45F));
            float reach = Mth.lerp(open, Mth.lerp(close, funnel, body), 1.3F + 2.9F * b) * wide;
            float high = tall * 1.1F * up + open * (0.15F + 0.75F * d) - open * open * 0.55F * (0.4F + c);
            // Slow at first, fastest when it closes.
            float angle = a * 37 + (Ease.smooth(k * 1.05F) * 3.1F + k * 0.9F) * Mth.TWO_PI * (0.86F + 0.28F * d);
            float turn = i + k * 26;
            petal(vc, m, x + Mth.cos(angle) * reach, y + Math.max(0.03F, high * height), z + Mth.sin(angle) * reach, (0.085F + 0.05F * c) * (1 + 0.85F * close * (1 - open)) * size, -angle + b, turn * (0.5F + c * 0.4F), turn * 0.37F + d * 6,
                    tint(rgb, i), 1, 1.06F, i & 3);
        }
        float flash = Ease.window(k, 0.26F, 0.48F, 0.5F, 0.72F);
        if (flash > 0) {
            Vec3 mid = feet.add(0, height * 0.52, 0);
            glow(w, mid, height * (0.85F + 0.5F * flash), blend(rgb, 0xFFFFFF, 0.5F), flash);
            glow(w, mid, height * 0.8F, 0xFFFFFF, 0.8F * flash * flash);
            glow(w, mid, height * 2, rgb, 0.3F * flash);
        }
        ring(w, feet, 3.2F * wide, Ease.span(k, 0.46F, 0.95F), rgb);
    }

    /** Petals blown outwards from a point. k: 0 to 1. */
    public static void burst(WorldDraw w, Vec3 at, float radius, float k, int count, int rgb) {
        if (w.solid() || k <= 0 || k >= 1) return;
        float x = (float) (at.x - w.cam().x), y = (float) (at.y - w.cam().y), z = (float) (at.z - w.cam().z);
        VertexConsumer vc = w.buffers().getBuffer(PETAL);
        Matrix4f m = w.pose().last().pose();
        for (int i = 0; i < count; i++) {
            float a = Ease.noise(i, 11), b = Ease.noise(i, 12), c = Ease.noise(i, 13);
            float size = Math.min(1, k * 14) * (1 - Ease.smooth(k, 0.5F + 0.25F * a, 0.72F + 0.28F * a));
            if (size <= 0.02F) continue;
            // Evenly in all directions, a little more upwards than down. Fast out, then they float and sink.
            float v = 1 - 1.75F * (i + 0.5F) / count, flat = Mth.sqrt(Math.max(0, 1 - v * v)), angle = i * 2.39996F + c * 0.5F + k * (0.5F + b);
            float far = radius * (0.28F + 0.72F * b) * (1 - (float) Math.pow(1 - k, 3.2)), turn = i + k * 17 * (0.5F + a);
            petal(vc, m, x + Mth.cos(angle) * flat * far, y + v * far + radius * (0.12F * k - 0.42F * k * k * (0.5F + 0.5F * c)), z + Mth.sin(angle) * flat * far,
                    (0.07F + 0.055F * c) * size * Math.min(1.6F, 0.75F + radius * 0.06F), turn, turn * 0.7F + b * 6, turn * 0.31F + a * 6, tint(rgb, i), 1, 1.05F, i & 3);
        }
        float flash = 1 - Ease.span(k, 0, 0.3F);
        if (flash > 0) glow(w, at, radius * (0.35F + k * 1.6F), blend(rgb, 0xFFFFFF, 0.4F), 0.7F * flash * flash);
    }

    /** Petals drifting through the picture around the camera, everywhere in the scene. */
    public static void drift(WorldDraw w, float t, int count, int rgb) {
        if (w.solid()) return;
        VertexConsumer vc = w.buffers().getBuffer(PETAL);
        Matrix4f m = w.pose().last().pose();
        float day = 0.4F + 0.62F * Mth.clamp((w.level().getSkyDarken(1) - 0.2F) / 0.8F, 0, 1);
        final float wide = 30, high = 17;
        for (int i = 0; i < count; i++) {
            float a = Ease.noise(i, 21), b = Ease.noise(i, 22), c = Ease.noise(i, 23), d = Ease.noise(i, 24);
            float sway = Mth.sin(t * (0.7F + 0.5F * a) + b * 9), swirl = Mth.cos(t * (0.55F + 0.4F * c) + a * 9);
            // Each has its place in the world, repeated every few blocks, so the camera moves through them.
            float x = wrap(a * wide + t * (0.62F + 0.35F * c) + sway * 0.45F - w.cam().x, wide);
            float y = wrap(b * high - t * (0.24F + 0.2F * d) + swirl * 0.22F - w.cam().y, high);
            float z = wrap(c * wide + t * (0.30F + 0.3F * a) + swirl * 0.45F - w.cam().z, wide);
            float edge = Math.min(1, 2.5F * (1 - 2 * Math.max(Math.max(Math.abs(x), Math.abs(z)) / wide, Math.abs(y) / high)));
            float dist = Mth.sqrt(x * x + y * y + z * z);
            // Near ones stay small in the picture: a petal must never cover a face.
            float size = (0.05F + 0.04F * d) * edge * Math.min(1, dist / 3.5F);
            if (size < 0.006F || dist < 0.7F) continue;
            float turn = t * (1.1F + 1.3F * a);
            petal(vc, m, x, y, z, size, turn + b * 9, turn * 0.8F + sway * 0.8F + c * 9, swirl + d * 9, tint(rgb, i), 1, day, i & 3);
        }
    }

    /** The crown of a tiny tree, made of petals in green. */
    public static void leaves(WorldDraw w, Vec3 at, float radius, int count, float t) {
        if (w.solid() || radius <= 0) return;
        float x = (float) (at.x - w.cam().x), y = (float) (at.y - w.cam().y), z = (float) (at.z - w.cam().z);
        VertexConsumer vc = w.buffers().getBuffer(PETAL);
        Matrix4f m = w.pose().last().pose();
        for (int i = 0; i < count; i++) {
            float a = Ease.noise(i, 61), b = Ease.noise(i, 62), v = 1 - 2 * (i + 0.5F) / count, flat = Mth.sqrt(1 - v * v), angle = i * 2.39996F + t * 0.7F, far = radius * (0.72F + 0.3F * a);
            petal(vc, m, x + Mth.cos(angle) * flat * far, y + v * far * 0.86F, z + Mth.sin(angle) * flat * far, radius * (0.24F + 0.1F * b), -angle + a, i + 0.35F * Mth.sin(t * 2 + i), b * 6,
                    blend(0x3E8F2E, 0x9BD94F, 0.15F + 0.5F * (v * 0.5F + 0.5F) + 0.35F * b), 1, 1.05F, i & 3);
        }
    }

    /** The roof of a tiny house, petals laid like tiles. at: the middle of its lower edge, long and wide: half of its length and width. angle in radians, like the rest of the house. */
    public static void roof(WorldDraw w, Vec3 at, float angle, float half, float wide, float high, int rgb) {
        if (w.solid() || wide <= 0) return;
        float x = (float) (at.x - w.cam().x), y = (float) (at.y - w.cam().y), z = (float) (at.z - w.cam().z), ca = Mth.cos(angle), sa = Mth.sin(angle);
        VertexConsumer vc = w.buffers().getBuffer(PETAL);
        Matrix4f m = w.pose().last().pose();
        int rows = 6, columns = 9;
        float tile = half / columns * 1.75F, slope = 1.0F / rows;
        for (int side = -1; side <= 1; side += 2) for (int row = 0; row < rows; row++) for (int i = 0; i <= columns; i++) {
            // The ridge runs from gable to gable; every other row is moved by half a tile, upper ones lie on the lower ones.
            float along = Mth.clamp((i - columns / 2F + (row & 1) * 0.5F - 0.25F) / columns * 2, -1, 1) * half, low = row * slope - 0.12F, up = low + slope * 2.1F, off = 0.012F + row * 0.004F;
            int col = 0xFF000000 | scale(blend(rgb, 0xFF8A66, 0.35F * Ease.noise(i, row * 2 + side + 9)), (side > 0 ? 1.05F : 0.85F) * (0.8F + 0.05F * row)), kind = i + row & 1;
            float u = kind * 0.5F;
            for (int c = 0; c < 4; c++) {
                float px = side * wide * (1 - (c == 0 || c == 3 ? low : Math.min(1, up))), py = high * (c == 0 || c == 3 ? low : Math.min(1, up)) + off, pz = along + (c < 2 ? -tile : tile);
                vc.addVertex(m, x + px * ca - pz * sa, y + py, z + px * sa + pz * ca).setUv(u + (c < 2 ? 0 : 0.5F), c == 0 || c == 3 ? 0 : 0.5F).setColor(col);
            }
        }
    }

    /** Shader packs lay their haze over far things, also where a light is black and should add nothing. From there on it would be a pale box. */
    private static boolean lost(WorldDraw w, Vec3 at) { return Look.packed() && at.distanceToSqr(w.cam()) > 56 * 56; }

    /** A soft round light that always faces the camera. */
    public static void glow(WorldDraw w, Vec3 at, float size, int rgb, float alpha) {
        if (w.solid() || alpha <= 0.004F || size <= 0 || lost(w, at)) return;
        float x = (float) (at.x - w.cam().x), y = (float) (at.y - w.cam().y), z = (float) (at.z - w.cam().z);
        RIGHT.set(w.camera().getLeftVector()).mul(-size);
        UP.set(w.camera().getUpVector()).mul(size);
        int c = dim(rgb, alpha);
        VertexConsumer vc = w.buffers().getBuffer(LIGHT);
        Matrix4f m = w.pose().last().pose();
        vc.addVertex(m, x - RIGHT.x - UP.x, y - RIGHT.y - UP.y, z - RIGHT.z - UP.z).setUv(0, 1).setColor(c);
        vc.addVertex(m, x + RIGHT.x - UP.x, y + RIGHT.y - UP.y, z + RIGHT.z - UP.z).setUv(0.5F, 1).setColor(c);
        vc.addVertex(m, x + RIGHT.x + UP.x, y + RIGHT.y + UP.y, z + RIGHT.z + UP.z).setUv(0.5F, 0).setColor(c);
        vc.addVertex(m, x - RIGHT.x + UP.x, y - RIGHT.y + UP.y, z - RIGHT.z + UP.z).setUv(0, 0).setColor(c);
    }

    /** A ring of light on the ground that grows from 0 to radius with k. */
    public static void ring(WorldDraw w, Vec3 at, float radius, float k, int rgb) {
        if (w.solid() || k <= 0 || k >= 1) return;
        float far = radius * Ease.out(k), fade = Math.min(1, k * 8) * (1 - Ease.smooth(k)), wide = radius * (0.10F + 0.12F * k);
        circle(w, at, far, wide, rgb, 0.9F * fade);
        circle(w, at, far * 0.72F, wide * 0.6F, rgb, 0.4F * fade);
    }

    /** A level circle of light. */
    public static void circle(WorldDraw w, Vec3 at, float radius, float wide, int rgb, float alpha) {
        if (w.solid() || alpha <= 0.004F || lost(w, at)) return;
        float x = (float) (at.x - w.cam().x), y = (float) (at.y - w.cam().y) + 0.06F, z = (float) (at.z - w.cam().z), in = Math.max(0, radius - wide), out = radius + wide;
        int c = dim(rgb, alpha), n = 56;
        VertexConsumer vc = w.buffers().getBuffer(LIGHT);
        Matrix4f m = w.pose().last().pose();
        for (int i = 0; i < n; i++) {
            float a = i * Mth.TWO_PI / n, b = (i + 1) * Mth.TWO_PI / n;
            vc.addVertex(m, x + Mth.cos(a) * in, y, z + Mth.sin(a) * in).setUv(0.505F, 0.5F).setColor(c);
            vc.addVertex(m, x + Mth.cos(b) * in, y, z + Mth.sin(b) * in).setUv(0.505F, 0.5F).setColor(c);
            vc.addVertex(m, x + Mth.cos(b) * out, y, z + Mth.sin(b) * out).setUv(0.995F, 0.5F).setColor(c);
            vc.addVertex(m, x + Mth.cos(a) * out, y, z + Mth.sin(a) * out).setUv(0.995F, 0.5F).setColor(c);
        }
    }

    /** A piece of light with four corners, each as strong as wanted. For sunlight in a room, a wave over the land, a gleam on metal. */
    public static void sheet(WorldDraw w, int rgb, Vec3 a, float sa, Vec3 b, float sb, Vec3 c, float sc, Vec3 d, float sd) {
        if (w.solid() || sa + sb + sc + sd < 0.01F || Look.packed()) return;
        VertexConsumer vc = w.buffers().getBuffer(LIGHT);
        corner(w, vc, a, dim(rgb, sa)); corner(w, vc, b, dim(rgb, sb)); corner(w, vc, c, dim(rgb, sc)); corner(w, vc, d, dim(rgb, sd));
    }

    /** A soft round shadow on level ground. */
    public static void shadow(WorldDraw w, Vec3 at, float radius, float alpha) {
        if (w.solid() || alpha <= 0.01F) return;
        VertexConsumer vc = w.buffers().getBuffer(SHADE);
        Matrix4f m = w.pose().last().pose();
        for (int i = 0; i < 4; i++) {
            int a = i == 1 || i == 2 ? 1 : 0, b = i > 1 ? 1 : 0;
            vc.addVertex(m, (float) (at.x - w.cam().x) + radius * (a * 2 - 1), (float) (at.y - w.cam().y) + 0.03F, (float) (at.z - w.cam().z) + radius * (b * 2 - 1)).setUv(a * 0.5F, b).setColor(dim(0xFFFFFF, alpha));
        }
    }

    private static void corner(WorldDraw w, VertexConsumer vc, Vec3 p, int color) {
        vc.addVertex(w.pose().last().pose(), (float) (p.x - w.cam().x), (float) (p.y - w.cam().y), (float) (p.z - w.cam().z)).setUv(0.75F, 0.5F).setColor(color);
    }

    /** A beam from the sky. */
    public static void beam(WorldDraw w, Vec3 foot, float width, float height, int rgb, float alpha) {
        if (w.solid() || alpha <= 0.004F || lost(w, foot)) return;
        float x = (float) (foot.x - w.cam().x), y = (float) (foot.y - w.cam().y), z = (float) (foot.z - w.cam().z), flat = Math.max(0.01F, Mth.sqrt(x * x + z * z));
        float rx = -z / flat, rz = x / flat;
        VertexConsumer vc = w.buffers().getBuffer(LIGHT);
        Matrix4f m = w.pose().last().pose();
        // A wide pale one with a bright core. It fades out towards the sky.
        for (int layer = 0; layer < 2; layer++) {
            float half = width * (layer == 0 ? 1 : 0.38F), strength = alpha * (layer == 0 ? 0.42F : 0.5F);
            int tone = blend(rgb, 0xFFFFFF, layer == 0 ? 0.25F : 0.65F), n = 6;
            for (int i = 0; i < n; i++) {
                float a = i / (float) n, b = (i + 1) / (float) n;
                int low = dim(tone, strength * fall(a)), top = dim(tone, strength * fall(b));
                vc.addVertex(m, x - rx * half, y + a * height, z - rz * half).setUv(0.505F, 0.5F).setColor(low);
                vc.addVertex(m, x + rx * half, y + a * height, z + rz * half).setUv(0.995F, 0.5F).setColor(low);
                vc.addVertex(m, x + rx * half, y + b * height, z + rz * half).setUv(0.995F, 0.5F).setColor(top);
                vc.addVertex(m, x - rx * half, y + b * height, z - rz * half).setUv(0.505F, 0.5F).setColor(top);
            }
        }
        glow(w, foot.add(0, 0.15, 0), width * 2.2F, rgb, alpha * 0.5F);
        circle(w, foot, width * 0.8F, width * 0.5F, rgb, alpha * 0.4F);
    }

    private static float fall(float k) { return (1 - k) * (1 - k); }

    /** Light on the ground, the leaves or the water around a lamp at this place. The land is looked at once, in the constructor: make it in prepare(). */
    public static final class Pool {
        /** x, y and z of each lit block, relative to the middle. */
        private final List<float[]> cells = new ArrayList<>();
        private final Vec3 at;
        private final float radius;
        /** Sand and snow need much less light than grass before they are white. 0: dark ground, 1: white. */
        private float pale;

        public Pool(Stage stage, Vec3 at, float radius) {
            this.at = at;
            this.radius = radius;
            int r = Mth.ceil(radius);
            BlockPos mid = BlockPos.containing(at);
            for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
                double px = mid.getX() + x, pz = mid.getZ() + z;
                if (Math.hypot(px + 0.5 - at.x, pz + 0.5 - at.z) > radius) continue;
                double y = stage.top(px + 0.5, pz + 0.5);
                if (Math.abs(y - at.y) > radius) continue;
                BlockPos p = BlockPos.containing(px, y + 0.05, pz), under = p.below();
                BlockState s = stage.level.getBlockState(p), below = stage.level.getBlockState(under);
                // Water and the like end a little below the edge of their block.
                if (!below.getFluidState().isEmpty()) y = under.getY() + 0.89;
                else if (below.isAir()) continue;
                else if (!below.is(net.minecraft.tags.BlockTags.LEAVES)) y = under.getY() + Math.max(0, Math.min(1, below.getShape(stage.level, under).max(net.minecraft.core.Direction.Axis.Y)));
                // Thin snow lies on the ground without being ground.
                if (s.is(net.minecraft.world.level.block.Blocks.SNOW)) y = p.getY() + s.getShape(stage.level, p).max(net.minecraft.core.Direction.Axis.Y);
                cells.add(new float[]{(float) (px - at.x), (float) (y - at.y) + 0.012F, (float) (pz - at.z)});
                int rgb = (s.is(net.minecraft.world.level.block.Blocks.SNOW) ? s : below).getMapColor(stage.level, under).col;
                pale += ((rgb >> 16 & 255) + (rgb >> 8 & 255) + (rgb & 255)) / 765F;
            }
            pale /= Math.max(1, cells.size());
        }

        /** strength: 1 makes the middle twice as bright as it is, 3 eight times. Pale ground gets less. */
        public void draw(WorldDraw w, int rgb, float strength) {
            if (w.solid() || strength <= 0.01F) return;
            float x = (float) (at.x - w.cam().x), y = (float) (at.y - w.cam().y), z = (float) (at.z - w.cam().z);
            VertexConsumer vc = w.buffers().getBuffer(LAMP);
            Matrix4f m = w.pose().last().pose();
            for (float left = Math.min(strength, 5) * (1 - 0.6F * Ease.smooth(pale, 0.35F, 0.95F)); left > 0.01F; left--) {
                int c = dim(rgb, left);
                for (float[] p : cells) for (int i = 0; i < 4; i++) {
                    float px = p[0] + (i == 1 || i == 2 ? 1 : 0), pz = p[2] + (i > 1 ? 1 : 0);
                    vc.addVertex(m, x + px, y + p[1], z + pz).setUv(0.25F + 0.25F * Math.min(1, Mth.sqrt(px * px + p[1] * p[1] + pz * pz) / radius), 0.5F).setColor(c);
                }
            }
        }
    }

    // ---- one petal ----

    /** A petal is two halves with a fold between them, never a flat card. s: half its length; a, b, c: turned around y, then x, then z. */
    private static void petal(VertexConsumer vc, Matrix4f m, float x, float y, float z, float s, float a, float b, float c, int rgb, float alpha, float bright, int kind) {
        float ca = Mth.cos(a), sa = Mth.sin(a), cb = Mth.cos(b), sb = Mth.sin(b), cc = Mth.cos(c), sc = Mth.sin(c);
        float zx = sc * sb, zy = cc * sb;
        float ux = (cc * ca + zx * sa) * s, uy = sc * cb * s, uz = (zx * ca - cc * sa) * s;
        float vx = (zy * sa - sc * ca) * s, vy = cc * cb * s, vz = (zy * ca + sc * sa) * s;
        float nx = cb * sa, ny = -sb, nz = cb * ca, fold = 0.34F * s;
        // Lit from above; from behind the light shines through a little.
        float light = bright * (0.74F + 0.3F * Math.abs(nx * 0.35F + ny * 0.85F + nz * 0.3F));
        int col = Titles.argb(alpha, scale(rgb, light));
        float u = (kind & 1) * 0.5F, v = (kind >> 1) * 0.5F;
        for (int side = -1; side <= 1; side += 2) {
            float ex = x + ux * side + nx * fold, ey = y + uy * side + ny * fold, ez = z + uz * side + nz * fold, eu = u + 0.25F + 0.25F * side;
            vc.addVertex(m, x + vx, y + vy, z + vz).setUv(u + 0.25F, v).setColor(col);
            vc.addVertex(m, x - vx, y - vy, z - vz).setUv(u + 0.25F, v + 0.5F).setColor(col);
            vc.addVertex(m, ex - vx, ey - vy, ez - vz).setUv(eu, v + 0.5F).setColor(col);
            vc.addVertex(m, ex + vx, ey + vy, ez + vz).setUv(eu, v).setColor(col);
        }
    }

    /** Most have the wanted colour, some are paler, some pink, some gold. */
    private static int tint(int rgb, int i) {
        float k = Ease.noise(i, 31), l = Ease.noise(i, 32);
        return k < 0.5F ? blend(rgb, 0xFFFFFF, l * 0.25F) : k < 0.74F ? blend(rgb, PALE, 0.55F + 0.35F * l) : k < 0.9F ? blend(rgb, PINK, 0.6F + 0.3F * l) : blend(rgb, 0xFFCB55, 0.55F + 0.35F * l);
    }

    private static float wrap(double x, float size) { return (float) (x - Math.floor(x / size + 0.5) * size); }

    public static int blend(int a, int b, float k) {
        return Math.round(Mth.lerp(k, a >> 16 & 255, b >> 16 & 255)) << 16 | Math.round(Mth.lerp(k, a >> 8 & 255, b >> 8 & 255)) << 8 | Math.round(Mth.lerp(k, a & 255, b & 255));
    }

    private static int scale(int rgb, float k) {
        return Math.min(255, (int) ((rgb >> 16 & 255) * k)) << 16 | Math.min(255, (int) ((rgb >> 8 & 255) * k)) << 8 | Math.min(255, (int) ((rgb & 255) * k));
    }

    /** For light: the colour with the strength in it. */
    static int dim(int rgb, float alpha) { return 0xFF000000 | scale(rgb, Ease.clamp(alpha)); }
}
