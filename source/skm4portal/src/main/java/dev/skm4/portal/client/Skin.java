package dev.skm4.portal.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.skm4.portal.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** The surface of a portal as if it was rubber: it is stretched by whoever presses against it, and trembles afterwards. And the tear in the sky, where there is no portal. */
final class Skin {
    private static final int FINE = 8;
    private static final float WIDE = 1.0F;

    private Skin() {}

    static void draw(Show s, Pose p, Vec3 cam, MultiBufferSource.BufferSource buffers) {
        if (s.theme.falls()) tear(s, p, cam, buffers);
        else if (s.theme != Theme.DEEP && !s.site.block().isAir()) rubber(s, p, cam, buffers);
        shine(s, p, cam, buffers);
    }

    // ---- rubber ----

    /** What presses from behind: across, up and how far out. */
    private static float[][] knobs(Show s, Pose p) {
        Vec3 across = across(s);
        float[][] k = new float[3][];
        Vec3[] at = {s.spot(p, 0, 0, -4, -3), s.spot(p, 2, -1, 9, 0), s.spot(p, 3, 1, 9, 0)};
        for (int i = 0; i < 3; i++) {
            Vec3 d = at[i].subtract(s.site.gate());
            k[i] = new float[] {(float) d.dot(across), (float) d.y, (float) d.dot(s.out) + (i == 0 ? 0.16F : 0.1F), i == 0 ? 0.34F : 0.2F};
        }
        return k;
    }

    private static Vec3 across(Show s) { return new Vec3(s.out.z, 0, -s.out.x); }

    private static void rubber(Show s, Pose p, Vec3 cam, MultiBufferSource.BufferSource buffers) {
        float bulge = p.get(Pose.Ch.BULGE), t = s.t, since = t - s.act.free;
        boolean pressed = s.theme == Theme.NETHER && !s.brief && t < 0.98F;
        // The last moment when something went through it, for the trembling after that.
        float hit = s.brief ? Act.BRIEF_OUT : switch (s.theme) { case NETHER -> 1.0F; case OTHER -> 1.36F; case CAVARYN -> 2.05F; case THORAXIS -> 0.45F; default -> 0.5F; };
        float ring = t > hit ? (float) Math.exp(-(t - hit) * 4.5F) * 0.14F : 0;
        if (bulge < 0.01F && ring < 0.004F && !pressed || since > 1.5F) return;
        float[][] knobs = knobs(s, p);
        float mx = 0, my = pressed ? knobs[0][1] : s.theme == Theme.CAVARYN && !s.brief ? (float) (s.spot(p, 1, 0, 11, 0).y - s.site.gate().y) : 0.95F;
        int cols = (int) (WIDE * 2 * FINE), rows = Math.round(Math.min(s.site.tall(), 2.75F) * FINE);
        float[][] h = new float[cols + 1][rows + 1];
        for (int i = 0; i <= cols; i++) for (int j = 0; j <= rows; j++) {
            float x = -WIDE + (float) i / FINE, y = (float) j / FINE;
            float edge = Math.min(1, Math.min(Math.min(i, cols - i), Math.min(j, rows - j)) / 4F);
            float v = 0;
            if (pressed) {
                for (float[] k : knobs) {
                    float d = Mth.sqrt(sq(x - k[0]) + sq(y - k[1]));
                    // Flat on top, where the face or the hand is, and steep around it.
                    v = Math.max(v, Math.max(0, k[2]) / (1 + (float) Math.pow(d / (k[3] + 0.12F), 4)));
                }
                v = v * 0.86F + 0.14F * bulge * (float) Math.exp(-(sq(x) + sq(y - my)) * 2.2F);
            } else v = bulge * 0.62F * (float) Math.exp(-(sq(x - mx) + sq(y - my)) * 4.5F);
            float d = Mth.sqrt(sq(x - mx) + sq(y - my));
            v += ring * (float) Math.cos(d * 9 - (t - hit) * 24) * Math.max(0, 1 - d * 0.6F);
            h[i][j] = v * edge * edge * (3 - 2 * edge);
        }
        TextureAtlasSprite sprite = Minecraft.getInstance().getBlockRenderer().getBlockModelShaper().getParticleIcon(s.site.block());
        RenderType type = RenderType.entityTranslucent(InventoryMenu.BLOCK_ATLAS);
        VertexConsumer vc = buffers.getBuffer(type);
        Vec3 across = across(s), base = s.site.gate().add(s.out.scale(0.13)).subtract(cam);
        double a0 = s.site.gate().dot(across), y0 = s.site.gate().y;
        PoseStack.Pose none = new PoseStack().last();
        for (int i = 0; i < cols; i++) for (int j = 0; j < rows; j++) {
            float most = Math.max(Math.max(Math.abs(h[i][j]), Math.abs(h[i + 1][j])), Math.max(Math.abs(h[i][j + 1]), Math.abs(h[i + 1][j + 1])));
            if (most < 0.004F) continue;
            float cx = -WIDE + (i + 0.5F) / FINE, cy = (j + 0.5F) / FINE;
            double tu = Math.floor(a0 + cx), tv = Math.floor(y0 + cy + 1.0e-4);
            for (int k = 0; k < 4; k++) {
                int ii = i + (k == 1 || k == 2 ? 1 : 0), jj = j + (k >= 2 ? 1 : 0);
                float x = -WIDE + (float) ii / FINE, y = (float) jj / FINE, out = h[ii][jj];
                float sx = h[Math.min(cols, ii + 1)][jj] - h[Math.max(0, ii - 1)][jj], sy = h[ii][Math.min(rows, jj + 1)] - h[ii][Math.max(0, jj - 1)];
                Vector3f n = new Vector3f(across.scale(-sx * FINE / 2).add(s.out).add(0, -sy * FINE / 2, 0).toVector3f()).normalize();
                Vec3 at = base.add(across.scale(x)).add(s.out.scale(out)).add(0, y, 0);
                float u = Mth.clamp((float) (a0 + x - tu), 0, 1), v = Mth.clamp((float) (1 - (y0 + y - tv)), 0, 1);
                // Stretched thin, it lets more light through on the slopes and shines on the tip.
                int light = 200 + (int) Math.min(55, Math.max(0, out) * 90);
                float fade = Math.min(1, Math.abs(out) * 9);
                vc.addVertex(none, (float) at.x, (float) at.y, (float) at.z).setColor(light, light, light, (int) (245 * fade)).setUv(sprite.getU(u), sprite.getV(v))
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(none, n.x, n.y, n.z);
            }
        }
        buffers.endBatch(type);
    }

    private static float sq(float x) { return x * x; }

    // ---- tear ----

    private static void tear(Show s, Pose p, Vec3 cam, MultiBufferSource.BufferSource buffers) {
        float open = p.get(Pose.Ch.BULGE);
        if (open < 0.01F) return;
        Vec3 mid = s.site.land().add(0, s.site.tall() + 0.01, 0).subtract(cam);
        final int n = 20;
        float[][] rim = new float[n][];
        for (int i = 0; i < n; i++) {
            double a = i * 2 * Math.PI / n;
            // Ragged, and never quite at rest.
            float r = open * (0.82F + (i % 2 == 0 ? 0.09F : -0.06F) + 0.05F * Mth.sin(i * 2.4F + s.t * 5));
            rim[i] = new float[] {(float) Math.cos(a) * r, (float) Math.sin(a) * r};
        }
        RenderType type = Glow.shaders() ? RenderType.entityTranslucentEmissive(net.minecraft.resources.ResourceLocation.withDefaultNamespace("textures/entity/end_portal.png")) : RenderType.endPortal();
        VertexConsumer vc = buffers.getBuffer(type);
        PoseStack.Pose none = new PoseStack().last();
        for (int side = 0; side < 2; side++) for (int i = 0; i < n; i++) {
            float[] a = rim[side == 0 ? i : (i + 1) % n], b = rim[side == 0 ? (i + 1) % n : i];
            float[][] q = {{0, 0}, a, b, {0, 0}};
            for (float[] c : q) {
                vc.addVertex((float) mid.x + c[0], (float) mid.y, (float) mid.z + c[1]);
                if (Glow.shaders()) vc.setColor(90, 200, 190, 255).setUv(c[0] * 0.5F + 0.5F + s.t * 0.02F, c[1] * 0.5F + 0.5F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(none, 0, -1, 0);
            }
        }
        buffers.endBatch(type);
        VertexConsumer g = buffers.getBuffer(Glow.TYPE);
        for (float[] c : rim) Glow.add(g, mid.add(c[0], 0, c[1]), 0.2F * open + 0.05F, 0xB060FF, 0.75F * open);
        Glow.add(g, mid, 1.5F * open, 0x7A3FD0, 0.35F * open);
        buffers.endBatch(Glow.TYPE);
    }

    /** A flash where the figure breaks through. */
    private static void shine(Show s, Pose p, Vec3 cam, MultiBufferSource.BufferSource buffers) {
        float at = s.brief && !s.theme.falls() ? Act.BRIEF_OUT : switch (s.theme) { case NETHER -> 1.0F; case CAVARYN -> 2.05F; case DEEP -> 0.97F; case OTHER -> 1.36F; default -> -9; };
        float k = s.t - at;
        if (k < 0 || k > 0.45F) return;
        int rgb = switch (s.theme) { case DEEP -> 0x9FE8FF; case CAVARYN -> 0xFFC070; default -> 0xC070FF; };
        VertexConsumer g = buffers.getBuffer(Glow.TYPE);
        float a = (1 - k / 0.45F) * (1 - k / 0.45F);
        Glow.add(g, s.site.gate().add(0, 1.1, 0).add(s.out.scale(0.3)).subtract(cam), 0.9F + 2.2F * k, rgb, 0.7F * a);
        buffers.endBatch(Glow.TYPE);
    }
}
