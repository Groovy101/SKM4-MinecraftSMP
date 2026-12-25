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

    /** Fire that streams from a mouth to something that holds it off, and goes round that on all sides. t: seconds, on and off: when the breath begins and ends. */
    public static void fire(WorldDraw w, Vec3 from, Vec3 to, float t, float on, float off, float strong) {
        if (w.solid()) return;
        final float fly = 0.34F, life = 0.78F;
        final int all = 150, kinds = 6;
        Vec3 way = to.subtract(from).normalize(), side = new Vec3(-way.z, 0, way.x).normalize(), up = side.cross(way).normalize();
        // One texture after the other, so that each needs to be bound only once.
        for (int kind = 0; kind < kinds; kind++) {
            w.flush();
            VertexConsumer v = w.buffers().getBuffer(RenderType.entityTranslucent(ResourceLocation.withDefaultNamespace("textures/particle/" + (kind == 0 ? "flame" : "generic_" + (kind + 2)) + ".png")));
            for (int i = kind; i < all; i += kinds) {
                float turn = t / life + i / (float) all, age = Mth.frac(turn) * life, born = t - age;
                if (born < on || born > off) continue;
                int seed = Mth.floor(turn) * 7 + i;
                float a = Ease.noise(seed, 3) * Mth.TWO_PI, n = Ease.noise(seed, 5), r = Ease.noise(seed, 9);
                if (age < fly) {
                    float k = age / fly, wide = (0.05F + 0.3F * k) * n * strong;
                    Vec3 p = from.lerp(to, k).add(side.scale(Mth.cos(a) * wide)).add(up.scale(Mth.sin(a) * wide));
                    puff(w, v, p, (0.10F + 0.2F * k) * (0.7F + 0.6F * r) * strong, 0, Fx.blend(0xFFF6B8, 0xFFB431, k), 0.95F, 0xF000F0);
                } else {
                    float k = (age - fly) / (life - fly), out = (0.25F + (0.7F + 0.8F * n) * Ease.out(k)) * strong;
                    // Along the shield and past it, more upwards than into the ground.
                    Vec3 p = to.subtract(way.scale(0.12)).add(side.scale(Mth.cos(a) * out)).add(0, Math.abs(Mth.sin(a)) * out * (Mth.sin(a) < 0 ? -0.55 : 0.85) + 0.35 * k * k, 0).add(way.scale(0.55 * k * k * strong));
                    puff(w, v, p, (0.27F - 0.13F * k) * (0.7F + 0.6F * r) * strong, 0, k < 0.45F ? Fx.blend(0xFFA526, 0xF0490F, k / 0.45F) : Fx.blend(0xF0490F, 0x4A3631, (k - 0.45F) / 0.55F), 0.85F * (1 - k) * (1 - 0.4F * k), 0xF000F0);
                }
            }
        }
    }

    /** Fire that rushes at somebody, is split by the shield there and goes on past both sides. t: seconds since it began. close: 0 to 1, the gap behind the shield fills. */
    public static void blast(WorldDraw w, Vec3 from, Vec3 shield, float t, float strong, float close) {
        if (w.solid() || t <= 0) return;
        final float life = 0.8F;
        final int all = 560, kinds = 7, lights = 110;
        double gap = shield.distanceTo(from), ground = shield.y - 0.95;
        Vec3 way = shield.subtract(from).normalize(), side = new Vec3(-way.z, 0, way.x).normalize(), up = side.cross(way).normalize(), behind = shield.subtract(w.cam());
        Vec3[] them = {behind.add(way.scale(0.8)), behind.add(way.scale(2)), behind.add(way.scale(3.2))};
        // First its light, then the flames themselves, each kind of them in one go. They hide what comes after them, so nothing may mix up this order.
        for (int kind = -1; kind < kinds; kind++) {
            w.flush();
            VertexConsumer v = kind < 0 ? null : w.buffers().getBuffer(RenderType.entityTranslucent(ResourceLocation.withDefaultNamespace("textures/particle/" + (kind < 2 ? "flame" : "generic_" + (kind + 1)) + ".png")));
            for (int i = Math.max(kind, 0); i < (kind < 0 ? lights : all); i += kind < 0 ? 1 : kinds) {
                float turn = t / life + i / (float) (kind < 0 ? lights : all), k = Mth.frac(turn);
                if (k * life > t) continue;
                int seed = Mth.floor(turn) * 7 + i + (kind < 0 ? 5000 : 0);
                float a = Ease.noise(seed, 3) * Mth.TWO_PI, n = Ease.noise(seed, 5), r = Ease.noise(seed, 9), d = (float) (gap + 7) * (float) Math.pow(k, 0.85), past = (float) (d - gap);
                float hole = Ease.smooth(past, -0.7F, 0.35F) * (1.3F - 1.1F * close) * (1 - 0.25F * Ease.smooth(past, 2, 7)), out = (0.1F + 0.15F * d) * Mth.sqrt(n) * strong;
                out = Mth.sqrt(out * out + hole * hole);
                Vec3 p = from.add(way.scale(d)).add(side.scale(Mth.cos(a) * out * 1.15)).add(up.scale(Mth.sin(a) * out));
                float size = (0.05F + 0.028F * d) * (0.5F + 1.1F * r) * strong;
                if (p.y < ground + size) p = new Vec3(p.x, ground + size + 0.3 * r * Math.max(0, past) * 0.3, p.z);
                // Right before the lens it would hide everything else.
                float near = (float) p.distanceTo(w.cam()), seen = Mth.lerp(close, Ease.smooth(near, 1.2F, 4), 1) * (1 - Ease.smooth(k, 0.8F, 1));
                // And one wants to see those who hold it off.
                float over = 0;
                for (Vec3 one : them) if (near < one.length() + 0.3) over = Math.max(over, Ease.smooth((float) p.subtract(w.cam()).normalize().dot(one.normalize()), 0.97F, 0.991F));
                seen *= 1 - 0.88F * (1 - close) * over;
                if (kind < 0) {
                    Fx.glow(w, p, size * 5, Fx.blend(0xFF9A30, 0xD03006, k), 0.3F * seen);
                    continue;
                }
                // Pale at its heart, red at its edge, in the end only soot.
                float hot = Ease.clamp(k * 0.75F + n * 0.4F + (r - 0.5F) * 0.3F);
                int rgb = hot < 0.35F ? Fx.blend(0xFFF9D0, 0xFFC040, hot / 0.35F) : hot < 0.7F ? Fx.blend(0xFFC040, 0xF25A12, (hot - 0.35F) / 0.35F) : Fx.blend(0xF25A12, 0x5A1C10, (hot - 0.7F) / 0.3F);
                puff(w, v, p, size * (kind < 2 ? 1.5F : 1), 0, kind < 2 ? Fx.blend(rgb, 0xFFFFFF, 0.35F) : rgb, 0.9F * seen, 0xF000F0);
            }
        }
        w.flush();
    }

    /** Dust and embers from all around that are drawn into a mouth, more from this side. t: seconds since it began, strong: 0 to 1. */
    public static void inhale(WorldDraw w, Vec3 mouth, Vec3 before, float t, float strong) {
        if (w.solid() || strong <= 0) return;
        final float life = 0.8F;
        VertexConsumer v = w.buffers().getBuffer(RenderType.entityTranslucent(ResourceLocation.withDefaultNamespace("textures/particle/generic_3.png")));
        for (int pass = 0; pass < 2; pass++) for (int i = pass; i < 120; i += 2) {
            float turn = t / life + i / 120F, k = Mth.frac(turn);
            if (k * life > t) continue;
            int seed = Mth.floor(turn) * 11 + i;
            float a = Ease.noise(seed, 3) * Mth.TWO_PI, n = Ease.noise(seed, 5), r = Ease.noise(seed, 9), pull = k * k;
            Vec3 start = before.add(Mth.cos(a) * (1 + 3.5 * n), 0.1 + 1.6 * r * r, Mth.sin(a) * (1 + 3.5 * n));
            float swirl = (1 - pull) * k * 1.6F;
            Vec3 p = start.lerp(mouth, pull).add(Mth.cos(a + k * 7) * swirl * 0.5, 0.5 * Moves.arc(k), Mth.sin(a + k * 7) * swirl * 0.5);
            float seen = strong * Math.min(1, k * 5);
            if (pass == 0) puff(w, v, p, 0.05F + 0.05F * r, a, 0xD8CDB8, 0.8F * seen, 0xF000A0); else Fx.glow(w, p, 0.09F + 0.08F * r, 0xFFA030, 0.9F * seen);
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

    /** A pole with a crossbar and the cloth of the school. hand: where it is held, yaw: where the one who holds it looks. */
    public static void banner(WorldDraw w, Vec3 hand, float yaw, float t, float blow, int light) {
        Vec3 f = Vec3.directionFromRotation(0, yaw), foot = hand.add(0, -0.55, 0), top = hand.add(f.scale(0.04)).add(0, 2.55, 0), across = new Vec3(-f.z, 0, f.x).scale(0.72);
        BlockState wood = Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState();
        rod(w, foot, top, 0.08F, wood, light);
        rod(w, top.add(0, -0.12, 0).subtract(across), top.add(0, -0.12, 0).add(across), 0.07F, wood, light);
        rod(w, top, top.add(0, 0.14, 0), 0.14F, Blocks.GOLD_BLOCK.defaultBlockState(), light);
        if (!w.solid()) return;
        Vec3 c = top.add(f.scale(0.06)).add(0, -0.12, 0).subtract(w.cam());
        PoseStack p = w.pose();
        p.pushPose();
        p.translate(c.x, c.y, c.z);
        p.mulPose(com.mojang.math.Axis.YP.rotationDegrees(-yaw));
        cloth(p, w.buffers(), false, 1.3F, 1.66F, t, blow, light);
        p.popPose();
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
