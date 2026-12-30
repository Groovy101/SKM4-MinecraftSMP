package dev.skm4.flow;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

/** Drinks milk and can be seen again; the upgrade rises out of a splash of milk. */
final class SceneMilk extends Scene {
    private final boolean big;

    SceneMilk(boolean big) {
        super(big ? "milkcrown" : "milk", big ? 100 : 60, 30);
        this.big = big;
    }

    @Override void figure(float t, Room room, Doll d) {}

    @Override void icon(PoseStack ps, VertexConsumer vc, float t) {}
}
