package dev.skm4.flow;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.Random;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Every special entrance through every tick, in many rooms, near and far, on the stage and in the world: nothing may throw, no corner may be nowhere, and at the landing the figure is at rest. */
public final class Check {
    static int bad, corners, faces;
    static String where;

    static final VertexConsumer LOOK = new VertexConsumer() {
        @Override public VertexConsumer addVertex(float x, float y, float z) { corners++; if (!Float.isFinite(x + y + z) || Math.abs(x) + Math.abs(y) + Math.abs(z) > 4000) fail("a corner at " + x + " " + y + " " + z); return this; }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) { if ((r | g | b | a) < 0 || (r | g | b | a) > 255) fail("colour " + r + " " + g + " " + b + " " + a); return this; }
        @Override public VertexConsumer setUv(float u, float v) { if (!(u >= -0.001F && u <= 1.001F && v >= -0.001F && v <= 1.001F)) fail("off the sheet: " + u + " " + v); return this; }
        @Override public VertexConsumer setUv1(int u, int v) { return this; }
        @Override public VertexConsumer setUv2(int u, int v) { return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { if (!Float.isFinite(x + y + z)) fail("normal"); return this; }
    };

    /** Light must end at the ceiling, and its picture repeats. */
    static final class Rays implements VertexConsumer {
        final Matrix4f back; final Room room; final Vector3f at = new Vector3f();
        Rays(Matrix4f pose, Room room) { back = pose.invert(new Matrix4f()); this.room = room; }
        @Override public VertexConsumer addVertex(float x, float y, float z) {
            corners++;
            back.transformPosition(at.set(x, y, z));
            if (!Float.isFinite(x + y + z)) fail("light at " + x + " " + y + " " + z);
            else if (at.y > room.up() + 0.6F || at.y < -1.5F) fail("light at a height of " + at.y);
            else if (Math.abs(at.x) > Math.max(2.4F, room.sides() + 0.7F) || at.z < -Math.max(2.4F, room.back() + 0.9F)) fail("light behind a wall: " + at.x + " " + at.z);
            return this;
        }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) { return LOOK.setColor(r, g, b, a); }
        @Override public VertexConsumer setUv(float u, float v) { if (!Float.isFinite(u + v)) fail("picture of the light"); return this; }
        @Override public VertexConsumer setUv1(int u, int v) { return this; }
        @Override public VertexConsumer setUv2(int u, int v) { return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { return this; }
    }

    static void fail(String what) { if (bad++ < 25) System.out.println("BAD " + where + ": " + what); }

    /** The scene must end up in front of the camera, whichever way the player looks, and whoever stands between the two is found, from every side. */
    private static void stage() {
        where = "stage";
        for (int own = -540; own <= 540; own += 7) for (int camera = -720; camera <= 720; camera += 5) {
            float scene = Stage.turned(own, camera), off = Stage.wrap(camera - scene - 180), was = Stage.wrap(camera - own - 180);
            if (off < Stage.LEFT - 0.01F || off > Stage.RIGHT + 0.01F) fail("player " + own + ", camera " + camera + ": " + off + " degrees beside the front");
            if (was >= Stage.LEFT && was <= Stage.RIGHT && Math.abs(scene - own) > 0.01F) fail("player " + own + ", camera " + camera + ": turned for nothing");
        }
        for (int yaw = -180; yaw < 180; yaw += 15) {
            // Where the camera is, seen from the player, as in Rig.view.
            double a = Math.toRadians(yaw), x = Math.sin(a), z = -Math.cos(a), sx = Math.cos(a), sz = Math.sin(a);
            if (!Stage.inWay(x * 4.2, z * 4.2, yaw, 4.7, 50, 0.3)) fail("yaw " + yaw + ": somebody right before the lens is seen");
            if (!Stage.inWay(x * 4 + sx, z * 4 + sz, yaw, 4.7, 50, 0.3)) fail("yaw " + yaw + ": somebody beside the line is seen");
            if (!Stage.inWay(-x * 2, -z * 2, yaw, 4.7, 50, 0.3)) fail("yaw " + yaw + ": somebody in the middle of the scene is seen");
            if (Stage.inWay(-x * 4, -z * 4, yaw, 4.7, 50, 0.3)) fail("yaw " + yaw + ": somebody well behind is gone");
            if (Stage.inWay(-x * 2, -z * 2, yaw, 3.6, -1, 0.3)) fail("yaw " + yaw + ": somebody behind is gone although there is no scene");
            if (Stage.inWay(x * 7, z * 7, yaw, 4.7, 50, 0.3)) fail("yaw " + yaw + ": somebody behind the camera is gone");
        }
    }

    public static void main(String[] a) {
        stage();
        Random r = new Random(5);
        String[] names = {"ALI", "GROOVY101", "XX_DRAGON_KING_X", "A-B!", "ÉÑ字 X"};
        java.util.List<Scene> every = new java.util.ArrayList<>(Scene.ALL);
        for (Scene s : Scene.ALL) {
            where = s.id;
            if (s.exit() == Scene.NONE) { if (a.length < 2 || a[1].contains(s.id)) fail("it has no way out"); } else every.add(s.exit());
        }
        for (Scene s : every) {
            if (a.length > 1 && !a[1].contains(s.id) && !(s.leaves() && a[1].contains(s.id.replace(".exit", "")))) continue;
            int most = 0, before = bad;
            for (int run = 0; run < 14; run++) {
                boolean flat = run % 4 == 3;
                Room room = run < 2 ? Room.OPEN : new Room(run % 3 == 0 ? Room.HIGH : 2.1F + r.nextFloat() * 5, 1 + r.nextFloat() * 8, 0.4F + r.nextFloat() * 8, 0.4F + r.nextFloat() * 8, 0.4F + r.nextFloat() * 8);
                Scene.Set set = new Scene.Set();
                set.few = run % 2 == 1;
                set.name = names[run % names.length];
                set.turned = r.nextFloat() * 7 - 3.5F;
                set.x = r.nextDouble() * 60000 - 30000;
                set.z = r.nextDouble() * 60000 - 30000;
                set.seed = r.nextLong();
                if (flat) Glow.faceScreen(); else Glow.face(new Vector3f(1, 0, 0), new Vector3f(0, 1, 0));
                float yaw = r.nextFloat() * 360, far = 2 + r.nextFloat() * 9, off = r.nextFloat() * 0.5F;
                for (float t = off; t < s.before + s.after; t += 0.5F) {
                    where = s.id + " tick " + t + " run " + run + " " + room + (flat ? " stage" : "") + (set.few ? " few" : "") + " " + set.name;
                    PoseStack ps = new PoseStack();
                    if (flat) { ps.translate(200, 300, 300); ps.scale(60, -60, 60); ps.mulPose(Axis.XP.rotationDegrees(17)); } else ps.translate(0.4F, -1.6F, -far);
                    ps.mulPose(Axis.YP.rotationDegrees(yaw));
                    Matrix4f was = new Matrix4f(ps.last().pose());
                    corners = 0;
                    try {
                        for (int pass = 0; pass < 4; pass++) {
                            set.at(s, t, room, ps);
                            switch (pass) { case 0 -> s.ground(ps, LOOK, set); case 1 -> s.solid(ps, LOOK, set); case 2 -> s.soft(ps, LOOK, set); default -> s.shine(ps, LOOK, set, flat ? 60 : 1, 1); }
                            Scene.done();
                        }
                        for (int pass = 0; pass < 2 && s.rays(); pass++) {
                            set.at(s, t, room, ps);
                            Glow.tint = pass == 0;
                            // In the way of the scene itself: what it is turned by belongs to it.
                            s.rays(ps, new Rays(ps.last().pose(), room), set, 1);
                            Glow.tint = false;
                            Scene.done();
                        }
                        float lamp = s.lit(t, room, new Vector3f(), t % 1 == 0);
                        if (!(lamp >= 0 && lamp <= 14)) fail("a lamp of " + lamp);
                    } catch (RuntimeException e) { fail(e + " at " + e.getStackTrace()[0]); }
                    if (!was.equals(ps.last().pose(), 1e-4F)) fail("the pose was not put back");
                    if (Parts.airy) { fail("airy was left on"); Parts.airy = false; }
                    if (corners % 4 != 0) fail("half a face");
                    most = Math.max(most, corners / 4);
                    Scene.Cam c = new Scene.Cam().rest();
                    s.camera(t, room, c);
                    if (!Float.isFinite(c.x + c.y + c.z + c.near + c.shake) || c.near < 0.15F || c.near > 3) fail("camera near " + c.near);
                }
                // Nothing may be somewhere else from one moment to the next.
                Doll p = new Doll(), q = new Doll();
                Scene.Cam c0 = new Scene.Cam(), c1 = new Scene.Cam();
                for (float t = 0; t < s.before - 0.06F; t += 0.05F) {
                    p.rest(); q.rest();
                    s.figure(t, room, p); s.figure(t + 0.05F, room, q);
                    where = s.id + " tick " + t + " run " + run + " " + room;
                    float gone = Math.abs(p.x - q.x) + Math.abs(p.y - q.y) + Math.abs(p.z - q.z), turned = Math.abs(wrap(p.yaw - q.yaw)) + Math.abs(wrap(p.pitch - q.pitch)) + Math.abs(wrap(p.roll - q.roll));
                    if (!p.gone && !q.gone && (gone > 0.22F || turned > 30)) fail("the figure jumps by " + gone + " blocks, " + turned + " degrees");
                    s.camera(t, room, c0.rest()); s.camera(t + 0.05F, room, c1.rest());
                    float moved = Math.abs(c0.x - c1.x) + Math.abs(c0.y - c1.y) + Math.abs(c0.z - c1.z) + 4 * Math.abs(c0.near - c1.near);
                    if (moved > 0.15F) fail("the camera jumps by " + moved);
                }
                Doll d = new Doll();
                Scene.Cam c = new Scene.Cam().rest();
                if (s.leaves()) {
                    // The way out begins where the game stops drawing the player, and at its end nobody is there.
                    d.rest();
                    s.figure(s.before - 0.0001F, room, d);
                    where = s.id + " at the end, run " + run + " " + room;
                    if (!d.gone) fail("the figure is still there");
                    s.camera(0, room, c);
                    if (Math.abs(c.x) + Math.abs(c.y) + Math.abs(c.z) + Math.abs(c.near - 1) + Math.abs(c.shake) > 0.02F) fail("the camera does not begin at rest");
                    if (s.after < s.last() + Scene.VEIL) fail("it is over before the sheet has closed");
                    if (s.before > (s.id.matches("(hellgate|container|redcarpet|popup|holiday|milkcrown|hero).exit") ? 62 : s.id.equals("vault.exit") ? 76 : 46)) fail("it takes too long: " + s.before);
                }
                d.rest();
                s.figure(s.leaves() ? 0 : s.before - 0.0001F, room, d);
                where = s.id + (s.leaves() ? " beginning, run " : " landing, run ") + run + " " + room;
                if (d.gone) fail("the figure is gone");
                float rest = Math.abs(d.x) + Math.abs(d.y) + Math.abs(d.z) + Math.abs(wrap(d.yaw)) / 60 + Math.abs(wrap(d.pitch)) / 60 + Math.abs(wrap(d.roll)) / 60 + Math.abs(d.sx - 1) + Math.abs(d.sy - 1) + Math.abs(d.sz - 1) + d.white + d.glow;
                if (rest > 0.03F) fail("not at rest: " + d.x + " " + d.y + " " + d.z + " turned " + d.yaw + " " + d.pitch + " " + d.roll + " size " + d.sx + " " + d.sy + " " + d.sz + " white " + d.white + " glow " + d.glow);
                if (s.leaves()) continue;
                s.camera(s.before + 6.01F, room, c.rest());
                if (Math.abs(c.x) + Math.abs(c.y) + Math.abs(c.z) + Math.abs(c.near - 1) + Math.abs(c.shake) > 0.02F) fail("the camera is not at rest: " + c.x + " " + c.y + " " + c.z + " " + c.near + " " + c.shake);
            }
            if (s.leaves()) { System.out.println((bad == before ? "ok  " : "BAD ") + s.id + ": gone at " + s.before + ", at most " + most + " faces without the figure"); continue; }
            Scene.surfaces(new PoseStack(), 0, 0, 0, 0, Tex.DIRT.cell);
            Glow.faceScreen();
            where = s.id + " icon";
            try { for (int t = -1; t < 80; t++) s.icon(new PoseStack(), LOOK, t); } catch (RuntimeException e) { fail(e + " at " + e.getStackTrace()[0]); }
            Scene.done();
            System.out.println((bad == before ? "ok  " : "BAD ") + s.id + ": at most " + most + " faces without the figure");
        }
        System.out.println(bad == 0 ? "All good." : bad + " faults");
    }

    static float wrap(float a) { a %= 360; return a > 180 ? a - 360 : a < -180 ? a + 360 : a; }
}
