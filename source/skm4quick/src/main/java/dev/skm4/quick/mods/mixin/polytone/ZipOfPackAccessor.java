package dev.skm4.quick.mods.mixin.polytone;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.server.packs.FilePackResources;

@Mixin(FilePackResources.class)
public interface ZipOfPackAccessor {
    @Accessor("zipFileAccess") FilePackResources.SharedZipFileAccess skm4quick$zip();
}
