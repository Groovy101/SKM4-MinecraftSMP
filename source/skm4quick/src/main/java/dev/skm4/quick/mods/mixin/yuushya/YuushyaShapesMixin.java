package dev.skm4.quick.mods.mixin.yuushya;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.yuushya.collision.CollisionFileReader;
import com.yuushya.collision.data.CollisionItem;

import dev.skm4.quick.mods.Workers;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Yuushya builds 11,500 block shapes from boxes, but only 3,200 of them are different, and it builds them all again for every world.
 * Build each different one once. A shape never changes, so blocks can share it.
 */
@Mixin(value = CollisionFileReader.class, remap = false)
abstract class YuushyaShapesMixin {
    @Shadow @Final @Mutable private static Map<VoxelShape, VoxelShape> RESTRICT_SHAPE_MAP;
    @Unique private static final Map<List<Double>, VoxelShape> skm4quick$shapes = new ConcurrentHashMap<>();

    @WrapMethod(method = "getVoxelShape")
    private static VoxelShape skm4quick$once(CollisionItem.Model model, Operation<VoxelShape> build) {
        if (model.collision == null) return build.call(model);
        List<Double> boxes = new ArrayList<>(model.collision.size() * 6);  // exactly the numbers the original uses, in its order
        for (CollisionItem.Model.Element box : model.collision) {
            for (int i = 0; i < 3; i++) boxes.add(box.from.get(i));
            for (int i = 0; i < 3; i++) boxes.add(box.to.get(i));
        }
        VoxelShape shape = skm4quick$shapes.get(boxes);
        if (shape == null) {
            shape = build.call(model);
            VoxelShape other = skm4quick$shapes.putIfAbsent(boxes, shape);
            if (other != null) shape = other;
        }
        return shape;
    }

    /** Block shapes are asked for by several threads, a HashMap can break then. */
    @Inject(method = "<clinit>", at = @At("RETURN"))
    private static void skm4quick$threadSafe(CallbackInfo ci) {
        RESTRICT_SHAPE_MAP = new ConcurrentHashMap<>();
        Workers.active("Yuushya shapes");
    }
}
