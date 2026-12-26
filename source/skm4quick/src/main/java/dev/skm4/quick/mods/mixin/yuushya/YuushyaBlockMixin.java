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

/** The same for the table that each block has for itself. */
@Mixin(value = YuushyaBlockFactory.BlockWithClassType.class, remap = false)
abstract class YuushyaBlockMixin {
    @Shadow @Final @Mutable private Map<String, VoxelShape> voxelShapeCache;
    @Shadow @Final @Mutable private Map<String, VoxelShape> collisionShapeCache;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void skm4quick$threadSafe(CallbackInfo ci) {
        voxelShapeCache = new ConcurrentHashMap<>();
        collisionShapeCache = new ConcurrentHashMap<>();
    }
}
