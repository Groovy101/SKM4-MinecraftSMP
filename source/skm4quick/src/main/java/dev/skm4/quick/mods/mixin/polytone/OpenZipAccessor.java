package dev.skm4.quick.mods.mixin.polytone;

import java.util.zip.ZipFile;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.server.packs.FilePackResources;

@Mixin(FilePackResources.SharedZipFileAccess.class)
public interface OpenZipAccessor {
    @Invoker("getOrCreateZipFile") ZipFile skm4quick$open();
}
