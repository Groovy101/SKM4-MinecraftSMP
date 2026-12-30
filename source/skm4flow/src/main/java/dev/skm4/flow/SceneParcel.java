package dev.skm4.flow;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

/** Out of a parcel; the upgrade out of a shipping container. */
final class SceneParcel extends Scene {
    private final boolean big;

    SceneParcel(boolean big) {
        super(big ? "container" : "parcel", big ? 100 : 60, 30);
        this.big = big;
    }

    @Override void figure(float t, Room room, Doll d) {}

    @Override void icon(PoseStack ps, VertexConsumer vc, float t) {}
}
