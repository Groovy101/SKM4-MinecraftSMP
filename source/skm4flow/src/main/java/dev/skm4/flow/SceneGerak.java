package dev.skm4.flow;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

/** Dropped off by a Gerak scooter; the upgrade by a limousine. */
final class SceneGerak extends Scene {
    private final boolean big;

    SceneGerak(boolean big) {
        super(big ? "redcarpet" : "gerak", big ? 100 : 60, 30);
        this.big = big;
    }

    @Override void figure(float t, Room room, Doll d) {}

    @Override void icon(PoseStack ps, VertexConsumer vc, float t) {}
}
