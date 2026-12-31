package dev.skm4.peek.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.skm4.peek.SKM4Peek;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Hangs the holograms, bubbles and flying items in the world, right after the creatures. */
final class WorldView {
    static final ResourceLocation BITS = ResourceLocation.fromNamespaceAndPath(SKM4Peek.ID, "textures/bits.png");
    private static final RenderType BITS_INK = Ink.of(BITS);
    private static final float BITS_SIZE = 64F;
    private static final int BRIGHT = LightTexture.FULL_BRIGHT;

    /** How strongly the camera magnifies, spyglass included: 1 / tan of half the angle of view. */
    static float zoom = 1.43F;

    private WorldView() {}

    static float partial() {
        Minecraft mc = Minecraft.getInstance();
        return mc.getTimer().getGameTimeDeltaPartialTick(true);
    }

    /** On which side of the panel the camera is. */
    static boolean cameraBehind(Figure f) {
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        float partial = partial(), size = Place.size(f.player), yaw = Place.bodyYaw(f.player, partial) * Mth.DEG_TO_RAD;
        Vec3 d = eye.subtract(f.player.getPosition(partial));
        // Into the player's own directions
        double forward = -d.x * Mth.sin(yaw) + d.z * Mth.cos(yaw);
        double y = d.y / size - Place.middle(f), z = forward / size - Place.FORWARD;
        double towardsUser = y * Place.SIN - z * Place.COS;
        // A little reluctant to change its mind, or it would flicker on the edge
        return towardsUser < (f.behind ? 0.03 : -0.03);
    }

    static void draw(PoseStack pose, Vec3 eye, Frustum frustum, MultiBufferSource.BufferSource buffers) {
        float partial = partial();
        for (int i = Peers.SEEN.size() - 1; i >= 0; i--) {
            Figure f = Peers.SEEN.get(i);
            if (f.hidden) continue; // found out just now, while the players were drawn
            Vec3 at = f.player.getPosition(partial);
            float size = Place.size(f.player);
            if (!frustum.isVisible(new AABB(at.x - 1.6 * size, at.y - 0.2, at.z - 1.6 * size, at.x + 1.6 * size, at.y + 3.2 * size, at.z + 1.6 * size))) continue;
            pose.pushPose();
            pose.translate(at.x - eye.x, at.y - eye.y, at.z - eye.z);
            pose.scale(size, size, size);
            if (f.show > 0 && f.panel != null && !f.player.isSleeping()) {
                pose.pushPose();
                pose.mulPose(Axis.YP.rotationDegrees(-Place.bodyYaw(f.player, partial)));
                hologram(f, pose, buffers, partial);
                pose.popPose();
            }
            if (PeekSettings.BUBBLES.get()) {
                if (f.bubble > 0 && !Boxes.over(f.player.getUUID())) bubble(f, pose, buffers);
                if (f.sleep > 0) sleep(f, pose, buffers);
            }
            pose.popPose();
        }
        Flights.draw(pose, eye, frustum, buffers, partial);
    }

    private static void hologram(Figure f, PoseStack pose, MultiBufferSource buffers, float partial) {
        PanelTexture t = f.panel;
        float unit = f.pictured ? f.unit = Place.unit(t.width, t.height, f.sheet) : 0.0072F * PeekSettings.SIZE.get().floatValue();
        // It unfolds from the hands
        float open = f.show >= 1 ? 1 : Figure.spring(f.show);
        float breathe = Mth.sin((f.player.tickCount + partial) * 0.06F + f.player.getId()) * 0.006F;
        float alpha = Math.min(1, f.show * 1.6F) * 0.97F;
        int argb = Math.round(alpha * 255) << 24 | 0xFFFFFF;
        float w = t.width * unit / 2 * (0.55F + 0.45F * open), h = t.height * unit / 2 * open;
        pose.pushPose();
        pose.translate(0, Place.middle(f) + breathe - (1 - open) * 0.25F, Place.FORWARD);
        pose.mulPose(Axis.XP.rotation(Place.TILT));
        // Our own pictures are upside down in memory: v runs from 1 at the top to 0.
        // +x is the player's left, so the picture's left edge hangs at +x when seen from their side and at -x from the other.
        VertexConsumer b = buffers.getBuffer(t.ink);
        float side = f.behind ? -1 : 1;
        quad(b, pose.last().pose(), side * w, h, -side * w, -h, 0, 0, t.width / t.wide, 1, 1 - t.height / t.tall, argb);
        if (f.layout != null && f.pictured && f.hand && f.show > 0.6F) finger(f, t, pose, b, unit * open);
        pose.popPose();
    }

    /** The slot under the mouse, the mouse itself, and what it carries: all pieces of the panel's own picture, so that they stay in this order. */
    private static void finger(Figure f, PanelTexture t, PoseStack pose, VertexConsumer b, float unit) {
        float side = f.behind ? 1 : -1; // towards the camera: -z is the user's side
        float gap = (0.004F + (float) Math.min(f.distance, 24) * 0.0012F) / unit;
        float cx = f.layout.width / 2F - f.x, cy = f.layout.height / 2F - f.y;
        pose.pushPose();
        pose.scale(unit, unit, unit);
        Matrix4f m = pose.last().pose();
        int slot = slotAt(f);
        if (slot >= 0) {
            float sx = f.layout.width / 2F - f.layout.slots[slot * 2] - 8, sy = f.layout.height / 2F - f.layout.slots[slot * 2 + 1];
            piece(b, m, t, side, sx, sy, 16, 16, gap, PanelPainter.LIGHT_X, 2, 16, 16, 0x90FFFFFF);
        }
        if (!f.carried.isEmpty()) piece(b, m, t, side, cx, cy + 9, 18, 18, gap + 6, 0.5F, 1.5F, 18, 18, -1);
        float lift = gap * 2 + (f.carried.isEmpty() ? 0 : 10);
        if (f.tap > 0) {
            float r = 5 + 9 * (1 - f.tap);
            piece(b, m, t, side, cx, cy + r, 2 * r, 2 * r, lift, PanelPainter.RING_X, 2, 16, 16, Math.round(f.tap * 255) << 24 | f.kind.colour);
        }
        // The tip of the arrow is its left corner, from whichever side one looks
        float press = 1 - 0.18F * f.tap;
        piece(b, m, t, side, cx + side * 5.5F * press, cy, 11 * press, 14 * press, lift + gap, PanelPainter.MOUSE_X, 2, 11, 14, -1);
        pose.popPose();
    }

    /** x is the middle and y the top, in panel pixels from the middle of the panel, growing to its user's left and up; u and v count within the strip. */
    private static void piece(VertexConsumer b, Matrix4f m, PanelTexture t, float side, float x, float y, float w, float h, float lift, float u, float v, float uw, float vh, int argb) {
        float left = x - side * w / 2, v0 = 1 - (t.height + v) / t.tall, v1 = 1 - (t.height + v + vh) / t.tall;
        quad(b, m, left, y, left + side * w, y - h, side * lift, u / t.wide, (u + uw) / t.wide, v0, v1, argb);
    }

    private static int slotAt(Figure f) {
        for (int i = 0; i < f.layout.slotCount(); i++) {
            if (!f.layout.shown(i)) continue;
            float dx = f.handX - f.layout.slots[i * 2], dy = f.handY - f.layout.slots[i * 2 + 1];
            if (dx >= -1 && dy >= -1 && dx < 17 && dy < 17) return i;
        }
        return -1;
    }

    /** Corners in the order the game wants for a square whose front looks along -z when x falls from left to right, and along +z when it rises. */
    private static void quad(VertexConsumer b, Matrix4f m, float left, float top, float right, float bottom, float z, float u0, float u1, float v0, float v1, int argb) {
        b.addVertex(m, left, top, z).setColor(argb).setUv(u0, v0).setLight(BRIGHT);
        b.addVertex(m, left, bottom, z).setColor(argb).setUv(u0, v1).setLight(BRIGHT);
        b.addVertex(m, right, bottom, z).setColor(argb).setUv(u1, v1).setLight(BRIGHT);
        b.addVertex(m, right, top, z).setColor(argb).setUv(u1, v0).setLight(BRIGHT);
    }

    private static void faceCamera(Figure f, PoseStack pose, float up) {
        pose.translate(0, f.player.getBbHeight() / Place.size(f.player) + up, 0);
        pose.mulPose(Minecraft.getInstance().gameRenderer.getMainCamera().rotation());
        pose.scale(0.03F, 0.03F, 0.03F);
    }

    /** Above the name, which hangs half a block over the head. */
    private static void bubble(Figure f, PoseStack pose, MultiBufferSource buffers) {
        pose.pushPose();
        float open = Figure.spring(f.bubble);
        faceCamera(f, pose, 0.72F);
        pose.scale(open, open, open);
        Matrix4f m = pose.last().pose();
        VertexConsumer b = buffers.getBuffer(BITS_INK);
        int a = Math.round(Math.min(1, f.bubble * 1.5F) * 255) << 24;
        quad(b, m, -13, 19, 13, 0, 0, 0, 26 / BITS_SIZE, 0, 19 / BITS_SIZE, a | 0xFFFFFF);
        double t = PeekClient.time();
        for (int i = 0; i < 3; i++) {
            // Every key pressed makes the dots jump; in between they wait
            float jump = f.typing() ? Math.max(0, Mth.sin((float) (t * 7.5 - i * 0.9))) * 2.2F : 0;
            float x = -8.5F + i * 6.5F, y = 13 + jump;
            quad(b, m, x, y, x + 4, y - 4, 0.15F, 28 / BITS_SIZE, 32 / BITS_SIZE, 0, 4 / BITS_SIZE, a | (f.typing() ? 0x3A3F4A : 0x9AA0AA));
        }
        pose.popPose();
    }

    private static void sleep(Figure f, PoseStack pose, MultiBufferSource buffers) {
        pose.pushPose();
        faceCamera(f, pose, f.player.isSleeping() ? 0.5F : 0.62F);
        Matrix4f m = pose.last().pose();
        VertexConsumer b = buffers.getBuffer(BITS_INK);
        double t = PeekClient.time() / 2.6;
        for (int i = 0; i < 3; i++) {
            float k = (float) ((t + i / 3.0) % 1.0), s = 4 + 6 * k;
            float x = 2 + 9 * k + Mth.sin(k * 7) * 1.5F, y = 2 + 20 * k + s;
            int a = Math.round(f.sleep * Mth.sin(k * Mth.PI) * 235);
            if (a < 26) continue;
            quad(b, m, x, y, x + s, y - s, i * 0.05F, 28 / BITS_SIZE, 37 / BITS_SIZE, 8 / BITS_SIZE, 17 / BITS_SIZE, a << 24 | 0xCFE3FF);
        }
        pose.popPose();
    }
}
