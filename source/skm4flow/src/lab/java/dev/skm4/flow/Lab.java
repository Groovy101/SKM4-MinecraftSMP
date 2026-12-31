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
 * Lab SKIN.png FOLDER film "name=petals,none,none,hero=0=end"                      a whole scene with everything after it
 * -Droom=3,2: only so much room above, and on every side; there is a ceiling then. -Dyaw=200: where the camera stands, -Ddist: how far away, -Dsize, -Dout: pixels
 * -Dshader=comp: as with the shader pack Complementary (its formulas for creatures, eyes, bloom and tones), -Dshader=old: the same with the light as it was before {@link Hot}
 * -Dsun=0.35: how much of the sun gets there, 1 in the open, about 0.35 under a roof
 * Lab SKIN.png FOLDER icons ""                                                    the small pictures of all parts
 * -Dstage=true: as on the stage of the Wardrobe and the trader, where the way out follows the entrance
 */
public final class Lab {
    static final int W = Integer.getInteger("size", 300), H = Integer.getInteger("high", W);
    static float[] r = new float[W * H], g = new float[W * H], b = new float[W * H], depth = new float[W * H];
    static final Vector3f F = new Vector3f(), R = new Vector3f(), U = new Vector3f();
    static float lens;
    static boolean flat;
    /** Drawn since it was set to 0. */
    static int faces;

    /** Takes the corners as the game's buffers do, four for a face. */
    static final String SHADER = System.getProperty("shader", "");
    static final boolean PACK = !SHADER.isEmpty(), OLD = SHADER.equals("old");
    /** How bright the sun is there, and the lamp of the scene, 0 to 15. */
    static float sun = Float.parseFloat(System.getProperty("sun", "1")), lamp;

    /** What the pack makes of the light of torches, and of all light together: by this it multiplies colours. */
    static float block(float l) { l = Math.max(l, 0) / 15; float s = l * l; s *= s; s *= s; return (float) Math.pow((s * 2.8F + l * 1.8F) / 4.6F, 2.25); }
    /** Measured on pictures of the game with everything at its brightest, 2026-12-30. */
    static final float[] TORCH = {1.25F, 1.08F, 1.02F};
    static float packed(int rgb, float torch, float sky, float side) {
        float around = night ? new float[] {0.016F, 0.02F, 0.03F}[rgb] : new float[] {1.25F, 1.15F, 1.05F}[rgb] * sun * (0.45F + 0.55F * side) + new float[] {0.16F, 0.2F, 0.26F}[rgb] * (1 - sun);
        return (float) Math.sqrt((0.55F + 0.45F * side) * block(torch) * TORCH[rgb] * (night ? 1 : 1 - 0.6F * sun) + around * sky / 15 + 0.012F);
    }
    static boolean night;

    static final class Sink implements VertexConsumer {
        final BufferedImage t; final boolean add; final float day;
        /** Drawn like the eyes of a spider, or like dust with the light as it was before. */
        boolean eyes, dust, same, tint;
        Sink eyes() { eyes = true; return this; }
        Sink dust() { dust = true; return this; }
        final List<float[]> v = new ArrayList<>();
        float[] now;
        Sink(BufferedImage t, boolean add, float day) { this.t = t; this.add = add; this.day = day; }
        @Override public VertexConsumer addVertex(float x, float y, float z) { flush(); now = new float[] {x, y, z, 1, 1, 1, 1, 0, 0, 15, 0, 1, 0, 15}; return this; }
        @Override public VertexConsumer setColor(int cr, int cg, int cb, int ca) { now[3] = cr / 255F; now[4] = cg / 255F; now[5] = cb / 255F; now[6] = ca / 255F; return this; }
        @Override public VertexConsumer setUv(float u, float w) { now[7] = u; now[8] = w; return this; }
        @Override public VertexConsumer setUv1(int u, int w) { now[10] = u / 15F; return this; }
        @Override public VertexConsumer setUv2(int u, int w) { if (PACK) { now[9] = Math.max(u >= 239 ? 15 : u >> 4, lamp); now[13] = w >= 239 ? 15 : w >> 4; } else now[9] = Math.max(Math.max(u >> 4, lamp), day * (w >> 4)); return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) {
            // As in the game: the first one counts.
            if (now[12] == 1) return this;
            now[12] = 1;
            // The two lights of the game.
            float a = flat ? Math.max(0, (-0.35F * x - 0.55F * -y * -1 + 0.8F * z) / 1.03F) : Math.max(0, (0.2F * x + y - 0.7F * z) / 1.237F), b = flat ? Math.max(0, (0.5F * x + 0.2F * y + 0.85F * z) / 1.0F) : Math.max(0, (-0.2F * x + y + 0.7F * z) / 1.237F);
            now[11] = Math.min(1, 0.4F + 0.6F * (a + b)); return this;
        }
        private void flush() { if (now == null) return; v.add(now); now = null; if (v.size() == 4) { faces++; tri(v.get(0), v.get(1), v.get(2)); tri(v.get(0), v.get(2), v.get(3)); v.clear(); } }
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
                if (iz <= depth[i] * (same ? 0.9999F : add ? 1.0F : 1.0001F)) continue;
                float[] m = new float[12]; for (int k = 3; k < 12; k++) m[k] = (wa * p[k] / a[2] + wb * q[k] / c[2] + wc * s[k] / d[2]) / iz;
                int px = t == ray ? t.getRGB(Math.floorMod((int) Math.floor(m[7] * t.getWidth()), t.getWidth()), Math.floorMod((int) Math.floor(m[8] * t.getHeight()), t.getHeight())) : t.getRGB(Mth.clamp((int) (m[7] * t.getWidth()), 0, t.getWidth() - 1), Mth.clamp((int) (m[8] * t.getHeight()), 0, t.getHeight() - 1));
                float ta = (px >>> 24) / 255F * (add ? 1 : m[6]), tr = (px >> 16 & 255) / 255F * m[3], tg = (px >> 8 & 255) / 255F * m[4], tb = (px & 255) / 255F * m[5];
                if (eyes) { r[i] += (float) Math.pow(tr, 1.5) * ta; g[i] += (float) Math.pow(tg, 1.5) * ta; b[i] += (float) Math.pow(tb, 1.5) * ta; continue; }
                if (dust) { r[i] += tr * ta * .4F; g[i] += tg * ta * .37F; b[i] += tb * ta * .36F; continue; }
                if (add) { r[i] += tr * ta; g[i] += tg * ta; b[i] += tb * ta; continue; }
                if (ta < .1F) continue;
                // Seen through, always bright, and nothing behind it is hidden.
                // The pack lights what one sees through like a block, so the sun makes it paler.
                if (tint && PACK) { tr *= packed(0, 15, 15, 1); tg *= packed(1, 15, 15, 1); tb *= packed(2, 15, 15, 1); }
                if (tint) { r[i] = Mth.lerp(ta, r[i], tr); g[i] = Mth.lerp(ta, g[i], tg); b[i] = Mth.lerp(ta, b[i], tb); continue; }
                if (PACK) {
                    float white = m[10] * .75F, al = m[6] < .99F ? m[6] : 1;
                    r[i] = Mth.lerp(al, r[i], Mth.lerp(white, tr, 1) * packed(0, m[9], p[13], m[11])); g[i] = Mth.lerp(al, g[i], Mth.lerp(white, tg, 1) * packed(1, m[9], p[13], m[11])); b[i] = Mth.lerp(al, b[i], Mth.lerp(white, tb, 1) * packed(2, m[9], p[13], m[11])); depth[i] = iz;
                    continue;
                }
                float l = (0.12F + 0.88F * m[9] / 15F) * m[11], white = m[10] * .75F, al = m[6] < .99F ? m[6] : 1;
                r[i] = Mth.lerp(al, r[i], Mth.lerp(white, tr, 1) * l); g[i] = Mth.lerp(al, g[i], Mth.lerp(white, tg, 1) * l); b[i] = Mth.lerp(al, b[i], Mth.lerp(white, tb, 1) * l); depth[i] = iz;
            }
        }
    }

    static BufferedImage tex(String n) throws Exception { return ImageIO.read(new File("src/main/resources/assets/skm4flow/textures/fx/" + n + ".png")); }

    static BufferedImage skin, glow, white, petal, parts, pixels, steps, ray;

    /** The sheet of the special entrances, from the pictures of the game itself. */
    static BufferedImage sheet() {
        int[] all = Sheet.stitch(name -> {
            BufferedImage i;
            try (var in = name.equals("parts") ? new java.io.FileInputStream("src/main/resources/assets/skm4flow/textures/fx/parts.png") : Lab.class.getResourceAsStream("/assets/minecraft/textures/" + name + ".png")) {
                if (in == null) throw new java.io.IOException(name);
                i = ImageIO.read(in);
            }
            int w = i.getWidth(), h = i.getHeight(); int[] out = new int[2 + w * h]; out[0] = w; out[1] = h;
            // Java makes grey pictures brighter than they are.
            boolean grey = i.getColorModel().getColorSpace().getType() == java.awt.color.ColorSpace.TYPE_GRAY; int deep = i.getSampleModel().getSampleSize(0), bands = i.getRaster().getNumBands();
            for (int k = 0; k < w * h; k++) out[2 + k] = grey ? (bands > 1 ? i.getRaster().getSample(k % w, k / w, 1) * 255 / ((1 << deep) - 1) : i.getRGB(k % w, k / w) >>> 24) << 24 | i.getRaster().getSample(k % w, k / w, 0) * 255 / ((1 << deep) - 1) * 0x10101 : i.getRGB(k % w, k / w);
            return out;
        });
        BufferedImage o = new BufferedImage(Sheet.SIZE, Sheet.SIZE, BufferedImage.TYPE_INT_ARGB); o.setRGB(0, 0, Sheet.SIZE, Sheet.SIZE, all, 0, Sheet.SIZE); return o;
    }

    public static void main(String[] a) throws Exception {
        Showing.admin = System.getenv("ADMIN") != null; // an admin's gold
        skin = ImageIO.read(new File(a[0])); glow = tex("glow"); petal = tex("petal"); parts = tex("parts"); white = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB); white.setRGB(0, 0, -1); pixels = sheet(); steps = tex("glow_pixels"); ray = tex("glow_ray");
        floor = Tex.valueOf(System.getProperty("floor", "SAND")); Showing.here = floor.cell; Showing.turned = (float) Math.toRadians(Float.parseFloat(System.getProperty("turn", "0")));
        new File(a[1]).mkdirs();
        Showing.who = System.getProperty("who", "GROOVY101");
        String room = System.getProperty("room"); if (room != null) { float[] q = floats(room); Showing.room = new Room(q[0], q[1], q[1], q[1], q[1]); }
        if (a[2].equals("icons")) { icons(new File(a[1], "icons.png")); return; }
        if (a[2].equals("film")) { for (String x : a[3].split(";")) { String[] p = x.split("="); film(new File(a[1], p[0] + ".mp4"), Outfit.of(p[1]), Float.parseFloat(p[2]), p[3].equals("end") ? Showing.length(Outfit.of(p[1])) : Float.parseFloat(p[3])); } return; }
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
            int most = 0; float when = 0;
            for (float t = from; t < to; t += 20 / 30F) { faces = 0; os.write(((java.awt.image.DataBufferByte) bgr(named(frame(o, t, true))).getRaster().getDataBuffer()).getData()); if (faces > most) { most = faces; when = t; } }
            System.out.println(out.getName() + ": at most " + (most - 196) + " faces, in tick " + Math.round(when) + " (the figure alone has about 400)");
        }
        System.out.print(new String(p.getInputStream().readAllBytes())); p.waitFor();
    }

    /** -Dtitle=Hell_Gate: its name in the corner of a film. */
    static BufferedImage named(BufferedImage i) {
        String title = System.getProperty("title"); if (title == null) return i;
        var gr = i.createGraphics(); gr.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING, java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON); gr.setFont(new java.awt.Font("Arial", java.awt.Font.BOLD, H / 18)); title = title.replace('_', ' ');
        int d = Math.max(1, H / 360); gr.setColor(Color.BLACK); for (int x = -d; x <= d; x += d) for (int y = -d; y <= d; y += d) gr.drawString(title, H / 28 + x, H / 12 + y); gr.setColor(Color.WHITE); gr.drawString(title, H / 28, H / 12);
        return i;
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
        /** What is seen through comes twice: first what lies on the ground, then smoke and glass, which nobody listens to. */
        private int softs;
        @Override public VertexConsumer pixels(boolean soft) { Sink s = open(pixels); return PACK && !OLD && !(soft && softs++ > 0) ? new Hot.Ear(s) : s; }
        @Override public void done() { if (last != null) last.end(); last = null; }
    }

    static Tex floor;

    /** The same as Showing.stage, painted by the lab. */
    static BufferedImage stage(Outfit whole, float at) {
        Outfit o = Showing.played(whole, at); float ticks = o == whole ? at : at - Showing.out(whole);
        flat = true; Glow.faceScreen(); lens = 1; Hot.forget();
        java.util.Arrays.fill(depth, 0); for (int i = 0; i < W * H; i++) { r[i] = .11F; g[i] = .1F; b[i] = .19F; }
        float yaw = Float.parseFloat(System.getProperty("yaw", "0")), block = H / 5.5F * Math.min(1, 5 / o.scene().wide());
        PoseStack ps = new PoseStack(); ps.translate(0, -H * .28F, 0); ps.scale(block, block, block); ps.mulPose(Axis.XP.rotationDegrees(17));
        PlayerSkin who = new PlayerSkin(ResourceLocation.withDefaultNamespace("x"), null, null, null, PlayerSkin.Model.WIDE, true);
        Showing.solid(ps, new Sheets(1), Skin.cells(who), o, ticks, yaw, yaw, Parts.BRIGHT, Skin.Stance.head(0, 0));
        Sink light = new Sink(o.scene() == Scene.NONE ? glow : steps, true, 1); Showing.light(ps, light, Skin.cells(who), o, ticks, yaw, block, 1); light.end();
        for (int i = 0; i < 2; i++) { Sink rays = new Sink(ray, i == 1, 1); rays.tint = Glow.tint = i == 0; Showing.rays(ps, rays, o, ticks, yaw, 1); rays.end(); Glow.tint = false; }
        return picture();
    }

    static BufferedImage frame(Outfit o, float ticks, boolean day) {
        if (Boolean.getBoolean("stage")) return stage(o, ticks);
        flat = false;
        float pitch = Float.parseFloat(System.getProperty("pitch", o.scene() == Scene.NONE ? "14" : "9")), yaw = Float.parseFloat(System.getProperty("yaw", "200")) + ticks * (o.scene() == Scene.NONE ? .28F : .1F), dist = Float.parseFloat(System.getProperty("dist", o.scene() == Scene.NONE ? "5.4" : "" + o.scene().far()));
        // As in the game: the chest, moved by what the scene wants. The figure looks along z.
        Scene.Cam c = new Scene.Cam().rest(); if (ticks < o.scene().before + o.scene().after) o.scene().camera(ticks, Showing.room, c.rest()); dist *= c.near;
        Vec3 look = Vec3.directionFromRotation(pitch, yaw), at = o.scene() == Scene.NONE ? new Vec3(0, 1.5, 0) : new Vec3(c.x + c.shake * Math.sin(ticks * 2.9), 1.27 + c.y + c.shake * Math.sin(ticks * 3.7 + 1), c.z), cam = at.subtract(look.scale(dist));
        F.set((float) look.x, (float) look.y, (float) look.z); F.cross(new Vector3f(0, 1, 0), R).normalize(); R.cross(F, U).normalize(); lens = H / 2F / (float) Math.tan(Math.toRadians(35)); Glow.face(R, U);
        java.util.Arrays.fill(depth, 0);
        for (int i = 0; i < W * H; i++) { float k = (i / W) / (float) H; r[i] = day ? .52F + .2F * k : .03F + .03F * k; g[i] = day ? .7F + .14F * k : .04F + .05F * k; b[i] = day ? .95F : .1F + .06F * k; }
        night = !day; lamp = 0; if (o.scene() != Scene.NONE && !OLD && System.getProperty("lamp", "on").equals("on") && ticks < o.scene().before + o.scene().after) lamp = o.scene().lit(ticks, Showing.room, new Vector3f(), PACK) - 1;
        Glow.noon = PACK && !OLD && !night ? sun : 0;
        if (PACK) for (int i = 0; i < W * H; i++) { r[i] = (float) Math.pow(r[i], .9); g[i] = (float) Math.pow(g[i], .9); b[i] = (float) Math.pow(b[i], .9); }
        Hot.forget();
        float l = day ? 15 : 3; int around = PACK ? (day ? 0xF00000 : 0x400000 | 3 << 4) : (int) l << 4; Sink ground = new Sink(pixels, false, 1);
        for (int x = -7; x < 7; x++) for (int z = -7; z < 7; z++) { for (float[] q : new float[][] {{x, z}, {x + 1, z}, {x + 1, z + 1}, {x, z + 1}}) ground.addVertex((float) (q[0] - cam.x), (float) -cam.y, (float) (q[1] - cam.z)).setColor(floor == Tex.GRASS_SIDE ? 0xFF7DB85A : -1).setUv(Parts.u(floor.cell, q[0] == x ? .02F : 15.98F), Parts.v(floor.cell, q[1] == z ? .02F : 15.98F)).setUv1(0, 0).setUv2(around & 0xFFFF, around >> 16).setNormal(0, 1, 0); }
        ground.end();
        if (Showing.room.roofed()) { Sink roof = new Sink(pixels, false, 1); for (int x = -5; x < 5; x++) for (int z = -5; z < 1; z++) for (float[] q : new float[][] {{x, z}, {x + 1, z}, {x + 1, z + 1}, {x, z + 1}}) roof.addVertex((float) (q[0] - cam.x), (float) (Showing.room.up() - cam.y), (float) (q[1] - cam.z)).setColor(-1).setUv(Parts.u(Tex.SPRUCE.cell, q[0] == x ? .02F : 15.98F), Parts.v(Tex.SPRUCE.cell, q[1] == z ? .02F : 15.98F)).setUv1(0, 0).setUv2(around & 0xFFFF, around >> 16).setNormal(0, 1, 0); roof.end(); }
        PoseStack ps = new PoseStack(); ps.translate(-cam.x, -cam.y, -cam.z);
        PlayerSkin who = new PlayerSkin(ResourceLocation.withDefaultNamespace("x"), null, null, null, PlayerSkin.Model.WIDE, true);
        Showing.solid(ps, new Sheets(1), Skin.cells(who), o, ticks, 0, 0, around, Skin.Stance.head(0, 0));
        Sink light = new Sink(o.scene() == Scene.NONE ? glow : steps, true, 1); if (PACK) { if (OLD) light.dust(); else light.eyes(); }
        Showing.light(ps, PACK && !OLD ? new Hot.Light(light) : light, Skin.cells(who), o, ticks, 0, 1, 1); light.end();
        if (!OLD) {
            Sink body = new Sink(ray, false, 1); body.tint = true; Glow.tint = true; Showing.rays(ps, body, o, ticks, 0, 1); body.end(); Glow.tint = false;
            Sink rays = new Sink(ray, true, 1); if (PACK) rays.eyes(); Showing.rays(ps, PACK ? new Hot.Light(rays) : rays, o, ticks, 0, 1); rays.end();
        }
        if (PACK && !OLD) { Sink more = new Sink(pixels, true, 1).eyes(); more.same = true; Hot.shine(more); more.end(); }
        return picture();
    }

    /** The end of the pack: bloom, then the curve that turns light into a picture. */
    static BufferedImage develop() {
        float[][] c = {r, g, b}; BufferedImage o = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB); float[][] out = new float[3][W * H];
        for (int k = 0; k < 3; k++) {
            float[] in = new float[W * H], sum = new float[W * H]; for (int i = 0; i < W * H; i++) in[i] = (float) Math.pow(Math.max(0, c[k][i]), 2.2);
            for (int n = 0; n < 6; n++) { float[] blur = blur(in, Math.max(1, W * (2 << n) / 640)); for (int i = 0; i < W * H; i++) sum[i] += blur[i] * .155F; }
            for (int i = 0; i < W * H; i++) out[k][i] = Mth.lerp(.12F, in[i], sum[i]);
        }
        double a = 1.05, mA = Math.pow(8, a), iA = Math.pow(.25, a), HM1 = mA * .25, HM2 = mA - iA, B = (-iA + HM1) / (HM2 * .25), C = (mA * iA - HM1 * iA) / (HM2 * .25);
        for (int i = 0; i < W * H; i++) {
            double lum = .299 * out[0][i] + .587 * out[1][i] + .114 * out[2][i], w = Mth.clamp(lum / 16, 0, 1), white = w * w * (3 - 2 * w); int rgb = 0;
            for (int k = 0; k < 3; k++) { double x = out[k][i], y = Math.pow(x, a) / (Math.pow(x, a) * B + C); y = y < .0031308 ? 12.92 * y : 1.055 * Math.pow(y, 1 / 2.4) - .055; rgb = rgb << 8 | c((float) (y + (1 - y) * white)); }
            o.setRGB(i % W, i / W, rgb);
        }
        return o;
    }
    static float[] blur(float[] in, int n) { float[] a = in.clone(); for (int pass = 0; pass < 2; pass++) { a = row(a, n, 1, W, H, W); a = row(a, n, W, H, W, 1); } return a; }
    static float[] row(float[] in, int n, int step, int len, int rows, int next) {
        float[] o = new float[in.length];
        for (int j = 0; j < rows; j++) { float sum = 0; int base = j * next; for (int i = -n; i <= n; i++) sum += in[base + Mth.clamp(i, 0, len - 1) * step]; for (int i = 0; i < len; i++) { o[base + i * step] = sum / (2 * n + 1); sum += in[base + Math.min(len - 1, i + n + 1) * step] - in[base + Math.max(0, i - n) * step]; } }
        return o;
    }

    static BufferedImage picture() { if (PACK && !flat) return develop(); BufferedImage o = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB); for (int i = 0; i < W * H; i++) o.setRGB(i % W, i / W, c(r[i]) << 16 | c(g[i]) << 8 | c(b[i])); return o; }

    static void icons(File out) throws Exception {
        flat = true; Glow.face(new Vector3f(1, 0, 0), new Vector3f(0, 1, 0)); Glow.faceScreen(); lens = 1;
        List<String> ids = new ArrayList<>(); for (Style s : Style.values()) ids.add(s.name()); for (Reveal x : Reveal.values()) if (x != Reveal.NONE) ids.add(x.name()); for (Mark x : Mark.values()) if (x != Mark.NONE) ids.add(x.name()); for (Scene x : Scene.ALL) ids.add(x.id);
        BufferedImage sheet = new BufferedImage(W * 8, H * 5, BufferedImage.TYPE_INT_RGB); var gr = sheet.createGraphics();
        for (int n = 0; n < ids.size(); n++) {
            java.util.Arrays.fill(depth, 0); for (int i = 0; i < W * H; i++) { r[i] = .11F; g[i] = .1F; b[i] = .19F; }
            Reveal v = Reveal.find(ids.get(n)); Mark m = Mark.find(ids.get(n)); Scene sc = Scene.find(ids.get(n)); boolean wind = v == Reveal.NONE && m == Mark.NONE && sc == Scene.NONE; Style s = Style.find(ids.get(n)); float size = 230;
            PoseStack ps = new PoseStack(); ps.scale(size, size, size); ps.mulPose(Axis.XP.rotationDegrees(wind ? 0 : m != Mark.NONE ? 52 : 12));
            if (sc != Scene.NONE) Scene.surfaces(ps, 0, 0, 0, 0, Tex.DIRT.cell); Sink k = new Sink(sc != Scene.NONE ? pixels : wind && s == Style.PETALS ? petal : parts, false, 1); if (sc != Scene.NONE) sc.icon(ps, k, -1); else if (wind) Showing.picture(ps, k, s, -1); else Showing.picture(ps, k, v, m, -1); k.end(); Scene.done();
            if (wind) { Sink l = new Sink(glow, true, 1); Showing.shine(ps, l, s, -1, size, 1); l.end(); }
            gr.drawImage(picture(), n % 8 * W, n / 8 * H, null); gr.setColor(Color.WHITE); gr.drawString(ids.get(n), n % 8 * W + 8, n / 8 * H + 16);
        }
        ImageIO.write(sheet, "png", out);
    }

    static int c(float x) { return Math.max(0, Math.min(255, (int) (x * 255))); }
}
