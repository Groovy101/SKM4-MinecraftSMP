package dev.skm4.core.client;

import com.google.gson.Gson;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import org.joml.Quaternionf;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A villager-shaped character made in Blockbench and baked by tools/npc_model.js. Vanilla model parts
 * can't hold its finer textures (name tag, letter), so it draws its own quads.
 * Space: pixels, Y up, facing -Z, the character's right side is +X.
 */
public class NpcModel<T extends Entity> extends EntityModel<T> {
    /** Filled in by Gson. "quads": 3 normal values, then 4 corners of x y z u v. */
    public static final class Part {
        String name;
        float[] pivot, rotation;
        boolean visible;
        float[][] quads;
        List<Part> children;
        /** Extra turn in degrees on top of the built-in rotation. */
        transient float turnX, turnY, turnZ;
        /** Tilt in degrees around the pivot after all turns, to raise or lower an aimed arm as a whole. */
        transient float leanX;
        transient float moveY;
        /** Drawn at full brightness. */
        transient boolean glows;

        private static final Quaternionf SCRATCH = new Quaternionf();

        private void render(PoseStack pose, VertexConsumer out, int light, int overlay, int color) {
            if (!visible) return;
            pose.pushPose();
            pose.translate(pivot[0], pivot[1] + moveY, pivot[2]);
            // One scratch rotation for every part (render thread only; mulPose copies it into the matrix).
            if (leanX != 0) pose.mulPose(SCRATCH.rotationX(leanX * Mth.DEG_TO_RAD));
            pose.mulPose(SCRATCH.rotationZYX((rotation[2] + turnZ) * Mth.DEG_TO_RAD,
                    (rotation[1] + turnY) * Mth.DEG_TO_RAD, (rotation[0] + turnX) * Mth.DEG_TO_RAD));
            pose.translate(-pivot[0], -pivot[1], -pivot[2]);
            PoseStack.Pose last = pose.last();
            for (float[] q : quads) {
                for (int i = 3; i < q.length; i += 5) {
                    out.addVertex(last, q[i], q[i + 1], q[i + 2]).setColor(color).setUv(q[i + 3], q[i + 4])
                            .setOverlay(overlay).setLight(glows ? LightTexture.FULL_BRIGHT : light).setNormal(last, q[0], q[1], q[2]);
                }
            }
            for (Part child : children) child.render(pose, out, light, overlay, color);
            pose.popPose();
        }
    }

    private static final class File {
        List<Part> parts;
    }

    private final List<Part> roots;
    private final Map<String, Part> byName = new HashMap<>();

    public NpcModel(ResourceManager resources, ResourceLocation file) {
        try (Reader reader = resources.openAsReader(file)) {
            roots = new Gson().fromJson(reader, File.class).parts;
        } catch (IOException e) {
            throw new UncheckedIOException("Missing NPC model " + file, e);
        }
        roots.forEach(this::index);
    }

    private void index(Part part) {
        byName.put(part.name, part);
        part.children.forEach(this::index);
    }

    public Part part(String name) {
        return byName.get(name);
    }

    /** Vanilla villager motion: the legs swing, the arms stay crossed, the head follows the look direction. */
    @Override
    public void setupAnim(T entity, float limbSwing, float limbSwingAmount, float age, float headYaw, float headPitch) {
        part("head").turnX = -headPitch;
        part("head").turnY = -headYaw;
        float swing = Mth.cos(limbSwing * 0.6662F) * 0.7F * limbSwingAmount * Mth.RAD_TO_DEG;
        part("leg_right").turnX = swing;
        part("leg_left").turnX = -swing;
    }

    @Override
    public void renderToBuffer(PoseStack pose, VertexConsumer out, int light, int overlay, int color) {
        pose.pushPose();
        // From vanilla's model space (Y down, feet at 1.5 blocks) to ours.
        pose.translate(0.0F, 1.5F, 0.0F);
        pose.scale(-1 / 16F, -1 / 16F, 1 / 16F);
        for (Part part : roots) part.render(pose, out, light, overlay, color);
        pose.popPose();
    }
}
