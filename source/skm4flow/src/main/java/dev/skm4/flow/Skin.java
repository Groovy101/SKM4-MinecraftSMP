package dev.skm4.flow;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.util.RandomSource;
import org.joml.Vector3f;

/** A player as about 200 small cubes, each wearing its own patch of the skin. Units are skin pixels, y points down. */
final class Skin {
    enum Limb {
        HEAD(0, 0, 0, -4, -8, -4, 8, 8, 8, 0, 0, 32, 0, 0.5F),
        BODY(0, 0, 0, -4, 0, -2, 8, 12, 4, 16, 16, 16, 32, 0.25F),
        RIGHT_ARM(-5, 2, 0, -3, -2, -2, 4, 12, 4, 40, 16, 40, 32, 0.25F),
        LEFT_ARM(5, 2, 0, -1, -2, -2, 4, 12, 4, 32, 48, 48, 48, 0.25F),
        RIGHT_LEG(-1.9F, 12, 0, -2, 0, -2, 4, 12, 4, 0, 16, 0, 32, 0.25F),
        LEFT_LEG(1.9F, 12, 0, -2, 0, -2, 4, 12, 4, 16, 48, 0, 48, 0.25F);

        final float px, py, pz, x, y, z, puff;
        final int w, h, d, u, v, u2, v2;

        Limb(float px, float py, float pz, float x, float y, float z, int w, int h, int d, int u, int v, int u2, int v2, float puff) {
            this.px = px; this.py = py; this.pz = pz; this.x = x; this.y = y; this.z = z;
            this.w = w; this.h = h; this.d = d; this.u = u; this.v = v; this.u2 = u2; this.v2 = v2; this.puff = puff;
        }
    }

    /** One visible or filler side: corner offsets come from the direction, uv in pixels for the skin and its outer layer. */
    private record Side(int dir, float u0, float v0, float u1, float v1, boolean outer) {}

    static final class Cell {
        final Limb limb;
        final float x, y, z, hx, hy, hz;
        final Side[] sides;
        /** Random numbers of this cube, 0 to 1, and its height in the body: 0 at the feet, 1 at the top of the head. */
        final float r1, r2, r3, rise;

        private Cell(Limb limb, float x, float y, float z, float hx, float hy, float hz, Side[] sides, RandomSource r) {
            this.limb = limb; this.x = x; this.y = y; this.z = z; this.hx = hx; this.hy = hy; this.hz = hz; this.sides = sides;
            r1 = r.nextFloat(); r2 = r.nextFloat(); r3 = r.nextFloat();
            rise = Flow.clamp((24 - (limb.py + y)) / 32F);
        }
    }

    /** Where a cube is right now: moved (skin pixels), turned (radians), scaled, and how white it glows. */
    static final class Pose {
        float dx, dy, dz, spin, size = 1, glow;
        /** white: without shining. tint: a colour over the skin. */
        float white;
        int tint = 0xFFFFFF;

        void rest() { dx = dy = dz = spin = glow = white = 0; size = 1; tint = 0xFFFFFF; }
    }

    /**
     * How the limbs are held, in degrees. lift, leftOut: the arms sideways, 0 hanging to 180 straight up. The swings: below 0 forwards, -90 straight ahead, -180 up.
     * rightLeg, leftLeg: the legs in the same way; rightApart, leftApart: outwards.
     */
    static final class Stance {
        float headYaw, headPitch, headTilt, lift, rightSwing, leftOut, leftSwing, rightLeg, leftLeg, rightApart, leftApart;
        static Stance head(float yaw, float pitch) { Stance s = new Stance(); s.headYaw = yaw; s.headPitch = pitch; return s; }
    }

    /** PLAIN glows white. GOLD is the same in gold, and SHELL the golden cubes around it, drawn with the white texture. */
    enum Look { PLAIN, GOLD, SHELL }

    /** The light around the loose cubes, with a short tail behind each. unit: size of a skin pixel where it is drawn. */
    static void halo(PoseStack ps, VertexConsumer vc, Cell[] cells, java.util.function.Function<Float, Motion> motion, float t, float unit,
                     int rgb, float strength) {
        Pose p = new Pose();
        for (int tail = 0; tail < 4; tail++) {
            float back = t - tail * 0.022F;
            if (back <= 0) break;
            Motion m = motion.apply(back);
            for (Cell c : cells) {
                p.rest();
                m.place(c, p);
                float away = Flow.clamp((Math.abs(p.dx) + Math.abs(p.dy) + Math.abs(p.dz)) / 9);
                // At rest two hundred lights lie on top of each other, so there each one is faint and the tail is gone.
                float a = p.glow * Math.min(1, p.size) * (tail == 0 ? 0.05F + 0.33F * away : away * (0.17F - tail * 0.04F)) * strength;
                if (a < 0.01F) continue;
                ps.pushPose();
                ps.translate(c.limb.px + c.x + p.dx, c.limb.py + c.y + p.dy, c.limb.pz + c.z + p.dz);
                Glow.add(ps, vc, unit * (6.2F - tail) * (0.6F + 0.4F * p.size), rgb, a);
                ps.popPose();
            }
        }
    }

    interface Motion { void place(Cell c, Pose p); }

    private static final Cell[] WIDE = build(false), SLIM = build(true);

    private Skin() {}

    static Cell[] cells(PlayerSkin skin) { return skin.model() == PlayerSkin.Model.SLIM ? SLIM : WIDE; }

    private static Cell[] build(boolean slim) {
        List<Cell> out = new ArrayList<>();
        RandomSource r = RandomSource.create(4);
        for (Limb l : Limb.values()) {
            boolean arm = l == Limb.RIGHT_ARM || l == Limb.LEFT_ARM;
            int w = slim && arm ? 3 : l.w;
            float x0 = slim && l == Limb.RIGHT_ARM ? -2 : l.x;
            int nx = l.w / 2, ny = l.h / 2, nz = l.d / 2;
            float sx = (float) w / nx;
            for (int i = 0; i < nx; i++) for (int j = 0; j < ny; j++) for (int k = 0; k < nz; k++) {
                float a = i * sx, b = j * 2, c = k * 2;
                List<Side> outer = new ArrayList<>();
                int d = l.d;
                // The usual unfolded box of a skin: the front starts at (d, d), the sides fold around it.
                if (k == 0) outer.add(new Side(0, d + a, d + b, d + a + sx, d + b + 2, true));
                if (k == nz - 1) outer.add(new Side(1, 2 * d + w + (w - a), d + b, 2 * d + w + (w - a - sx), d + b + 2, true));
                if (i == 0) outer.add(new Side(2, d - c, d + b, d - c - 2, d + b + 2, true));
                if (i == nx - 1) outer.add(new Side(3, d + w + c, d + b, d + w + c + 2, d + b + 2, true));
                if (j == 0) outer.add(new Side(4, d + a, d - c, d + a + sx, d - c - 2, true));
                if (j == ny - 1) outer.add(new Side(5, d + w + a, d - c, d + w + a + sx, d - c - 2, true));
                if (outer.isEmpty()) continue;
                Side look = outer.get(0);
                Side[] all = new Side[6];
                for (int dir = 0; dir < 6; dir++) all[dir] = new Side(dir, look.u0, look.v0, look.u1, look.v1, false);
                for (Side s : outer) all[s.dir] = s;
                out.add(new Cell(l, x0 + a + sx / 2, l.y + b + 1, l.z + c + 1, sx / 2, 1, 1, all, r));
            }
        }
        return out.toArray(Cell[]::new);
    }

    /** To the joint of a limb, turned as it is held. */
    static void joint(PoseStack ps, Limb at, Stance st) {
        // The joint sits inside the arm. Lifted, the arm would turn into the chest, so the shoulder moves out with it.
        float up = at == Limb.RIGHT_ARM ? Flow.smooth(st.lift / 130) : at == Limb.LEFT_ARM ? Flow.smooth(st.leftOut / 130) : 0, out = at == Limb.LEFT_ARM ? 2.1F : -2.1F;
        ps.translate(at.px + out * up, at.py - 0.4F * up, at.pz);
        switch (at) {
            case HEAD -> { ps.mulPose(Axis.YP.rotationDegrees(st.headYaw)); ps.mulPose(Axis.XP.rotationDegrees(st.headPitch)); ps.mulPose(Axis.ZP.rotationDegrees(st.headTilt)); }
            case RIGHT_ARM -> turn(ps, st.lift, st.rightSwing);
            case LEFT_ARM -> turn(ps, -st.leftOut, st.leftSwing);
            case RIGHT_LEG -> turn(ps, st.rightApart, st.rightLeg);
            case LEFT_LEG -> turn(ps, -st.leftApart, st.leftLeg);
            default -> {}
        }
    }

    private static void turn(PoseStack ps, float out, float swing) {
        if (out != 0) ps.mulPose(Axis.ZP.rotationDegrees(out));
        if (swing != 0) ps.mulPose(Axis.XP.rotationDegrees(swing));
    }

    static void draw(PoseStack ps, VertexConsumer vc, Cell[] cells, Motion motion, int light, Stance st, Look look) {
        Pose p = new Pose();
        Limb at = null;
        for (Cell c : cells) {
            if (c.limb != at) {
                if (at != null) ps.popPose();
                at = c.limb;
                ps.pushPose();
                joint(ps, at, st);
            }
            p.rest();
            motion.place(c, p);
            if (p.size <= 0.02F) continue;
            ps.pushPose();
            ps.translate(c.x + p.dx, c.y + p.dy, c.z + p.dz);
            if (p.spin != 0) ps.mulPose(new org.joml.Quaternionf().rotationAxis(p.spin, axis(c)));
            if (p.size != 1) ps.scale(p.size, p.size, p.size);
            if (look == Look.SHELL) {
                if (p.glow > 0.5F) spark(ps, vc, 1.08F, 0xFF000000 | (c.r2 < 0.3F ? 0xFFE08A : Flow.GOLD));
                ps.popPose();
                continue;
            }
            boolean loose = p.spin != 0;
            int overlay = OverlayTexture.pack(look == Look.GOLD ? p.white : Math.max(p.glow, p.white), false);
            int tint = look == Look.GOLD ? net.minecraft.util.FastColor.ARGB32.lerp(Flow.clamp(p.glow), 0xFF000000 | p.tint, 0xFFFFC23A) : 0xFF000000 | p.tint;
            // Close to the body the light is the light of the place, while flying the cube shines by itself.
            int glow = (int) (15 * Flow.clamp(p.glow * 1.3F));
            int lit = Math.max(light & 0xF0, glow << 4) | Math.max(light >> 16 & 0xF0, glow << 4) << 16;
            for (Side s : c.sides) {
                if (!s.outer && !loose) continue;
                side(ps.last(), vc, c, s, 0, c.limb.u, c.limb.v, lit, overlay, tint);
                if (s.outer) side(ps.last(), vc, c, s, c.limb.puff, c.limb.u2, c.limb.v2, lit, overlay, tint);
            }
            ps.popPose();
        }
        if (at != null) ps.popPose();
    }

    private static Vector3f axis(Cell c) { return new Vector3f(c.r1 - 0.5F, c.r2 - 0.5F, c.r3 - 0.45F).normalize(); }

    private static void side(PoseStack.Pose ps, VertexConsumer vc, Cell c, Side s, float puff, int u, int v, int light, int overlay, int tint) {
        float x = c.hx + puff, y = c.hy + puff, z = c.hz + puff;
        // Only push the layer out, do not widen it: neighbouring patches would overlap and flicker.
        if (puff > 0) {
            if (s.dir < 2) { x = c.hx; y = c.hy; } else if (s.dir < 4) { y = c.hy; z = c.hz; } else { x = c.hx; z = c.hz; }
        }
        float u0 = (u + s.u0) / 64F, u1 = (u + s.u1) / 64F, v0 = (v + s.v0) / 64F, v1 = (v + s.v1) / 64F;
        switch (s.dir) {
            case 0 -> quad(ps, vc, -x, -y, -z, x, -y, -z, x, y, -z, -x, y, -z, u0, v0, u1, v1, 0, 0, -1, light, overlay, tint);
            case 1 -> quad(ps, vc, -x, -y, z, x, -y, z, x, y, z, -x, y, z, u0, v0, u1, v1, 0, 0, 1, light, overlay, tint);
            case 2 -> quad(ps, vc, -x, -y, -z, -x, -y, z, -x, y, z, -x, y, -z, u0, v0, u1, v1, -1, 0, 0, light, overlay, tint);
            case 3 -> quad(ps, vc, x, -y, -z, x, -y, z, x, y, z, x, y, -z, u0, v0, u1, v1, 1, 0, 0, light, overlay, tint);
            case 4 -> quad(ps, vc, -x, -y, -z, x, -y, -z, x, -y, z, -x, -y, z, u0, v0, u1, v1, 0, -1, 0, light, overlay, tint);
            default -> quad(ps, vc, -x, y, -z, x, y, -z, x, y, z, -x, y, z, u0, v0, u1, v1, 0, 1, 0, light, overlay, tint);
        }
    }

    private static void quad(PoseStack.Pose ps, VertexConsumer vc, float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz,
                             float u0, float v0, float u1, float v1, float nx, float ny, float nz, int light, int overlay, int tint) {
        if (Cut.on()) {
            Cut.face(ps, (x, y, z, u, v) -> vc.addVertex(x, y, z).setColor(tint).setUv(u, v).setOverlay(overlay).setLight(light).setNormal(ps, nx, ny, nz),
                    ax, ay, az, u0, v0, bx, by, bz, u1, v0, cx, cy, cz, u1, v1, dx, dy, dz, u0, v1);
            return;
        }
        vertex(ps, vc, ax, ay, az, u0, v0, nx, ny, nz, light, overlay, tint);
        vertex(ps, vc, bx, by, bz, u1, v0, nx, ny, nz, light, overlay, tint);
        vertex(ps, vc, cx, cy, cz, u1, v1, nx, ny, nz, light, overlay, tint);
        vertex(ps, vc, dx, dy, dz, u0, v1, nx, ny, nz, light, overlay, tint);
    }

    private static void vertex(PoseStack.Pose ps, VertexConsumer vc, float x, float y, float z, float u, float v,
                               float nx, float ny, float nz, int light, int overlay, int tint) {
        vc.addVertex(ps, x, y, z).setColor(tint).setUv(u, v).setOverlay(overlay).setLight(light).setNormal(ps, nx, ny, nz);
    }

    /** A plain glowing cube, for the sparks around the pop. Uses the same kind of vertices with a white texture. */
    static void spark(PoseStack ps, VertexConsumer vc, float half, int argb) {
        PoseStack.Pose p = ps.last();
        float h = half;
        float[][] f = {
                {-h, -h, -h, h, -h, -h, h, h, -h, -h, h, -h, 0, 0, -1}, {-h, -h, h, h, -h, h, h, h, h, -h, h, h, 0, 0, 1},
                {-h, -h, -h, -h, -h, h, -h, h, h, -h, h, -h, -1, 0, 0}, {h, -h, -h, h, -h, h, h, h, h, h, h, -h, 1, 0, 0},
                {-h, -h, -h, h, -h, -h, h, -h, h, -h, -h, h, 0, -1, 0}, {-h, h, -h, h, h, -h, h, h, h, -h, h, h, 0, 1, 0}};
        for (float[] q : f) for (int i = 0; i < 4; i++)
            vc.addVertex(p, q[i * 3], q[i * 3 + 1], q[i * 3 + 2]).setColor(argb).setUv(0.5F, 0.5F)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(p, q[12], q[13], q[14]);
    }

    /** Cubes swirl down and build the body from the feet up. t runs 0 to 1. */
    static Motion gather(float t) {
        return (c, p) -> {
            float start = c.rise * 0.42F + c.r1 * 0.14F;
            float k = Flow.clamp((t - start) / 0.44F);
            if (k <= 0) { p.size = 0; return; }
            float far = 1 - Flow.smooth(k);
            float turn = far * (3.2F + c.r2 * 2.2F) + c.r1 * 6.28F;
            float reach = far * (22 + c.r3 * 30);
            p.dx = (float) Math.cos(turn) * reach;
            p.dz = (float) Math.sin(turn) * reach;
            p.dy = -far * (34 + c.r2 * 62);
            p.spin = far * (5 + c.r3 * 6);
            if (k >= 1) p.spin = 0;
            p.size = Flow.clamp(k * 5) * (1 + 0.55F * (float) Math.sin(Math.PI * k));
            p.glow = 1 - Flow.smooth((k - 0.55F) / 0.45F);
            // The whole figure lights up once more just before it becomes the real player.
            p.glow = Math.max(p.glow, Flow.smooth((t - 0.84F) / 0.1F));
        };
    }

    /** The body lights up, swells and flies apart upwards. t runs 0 to 1. */
    static Motion scatter(float t) {
        return (c, p) -> {
            float k = Flow.clamp((t - 0.24F - c.r1 * 0.08F) / 0.68F);
            p.glow = Flow.clamp(t / 0.2F);
            if (k <= 0) return;
            float fly = Flow.out(k);
            float cx = c.limb.px + c.x, cz = c.limb.pz + c.z;
            float len = Math.max(1, (float) Math.sqrt(cx * cx + cz * cz));
            float push = fly * (14 + c.r2 * 34);
            p.dx = cx / len * push + (c.r3 - 0.5F) * 30 * fly;
            p.dz = cz / len * push + (c.r1 - 0.5F) * 30 * fly;
            p.dy = -(fly * (10 + c.r3 * 26) + k * k * (30 + c.rise * 30));
            p.spin = k * (4 + c.r2 * 7) + 0.001F;
            p.size = (1 + 0.35F * (float) Math.sin(Math.PI * Math.min(1, k * 2))) * (1 - Flow.in((k - 0.35F) / 0.65F));
        };
    }

    /** No flying: the body grows where it stands, from the feet up, inside the petals. */
    static Motion grow(float t) {
        return (c, p) -> {
            float k = (t - 0.5F - c.rise * 0.34F - c.r1 * 0.04F) / 0.1F;
            if (k <= 0) { p.size = 0; return; }
            p.size = Flow.pop(k);
            p.glow = Math.max(1 - Flow.smooth((k - 0.6F) / 1.4F), Flow.smooth((t - 0.92F) / 0.06F));
        };
    }

    /** The other way: it goes piece by piece from the head down while the petals carry it off. */
    static Motion wither(float t) {
        return (c, p) -> {
            p.glow = Flow.clamp(t / 0.14F);
            p.size = 1 - Flow.smooth((t - 0.12F - (1 - c.rise) * 0.3F - c.r1 * 0.04F) / 0.1F);
        };
    }

    /** Built by a machine: line after line from the feet up, each one jumps into its place, and the whole picture fails twice before it holds. t runs 0 to 1. */
    static Motion slices(float t) {
        return (c, p) -> {
            int line = (int) (c.rise * 16);
            float k = (t - 0.3F - line * 0.032F) / 0.12F;
            boolean fails = (t > 0.86F && t < 0.885F || t > 0.925F && t < 0.945F) && (line + (t > 0.9F ? 1 : 0)) % 2 == 0;
            if (k <= 0 || fails) { p.size = 0; return; }
            if (k < 1) {
                float step = (float) Math.floor((1 - k) * 4) / 4;
                p.dx = (line % 2 == 0 ? 9 : -9) * step + (c.r1 - 0.5F) * 6 * step;
                p.dz = (c.r2 - 0.5F) * 10 * step;
            }
            p.glow = Math.max(1 - Flow.smooth((k - 0.4F) / 2), t > 0.84F && t < 0.95F ? 0.5F : 0);
        };
    }

    /** And taken apart again, from the head down. */
    static Motion unslice(float t) {
        return (c, p) -> {
            int line = (int) (c.rise * 16);
            float k = (t - 0.12F - (16 - line) * 0.03F) / 0.14F;
            p.glow = Flow.clamp(t / 0.14F);
            if (k <= 0) return;
            if (k >= 1) { p.size = 0; return; }
            float step = (float) Math.ceil(k * 4) / 4;
            p.dx = (line % 2 == 0 ? 12 : -12) * step;
            p.size = 1 - 0.5F * step;
        };
    }

    /** What the cubes of the skin do while the wind blows. With cubes they join in a little after the petals. */
    static Motion form(float t) { return FlowConfig.cubes() ? gather(Flow.clamp((t - 0.24F) / 0.76F)) : grow(t); }

    static Motion leave(float t) { return FlowConfig.cubes() ? scatter(t) : wither(t); }

    static final Motion STILL = (c, p) -> {};
}
