package dev.skm4.peek.mixin;

import dev.skm4.peek.client.Recorder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InventoryScreen.class)
public abstract class InventoryScreenMixin {
    @Inject(method = "renderEntityInInventoryFollowsAngle", at = @At("HEAD"))
    private static void skm4peek$doll(GuiGraphics g, int x1, int y1, int x2, int y2, int scale, float up, float angleX, float angleY, LivingEntity entity, CallbackInfo ci) {
        if (Recorder.on && entity == Minecraft.getInstance().player) Recorder.doll(x1, y1, x2, y2, scale);
    }
}
