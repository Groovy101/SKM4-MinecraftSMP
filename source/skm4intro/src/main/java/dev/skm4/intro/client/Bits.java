package dev.skm4.intro.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import dev.skm4.intro.SKM4Intro;
import java.io.IOException;
import java.io.InputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Small things that the scenes draw themselves: single blocks and items, dust, sparks, a slice of pizza. */
public final class Bits {
    private static final ResourceLocation PIZZA = SKM4Intro.id("textures/prop/pizza.png");
    /** Which pixels of the slice are there, one row of bits per line. */
    private static int[] slice;

    private Bits() {}

    /** The light at a place, for things drawn there. Looks a little higher when the place itself is inside the ground. */
    public static int light(WorldDraw w, Vec3 at) { return LevelRenderer.getLightColor(w.level(), BlockPos.containing(at.x, at.y + 0.6, at.z)); }

    /** One block. at: the middle of its underside. turn, tip: degrees around the upright axis and forward, around its middle. */
    public static void block(WorldDraw w, BlockState s, Vec3 at, float wide, float tall, float turn, float tip, int light) { block(w, s, at, wide, tall, turn, tip, light, -1); }

    public static void block(WorldDraw w, BlockState s, Vec3 at, float wide, float tall, float turn, float tip, int light, int tint) {
        if (!w.solid() || wide <= 0.01F || tall <= 0.01F) return;
        PoseStack p = w.pose();
        p.pushPose();
        p.translate(at.x - w.cam().x, at.y - w.cam().y + tall / 2, at.z - w.cam().z);
        if (turn != 0) p.mulPose(Axis.YP.rotationDegrees(turn));
        if (tip != 0) p.mulPose(Axis.XP.rotationDegrees(tip));
        p.scale(wide, tall, wide);
        p.translate(-0.5F, -0.5F, -0.5F);
        block(p, w.buffers(), s, light, tint);
        p.popPose();
    }

    public static void block(PoseStack p, MultiBufferSource buffers, BlockState s, int light, int tint) {
        var blocks = Minecraft.getInstance().getBlockRenderer();
        blocks.getModelRenderer().renderModel(p.last(), buffers.getBuffer(ItemBlockRenderTypes.getRenderType(s, false)), s, blocks.getBlockModel(s),
                (tint >> 16 & 255) / 255F, (tint >> 8 & 255) / 255F, (tint & 255) / 255F, light, OverlayTexture.NO_OVERLAY);
    }

    /** An item in the world, upright and flat like a card. at: its middle. */
    public static void item(WorldDraw w, ItemStack s, Vec3 at, float size, float yaw, float roll, float tip, int light) {
        if (!w.solid()) return;
        PoseStack p = w.pose();
        p.pushPose();
        p.translate(at.x - w.cam().x, at.y - w.cam().y, at.z - w.cam().z);
        p.mulPose(Axis.YP.rotationDegrees(-yaw));
        p.mulPose(Axis.XP.rotationDegrees(tip));
        p.mulPose(Axis.ZP.rotationDegrees(roll));
        p.scale(size, size, size);
        Minecraft.getInstance().getItemRenderer().renderStatic(s, ItemDisplayContext.NONE, light, OverlayTexture.NO_OVERLAY, p, w.buffers(), w.level(), 0);
        p.popPose();
    }

    // ---- light and dust: only in the second pass ----

    private static void puff(WorldDraw w, VertexConsumer v, Vec3 at, float size, float spin, int rgb, float alpha, int light) {
        Vec3 c = at.subtract(w.cam());
        var side = new org.joml.Vector3f(size, 0, 0).rotateZ(spin).rotate(w.camera().rotation());
        var up = new org.joml.Vector3f(0, size, 0).rotateZ(spin).rotate(w.camera().rotation());
        int color = Titles.argb(alpha, rgb);
        for (int i = 0; i < 4; i++) {
            float a = i == 0 || i == 3 ? -1 : 1, b = i < 2 ? -1 : 1;
            v.addVertex(w.pose().last(), (float) c.x + side.x * a + up.x * b, (float) c.y + side.y * a + up.y * b, (float) c.z + side.z * a + up.z * b)
                    .setColor(color).setUv(a > 0 ? 1 : 0, b > 0 ? 0 : 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(w.pose().last(), 0, 1, 0);
        }
    }

    /** Dust that is kicked out along the ground. k: 0 to 1. */
    public static void dust(WorldDraw w, Vec3 at, float radius, float k, int count, int seed, int rgb) {
        if (w.solid() || k <= 0 || k >= 1) return;
        float far = Ease.out(k), thin = 1 - Ease.smooth(k, 0.35F, 1);
        int light = light(w, at);
        for (int i = 0, all = count * 3 / 2; i < all; i++) {
            float n = Ease.noise(i, seed), m = Ease.noise(seed + 31, i), a = (i + n * 0.8F) / all * Mth.TWO_PI, r = radius * (0.25F + 0.75F * m) * far + 0.15F;
            Vec3 p = at.add(Mth.cos(a) * r, 0.08 + (0.1 + 0.6 * n * n) * far * radius * 0.45, Mth.sin(a) * r);
            VertexConsumer v = w.buffers().getBuffer(RenderType.entityTranslucent(ResourceLocation.withDefaultNamespace("textures/particle/generic_" + Mth.clamp((int) (7.5F - k * 6 - n * 1.5F), 0, 7) + ".png")));
            puff(w, v, p, (0.07F + 0.09F * m) * (0.7F + 0.6F * far) * Math.min(1.5F, 0.6F + radius * 0.3F), 0, rgb, thin * 0.8F, light);
        }
    }

    /** Smoke that rises in single puffs. t: seconds, it never ends. */
    public static void smoke(WorldDraw w, Vec3 at, float t, float height, int rgb) {
        if (w.solid()) return;
        int light = light(w, at.add(0, 1, 0));
        for (int i = 0; i < 6; i++) {
            float k = Mth.frac(t * 0.45F + i / 6F);
            int born = Mth.floor(t * 0.45F + i / 6F) * 6 + i;
            // Nothing has risen yet that was born before the start.
            if (t < k / 0.45F) continue;
            float n = Ease.noise(born, 5) - 0.5F;
            VertexConsumer v = w.buffers().getBuffer(RenderType.entityTranslucent(ResourceLocation.withDefaultNamespace("textures/particle/generic_" + (7 - (int) (k * 5)) + ".png")));
            puff(w, v, at.add(n * 0.5 * k + 0.35 * k * k, height * Ease.out(k) * 0.9, 0.25 * k * n), 0.16F + 0.2F * k, 0, rgb, 0.75F * Math.min(1, k * 8) * (1 - k), light);
        }
    }

    /** Sparks flying off something that was hit: short bright streaks that fall. dt: seconds since the hit. */
    public static void sparks(WorldDraw w, Vec3 at, float dt, float size, int count, int seed, int rgb) {
        if (w.solid() || dt < 0 || dt > 0.5F) return;
        VertexConsumer v = w.buffers().getBuffer(RenderType.lightning());
        var m = w.pose().last();
        Vec3 look = new Vec3(w.camera().getLookVector());
        for (int i = 0; i < count; i++) {
            float a = Ease.noise(i, seed) * Mth.TWO_PI, up = Ease.noise(seed, i) * 1.6F - 0.35F, speed = (2.2F + 3 * Ease.noise(i * 3, seed)) * size, life = 0.22F + 0.26F * Ease.noise(i, seed + 9);
            if (dt > life) continue;
            Vec3 dir = new Vec3(Mth.cos(a), up, Mth.sin(a)).normalize().scale(speed);
            double far = (1 - Math.exp(-5 * dt)) / 5, before = (1 - Math.exp(-5 * Math.max(0, dt - 0.045))) / 5;
            Vec3 p = at.add(dir.scale(far)).add(0, -4.5 * dt * dt, 0).subtract(w.cam()), q = at.add(dir.scale(before)).add(0, -4.5 * Math.pow(Math.max(0, dt - 0.045), 2), 0).subtract(w.cam());
            Vec3 side = p.subtract(q).cross(look).normalize().scale(0.022 * size * (1 - dt / life) + 0.006);
            int c = Titles.argb(1 - dt / life, rgb), tail = Titles.argb(0, rgb);
            v.addVertex(m, p.subtract(side).toVector3f()).setColor(c);
            v.addVertex(m, p.add(side).toVector3f()).setColor(c);
            v.addVertex(m, q.add(side).toVector3f()).setColor(tail);
            v.addVertex(m, q.subtract(side).toVector3f()).setColor(tail);
        }
        // A short flash in the middle.
        float flash = 1 - dt / 0.12F;
        if (flash > 0) for (int i = 0; i < 4; i++) {
            float a = i * Mth.HALF_PI + 0.4F + seed;
            var tip = new org.joml.Vector3f(Mth.cos(a), Mth.sin(a), 0).mul(0.55F * size * (0.5F + flash)).rotate(w.camera().rotation());
            var side = new org.joml.Vector3f(-Mth.sin(a), Mth.cos(a), 0).mul(0.09F * size * flash).rotate(w.camera().rotation());
            Vec3 c = at.subtract(w.cam());
            int bright = Titles.argb(flash, 0xFFFFFF), none = Titles.argb(0, rgb);
            v.addVertex(m, (float) c.x + side.x, (float) c.y + side.y, (float) c.z + side.z).setColor(bright);
            v.addVertex(m, (float) c.x + tip.x, (float) c.y + tip.y, (float) c.z + tip.z).setColor(none);
            v.addVertex(m, (float) c.x + tip.x, (float) c.y + tip.y, (float) c.z + tip.z).setColor(none);
            v.addVertex(m, (float) c.x - side.x, (float) c.y - side.y, (float) c.z - side.z).setColor(bright);
        }
    }

    // ---- the light of a film ----

    private static final RenderType SKY = RenderType.create("skm4intro_sky", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1 << 13, false, false, RenderType.CompositeState.builder()
            .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionColorShader)).setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
            .setCullState(RenderStateShard.NO_CULL).setWriteMaskState(RenderStateShard.COLOR_WRITE).createCompositeState(false));

    /** Lays colours over the sky, behind all land: low just over the horizon, mid a little above, high from halfway up. The game's own sky is pale there, and white in snow. */
    public static void sky(WorldDraw w, int low, int mid, int high, float alpha) {
        if (!w.solid() || alpha <= 0) return;
        VertexConsumer v = w.buffers().getBuffer(SKY);
        var m = w.pose().last();
        int chunks = Minecraft.getInstance().options.getEffectiveRenderDistance(), n = 24;
        float far = Math.min(Math.max(chunks * 35, 180), chunks * 60);
        float[] up = {-6, 3, 8, 14, 24, 40, 90};
        for (int j = 0; j < up.length - 1; j++) for (int i = 0; i < n; i++) for (int c = 0; c < 4; c++) {
            float e = up[c == 1 || c == 2 ? j + 1 : j], a = (c < 2 ? i : i + 1) * Mth.TWO_PI / n, flat = Mth.cos(e * Mth.DEG_TO_RAD) * far;
            v.addVertex(m, Mth.cos(a) * flat, Mth.sin(e * Mth.DEG_TO_RAD) * far, Mth.sin(a) * flat).setColor(Titles.argb(alpha, Fx.blend(Fx.blend(low, mid, Ease.span(e, 0, 14)), high, Ease.span(e, 14, 40))));
        }
    }

    /** The long shadow of somebody in a low sun. The game only has a round spot, and none at all on our own floors. sun: the way to it. */
    public static void shadow(WorldDraw w, Vec3 feet, Vec3 sun, float tall, float wide, float alpha) {
        if (w.solid() || alpha <= 0.01F || sun.y < 0.02) return;
        double flat = Math.sqrt(sun.x * sun.x + sun.z * sun.z), len = Math.min(tall * flat / sun.y, 4.6);
        Vec3 way = flat < 0.01 ? new Vec3(1, 0, 0) : new Vec3(-sun.x / flat, 0, -sun.z / flat), side = new Vec3(-way.z, 0, way.x).scale(wide), a = feet.add(way.scale(-0.45 * wide)).add(0, 0.03, 0).subtract(w.cam()), b = feet.add(way.scale(len + wide)).add(0, 0.03, 0).subtract(w.cam());
        VertexConsumer v = w.buffers().getBuffer(Fx.SHADE);
        var m = w.pose().last();
        // Shade is a little blue.
        int c = Fx.dim(0xFFF0D8, alpha);
        v.addVertex(m, a.subtract(side).toVector3f()).setUv(0, 0).setColor(c);
        v.addVertex(m, a.add(side).toVector3f()).setUv(0, 1).setColor(c);
        v.addVertex(m, b.add(side).toVector3f()).setUv(0.5F, 1).setColor(c);
        v.addVertex(m, b.subtract(side).toVector3f()).setUv(0.5F, 0).setColor(c);
    }

    /** Light from behind: a soft glow behind somebody, so that the outline stands out from what is there. */
    public static void rim(WorldDraw w, Vec3 feet, int rgb, float alpha) {
        Vec3 back = feet.subtract(w.cam()).multiply(1, 0, 1).normalize();
        Fx.glow(w, feet.add(back.scale(0.7)).add(0, 1.15, 0), 1.55F, rgb, alpha);
    }

    /** A star of light with four points. */
    public static void glint(WorldDraw w, Vec3 at, float size, int rgb, float alpha) {
        if (w.solid() || alpha <= 0.01F || size <= 0) return;
        Vec3 c = at.subtract(w.cam());
        int color = Fx.dim(rgb, alpha);
        VertexConsumer v = w.buffers().getBuffer(Fx.LIGHT);
        for (int i = 0; i < 2; i++) {
            var a = new org.joml.Vector3f(i == 0 ? size : size * 0.05F, 0, 0).rotate(w.camera().rotation());
            var b = new org.joml.Vector3f(0, i == 0 ? size * 0.05F : size, 0).rotate(w.camera().rotation());
            for (int k = 0; k < 4; k++) {
                float p = k == 0 || k == 3 ? -1 : 1, q = k < 2 ? -1 : 1;
                v.addVertex(w.pose().last(), (float) c.x + a.x * p + b.x * q, (float) c.y + a.y * p + b.y * q, (float) c.z + a.z * p + b.z * q).setUv(p > 0 ? 0.5F : 0, q > 0 ? 0 : 1).setColor(color);
            }
        }
        Fx.glow(w, at, size * 0.35F, rgb, alpha * 0.8F);
    }

    // ---- pizza ----

    /** In a hand, for Actor.carry. size 0 to 1: it pops up. The first is for an arm that points at the camera, the second for one that is raised, the third for one seen from the side. */
    public static Warp.Prop pizza(float size) { return pizza(size, 0, 0); }
    public static Warp.Prop pizzaUp(float size) { return pizza(size, 0, -90); }
    public static Warp.Prop pizzaSide(float size) { return pizza(size, -90, 0); }

    private static Warp.Prop pizza(float size, float turn, float tip) {
        return size <= 0.01F ? null : (p, buffers, light) -> {
            p.translate(0, 0.1F, -0.02F);
            p.mulPose(Axis.YP.rotationDegrees(turn));
            p.mulPose(Axis.XP.rotationDegrees(tip));
            p.mulPose(Axis.ZP.rotationDegrees(tip == 0 ? -12 : 12));
            p.scale(0.54F * size, 0.54F * size, 0.54F * size);
            p.translate(0, tip == 0 ? 0.3F : 0.42F, 0);
            pizza(p, buffers, light);
        };
    }

    /** Flying about. at: its middle, turned to face the yaw. */
    public static void pizza(WorldDraw w, Vec3 at, float size, float yaw, float roll, float tip) {
        if (!w.solid() || size <= 0.01F) return;
        PoseStack p = w.pose();
        p.pushPose();
        p.translate(at.x - w.cam().x, at.y - w.cam().y, at.z - w.cam().z);
        p.mulPose(Axis.YP.rotationDegrees(-yaw));
        p.mulPose(Axis.XP.rotationDegrees(tip));
        p.mulPose(Axis.ZP.rotationDegrees(roll));
        p.scale(size, size, size);
        pizza(p, w.buffers(), light(w, at));
        p.popPose();
    }

    /** One block tall, its middle at 0, a sixteenth thick like the game's own flat items: front, back, and an edge wherever a pixel has no neighbour. */
    private static void pizza(PoseStack p, MultiBufferSource buffers, int light) {
        if (slice == null) slice = pixels();
        VertexConsumer v = buffers.getBuffer(RenderType.entityCutoutNoCull(PIZZA));
        float d = 0.045F;
        quad(p, v, light, 0, 0, 1, new float[][] {{0, 16, d}, {16, 16, d}, {16, 0, d}, {0, 0, d}}, -1, 0);
        quad(p, v, light, 0, 0, -1, new float[][] {{16, 16, -d}, {0, 16, -d}, {0, 0, -d}, {16, 0, -d}}, -1, 0);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            if (!there(x, y)) continue;
            if (!there(x - 1, y)) quad(p, v, light, -1, 0, 0, new float[][] {{x, y, -d}, {x, y + 1, -d}, {x, y + 1, d}, {x, y, d}}, x, y);
            if (!there(x + 1, y)) quad(p, v, light, 1, 0, 0, new float[][] {{x + 1, y, d}, {x + 1, y + 1, d}, {x + 1, y + 1, -d}, {x + 1, y, -d}}, x, y);
            if (!there(x, y - 1)) quad(p, v, light, 0, 1, 0, new float[][] {{x, y, -d}, {x, y, d}, {x + 1, y, d}, {x + 1, y, -d}}, x, y);
            if (!there(x, y + 1)) quad(p, v, light, 0, -1, 0, new float[][] {{x, y + 1, d}, {x, y + 1, -d}, {x + 1, y + 1, -d}, {x + 1, y + 1, d}}, x, y);
        }
    }

    private static boolean there(int x, int y) { return x >= 0 && y >= 0 && x < 16 && y < 16 && (slice[y] >> x & 1) != 0; }

    /** Corners in pixels of the picture. px, py: take the colour of this one pixel, or -1 for the picture itself. */
    private static void quad(PoseStack p, VertexConsumer v, int light, float nx, float ny, float nz, float[][] at, int px, int py) {
        for (float[] a : at) v.addVertex(p.last(), a[0] / 16 - 0.5F, 0.5F - a[1] / 16, a[2]).setColor(-1)
                .setUv(px < 0 ? a[0] / 16 : (px + 0.5F) / 16, px < 0 ? a[1] / 16 : (py + 0.5F) / 16).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p.last(), nx, ny, nz);
    }

    private static int[] pixels() {
        int[] rows = new int[16];
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(PIZZA); NativeImage i = NativeImage.read(in)) {
            for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) if ((i.getPixelRGBA(x * i.getWidth() / 16, y * i.getHeight() / 16) >>> 24) > 100) rows[y] |= 1 << x;
        } catch (IOException e) {
            // Without its edges it is only a little flatter.
            SKM4Intro.LOG.warn("[SKM4 Intro] No pizza: {}", e.toString());
        }
        return rows;
    }
}
