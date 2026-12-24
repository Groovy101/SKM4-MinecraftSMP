package dev.skm4.intro.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** The place above the clouds where the dream stands: how high, the sea of clouds under it, the sun and its rays. */
public final class Heaven {
    /** How far the haze of this place reaches, in blocks. */
    public static final float NEAR = 170, FAR = 620;
    private static final float PUFF = 6;

    private Heaven() {}

    /**
     * Above every hill around the spawn, below the upper end of the world. Always above the game's own clouds (192), or they would hide the sun.
     * Not higher than it has to be, because the game doesn't draw land that is further down than its render distance.
     */
    public static float height(Stage stage) {
        float top = (float) stage.heart.y;
        for (int x = -112; x <= 112; x += 7) for (int z = -112; z <= 112; z += 7) top = Math.max(top, stage.top(stage.heart.x + x, stage.heart.z + z));
        return Mth.clamp(Math.round(top + 50), 222, 272);
    }

    /** So high up the land can't be seen, so there are hardly any holes in the clouds. */
    public static boolean shut(Vec3 middle) { return middle.y > 230; }

    /** The direction to the sun at this time of day (in ticks). It rises exactly in the east, at +x. */
    public static Vec3 sun(float ticks) {
        double d = Mth.frac(ticks / 24000.0 - 0.25), a = (d * 2 + 0.5 - Math.cos(d * Math.PI) / 2) / 3 * Math.PI * 2;
        return new Vec3(-Math.sin(a), Math.cos(a), 0);
    }

    /** Big soft steps of cloud as far as the eye reaches, with holes through which the land can be seen. (0,0,0) is under the middle of the island. */
    static Build clouds(boolean shut) {
        var p = new Build.Plan().sun(new Vec3(0.85, 0.42, 0.3)).lift(0.6F);
        int far = 80, seed = 3;
        for (int x = -far; x <= far; x++) for (int z = -far; z <= far; z++) {
            float r = Mth.sqrt(x * x + z * z);
            if (r > far) continue;
            // Thin close by, a closed sea further out: that also hides where the loaded land ends.
            float n = puff(x / 7F, z / 7F, seed) * 0.65F + puff(x / 2.7F, z / 2.7F, seed + 40) * 0.35F, need = 0.66F - 0.4F * Ease.span(r, 10, 40) - (shut ? 0.22F : 0);
            if (n < need) continue;
            int high = 1 + (int) ((n - need) * 7 + Ease.span(r, 34, 80) * 4 * puff(x / 9F, z / 9F, seed + 80));
            // Towers at the horizon, but not in front of the sun.
            float tower = puff(x / 10F, z / 10F, seed + 120) * 0.85F + puff(x / 3.5F, z / 3.5F, seed + 160) * 0.15F - 0.45F;
            high += (int) (Mth.sqrt(Math.max(0, tower)) * 19 * Ease.window(r, 32, 42, 58, 72) * Ease.smooth(Math.abs(z) / Math.max(1F, x > 0 ? x : 1), 0.12F, 0.45F));
            for (int y = 0; y < high; y++) p.set(x, y - (n - need > 0.12F ? 1 : 0), z, Blocks.WHITE_CONCRETE.defaultBlockState());
        }
        return p.done().haze(150, 470);
    }

    /** The clouds lie this far below the island and move on slowly. */
    public static void draw(WorldDraw w, Build clouds, Vec3 middle, float t) { clouds.draw(w, middle.add(t * 0.7 - 4, -52, t * 0.25 - 4), 0, PUFF, 1, 0, (p, i, n, k) -> Vec3.ZERO); }

    /** Haze below the horizon and the colours of the morning above it, behind everything else. Without it the game shows a black floor there when the player's
     *  body is standing low. above: 0 leaves the sky as it is. */
    public static void depths(WorldDraw w, float above) {
        if (!w.solid() || Look.packed()) return;
        float far = Minecraft.getInstance().gameRenderer.getDepthFar() * 0.9F;
        float[] rise = {0.52F, 0.2F, 0.05F, -0.05F, -0.4F, -1}, alpha = {0, 0.42F, 1, 1, 1, 1}, fog = RenderSystem.getShaderFogColor();
        var pose = w.pose().last().pose();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        try {
            var b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            for (int i = 0; i < 32; i++) for (int j = 0; j < 5; j++) for (int c = 0; c < 4; c++) {
                int row = c == 0 || c == 3 ? j : j + 1;
                float a = (i + (c >= 2 ? 1 : 0)) * Mth.TWO_PI / 32, flat = Mth.sqrt(1 - rise[row] * rise[row]) * far;
                b.addVertex(pose, Mth.cos(a) * flat, rise[row] * far, Mth.sin(a) * flat)
                        // Rosier towards the sun, and only as far up as there is a sunrise.
                        .setColor(argb(row < 2 ? alpha[row] * above : row == 2 ? Math.max(above, 0.6F) : 1, warm(fog, above * (0.68F + (row < 4 ? 0.3F * Mth.cos(a) : 0)))));
            }
            BufferUploader.drawWithShader(b.buildOrThrow());
        } finally {
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.disableBlend();
        }
    }

    /** Thin mist between the clouds: the land far below only shimmers through, and where it ends one doesn't see it end. */
    public static void mist(WorldDraw w, Vec3 middle) {
        if (w.solid() || Look.packed()) return;
        float[] c = warm(RenderSystem.getShaderFogColor(), 0.68F);
        var pose = w.pose().last().pose();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        try {
            var b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            float x = (float) (middle.x - w.cam().x), z = (float) (middle.z - w.cam().z), far = 420;
            for (int i = 0; i < 4; i++) {
                float y = (float) (middle.y - 62 + i * 5 - w.cam().y);
                int color = argb(0.17F, c);
                b.addVertex(pose, x - far, y, z - far).setColor(color);
                b.addVertex(pose, x - far, y, z + far).setColor(color);
                b.addVertex(pose, x + far, y, z + far).setColor(color);
                b.addVertex(pose, x + far, y, z - far).setColor(color);
            }
            BufferUploader.drawWithShader(b.buildOrThrow());
        } finally {
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.disableBlend();
        }
    }

    private static int argb(float alpha, float[] c) { return Titles.argb(alpha, (int) (c[0] * 255) << 16 | (int) (c[1] * 255) << 8 | (int) (c[2] * 255)); }

    /** The haze of the morning: the game's own colour with rose and gold in it. */
    static float[] warm(float[] fog, float k) { return new float[] {Mth.lerp(k, fog[0], 0.93F), Mth.lerp(k, fog[1], 0.65F), Mth.lerp(k, fog[2], 0.53F)}; }

    private static float puff(float x, float z, int seed) {
        int a = Mth.floor(x), b = Mth.floor(z);
        float u = Ease.smooth(x - a), v = Ease.smooth(z - b);
        return Mth.lerp(v, Mth.lerp(u, Ease.noise(a + seed, b), Ease.noise(a + 1 + seed, b)), Mth.lerp(u, Ease.noise(a + seed, b + 1), Ease.noise(a + 1 + seed, b + 1)));
    }

    /**
     * Light around the sun: a glow and slowly turning rays. It lies this far away from the camera, so whatever is closer stands dark in front of it
     * and cuts the rays. size: blocks at that distance.
     */
    public static void burst(WorldDraw w, Vec3 to, float away, float size, float t, int rgb, float strength) {
        if (w.solid() || strength < 0.01F || Look.packed()) return;
        Vec3 c = to.normalize().scale(away), side = c.cross(new Vec3(0, 1, 0)).normalize(), up = side.cross(c).normalize();
        var pose = w.pose().last().pose();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        try {
            var b = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
            int n = 48;
            float[] at = {0, 0.05F, 0.13F, 0.28F, 0.55F, 1}, light = {0.95F, 0.72F, 0.36F, 0.15F, 0.05F, 0};
            for (int i = 0; i < n; i++) for (int j = 0; j < 5; j++) {
                float a0 = i * Mth.TWO_PI / n, a1 = (i + 1) * Mth.TWO_PI / n;
                int in = Titles.argb(light[j] * strength, rgb), out = Titles.argb(light[j + 1] * strength, rgb);
                point(b, pose, c, side, up, a0, at[j] * size, in); point(b, pose, c, side, up, a0, at[j + 1] * size, out); point(b, pose, c, side, up, a1, at[j + 1] * size, out);
                point(b, pose, c, side, up, a0, at[j] * size, in); point(b, pose, c, side, up, a1, at[j + 1] * size, out); point(b, pose, c, side, up, a1, at[j] * size, in);
            }
            int rays = 22;
            for (int i = 0; i < rays; i++) {
                float a = i * Mth.TWO_PI / rays + (Ease.noise(i, 71) - 0.5F) * 0.2F + t * 0.035F * (i % 2 == 0 ? 1 : -0.6F), wide = 0.035F + 0.06F * Ease.noise(i, 72);
                float s = strength * (0.10F + 0.13F * Ease.noise(i, 73)) * (0.75F + 0.25F * Mth.sin(t * 0.9F + i * 2.1F)), reach = size * (0.9F + 0.9F * Ease.noise(i, 74));
                // Soft at both edges: two halves that are brightest where they meet.
                for (int h = -1; h <= 1; h += 2) {
                    point(b, pose, c, side, up, a, 0, Titles.argb(s, rgb));
                    point(b, pose, c, side, up, a, reach, Titles.argb(0, rgb));
                    point(b, pose, c, side, up, a + wide * h * 1.5F, reach * 0.8F, Titles.argb(0, rgb));
                }
            }
            MeshData mesh = b.build();
            if (mesh != null) BufferUploader.drawWithShader(mesh);
        } finally {
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
        }
    }

    private static void point(com.mojang.blaze3d.vertex.BufferBuilder b, org.joml.Matrix4f pose, Vec3 c, Vec3 side, Vec3 up, float a, float r, int color) {
        float x = Mth.cos(a) * r, y = Mth.sin(a) * r;
        b.addVertex(pose, (float) (c.x + side.x * x + up.x * y), (float) (c.y + side.y * x + up.y * y), (float) (c.z + side.z * x + up.z * y)).setColor(color);
    }
}
