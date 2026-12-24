package dev.skm4.core.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.skm4.core.SKM4Core;
import dev.skm4.core.parcel.HahamoveVan;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** The Hahamove van: tilts with the ground, wheels turn with the distance driven, rear doors swing open. */
public class HahamoveVanRenderer extends EntityRenderer<HahamoveVan> {
    static final ResourceLocation MODEL = SKM4Core.id("npc/hahamove_van.json");
    static final ResourceLocation TEXTURE = SKM4Core.id("textures/entity/hahamove_van.png");
    private static final String[] WHEELS = {"wheel_front_right", "wheel_front_left", "wheel_rear_right", "wheel_rear_left"};

    private final NpcModel<HahamoveVan> model;

    public HahamoveVanRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.model = new NpcModel<>(context.getResourceManager(), MODEL);
        this.shadowRadius = 1.6F;
        this.shadowStrength = 0.8F;
    }

    @Override
    public void render(HahamoveVan van, float yaw, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        float y = Mth.rotLerp(partialTicks, van.yRotO, van.getYRot());
        float pitch = Mth.lerp(partialTicks, van.xRotO, van.getXRot());
        pose.mulPose(Axis.YP.rotationDegrees(180 - y));
        // Nose up is a negative pitch; a positive turn around X lifts the front (-Z).
        pose.mulPose(Axis.XP.rotationDegrees(-pitch));
        float wheel = Mth.lerp(partialTicks, van.wheelTurnO, van.wheelTurn);
        for (String w : WHEELS) model.part(w).turnX = -wheel;
        float open = Mth.lerp(partialTicks, van.doorOpenO, van.doorOpen);
        open = open * open * (3 - 2 * open);
        model.part("door_rear_right").turnY = 105 * open;
        model.part("door_rear_left").turnY = -105 * open;
        // NpcModel brings vanilla mob space to Blockbench space; a plain entity starts in world space, so undo that first.
        pose.scale(-1, -1, 1);
        pose.translate(0, -1.5, 0);
        model.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE)), light, OverlayTexture.NO_OVERLAY, -1);
        pose.popPose();
        super.render(van, yaw, partialTicks, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(HahamoveVan van) {
        return TEXTURE;
    }
}
