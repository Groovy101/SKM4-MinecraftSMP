package dev.skm4.core.mixin;

import dev.skm4.core.SKM4Core;
import dev.skm4.core.client.ClientConfig;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Gives Xaero's minimap our frame picture (drawn by tools/minimap-frame.js) while the player has it switched on.
 * A setting and not a resource pack: changing resource packs in a world runs this pack out of memory, and the game then
 * switches all of them off.
 */
@Pseudo
@Mixin(targets = "xaero.common.minimap.render.MinimapRenderer", remap = false)
public abstract class MinimapFrameMixin {
    @Unique private static final ResourceLocation SKM4CORE$FRAME = SKM4Core.id("textures/gui/minimap_frame.png");

    @Redirect(method = "renderMinimap", remap = false, at = @At(value = "FIELD",
            target = "Lxaero/hud/render/TextureLocations;MINIMAP_FRAME_TEXTURES:Lnet/minecraft/resources/ResourceLocation;"))
    private ResourceLocation skm4core$schoolFrame() {
        return ClientConfig.schoolMinimap() ? SKM4CORE$FRAME
                : ResourceLocation.fromNamespaceAndPath("xaerobetterpvp", "gui/minimap_frame.png");
    }
}
