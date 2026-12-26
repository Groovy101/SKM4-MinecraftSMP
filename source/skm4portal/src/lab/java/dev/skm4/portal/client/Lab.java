package dev.skm4.portal.client;

import dev.skm4.portal.Theme;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Looks at the figure's movements without the game: sheets of pictures from the scene's own camera and from the side.
 * Lab SKIN FOLDER [THEME,THEME] [PICTURES A SECOND]   see tools/lab.sh
 */
public final class Lab {
    static BufferedImage skin;
    /** Where each part is on a skin: left edge, top edge. Width, height and depth follow from the box. */
    static final int[][] UV = {{0, 0}, {16, 16}, {40, 16}, {32, 48}, {0, 16}, {16, 48}};

    public static void main(String[] a) throws Exception {
        skin = ImageIO.read(new File(a[0]));
        new File(a[1]).mkdirs();
        float fps = a.length > 3 ? Float.parseFloat(a[3]) : 10;
        for (Theme t : Theme.values()) {
            if (t == Theme.DROP || a.length > 2 && !("," + a[2] + ",").contains("," + t.name() + ",")) continue;
            for (int view = 0; view < 2; view++) { sheet(t, view, false, fps, new File(a[1], t.name().toLowerCase() + (view == 0 ? "" : "-side") + ".png")); if (view == 0) sheet(t, view, true, 16, new File(a[1], t.name().toLowerCase() + "-short.png")); }
        }
    }

    static void sheet(Theme t, int view, boolean brief, float fps, File out) throws Exception {
        float reach = t.falls() ? 0 : 2.2F, high = 3.3F;
        Act act = Act.of(t, reach, high, 1, brief);
        int w = 300, h = 210, all = (int) (act.back * fps) + 1, cols = 6, rows = (all + cols - 1) / cols;
        BufferedImage sheet = new BufferedImage(w * cols, h * rows, BufferedImage.TYPE_INT_RGB);
        var g = sheet.createGraphics();
        for (int i = 0; i < all; i++) {
            float s = i / fps;
            BufferedImage p = frame(act, t, s, reach, high, view, w, h);
            g.drawImage(p, i % cols * w, i / cols * h, null);
            g.setColor(Color.BLACK);
            g.drawString(String.format("%.2f", s), i % cols * w + 6, i / cols * h + 14);
        }
        ImageIO.write(sheet, "png", out);
    }

    /** The portal stands at z = 0, the way out is +z, which is yaw 0. */
    static BufferedImage frame(Act act, Theme t, float s, float reach, float high, int view, int w, int h) {
        Shot.Look l = Shot.at(act, s, new Vec3(0, 0, 0), 0, new Vec3(0, 0, reach), high, 1, 0, switch (t) { case ELYTHIA, CAVARYN -> 50; case THORAXIS, OTHER -> 34; case NETHER, DEEP -> 40; default -> 30; }, 8, 4.4F);
        Vec3 look = Vec3.directionFromRotation(l.pitch(), l.yaw());
        View v = view == 0 ? new View(l.focus().subtract(look.scale(l.dist())), l.yaw(), l.pitch(), 0, 60) : new View(new Vec3(6, 1.2, reach / 2), 90, 0, 0, 42);
        Raster.begin(w, h, v, 0x9FB8C8);
        Matrix4f id = new Matrix4f();
        for (int x = -6; x < 7; x++) for (int z = -4; z < 8; z++) Raster.box(id, Vec3.ZERO, x - 0.5, -1, z, new float[] {0, 0, 0, 1, 1, 1}, 0x9A8F80, 0, 1);
        if (!t.falls()) for (int y = 0; y < 4; y++) for (int x = -2; x < 3; x++) if (y == 3 || x == -2 || x == 2) Raster.box(id, Vec3.ZERO, x - 0.5, y, -0.5, new float[] {0, 0, 0, 1, 1, 1}, 0x3A2E55, 0, 1);
        Pose p = act.at(s);
        Matrix4f body = new Matrix4f().translate(p.get(Pose.Ch.S), p.get(Pose.Ch.U), p.get(Pose.Ch.F)).mul(p.body());
        for (int i = 0; i < 6; i++) part(p.part(i, body), Pose.BOXES[i], UV[i], t.falls() ? high : 99, t.falls() ? -99 : 0);
        BufferedImage o = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        o.setRGB(0, 0, w, h, Raster.px, 0, w);
        return o;
    }

    /** Cut into small tiles, so that what is behind the portal can be left out. */
    static void part(Matrix4f m, float[] b, int[] uv, float under, float before) {
        float dx = b[3] - b[0], dy = b[4] - b[1], dz = b[5] - b[2];
        // side: corner, across, down, place on the skin, size
        Object[][] f = {
                {new float[] {b[0], b[1], b[2]}, new float[] {1, 0, 0}, new float[] {0, 1, 0}, uv[0] + dz, uv[1] + dz, dx, dy},
                {new float[] {b[3], b[1], b[5]}, new float[] {-1, 0, 0}, new float[] {0, 1, 0}, uv[0] + dz + dx + dz, uv[1] + dz, dx, dy},
                {new float[] {b[0], b[1], b[5]}, new float[] {0, 0, -1}, new float[] {0, 1, 0}, (float) uv[0], uv[1] + dz, dz, dy},
                {new float[] {b[3], b[1], b[2]}, new float[] {0, 0, 1}, new float[] {0, 1, 0}, uv[0] + dz + dx, uv[1] + dz, dz, dy},
                {new float[] {b[0], b[1], b[5]}, new float[] {1, 0, 0}, new float[] {0, 0, -1}, uv[0] + dz, (float) uv[1], dx, dz},
                {new float[] {b[0], b[4], b[5]}, new float[] {1, 0, 0}, new float[] {0, 0, -1}, uv[0] + dz + dx, (float) uv[1], dx, dz}};
        for (Object[] s : f) {
            float[] c = (float[]) s[0], x = (float[]) s[1], y = (float[]) s[2];
            float u0 = (Float) s[3], v0 = (Float) s[4], w = (Float) s[5], h = (Float) s[6];
            Vector3f n = m.transformDirection(new Vector3f(x[1] * y[2] - x[2] * y[1], x[2] * y[0] - x[0] * y[2], x[0] * y[1] - x[1] * y[0])).normalize();
            float light = 0.78F + 0.2F * Math.abs(n.y) + 0.08F * n.x;
            for (int i = 0; i < w; i++) for (int j = 0; j < h; j++) {
                int argb = skin.getRGB(Math.min(63, (int) u0 + i) * skin.getWidth() / 64, Math.min(63, (int) v0 + j) * skin.getWidth() / 64);
                Vector3f[] q = new Vector3f[4];
                Vector3f mid = new Vector3f();
                for (int k = 0; k < 4; k++) {
                    float a = i + (k == 1 || k == 2 ? 1 : 0), d = j + (k >= 2 ? 1 : 0);
                    q[k] = m.transformPosition(new Vector3f(c[0] + x[0] * a + y[0] * d, c[1] + x[1] * a + y[1] * d, c[2] + x[2] * a + y[2] * d));
                    mid.add(q[k]);
                }
                if (mid.y / 4 > under || mid.z / 4 < before) continue;
                for (Vector3f k : q) k.sub((float) Raster.cam.x, (float) Raster.cam.y, (float) Raster.cam.z);
                Raster.face(q[0], q[1], q[2], q[3], Raster.shade(argb & 0xFFFFFF, light), null, null);
            }
        }
    }
}
