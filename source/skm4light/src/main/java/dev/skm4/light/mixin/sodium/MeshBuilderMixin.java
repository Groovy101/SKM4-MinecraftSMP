package dev.skm4.light.mixin.sodium;

import dev.skm4.light.client.Shading;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexEncoder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Sodium uses three bits of the material of a quad. Bits 5 to 7 say which way it looks. */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.vertex.builder.ChunkMeshBufferBuilder", remap = false)
public abstract class MeshBuilderMixin {
    @ModifyVariable(method = "push([Lnet/caffeinemc/mods/sodium/client/render/chunk/vertex/format/ChunkVertexEncoder$Vertex;I)V",
            at = @At("HEAD"), argsOnly = true)
    private int skm4light$facing(int bits, ChunkVertexEncoder.Vertex[] v, int same) {
        if (v.length != 4) return bits;
        return bits | Shading.facing(v[0].x, v[0].y, v[0].z, v[1].x, v[1].y, v[1].z, v[2].x, v[2].y, v[2].z, v[3].x, v[3].y, v[3].z);
    }
}
