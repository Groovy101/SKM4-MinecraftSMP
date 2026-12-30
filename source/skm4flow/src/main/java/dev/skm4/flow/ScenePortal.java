package dev.skm4.flow;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

/** Through a golden portal; the upgrade straight from the beach. */
final class ScenePortal extends Scene {
    private final boolean big;

    ScenePortal(boolean big) {
        super(big ? "holiday" : "portal", big ? 100 : 60, 30);
        this.big = big;
    }

    @Override void figure(float t, Room room, Doll d) {}

    @Override void icon(PoseStack ps, VertexConsumer vc, float t) {}
}
