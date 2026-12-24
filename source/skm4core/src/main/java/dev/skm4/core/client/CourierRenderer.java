package dev.skm4.core.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.skm4.core.SKM4Core;
import dev.skm4.core.courier.CourierEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

/** Pak Suharto with the letter on his crossed arms. His rifle and spare arms are for the gate guard and stay hidden. */
public class CourierRenderer extends MobRenderer<CourierEntity, NpcModel<CourierEntity>> {
    static final ResourceLocation MODEL = SKM4Core.id("npc/pak_suharto.json");
    static final ResourceLocation TEXTURE = SKM4Core.id("textures/entity/pak_suharto.png");

    /** Set while he is drawn as the portrait in the newsletter window. */
    static boolean hideName;

    public CourierRenderer(EntityRendererProvider.Context context) {
        super(context, new NpcModel<>(context.getResourceManager(), MODEL), 0.5F);
    }

    @Override
    public void render(CourierEntity entity, float yaw, float partialTicks, PoseStack pose,
                       net.minecraft.client.renderer.MultiBufferSource buffers, int light) {
        model.part("letter").visible = entity.hasLetter();
        super.render(entity, yaw, partialTicks, pose, buffers, light);
    }

    @Override
    protected boolean shouldShowName(CourierEntity entity) {
        return !hideName && super.shouldShowName(entity);
    }

    /** Same size as a vanilla villager. */
    @Override
    protected void scale(CourierEntity entity, PoseStack pose, float partialTicks) {
        pose.scale(0.9375F, 0.9375F, 0.9375F);
    }

    @Override
    public ResourceLocation getTextureLocation(CourierEntity entity) {
        return TEXTURE;
    }
}
