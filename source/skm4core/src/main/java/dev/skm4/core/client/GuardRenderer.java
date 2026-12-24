package dev.skm4.core.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.skm4.core.guard.GuardEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Pak Suharto at the gate: arms crossed, or both arms up with the rifle. Angles come from pak_suharto-aim and -shoot.bbmodel. */
public class GuardRenderer extends MobRenderer<GuardEntity, GuardRenderer.Model> {
    public GuardRenderer(EntityRendererProvider.Context context) {
        super(context, new Model(context), 0.5F);
    }

    /** Same size as a vanilla villager. */
    @Override
    protected void scale(GuardEntity entity, PoseStack pose, float partialTicks) {
        pose.scale(0.9375F, 0.9375F, 0.9375F);
    }

    @Override
    public ResourceLocation getTextureLocation(GuardEntity entity) {
        return CourierRenderer.TEXTURE;
    }

    public static final class Model extends NpcModel<GuardEntity> {
        private float recoil;
        private boolean shake;

        Model(EntityRendererProvider.Context context) {
            super(context.getResourceManager(), CourierRenderer.MODEL);
            part("muzzle_flash").glows = true;
        }

        @Override
        public void prepareMobModel(GuardEntity entity, float limbSwing, float limbSwingAmount, float partialTicks) {
            recoil = entity.recoil(partialTicks);
            shake = entity.isShakingHead();
        }

        @Override
        public void setupAnim(GuardEntity entity, float limbSwing, float limbSwingAmount, float age, float headYaw, float headPitch) {
            super.setupAnim(entity, limbSwing, limbSwingAmount, age, headYaw, headPitch);
            // Shared model: reset the roll every frame.
            part("head").turnZ = 0;
            if (shake) {
                // Vanilla unhappy villager (VillagerModel): zRot = 0.3*sin(0.45*age), xRot = 0.4 down.
                // Y-up space here, so looking down is a negative turnX. age = tickCount + partialTicks.
                part("head").turnZ = 0.3F * Mth.sin(0.45F * age) * Mth.RAD_TO_DEG;
                part("head").turnX += -0.4F * Mth.RAD_TO_DEG;
            }
            boolean aim = entity.isAiming();
            part("arms_crossed").visible = !aim;
            part("arm_right").visible = aim;
            part("arm_left").visible = aim;
            part("rifle").visible = aim;
            part("muzzle_flash").visible = recoil > 0.6F;
            if (!aim) return;
            // Feet apart while he stands.
            float stance = 10 * (1 - Math.min(1, limbSwingAmount * 3));
            part("leg_right").turnX += stance;
            part("leg_left").turnX -= stance;
            Part right = part("arm_right"), left = part("arm_left"), rifle = part("rifle");
            right.leanX = left.leanX = -headPitch;
            right.turnX = Mth.lerp(recoil, 85.1F, 86.6F);
            right.turnY = Mth.lerp(recoil, 18.9F, 20.2F);
            left.turnX = Mth.lerp(recoil, 82.75F, 84.3F);
            left.turnY = Mth.lerp(recoil, -36.95F, -38.8F);
            // On top of the -90 degrees it already has in the model.
            rifle.turnX = Mth.lerp(recoil, 4.64F, 6.18F);
            rifle.turnY = Mth.lerp(recoil, -1.59F, -1.17F);
            rifle.turnZ = Mth.lerp(recoil, 18.84F, 20.16F);
            rifle.moveY = Mth.lerp(recoil, 0.08F, 0.97F);
        }
    }
}
