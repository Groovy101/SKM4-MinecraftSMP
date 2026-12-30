package dev.skm4.flow;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;

/** Do the feet of a walking figure stay where they are put down? For each half tick the lower foot, how far it slid along the ground, and how deep or high it is.   java ... Feet id from to [back] */
public final class Feet {
    static Vector3f foot(Doll d, Skin.Limb limb) {
        PoseStack ps = new PoseStack();
        d.limb(ps, limb);
        return ps.last().pose().transformPosition(new Vector3f(0, -0.7F, 0));
    }

    public static void main(String[] a) {
        Scene s = null;
        for (Scene x : Scene.ALL) if (x.id.equals(a[0])) s = x;
        Room room = a.length > 3 ? new Room(Room.HIGH, 6, Float.parseFloat(a[3]), 6, 6) : Room.OPEN;
        float from = Float.parseFloat(a[1]), to = Float.parseFloat(a[2]), slid = 0, worst = 0, low = 9, high = -9, way = 0;
        Doll p = new Doll(), q = new Doll();
        for (float t = from; t < to; t += 0.25F) {
            p.rest(); q.rest();
            s.figure(t, room, p); s.figure(t + 0.25F, room, q);
            Vector3f r0 = foot(p, Skin.Limb.RIGHT_LEG), r1 = foot(q, Skin.Limb.RIGHT_LEG), l0 = foot(p, Skin.Limb.LEFT_LEG), l1 = foot(q, Skin.Limb.LEFT_LEG);
            // The foot that carries the figure is the one that moves less.
            float r = (float) Math.hypot(r1.x - r0.x, r1.z - r0.z), l = (float) Math.hypot(l1.x - l0.x, l1.z - l0.z), less = Math.min(r, l);
            slid += less; worst = Math.max(worst, less * 4); way += (float) Math.hypot(q.x - p.x, q.z - p.z);
            float y = Math.min(r0.y, l0.y);
            low = Math.min(low, y); high = Math.max(high, y);
        }
        System.out.printf("%s: way %.2f blocks, the standing foot slid %.3f in all (worst %.3f a tick), lower foot between %.3f and %.3f%n", a[0], way, slid, worst, low, high);
    }
}
