package dev.skm4.menu.mixin;

import dev.skm4.menu.Wood;
import java.util.List;
import java.util.concurrent.Executor;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Only the pieces of the interface: blocks and things have sheets of their own. */
@Mixin(SpriteLoader.class)
public abstract class PieceMixin {
    @Shadow @Final private ResourceLocation location;

    @Inject(method = "stitch", at = @At("HEAD"), require = 0)
    private void skm4menu$wood(List<SpriteContents> all, int mip, Executor ex, CallbackInfoReturnable<SpriteLoader.Preparations> cir) {
        if (location.getPath().equals("textures/atlas/gui.png")) for (SpriteContents s : all) Wood.piece(s.name(), s.getOriginalImage());
    }
}
