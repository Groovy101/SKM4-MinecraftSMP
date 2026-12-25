package dev.skm4.intro.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.Vec3;

/** pose is at the camera: move by (place - cam) first. solid: the pass for blocks and items; otherwise the one for light, petals and other see-through things. */
public record WorldDraw(PoseStack pose, MultiBufferSource.BufferSource buffers, Camera camera, Vec3 cam, ClientLevel level, boolean solid) {
    /** Draws all that has been collected. For things that must not change their order: some mods sort them by picture to be faster. */
    public void flush() { buffers.endBatch(); }
}
