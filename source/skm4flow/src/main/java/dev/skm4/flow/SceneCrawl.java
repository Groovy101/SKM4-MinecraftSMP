package dev.skm4.flow;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.Mth;

/** Out of the ground; the upgrade out of a burning pit. */
final class SceneCrawl extends Scene {
    private final boolean big;

    SceneCrawl(boolean big) {
        super(big ? "hellgate" : "crawl", big ? 100 : 60, 30);
        this.big = big;
    }

    @Override void figure(float t, Room room, Doll d) {
        float up = ease(t, 20, before - 8);
        d.y = -1.9F * (1 - up);
        d.st.lift = 160 * (1 - up); d.st.leftOut = 160 * (1 - up);
        d.pitch = 20 * (1 - up);
    }

    @Override void cut(PoseStack ps, Set s) { Cut.keep(ps, 0, 1, 0, 0); }

    @Override void ground(PoseStack ps, VertexConsumer vc, Set s) {
        float open = during(s.t, 4, before + after, 12);
        Ground.cracks(ps, vc, 3, 9, 0.5F, 2.6F, part(s.t, 0, 14), 0.12F, Parts.BRIGHT, 0xFFFF7A1E);
        Ground.hole(ps, vc, s.eye, s.flat, Ground.jagged(1.3F * open, 0.18F, 5), 2.5F, Parts.BRIGHT, (down, bottom, a, x, z) ->
            0xFF000000 | (bottom ? 0xFFFFFF : Parts.mix(0x8C7A74, 0xFF9050, down * down)), Tex.LAVA, Tex.HERE, Tex.STONE, Tex.NETHERRACK, Tex.NETHERRACK, Tex.MAGMA);
    }

    @Override void icon(PoseStack ps, VertexConsumer vc, float t) { Parts.box(ps, vc, -0.3F, -0.3F, -0.3F, 0.3F, 0.3F, 0.3F, Parts.BRIGHT, 0xFF7A1E); }
}
