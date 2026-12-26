package dev.skm4.menu.stage;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** A player of six solid blocks: head, chest, two arms, two legs. No elbows and no knees: a joint slides a little instead of bending. */
final class Rig {
    static final float PX = 1 / 16f;

    static final class Node {
        final Node up;
        final Vector3f pos = new Vector3f(), size = new Vector3f(1);
        final Quaternionf turn = new Quaternionf();
        final Matrix4f world = new Matrix4f();
        Node(Node up, float x, float y, float z) { this.up = up; pos.set(x, y, z); }
        /** Same order as the first version of the chase: turn, then tilt, then roll. */
        void turn(double x, double y, double z) { turn.rotationYXZ((float) y, (float) x, (float) z); }
        void update() {
            if (up == null) world.identity(); else world.set(up.world);
            world.translate(pos).rotate(turn).scale(size);
        }
    }

    private record Part(Node at, int u, int v, int ou, int ov, float w, float h, float d, float grow) {}

    final Node root = new Node(null, 0, 0, 0), hips = new Node(root, 0, 12, 0), torso = new Node(hips, 0, 0, 0), chest = new Node(torso, 0, 12, 0), head = new Node(torso, 0, 12, 0);
    final Node armR = new Node(torso, -5.5f, 10, 0), armL = new Node(torso, 5.5f, 10, 0), legR = new Node(hips, -2, 0, 0), legL = new Node(hips, 2, 0, 0);
    private final Node[] all = {root, hips, torso, chest, head, armR, armL, legR, legL};
    private final Part[] parts;
    private final float tu, tv;

    /** tu, tv: place of the 64 x 64 skin inside the 256 x 256 picture. */
    Rig(int tu, int tv) {
        this.tu = tu; this.tv = tv;
        root.size.set(PX);
        parts = new Part[] {
                new Part(chest, 16, 16, 16, 32, 8, 12, 4, .25f), new Part(new Node(head, 0, 8, 0), 0, 0, 32, 0, 8, 8, 8, .5f),
                new Part(new Node(armR, 0, 2, 0), 40, 16, 40, 32, 3, 12, 4, .25f), new Part(new Node(armL, 0, 2, 0), 32, 48, 48, 48, 3, 12, 4, .25f),
                new Part(legR, 0, 16, 0, 32, 3.96f, 12, 3.96f, .25f), new Part(legL, 16, 48, 0, 48, 3.96f, 12, 3.96f, .25f)};
    }

    void update() {
        for (Node n : all) n.update();
        for (Part p : parts) if (p.at.up == head || p.at.up == armR || p.at.up == armL) p.at.update();
    }

    /** Middle of the palm, in the world. */
    Vector3f hand(Node arm, Vector3f out) { return arm.world.transformPosition(out.set(0, -9.5f, 0)); }

    private static final Vector3f DOWN = new Vector3f(0, -1, 0);
    private final Matrix4f inv = new Matrix4f();
    private final Vector3f v = new Vector3f();
    private final Quaternionf q = new Quaternionf();

    /** Turns an arm so that its hand points at a place in the world, by the share k. */
    void aim(Node arm, Vector3f goal, double k) {
        if (k <= 0) return;
        update();
        torso.world.invert(inv).transformPosition(v.set(goal)).sub(arm.pos).normalize();
        arm.turn.slerp(q.rotationTo(DOWN, v), (float) k);
    }

    private final float[] c = new float[12];

    void draw(Stream s) {
        for (Part p : parts) {
            float w = p.w, h = p.h, d = p.d;
            int iw = Math.round(w), id = Math.round(d);
            for (int layer = 0; layer < 2; layer++) {
                float g = layer == 0 ? 0 : p.grow, x = w / 2 + g, z = d / 2 + g;
                float u = tu + (layer == 0 ? p.u : p.ou), t = tv + (layer == 0 ? p.v : p.ov);
                face(s, p.at.world, 0, x, z, h, g, u, t + id, u + id, t + id + h);
                face(s, p.at.world, 5, x, z, h, g, u + id, t + id, u + id + iw, t + id + h);
                face(s, p.at.world, 1, x, z, h, g, u + id + iw, t + id, u + 2 * id + iw, t + id + h);
                face(s, p.at.world, 4, x, z, h, g, u + 2 * id + iw, t + id, u + 2 * id + 2 * iw, t + id + h);
                face(s, p.at.world, 3, x, z, h, g, u + id, t, u + id + iw, t + id);
                face(s, p.at.world, 2, x, z, h, g, u + id + iw, t, u + id + 2 * iw, t + id);
            }
        }
    }

    private void face(Stream s, Matrix4f m, int side, float x, float z, float h, float g, float u1, float v1, float u2, float v2) {
        Stream.side(side, -x, -h - g, -z, x, g, z, c);
        float e = .02f;   // stay inside the pixels, so that no neighbour colour bleeds in at the edge
        s.quad(m, c, (u1 + e) / 256, (v1 + e) / 256, (u2 - e) / 256, (v2 - e) / 256, 0xffffff, 0, 1);
    }
}
