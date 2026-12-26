package dev.skm4.quick.mods.mixin.yuushya;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.yuushya.block.YuushyaBlockFactory;

import net.minecraft.world.phys.shapes.VoxelShape;

/** Makes Yuushya's shared shape tables safe for several threads (they are filled the first time a shape is asked for). */
@Mixin(value = YuushyaBlockFactory.class, remap = false)
abstract class YuushyaBlocksMixin {
    @Shadow @Final @Mutable private static Map<String, VoxelShape> yuushyaVoxelShapes;
    @Shadow @Final @Mutable private static Map<String, VoxelShape> yuushyaCollisionShapes;

    @Inject(method = "<clinit>", at = @At("RETURN"))
    private static void skm4quick$threadSafe(CallbackInfo ci) {
        yuushyaVoxelShapes = new ConcurrentHashMap<>();
        yuushyaCollisionShapes = new ConcurrentHashMap<>();
    }
}
