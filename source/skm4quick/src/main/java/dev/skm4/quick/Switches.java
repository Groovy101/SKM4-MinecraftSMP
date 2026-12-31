package dev.skm4.quick;

import java.util.List;
import java.util.Set;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import net.neoforged.fml.loading.LoadingModList;

/**
 * Turns single speed-ups off for tests: -Dskm4quick.off=all or a list of mixin class names, for example -Dskm4quick.off=LcVariantsMixin.
 * Never BakeryMixin alone: ModelBakerImplMixin relies on it, and every model would fail.
 * A mixin in a package named after a mod (…mixin.lightmanscurrency.X) is only used when that mod is there.
 */
public final class Switches implements IMixinConfigPlugin {
    private static final Set<String> OFF = Set.of(System.getProperty("skm4quick.off", "").split(","));
    private String root;

    public static boolean on(String name) { return !OFF.contains("all") && !OFF.contains(name); }

    @Override public void onLoad(String mixinPackage) { root = mixinPackage; }
    @Override public String getRefMapperConfig() { return null; }

    @Override public boolean shouldApplyMixin(String target, String mixin) {
        if (!on(mixin.substring(mixin.lastIndexOf('.') + 1))) return false;
        String rest = mixin.substring(root.length() + 1);
        int dot = rest.indexOf('.');
        return dot < 0 || LoadingModList.get().getModFileById(rest.substring(0, dot)) != null;
    }

    @Override public void acceptTargets(Set<String> mine, Set<String> others) {}
    @Override public List<String> getMixins() { return null; }
    @Override public void preApply(String t, ClassNode n, String m, IMixinInfo i) {}
    @Override public void postApply(String t, ClassNode n, String m, IMixinInfo i) {}
}
