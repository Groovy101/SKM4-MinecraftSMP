package dev.skm4.sound.client;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.fml.common.asm.enumextension.EnumProxy;
import net.neoforged.neoforge.client.IArmPoseTransformer;

/** Worked out with tools/mouth.mjs. The whole arm goes up in one piece, the hand ends just below the mouth and follows the head. Named in META-INF/enumextensions.json. */
public final class Pose {
    private Pose() {}
    public static final EnumProxy<HumanoidModel.ArmPose> MICROPHONE = new EnumProxy<>(HumanoidModel.ArmPose.class, false, (IArmPoseTransformer) Pose::hold);

    private static void hold(HumanoidModel<?> m, LivingEntity who, HumanoidArm side) {
        boolean right = side == HumanoidArm.RIGHT;
        var arm = right ? m.rightArm : m.leftArm;
        arm.xRot = Mth.clamp(m.head.xRot, -.9F, .7F) - 1.3F;
        arm.yRot = m.head.yRot + (right ? -.7F : .7F);
        arm.zRot = 0;
    }
}
