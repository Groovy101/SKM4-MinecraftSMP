package dev.skm4.menu.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * EMI draws its list of things in one go, but only things with a plain model of the game. Continuity and EveryXHotpot put a thin cover around
 * nearly every model, so the whole list was drawn thing by thing in every picture. Both draw like a plain model. If one of them fails in the
 * quick way, EMI itself takes the slow way for it.
 */
@Pseudo
@Mixin(targets = "dev.emi.emi.platform.neoforge.EmiAgnosNeoForge", remap = false)
public abstract class ListMixin {
    @ModifyReturnValue(method = "canBatchAgnos", at = @At("RETURN"), require = 0, remap = false)
    private boolean skm4menu$covered(boolean plain, ItemStack s) {
        if (plain) return true;
        Minecraft mc = Minecraft.getInstance();
        var m = mc.getItemRenderer().getModel(s, mc.level, null, 0);
        if (m == null || m.isCustomRenderer()) return false;
        String n = m.getClass().getName();
        return n.equals("me.pepperbell.continuity.client.model.EmissiveBakedModel") || n.equals("com.github.argon4w.hotpot.client.items.sprites.OverlayBakedModel");
    }
}
