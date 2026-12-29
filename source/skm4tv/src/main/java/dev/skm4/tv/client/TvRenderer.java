package dev.skm4.tv.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.skm4.tv.SKM4Tv;
import dev.skm4.tv.BigTvBlock;
import dev.skm4.tv.Channel;
import dev.skm4.tv.TvBlock;
import dev.skm4.tv.Clock;
import dev.skm4.tv.TvEntity;
import dev.skm4.tv.compat.Shadows;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Puts one flat picture in full light in front of the glass. The TV itself is a normal block model. */
final class TvRenderer implements BlockEntityRenderer<TvEntity> {
    /** How long it flickers after a change, in milliseconds. */
    private static final int FLICKER = 300;
    static int drawn;
    private final Vector3f point = new Vector3f();

    @Override public int getViewDistance() { return 64; }
    @Override public AABB getRenderBoundingBox(TvEntity tv) {
        BlockPos p = tv.getBlockPos();
        return tv.getBlockState().getBlock() instanceof BigTvBlock ? new AABB(p.getX() - 1, p.getY(), p.getZ() - 1, p.getX() + 2, p.getY() + 2, p.getZ() + 2) : new AABB(p);
    }

    @Override public void render(TvEntity tv, float part, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        // Not in the shadow pass of a shader pack, and not as a part of something that Create moves: there the world is another one.
        if (!tv.on() || tv.getLevel() != Minecraft.getInstance().level || Shadows.now()) return;
        View v = View.of(tv);
        v.shape(tv);
        Shot s;
        float u = 0, w = 0;
        long since = Clock.now() - tv.changed;
        if (since >= 0 && since < FLICKER) {
            s = Noise.get();
            // Another corner of the noise every 40 milliseconds.
            int r = (int) (since / 40) * 0x9E3779B9;
            u = (r >>> 24) / 256F;
            w = (r >>> 16 & 255) / 256F;
        } else if (tv.channel() == Channel.CCTV && cameras(tv, v, pose, buffers)) return;
        else s = Picture.of(tv.channel()).now(tv, v);
        if (s == null) return;
        drawn++;
        VertexConsumer b = buffers.getBuffer(s.type);
        Matrix4f m = pose.last().pose();
        for (int i = 0; i < 4; i++) {
            m.transformPosition(v.corners[i * 3], v.corners[i * 3 + 1], v.corners[i * 3 + 2], point);
            b.addVertex(point.x, point.y, point.z).setColor(-1).setUv(u + (i < 2 ? 0 : 1), w + (i == 0 || i == 3 ? 0 : 1)).setLight(LightTexture.FULL_BRIGHT);
        }
    }

    /** The cameras draw themselves, into the glass seen from the front: x to the right, y down, one unit a block, z towards the viewer (as for the text of a sign). */
    private boolean cameras(TvEntity tv, View v, PoseStack pose, MultiBufferSource buffers) {
        if (!SKM4Tv.CAMERAS || !(tv.getBlockState().getBlock() instanceof TvBlock)) return false;
        float[] c = v.corners;
        float w = (float) Math.hypot(c[9] - c[0], c[11] - c[2]), h = c[1] - c[4];
        pose.pushPose();
        pose.translate(c[0], c[1], c[2]);
        pose.mulPose(Axis.YP.rotationDegrees(-tv.getBlockState().getValue(TvBlock.FACING).toYRot()));
        pose.scale(1, -1, 1);
        boolean shown = Cctv.draw(tv, pose, buffers, w, h, Math.sqrt(v.far));
        pose.popPose();
        if (shown) drawn++;
        return shown;
    }
}
