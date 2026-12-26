package dev.skm4.portal.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.skm4.portal.client.Figure;
import dev.skm4.portal.client.Scenes;
import dev.skm4.portal.client.Show;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = PlayerRenderer.class, priority = 500)
public abstract class PlayerRendererMixin {
    @Inject(method = "setupRotations(Lnet/minecraft/client/player/AbstractClientPlayer;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V", at = @At("HEAD"), cancellable = true)
    private void skm4portal$turn(AbstractClientPlayer who, PoseStack ps, float bob, float yaw, float partial, float scale, CallbackInfo ci) {
        Show s = Scenes.acting(who);
        if (s == null) return;
        Figure.turn(s, who, ps, partial, scale);
        ci.cancel();
    }
}
