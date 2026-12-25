package dev.skm4.intro.client.scene;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.skm4.intro.client.Ease;
import dev.skm4.intro.client.Look;
import dev.skm4.intro.client.Stage;
import dev.skm4.intro.client.WorldDraw;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Sky, light, mist and birds for the first two scenes. Everything is soft coloured faces, a few thousand at the most, and follows from t. */
public final class Air extends RenderStateShard {
    /** Covers what is behind it. */
    private static final RenderType VEIL = type("skm4intro_veil", TRANSLUCENT_TRANSPARENCY);
    /** Adds its light to what is behind it. */
    private static final RenderType SHINE = type("skm4intro_shine", LIGHTNING_TRANSPARENCY);
    private static final Vec3 UP = new Vec3(0, 1, 0), NORTH = new Vec3(0, 0, 1);

    private Air() { super("", () -> {}, () -> {}); }

    private static RenderType type(String name, TransparencyStateShard how) {
        return RenderType.create(name, DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1 << 16, false, false, RenderType.CompositeState.builder()
                .setShaderState(POSITION_COLOR_SHADER).setTransparencyState(how).setCullState(NO_CULL).setWriteMaskState(COLOR_WRITE).createCompositeState(false));
    }

    /** Writes corners of faces that are given in places of the world. */
    private record Pen(VertexConsumer to, Matrix4f pose, Vec3 cam) {
        void dot(Vec3 p, int rgb, float a) { dot(p.x, p.y, p.z, rgb, a); }
        void dot(double x, double y, double z, int rgb, float a) {
            to.addVertex(pose, (float) (x - cam.x), (float) (y - cam.y), (float) (z - cam.z)).setColor(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, (int) (Ease.clamp(a) * 255 + 0.5F));
        }
    }

    private static Pen veil(WorldDraw w) { return new Pen(w.buffers().getBuffer(VEIL), w.pose().last().pose(), w.cam()); }
    private static Pen shine(WorldDraw w) { return new Pen(w.buffers().getBuffer(SHINE), w.pose().last().pose(), w.cam()); }

    /** Far behind all land, but still within what the game draws. */
    private static double far() {
        int chunks = Minecraft.getInstance().options.getEffectiveRenderDistance();
        return Math.min(Math.max(chunks * 35, 180), chunks * 60);
    }

    static int mix(int a, int b, float k) {
        k = Ease.clamp(k);
        return (int) Mth.lerp(k, a >> 16 & 255, b >> 16 & 255) << 16 | (int) Mth.lerp(k, a >> 8 & 255, b >> 8 & 255) << 8 | (int) Mth.lerp(k, a & 255, b & 255);
    }

    // ---- the sun ----

    /** How high the sun of the game stands at this time, in degrees. Only for the morning side: from midnight (18000) to noon (30000). */
    static float height(double time) {
        double d = Mth.frac(time / 24000 - 0.25);
        return (float) ((d * 2 + 0.5 - Math.cos(d * Math.PI) / 2) / 3 * 360 - 270);
    }

    /** The time at which the sun stands this high. */
    static float when(float height) {
        double a = 18000, b = 29900;
        for (int i = 0; i < 40; i++) { double m = (a + b) / 2; if (height(m) < height) a = m; else b = m; }
        return (float) a;
    }

    /** It rises exactly in the east. */
    static Vec3 sun(float height) {
        float a = height * Mth.DEG_TO_RAD;
        return new Vec3(Mth.cos(a), Mth.sin(a), 0);
    }

    /** How high the land stands against the sky in this direction, in degrees. bearing: 0 is east, 90 south. */
    static float skyline(Stage stage, Vec3 eye, float bearing) {
        double c = Math.cos(bearing * Mth.DEG_TO_RAD), s = Math.sin(bearing * Mth.DEG_TO_RAD), most = -1;
        for (double d = 2; d < 260; d += d < 14 ? 1.5 : 3) {
            double x = eye.x + c * d, z = eye.z + s * d;
            if (!loaded(stage, x, z)) break;
            most = Math.max(most, (stage.top(x, z) - eye.y) / d);
        }
        return (float) Math.atan(most) * Mth.RAD_TO_DEG;
    }

    private static boolean loaded(Stage s, double x, double z) { return Math.hypot(x - s.heart.x, z - s.heart.z) < s.land; }

    // ---- shapes ----

    /** A round soft spot across the direction from the camera. */
    private static void blob(Pen pen, Vec3 at, Vec3 toward, double size, int rgb, float a, int corners, boolean soft) {
        Vec3 r = toward.cross(Math.abs(toward.y) > 0.95 ? NORTH : UP).normalize(), u = r.cross(toward).normalize();
        Vec3[] rim = new Vec3[corners + 1];
        for (int i = 0; i <= corners; i++) {
            float b = Mth.TWO_PI * i / corners;
            rim[i] = r.scale(Mth.cos(b) * size).add(u.scale(Mth.sin(b) * size));
        }
        double inner = soft ? 0.42 : 1;
        float mid = soft ? a * 0.42F : 0;
        for (int i = 0; i < corners; i += 2) {
            pen.dot(at, rgb, a);
            for (int j = 0; j <= 2; j++) pen.dot(at.add(rim[i + j].scale(inner)), rgb, mid);
        }
        if (soft) for (int i = 0; i < corners; i++) {
            pen.dot(at.add(rim[i].scale(inner)), rgb, mid);
            pen.dot(at.add(rim[i + 1].scale(inner)), rgb, mid);
            pen.dot(at.add(rim[i + 1]), rgb, 0);
            pen.dot(at.add(rim[i]), rgb, 0);
        }
    }

    /** A soft light in the sky, behind the land. size in degrees. */
    static void glow(WorldDraw w, Vec3 toward, float size, int rgb, float a) {
        if (a > 0.004F && !Look.packed()) blob(shine(w), w.cam().add(toward.scale(far())), toward, Math.tan(size * Mth.DEG_TO_RAD) * far(), rgb, a, 24, true);
    }

    /**
     * The end of the world: haze in the colour that far land fades into, and three rows of far hills in it. It gives every map a horizon. The sun comes up
     * from behind it, although the game draws no land there, and the end of the loaded land is lost in it.
     */
    static final class Horizon {
        private static final int N = 240, ROWS = 3;
        private static final float[] FAR = {1.12F, 1.4F, 1.75F}, LOW = {-0.06F, -0.02F, 0.01F}, HIGH = {0.06F, 0.115F, 0.18F}, DARK = {0.42F, 0.28F, 0.16F};
        private final double[][] r = new double[ROWS][N];
        private final double[][] top = new double[ROWS][N];
        /** How clearly the crest stands out: low parts drown in the haze, so that single hills are left. */
        private final float[][] clear = new float[ROWS][N];
        /** A floor of haze over the outermost land, thin at first, closed where the land ends. */
        private static final int ROUND = 48, OUT = 9;
        private final float[][] floor = new float[OUT][ROUND];
        private final double land;
        private final Vec3 middle;

        /** By now more land may have loaded than at the start of the film. Then the haze belongs further out. */
        Horizon now(Stage stage) {
            Stage more = stage.wider();
            return more == stage ? this : new Horizon(more);
        }

        Horizon(Stage stage) {
            middle = stage.heart;
            int chunks = Minecraft.getInstance().options.getEffectiveRenderDistance();
            // With a small view distance they stand well beyond the land, or they would look like a fence around it.
            double land = Math.max(chunks * 16, Math.min(110, chunks * 27));
            float wet = 0;
            for (int i = 0; i < 64; i++) if (stage.water(middle.x + (i % 8 - 3.5) * stage.reach / 4, middle.z + (i / 8 - 3.5) * stage.reach / 4)) wet += 1 / 64F;
            this.land = stage.land;
            for (int i = 0; i < ROUND; i++) for (int j = 0; j < OUT; j++) {
                float sum = 0;
                for (int d = -1; d <= 1; d++) {
                    double b = Math.PI * 2 * (i + d * 0.6) / ROUND, q = Math.min(out(j), 0.93) * stage.land;
                    sum += stage.ground(middle.x + Math.cos(b) * q, middle.z + Math.sin(b) * q) / 3;
                }
                floor[j][i] = sum + 1.4F;
            }
            // It lies over the land like a cloth, but not over a tower or something that floats: from there it would hang down as a wall.
            for (int n = 0; n < ROUND / 2; n++) for (int i = 0; i < ROUND; i++) for (int j = 0; j < OUT; j++) {
                float low = Math.min(floor[j][(i + 1) % ROUND], floor[j][(i + ROUND - 1) % ROUND]);
                if (j > 0) low = Math.min(low, floor[j - 1][i]);
                if (j < OUT - 1) low = Math.min(low, floor[j + 1][i]);
                floor[j][i] = Math.min(floor[j][i], low + 8);
            }
            for (int j = 0; j < ROWS; j++) {
                for (int i = 0; i < N; i++) {
                    // Not in a perfect circle, that would show from high up.
                    r[j][i] = Math.max(land * FAR[j], stage.land * 1.05) * (0.98 + 0.22 * wave(i, 20, j + 30));
                    float hill = Ease.clamp(1.25F * (0.52F * wave(i, 24, j) + 0.36F * wave(i, 10, j + 10) + 0.12F * wave(i, 4, j + 20)) - 0.1F);
                    clear[j][i] = Ease.smooth(hill, 0.25F, 0.7F);
                    // A wide valley in the east, for the sun, and lower coasts around a sea.
                    float valley = 0.35F + 0.65F * Ease.smooth((float) Math.abs(Math.sin(Math.PI * i / N)) * 2.2F);
                    double h = r[j][i] * (LOW[j] + (HIGH[j] - LOW[j]) * Math.min(1.1F, hill * hill * 1.7F) * valley * (1 - 0.6F * wet));
                    // In steps, like everything in this world.
                    top[j][i] = middle.y + Math.round(h / (2 + j * 0.5)) * (2 + j * 0.5);
                }
            }
        }

        private static double out(int j) { return 0.62 + 0.09 * j; }

        private static float wave(int i, int step, int row) {
            int a = i / step, n = N / step;
            float k = Ease.smooth((i % step) / (float) step);
            return Mth.lerp(k, Ease.noise(a, row + 60), Ease.noise((a + 1) % n, row + 60));
        }

        /** How high the hills stand in the direction of the sunrise, in degrees. */
        float east(Vec3 eye) {
            double most = 0;
            for (int j = 0; j < ROWS; j++) for (int i = -1; i <= 1; i++) most = Math.max(most, (top[j][(i + N) % N] - eye.y) / (middle.x + r[j][(i + N) % N] - eye.x));
            return (float) Math.atan(most) * Mth.RAD_TO_DEG;
        }

        void draw(WorldDraw w) {
            if (Look.packed()) return;
            float[] f = com.mojang.blaze3d.systems.RenderSystem.getShaderFogColor();
            int fog = rgb(f[0], f[1], f[2]), dark = rgb(f[0] * 0.42F, f[1] * 0.4F + 0.02F, f[2] * 0.5F + 0.05F);
            Pen pen = veil(w);
            Vec3 cam = w.cam(), look = new Vec3(w.camera().getLookVector());
            double[] up = {-1.5, -0.02, 0.01, 0.05};
            float[] k = {1, 1, 0.6F, 0};
            for (int i = 0; i < 40; i++) {
                double b = Math.PI * 2 * i / 40, c = Math.PI * 2 * (i + 1) / 40, d = far();
                for (int j = 0; j < 3; j++) {
                    pen.dot(cam.x + Math.cos(b) * d, cam.y + up[j] * d, cam.z + Math.sin(b) * d, fog, k[j]);
                    pen.dot(cam.x + Math.cos(c) * d, cam.y + up[j] * d, cam.z + Math.sin(c) * d, fog, k[j]);
                    pen.dot(cam.x + Math.cos(c) * d, cam.y + up[j + 1] * d, cam.z + Math.sin(c) * d, fog, k[j + 1]);
                    pen.dot(cam.x + Math.cos(b) * d, cam.y + up[j + 1] * d, cam.z + Math.sin(b) * d, fog, k[j + 1]);
                }
            }
            for (int j = ROWS - 1; j >= 0; j--) {
                for (int i = 0; i < N; i++) {
                    double far = r[j][i], left = (far + r[j][(i + N - 1) % N]) / 2, right = (far + r[j][(i + 1) % N]) / 2, b = Math.PI * 2 * (i - 0.5) / N, c = Math.PI * 2 * (i + 0.5) / N;
                    double x0 = middle.x + Math.cos(b) * left, z0 = middle.z + Math.sin(b) * left, x1 = middle.x + Math.cos(c) * right, z1 = middle.z + Math.sin(c) * right, y = top[j][i], foot = far * 0.11, deep = far;
                    int crest = mix(fog, dark, DARK[j] * clear[j][i]);
                    if ((x0 - cam.x) * look.x + (z0 - cam.z) * look.z < 0) continue;
                    pen.dot(x0, y, z0, crest, 1);
                    pen.dot(x1, y, z1, crest, 1);
                    pen.dot(x1, y - foot, z1, fog, 1);
                    pen.dot(x0, y - foot, z0, fog, 1);
                    pen.dot(x0, y - foot, z0, fog, 1);
                    pen.dot(x1, y - foot, z1, fog, 1);
                    pen.dot(x1, y - deep, z1, fog, 1);
                    pen.dot(x0, y - deep, z0, fog, 1);
                }
            }
        }

        /** Goes over the land, so it comes with the other mist. from: where it begins to cover the land, as a part of the way to its end. */
        void edge(WorldDraw w, float from) {
            if (Look.packed()) return;
            float[] f = com.mojang.blaze3d.systems.RenderSystem.getShaderFogColor();
            int fog = rgb(f[0], f[1], f[2]);
            Pen pen = veil(w);
            for (int j = 0; j < OUT - 1; j++) for (int i = 0; i < ROUND; i++) {
                spot(pen, j, i, fog, from);
                spot(pen, j, i + 1, fog, from);
                spot(pen, j + 1, i + 1, fog, from);
                spot(pen, j + 1, i, fog, from);
            }
        }

        private void spot(Pen pen, int j, int i, int rgb, float from) {
            double b = Math.PI * 2 * i / ROUND, x = middle.x + Math.cos(b) * land * out(j), y = floor[j][i % ROUND], z = middle.z + Math.sin(b) * land * out(j);
            pen.dot(x, y, z, rgb, Ease.smooth((float) out(j), from, Math.max(0.93F, from + 0.18F)) * Ease.clamp((float) (Math.sqrt(pen.cam.distanceToSqr(x, y, z)) - 6) / 25));
        }

        private static int rgb(float r, float g, float b) { return (int) (Ease.clamp(r) * 255) << 16 | (int) (Ease.clamp(g) * 255) << 8 | (int) (Ease.clamp(b) * 255); }
    }

    /** A line of light that ends in nothing. */
    static void streak(WorldDraw w, Vec3 a, Vec3 b, double wide, int rgb, float alphaA, float alphaB) {
        if (Look.packed()) return;
        Vec3 side = b.subtract(a).cross(a.subtract(w.cam())).normalize().scale(wide);
        Pen p = shine(w);
        // Right in front of the camera it would be a beam.
        alphaA *= near(a, w.cam());
        alphaB *= near(b, w.cam());
        for (int s = -1; s <= 1; s += 2) {
            p.dot(a, rgb, alphaA);
            p.dot(b, rgb, alphaB);
            p.dot(b.add(side.scale(s)), rgb, 0);
            p.dot(a.add(side.scale(s)), rgb, 0);
        }
    }

    private static float near(Vec3 p, Vec3 cam) { return Ease.clamp((float) (p.distanceTo(cam) - 3) / 7); }

    /** A tumbling petal. */
    static void petal(WorldDraw w, Vec3 p, float turn, double size, int rgb, float a) {
        if (a < 0.01F) return;
        Vec3 r = new Vec3(Mth.cos(turn), 0.5 * Mth.sin(turn * 0.7F), Mth.sin(turn)).scale(size), u = new Vec3(0.4 * Mth.sin(turn), Mth.cos(turn * 0.8F), 0.6 * Mth.sin(turn * 1.3F)).scale(size);
        a *= near(p, w.cam());
        Pen pen = veil(w);
        pen.dot(p.add(r), rgb, a);
        pen.dot(p.add(u), rgb, a);
        pen.dot(p.subtract(r.scale(0.8)), rgb, a);
        pen.dot(p.subtract(u), rgb, a);
    }

    // ---- the night ----

    /** More stars than the game has, and the band of the galaxy. They turn with the game's own. */
    static final class Night {
        private static final int BLOBS = 110, STARS = 760;
        private final Vec3[] at = new Vec3[BLOBS + STARS];
        private final Vec3 core, line;

        /** through: a direction (at the given height of the sun) that the band passes. */
        Night(Vec3 through, float sun) {
            Vec3 d = turn(through, -sun), along = turn(new Vec3(-through.y, through.x, 0).scale(0.74).add(0, 0, 0.67).normalize(), -sun), side = d.cross(along).normalize();
            core = d;
            line = along;
            for (int i = 0; i < at.length; i++) {
                boolean blob = i < BLOBS;
                float s = blob ? (i + 0.5F) / BLOBS * 2 - 1 : Ease.noise(i, 1) * 2 - 1, q = Ease.noise(i, 2) + Ease.noise(i, 3) - 1;
                // Two thirds of the stars belong to the band, the others are anywhere.
                double wide = blob ? 0.13 : i % 3 == 0 ? 1.1 : 0.22;
                at[i] = d.scale(Math.cos(s * 1.7)).add(along.scale(Math.sin(s * 1.7))).add(side.scale(q * wide)).normalize();
            }
        }

        private static Vec3 turn(Vec3 v, float degrees) {
            double a = degrees * Mth.DEG_TO_RAD, c = Math.cos(a), s = Math.sin(a);
            return new Vec3(v.x * c - v.y * s, v.x * s + v.y * c, v.z);
        }

        void draw(WorldDraw w, float t, float sun, float alpha) {
            if (Look.packed()) return;
            if (alpha < 0.01F) return;
            double far = far();
            Pen pen = shine(w);
            Vec3 look = new Vec3(w.camera().getLookVector());
            // The whole band glows softly, brightest in its middle.
            for (int i = 0; i < 7; i++) {
                Vec3 v = turn(core.scale(Math.cos((i - 3) * 0.42)).add(line.scale(Math.sin((i - 3) * 0.42))), sun);
                if (v.y > -0.1 && v.dot(look) > 0.2) blob(pen, w.cam().add(v.scale(far)), v, far * 0.36, i == 3 ? 0x7F78C8 : 0x4F6AD0, alpha * Ease.clamp((float) v.y * 5) * 0.11F, 24, true);
            }
            for (int i = 0; i < at.length; i++) {
                Vec3 v = turn(at[i], sun);
                if (v.y < -0.1 || v.dot(look) < 0.5) continue;
                float n = Ease.noise(i, 7), m = Ease.noise(i, 8);
                // Thick air just above the land swallows them.
                float a = alpha * Ease.clamp((float) v.y * 5);
                if (i < BLOBS) blob(pen, w.cam().add(v.scale(far)), v, far * (0.07 + 0.11 * n), mix(0x5A6FD8, n > 0.6F ? 0xC98BD0 : 0x9FC0FF, m), a * (0.09F + 0.12F * m), 12, true);
                else {
                    float big = n * n * n, twinkle = 0.75F + 0.25F * Mth.sin(t * (1.5F + 3 * m) + i);
                    blob(pen, w.cam().add(v.scale(far)), v, far * (0.0021 + 0.0075 * big), mix(0xBBD0FF, 0xFFE9C4, m), a * twinkle * (0.45F + 0.55F * n), 8, false);
                }
            }
        }
    }

    // ---- mist ----

    /** It lies in the dips of the land and over water: a smoothed copy of the ground, visible only where the real ground is lower. */
    static final class Mist {
        private static final int CELL = 7, LAYERS = 3;
        private final int n;
        private final double x0, z0;
        private final float[] y, deep;

        Mist(Stage stage) {
            float r = Math.min(stage.reach * 1.25F, 140);
            n = (int) (r * 2 / CELL) + 1;
            x0 = stage.heart.x - r;
            z0 = stage.heart.z - r;
            float[] g = new float[n * n];
            for (int i = 0; i < g.length; i++) g[i] = stage.ground(x0 + i % n * CELL, z0 + i / n * CELL);
            y = new float[n * n];
            deep = new float[n * n];
            for (int i = 0; i < g.length; i++) {
                float sum = 0, all = 0;
                for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) {
                    int a = Mth.clamp(i % n + dx, 0, n - 1), b = Mth.clamp(i / n + dz, 0, n - 1);
                    // A peak next door must not lift the mist up its side.
                    float k = 1 / (1F + dx * dx + dz * dz), h = Math.min(g[b * n + a], g[i] + 10);
                    sum += h * k;
                    all += k;
                }
                y[i] = Math.max(sum / all, g[i] - 2) + 0.6F;
                float edge = (float) Math.hypot(i % n * CELL - r, i / n * CELL - r) / r;
                deep[i] = Ease.clamp((y[i] - g[i] + 1.2F) / 3) * Ease.clamp((1 - edge) * 5);
            }
            // Next to a tower or under something that floats it would stand upright like a wall with a hard edge.
            for (int i = 0; i < g.length; i++) {
                float steep = 0;
                for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) steep = Math.max(steep, Math.abs(y[i] - y[Mth.clamp(i / n + dz, 0, n - 1) * n + Mth.clamp(i % n + dx, 0, n - 1)]));
                deep[i] *= 1 - Ease.smooth(steep, 8, 15);
            }
        }

        void draw(WorldDraw w, float t, int rgb, float alpha) {
            if (Look.packed()) return;
            if (alpha < 0.01F) return;
            Pen pen = veil(w);
            Vec3 cam = w.cam(), look = new Vec3(w.camera().getLookVector());
            float[] a = new float[n * n];
            for (int l = 0; l < LAYERS; l++) {
                float up = l * 1.3F + 0.25F * Mth.sin(t * 0.4F + l * 2);
                for (int i = 0; i < a.length; i++) {
                    if (deep[i] <= 0) { a[i] = 0; continue; }
                    double x = x0 + i % n * CELL, z = z0 + i / n * CELL, d = Math.sqrt(cam.distanceToSqr(x, y[i] + up, z));
                    float puff = 0.55F + 0.45F * Mth.sin((float) x * 0.055F + t * 0.21F + l * 1.7F) * Mth.sin((float) z * 0.071F - t * 0.13F + l) + 0.3F * Mth.sin((float) (x - z) * 0.13F + t * 0.3F + l * 4);
                    a[i] = alpha * deep[i] * Ease.clamp(puff) * (1 - l * 0.22F) * Ease.clamp((float) (d - 5) / 22) * Ease.clamp((float) Math.abs(cam.y - y[i] - up) / 4);
                }
                for (int i = 0; i < n - 1; i++) for (int j = 0; j < n - 1; j++) {
                    int p = j * n + i;
                    if (a[p] + a[p + 1] + a[p + n] + a[p + n + 1] < 0.02F) continue;
                    double x = x0 + i * CELL, z = z0 + j * CELL;
                    if ((x - cam.x) * look.x + (z - cam.z) * look.z < -CELL * 2) continue;
                    pen.dot(x, y[p] + up, z, rgb, a[p]);
                    pen.dot(x + CELL, y[p + 1] + up, z, rgb, a[p + 1]);
                    pen.dot(x + CELL, y[p + n + 1] + up, z + CELL, rgb, a[p + n + 1]);
                    pen.dot(x, y[p + n] + up, z + CELL, rgb, a[p + n]);
                }
            }
        }
    }

    // ---- light over the land ----

    /** Long shafts of sunlight. They are all parallel, so in the picture they fan out from the sun. */
    public static void rays(WorldDraw w, float t, Vec3 sun, Vec3 middle, float spread, int rgb, float alpha) {
        if (alpha < 0.004F || Look.packed()) return;
        Pen pen = shine(w);
        Vec3 across = sun.cross(UP).normalize(), over = across.cross(sun).normalize();
        for (int i = 0; i < 22; i++) {
            float n = Ease.noise(i, 11), m = Ease.noise(i, 12);
            Vec3 p = middle.add(across.scale((n * 2 - 1) * spread)).add(over.scale((m * 1.3 - 0.35) * spread * 0.5));
            float a = alpha * (0.35F + 0.65F * Ease.noise(i, 13)) * (0.6F + 0.4F * Mth.sin(t * (0.25F + 0.4F * m) + i * 2.1F));
            // One that goes by close to the camera would be a pale wall with a hard edge.
            a *= Ease.clamp((float) (p.subtract(w.cam()).cross(sun).length() / sun.length() - 7) / 12);
            Vec3 side = sun.cross(p.subtract(w.cam())).normalize().scale(1.5 + 4.5 * Ease.noise(i, 14));
            double[] far = {-60, 10, 90, 190};
            float[] k = {0, 1, 0.8F, 0};
            for (int j = 0; j < 3; j++) for (int s = -1; s <= 1; s += 2) {
                Vec3 a0 = p.add(sun.scale(far[j])), a1 = p.add(sun.scale(far[j + 1]));
                pen.dot(a0, rgb, a * k[j]);
                pen.dot(a1, rgb, a * k[j + 1]);
                pen.dot(a1.add(side.scale(s)), rgb, 0);
                pen.dot(a0.add(side.scale(s)), rgb, 0);
            }
        }
    }

    /** The path of the sun on water: small flat sparks between the camera and the sun. */
    static void glitter(WorldDraw w, Stage stage, float t, int rgb, float alpha) {
        if (alpha < 0.01F || Look.packed()) return;
        Pen pen = shine(w);
        int bx = Mth.floor(w.cam().x / 2), bz = Mth.floor(w.cam().z / 2);
        for (int i = 2; i < 62; i++) for (int wide = 2 + i / 5, j = -wide; j <= wide; j++) {
            int cx = bx + i, cz = bz + j;
            float n = Ease.noise(cx, cz), blink = Mth.sin(t * (2 + 3 * n) + n * 40);
            if (n < 0.25F || blink < 0.1F) continue;
            double x = cx * 2 + n * 2, z = cz * 2 + Ease.noise(cz, cx) * 2;
            if (!stage.water(x, z)) continue;
            double y = stage.ground(x, z) + 0.03, half = (0.2 + 0.8 * n) * Math.min(1, i / 14.0), thin = 0.12 * Math.min(1, i / 10.0);
            float a = alpha * blink * (1 - Math.abs(j) / (wide + 1F)) * Ease.clamp((i - 2) / 6F) * Ease.clamp((62 - i) / 20F);
            pen.dot(x - thin, y, z, rgb, a);
            pen.dot(x, y, z - half, rgb, 0);
            pen.dot(x + thin, y, z, rgb, a);
            pen.dot(x, y, z + half, rgb, 0);
        }
    }

    // ---- birds ----

    /** A flock on its way: count birds in a loose wedge behind the first one, which is at lead and flies towards way. */
    public static void birds(WorldDraw w, float t, Vec3 lead, Vec3 way, int count, float size, int rgb, float alpha) {
        if (alpha < 0.01F) return;
        Pen pen = veil(w);
        Vec3 f = way.normalize(), r = f.cross(UP).normalize();
        for (int i = 0; i < count; i++) {
            int row = (i + 1) / 2, side = (i & 1) == 0 ? 1 : -1;
            float n = Ease.noise(i, 21), m = Ease.noise(i, 22);
            Vec3 p = lead.add(f.scale(-(row * 1.9 + n) * size)).add(r.scale(side * (row * 1.7 + m * 1.2) * size)).add(0, (Math.sin(t * 0.9 + i * 1.9) * 0.5 + m) * size, 0);
            // A few strokes, then it glides for a moment.
            float beat = t * (8.5F + n) + i * 1.3F, work = 0.35F + 0.65F * Ease.smooth(0.5F + 0.9F * Mth.sin(t * 0.8F + i * 1.1F));
            double high = Math.sin(beat) * work * 0.55 + 0.12, tip = Math.sin(beat - 0.9) * work * 0.95 + 0.05;
            for (int s = -1; s <= 1; s += 2) {
                Vec3 joint = p.add(r.scale(0.55 * s * size)).add(0, high * size * 0.6, 0), end = p.add(r.scale(1.15 * s * size)).add(f.scale(-0.35 * size)).add(0, (high * 0.6 + tip * 0.5) * size, 0);
                pen.dot(p.add(f.scale(0.28 * size)), rgb, alpha);
                pen.dot(joint.add(f.scale(0.2 * size)), rgb, alpha);
                pen.dot(joint.add(f.scale(-0.2 * size)), rgb, alpha);
                pen.dot(p.add(f.scale(-0.3 * size)), rgb, alpha);
                pen.dot(joint.add(f.scale(0.2 * size)), rgb, alpha);
                pen.dot(end, rgb, alpha);
                pen.dot(end, rgb, alpha);
                pen.dot(joint.add(f.scale(-0.2 * size)), rgb, alpha);
            }
            pen.dot(p.add(f.scale(0.6 * size)), rgb, alpha);
            pen.dot(p.add(r.scale(0.11 * size)), rgb, alpha);
            pen.dot(p.add(f.scale(-0.7 * size)), rgb, alpha);
            pen.dot(p.add(r.scale(-0.11 * size)), rgb, alpha);
        }
    }
}
