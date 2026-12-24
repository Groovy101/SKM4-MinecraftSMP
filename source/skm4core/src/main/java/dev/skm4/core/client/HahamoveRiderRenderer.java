package dev.skm4.core.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.skm4.core.SKM4Core;
import dev.skm4.core.parcel.HahamoveRider;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

/** The Hahamove rider: orange polo, cap and thermal backpack. The parcel on his arms shows while he carries one. */
public class HahamoveRiderRenderer extends MobRenderer<HahamoveRider, NpcModel<HahamoveRider>> {
    static final ResourceLocation MODEL = SKM4Core.id("npc/hahamove_courier.json");
    static final ResourceLocation TEXTURE = SKM4Core.id("textures/entity/hahamove_courier.png");

    public HahamoveRiderRenderer(EntityRendererProvider.Context context) {
        super(context, new NpcModel<>(context.getResourceManager(), MODEL), 0.5F);
    }

    @Override
    public void render(HahamoveRider entity, float yaw, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light) {
        model.part("parcel").visible = entity.hasLetter();
        super.render(entity, yaw, partialTicks, pose, buffers, light);
    }

    /** Same size as a vanilla villager. */
    @Override
    protected void scale(HahamoveRider entity, PoseStack pose, float partialTicks) {
        pose.scale(0.9375F, 0.9375F, 0.9375F);
    }

    @Override
    public ResourceLocation getTextureLocation(HahamoveRider entity) {
        return TEXTURE;
    }
}
