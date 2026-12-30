package dev.skm4.flow;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

/** Out of a book; the upgrade out of a pop-up book. */
final class SceneBook extends Scene {
    private final boolean big;

    SceneBook(boolean big) {
        super(big ? "popup" : "book", big ? 100 : 60, 30);
        this.big = big;
    }

    @Override void figure(float t, Room room, Doll d) {}

    @Override void icon(PoseStack ps, VertexConsumer vc, float t) {}
}
