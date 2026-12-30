package dev.skm4.flow;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * Pictures of the entrances without the game, drawn by the real code (tools/lab.sh):
 * Lab SKIN.png FOLDER NAME "wind,reveal,mark;wind,reveal,mark" "4,9,14" [night]   one row for each outfit
 * Lab SKIN.png FOLDER film "name=wind,reveal,mark=from=to;..."                     films of 30 pictures a second, by ffmpeg
 * Lab SKIN.png FOLDER icons ""                                                    the small pictures of all parts
 */
public final class Lab {
    static final int W = Integer.getInteger("size", 300), H = W;
    static float[] r = new float[W * H], g = new float[W * H], b = new float[W * H], depth = new float[W * H];
    static final Vector3f F = new Vector3f(), R = new Vector3f(), U = new Vector3f();
    static float lens;
    static boolean flat;

    /** Takes the corners as the game's buffers do, four for a face. */
    static final class Sink implements VertexConsumer {
        final BufferedImage t; final boolean add; final float day;
        final List<float[]> v = new ArrayList<>();
        float[] now;
        Sink(BufferedImage t, boolean add, float day) { this.t = t; this.add = add; this.day = day; }
        @Override public VertexConsumer addVertex(float x, float y, float z) { flush(); now = new float[] {x, y, z, 1, 1, 1, 1, 0, 0, 15, 0, 1, 0}; return this; }
        @Override public VertexConsumer setColor(int cr, int cg, int cb, int ca) { now[3] = cr / 255F; now[4] = cg / 255F; now[5] = cb / 255F; now[6] = ca / 255F; return this; }
        @Override public VertexConsumer setUv(float u, float w) { now[7] = u; now[8] = w; return this; }
        @Override public VertexConsumer setUv1(int u, int w) { now[10] = u / 15F; return this; }
        @Override public VertexConsumer setUv2(int u, int w) { now[9] = Math.max(u >> 4, day * (w >> 4)); return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) {
            // As in the game: the first one counts.
            if (now[12] == 1) return this;
            now[12] = 1;
            // The two lights of the game.
            float a = flat ? Math.max(0, (-0.35F * x - 0.55F * -y * -1 + 0.8F * z) / 1.03F) : Math.max(0, (0.2F * x + y - 0.7F * z) / 1.237F), b = flat ? Math.max(0, (0.5F * x + 0.2F * y + 0.85F * z) / 1.0F) : Math.max(0, (-0.2F * x + y + 0.7F * z) / 1.237F);
            now[11] = Math.min(1, 0.4F + 0.6F * (a + b)); return this;
        }
        private void flush() { if (now == null) return; v.add(now); now = null; if (v.size() == 4) { tri(v.get(0), v.get(1), v.get(2)); tri(v.get(0), v.get(2), v.get(3)); v.clear(); } }
        void end() { flush(); v.clear(); }

        private float[] see(float[] p) { if (flat) return new float[] {W / 2F + p[0] * lens, H / 2F - p[1] * lens, 1 / (1000 + p[2])}; float x = p[0] * R.x + p[1] * R.y + p[2] * R.z, y = p[0] * U.x + p[1] * U.y + p[2] * U.z, z = p[0] * F.x + p[1] * F.y + p[2] * F.z; return new float[] {W / 2F + x / z * lens, H / 2F - y / z * lens, z}; }

        private void tri(float[] p, float[] q, float[] s) {
            float[] a = see(p), c = see(q), d = see(s);
            if (!flat && (a[2] < 0.05F || c[2] < 0.05F || d[2] < 0.05F)) return;
            float area = (c[0] - a[0]) * (d[1] - a[1]) - (c[1] - a[1]) * (d[0] - a[0]);
            if (Math.abs(area) < 1e-5F) return;
            int x0 = Math.max(0, (int) Math.min(a[0], Math.min(c[0], d[0]))), x1 = Math.min(W - 1, (int) Math.ceil(Math.max(a[0], Math.max(c[0], d[0])))), y0 = Math.max(0, (int) Math.min(a[1], Math.min(c[1], d[1]))), y1 = Math.min(H - 1, (int) Math.ceil(Math.max(a[1], Math.max(c[1], d[1]))));
            for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++) {
                float X = x + .5F, Y = y + .5F, wa = ((c[0] - X) * (d[1] - Y) - (c[1] - Y) * (d[0] - X)) / area, wb = ((d[0] - X) * (a[1] - Y) - (d[1] - Y) * (a[0] - X)) / area, wc = 1 - wa - wb;
                if (wa < 0 || wb < 0 || wc < 0) continue;
                float iz = wa / a[2] + wb / c[2] + wc / d[2]; int i = y * W + x;
                if (iz <= depth[i] * (add ? 1.0F : 1.0001F)) continue;
                float[] m = new float[12]; for (int k = 3; k < 12; k++) m[k] = (wa * p[k] / a[2] + wb * q[k] / c[2] + wc * s[k] / d[2]) / iz;
                int px = t.getRGB(Mth.clamp((int) (m[7] * t.getWidth()), 0, t.getWidth() - 1), Mth.clamp((int) (m[8] * t.getHeight()), 0, t.getHeight() - 1));
                float ta = (px >>> 24) / 255F * (add ? 1 : m[6]), tr = (px >> 16 & 255) / 255F * m[3], tg = (px >> 8 & 255) / 255F * m[4], tb = (px & 255) / 255F * m[5];
                if (add) { r[i] += tr * ta; g[i] += tg * ta; b[i] += tb * ta; continue; }
                if (ta < .1F) continue;
                float l = (0.12F + 0.88F * m[9] / 15F) * m[11], white = m[10] * .75F, al = m[6] < .99F ? m[6] : 1;
                r[i] = Mth.lerp(al, r[i], Mth.lerp(white, tr, 1) * l); g[i] = Mth.lerp(al, g[i], Mth.lerp(white, tg, 1) * l); b[i] = Mth.lerp(al, b[i], Mth.lerp(white, tb, 1) * l); depth[i] = iz;
            }
        }
    }

    static BufferedImage tex(String n) throws Exception { return ImageIO.read(new File("src/main/resources/assets/skm4flow/textures/fx/" + n + ".png")); }

    static BufferedImage skin, glow, white, petal, parts;

    public static void main(String[] a) throws Exception {
        Showing.admin = System.getenv("ADMIN") != null; // an admin's gold
        skin = ImageIO.read(new File(a[0])); glow = tex("glow"); petal = tex("petal"); parts = tex("parts"); white = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB); white.setRGB(0, 0, -1);
        new File(a[1]).mkdirs();
        if (a[2].equals("icons")) { icons(new File(a[1], "icons.png")); return; }
        if (a[2].equals("film")) { for (String x : a[3].split(";")) { String[] p = x.split("="); film(new File(a[1], p[0] + ".mp4"), Outfit.of(p[1]), Float.parseFloat(p[2]), Float.parseFloat(p[3])); } return; }
        String[] outfits = a[3].split(";"); float[] at = floats(a[4]); boolean day = a.length < 6 || !a[5].equals("night");
        BufferedImage sheet = new BufferedImage(W * at.length, H * outfits.length, BufferedImage.TYPE_INT_RGB); var gr = sheet.createGraphics();
        for (int o = 0; o < outfits.length; o++) for (int i = 0; i < at.length; i++) {
            gr.drawImage(frame(Outfit.of(outfits[o]), at[i], day), i * W, o * H, null); gr.setColor(Color.WHITE); gr.drawString(Outfit.of(outfits[o]) + "  " + (int) at[i], i * W + 6, o * H + 14);
        }
        ImageIO.write(sheet, "png", new File(a[1], a[2] + ".png"));
    }

    static void film(File out, Outfit o, float from, float to) throws Exception {
        int small = Integer.getInteger("out", 480);
        Process p = new ProcessBuilder("ffmpeg", "-v", "error", "-y", "-f", "rawvideo", "-pix_fmt", "bgr24", "-s", W + "x" + H, "-r", "30", "-i", "-", "-vf", "scale=" + small + ":-2:flags=area", "-c:v", "libx264", "-crf", "23", "-preset", "slow", "-pix_fmt", "yuv420p", "-movflags", "+faststart", out.getPath()).redirectErrorStream(true).start();
        try (var os = new java.io.BufferedOutputStream(p.getOutputStream(), 1 << 20)) {
            for (float t = from; t < to; t += 20 / 30F) os.write(((java.awt.image.DataBufferByte) bgr(frame(o, t, true)).getRaster().getDataBuffer()).getData());
        }
        System.out.print(new String(p.getInputStream().readAllBytes())); p.waitFor();
    }

    static BufferedImage bgr(BufferedImage i) { BufferedImage o = new BufferedImage(W, H, BufferedImage.TYPE_3BYTE_BGR); o.createGraphics().drawImage(i, 0, 0, null); return o; }

    static float[] floats(String s) { String[] p = s.split(","); float[] f = new float[p.length]; for (int i = 0; i < f.length; i++) f[i] = Float.parseFloat(p[i]); return f; }

    /** One sink after the other, as the game draws one kind after the other. */
    static final class Sheets implements Showing.Layers {
        final float day; Sink last;
        Sheets(float day) { this.day = day; }
        private Sink open(BufferedImage t) { return last = new Sink(t, false, day); }
        @Override public VertexConsumer skin() { return open(skin); }
        @Override public VertexConsumer wind(Style s) { return open(s == Style.PETALS ? petal : parts); }
        @Override public VertexConsumer solid() { return open(parts); }
        @Override public VertexConsumer soft() { return open(parts); }
        @Override public void done() { if (last != null) last.end(); last = null; }
    }

    static BufferedImage frame(Outfit o, float ticks, boolean day) {
        flat = false;
        float pitch = 14, yaw = Float.parseFloat(System.getProperty("yaw", "200")) + ticks * .28F, dist = Float.parseFloat(System.getProperty("dist", "5.4")); Vec3 look = Vec3.directionFromRotation(pitch, yaw), cam = new Vec3(0, 1.5, 0).subtract(look.scale(dist));
        F.set((float) look.x, (float) look.y, (float) look.z); F.cross(new Vector3f(0, 1, 0), R).normalize(); R.cross(F, U).normalize(); lens = H / 2F / (float) Math.tan(Math.toRadians(35)); Glow.face(R, U);
        java.util.Arrays.fill(depth, 0);
        for (int i = 0; i < W * H; i++) { float k = (i / W) / (float) H; r[i] = day ? .52F + .2F * k : .03F + .03F * k; g[i] = day ? .7F + .14F * k : .04F + .05F * k; b[i] = day ? .95F : .1F + .06F * k; }
        float l = day ? 15 : 3; int around = (int) l << 4; Sink ground = new Sink(white, false, 1);
        for (int x = -7; x < 7; x++) for (int z = -7; z < 7; z++) { int c = (x + z & 1) == 0 ? 0xC2AF84 : 0xB8A578; for (float[] q : new float[][] {{x, z}, {x + 1, z}, {x + 1, z + 1}, {x, z + 1}}) ground.addVertex((float) (q[0] - cam.x), (float) -cam.y, (float) (q[1] - cam.z)).setColor(0xFF000000 | c).setUv(.5F, .5F).setUv1(0, 0).setUv2(around, 0); }
        ground.end();
        PoseStack ps = new PoseStack(); ps.translate(-cam.x, -cam.y, -cam.z);
        PlayerSkin who = new PlayerSkin(ResourceLocation.withDefaultNamespace("x"), null, null, null, PlayerSkin.Model.WIDE, true);
        Showing.solid(ps, new Sheets(1), Skin.cells(who), o, ticks, 0, 0, around, Skin.Stance.head(0, 0));
        Sink light = new Sink(glow, true, 1); Showing.light(ps, light, Skin.cells(who), o, ticks, 0, 1, 1); light.end();
        return picture();
    }

    static BufferedImage picture() { BufferedImage o = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB); for (int i = 0; i < W * H; i++) o.setRGB(i % W, i / W, c(r[i]) << 16 | c(g[i]) << 8 | c(b[i])); return o; }

    static void icons(File out) throws Exception {
        flat = true; Glow.face(new Vector3f(1, 0, 0), new Vector3f(0, 1, 0)); Glow.faceScreen(); lens = 1;
        List<String> ids = new ArrayList<>(); for (Style s : Style.values()) ids.add(s.name()); for (Reveal x : Reveal.values()) if (x != Reveal.NONE) ids.add(x.name()); for (Mark x : Mark.values()) if (x != Mark.NONE) ids.add(x.name());
        BufferedImage sheet = new BufferedImage(W * 8, H * 3, BufferedImage.TYPE_INT_RGB); var gr = sheet.createGraphics();
        for (int n = 0; n < ids.size(); n++) {
            java.util.Arrays.fill(depth, 0); for (int i = 0; i < W * H; i++) { r[i] = .11F; g[i] = .1F; b[i] = .19F; }
            Reveal v = Reveal.find(ids.get(n)); Mark m = Mark.find(ids.get(n)); boolean wind = v == Reveal.NONE && m == Mark.NONE; Style s = Style.find(ids.get(n)); float size = 230;
            PoseStack ps = new PoseStack(); ps.scale(size, size, size); ps.mulPose(Axis.XP.rotationDegrees(wind ? 0 : m != Mark.NONE ? 52 : 12));
            Sink k = new Sink(wind && s == Style.PETALS ? petal : parts, false, 1); if (wind) Showing.picture(ps, k, s, -1); else Showing.picture(ps, k, v, m, -1); k.end();
            if (wind) { Sink l = new Sink(glow, true, 1); Showing.shine(ps, l, s, -1, size, 1); l.end(); }
            gr.drawImage(picture(), n % 8 * W, n / 8 * H, null); gr.setColor(Color.WHITE); gr.drawString(ids.get(n), n % 8 * W + 8, n / 8 * H + 16);
        }
        ImageIO.write(sheet, "png", out);
    }

    static int c(float x) { return Math.max(0, Math.min(255, (int) (x * 255))); }
}
