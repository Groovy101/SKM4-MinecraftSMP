package dev.skm4.flow;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Vector3f;

/** What drawing the special entrances costs the processor: the real code into nothing. Milliseconds for one frame of one scene, on average and at the worst tick. */
public final class Cost {
    static int corners;
    static final VertexConsumer NOTHING = new VertexConsumer() {
        @Override public VertexConsumer addVertex(float x, float y, float z) { corners++; return this; }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer setUv(float u, float v) { return this; }
        @Override public VertexConsumer setUv1(int u, int v) { return this; }
        @Override public VertexConsumer setUv2(int u, int v) { return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { return this; }
    };

    public static void main(String[] a) {
        Glow.face(new Vector3f(1, 0, 0), new Vector3f(0, 1, 0));
        java.util.List<Scene> all0 = new java.util.ArrayList<>(Scene.ALL);
        for (Scene s : Scene.ALL) if (s.exit() != Scene.NONE) all0.add(s.exit());
        for (Scene s : all0) {
            Scene.Set set = new Scene.Set();
            int ticks = s.before + s.after;
            for (int round = 0; round < 12; round++) for (int t = 0; t < ticks; t++) one(s, set, t);
            double all = 0, worst = 0; int when = 0, most = 0;
            for (int t = 0; t < ticks; t++) {
                double best = 1e9;
                for (int k = 0; k < 5; k++) { corners = 0; long from = System.nanoTime(); one(s, set, t + 0.37F); best = Math.min(best, (System.nanoTime() - from) / 1e6); }
                all += best;
                most = Math.max(most, corners / 4);
                if (best > worst) { worst = best; when = t; }
            }
            System.out.printf(java.util.Locale.ROOT, "%-10s %.2f ms on average, %.2f ms at worst (tick %d), at most %d faces%n", s.id, all / ticks, worst, when, most);
        }
    }

    static void one(Scene s, Scene.Set set, float t) {
        PoseStack ps = new PoseStack();
        ps.translate(0.4F, -1.6F, -4.2F);
        set.turned = 0.5F;
        set.x = 100.3;
        set.z = -20.7;
        for (int pass = 0; pass < 4; pass++) {
            set.at(s, t, Room.OPEN, ps);
            switch (pass) { case 0 -> s.ground(ps, NOTHING, set); case 1 -> s.solid(ps, NOTHING, set); case 2 -> s.soft(ps, NOTHING, set); default -> s.shine(ps, NOTHING, set, 1, 1); }
            Scene.done();
        }
        for (int pass = 0; pass < 2 && s.rays(); pass++) {
            set.at(s, t, Room.OPEN, ps);
            Glow.tint = pass == 0;
            s.rays(ps, NOTHING, set, 1);
            Glow.tint = false;
            Scene.done();
        }
    }
}
