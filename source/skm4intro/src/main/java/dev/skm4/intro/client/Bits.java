package dev.skm4.intro.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import dev.skm4.intro.SKM4Intro;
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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Small things that the scenes draw themselves: single blocks and items, dust, sparks, what people carry. */
public final class Bits {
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
        if (!w.solid() || alpha <= 0 || Look.packed()) return;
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

    // ---- what people carry ----

    private static final ResourceLocation CLOTH = SKM4Intro.id("textures/prop/cloth.png");

    /** A stick between two places. */
    public static void rod(WorldDraw w, Vec3 a, Vec3 b, float thick, BlockState s, int light) {
        double all = a.distanceTo(b);
        if (!w.solid() || all < 0.01) return;
        Vec3 d = b.subtract(a).normalize();
        var turn = new org.joml.Quaternionf().rotationTo(0, 1, 0, (float) d.x, (float) d.y, (float) d.z);
        int n = (int) Math.ceil(all);
        for (int i = 0; i < n; i++) {
            Vec3 at = a.lerp(b, i / (double) n).subtract(w.cam());
            PoseStack p = w.pose();
            p.pushPose();
            p.translate(at.x, at.y, at.z);
            p.mulPose(turn);
            p.scale(thick, (float) all / n, thick);
            p.translate(-0.5F, 0, -0.5F);
            block(p, w.buffers(), s, light, -1);
            p.popPose();
        }
    }

    /** Cloth that hangs from its upper edge, which is at the origin and runs along x. blow: how far the wind lifts it towards z, 0 to 1. cape: the smaller one without letters. */
    public static void cloth(PoseStack p, MultiBufferSource buffers, boolean cape, float wide, float tall, float t, float blow, int light) {
        VertexConsumer v = buffers.getBuffer(RenderType.entityCutoutNoCull(CLOTH));
        int n = 8;
        float u0 = cape ? 0.5F : 0, u1 = (cape ? 46 : 25) / 64F, v1 = cape ? 22 / 32F : 1;
        for (int i = 0; i < n; i++) for (int j = 0; j < 4; j++) for (int c = 0; c < 4; c++) {
            float k = (i + (c == 1 || c == 2 ? 1 : 0)) / (float) n, x = (j + (c > 1 ? 1 : 0)) / 4F, wave = Mth.sin(t * 5.2F - k * 5 + x * 1.3F), slope = Mth.cos(t * 5.2F - k * 5 + x * 1.3F);
            // Its own weight pulls it down, so it is lifted most at the lower end.
            float out = tall * (blow * k * k * 0.75F + 0.07F * k * wave), down = tall * k * (1 - 0.22F * blow * k);
            int shade = (int) (222 + 30 * slope * k);
            v.addVertex(p.last(), (x - 0.5F) * wide + 0.05F * tall * k * Mth.sin(t * 3.1F - k * 3), -down, out).setColor(shade, shade, shade, 255).setUv(Mth.lerp(x, u0, u1), v1 * k)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p.last(), 0, 1, 0);
        }
    }

    /** One part of what is on somebody's back, in sixteenths of a block: x from the middle to the left, y down from the shoulders, z away from the back; then how big it is. */
    public record Box(BlockState s, float x, float y, float z, float wide, float tall, float deep) {
        public Box(Block b, float x, float y, float z, float wide, float tall, float deep) { this(b.defaultBlockState(), x, y, z, wide, tall, deep); }
    }

    /** For Actor.back. */
    public static Warp.Prop pack(Box... all) {
        var parts = new java.util.ArrayList<>(java.util.List.of(all));
        // The straps in front.
        for (int i = -1; i <= 1; i += 2) parts.add(new Box(Blocks.BROWN_TERRACOTTA, i * 2.7F, -0.1F, -4.5F, 1.2F, 7.5F, 0.3F));
        return (p, buffers, light) -> {
            for (Box b : parts) {
                p.pushPose();
                p.translate((b.x - b.wide / 2) / 16, b.y / 16, (2.1F + b.z) / 16);
                p.scale(b.wide / 16, b.tall / 16, b.deep / 16);
                block(p, buffers, b.s, light, -1);
                p.popPose();
            }
        };
    }

    /** For Actor.back too: hangs from the shoulders. */
    public static Warp.Prop cape(float t, float blow) {
        return (p, buffers, light) -> {
            p.translate(0, 0.02F, 0.15F);
            // The model stands on its head, the cloth does not.
            p.scale(1, -1, 1);
            cloth(p, buffers, true, 0.66F, 1.12F, t, blow, light);
        };
    }
}
