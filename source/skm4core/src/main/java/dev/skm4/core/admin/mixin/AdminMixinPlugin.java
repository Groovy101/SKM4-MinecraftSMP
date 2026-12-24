package dev.skm4.core.admin.mixin;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/** Applies each mixin only when its target mod is installed; the grave stops also need Gravestone. */
public final class AdminMixinPlugin implements IMixinConfigPlugin {
    private static boolean has(String cls) {
        return AdminMixinPlugin.class.getClassLoader().getResource(cls.replace('.', '/') + ".class") != null;
    }

    @Override
    public boolean shouldApplyMixin(String target, String mixin) {
        if (mixin.endsWith("GlraAttachMixin")) return has(target);
        return has(target) && has("de.maxhenkel.gravestone.tileentity.GraveStoneTileEntity");
    }

    @Override public void onLoad(String mixinPackage) {}
    @Override public String getRefMapperConfig() { return null; }
    @Override public void acceptTargets(Set<String> mine, Set<String> others) {}
    @Override public List<String> getMixins() { return null; }
    @Override public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
    @Override public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
}
