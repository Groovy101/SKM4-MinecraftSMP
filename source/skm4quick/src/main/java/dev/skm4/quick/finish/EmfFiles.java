package dev.skm4.quick.finish;

import java.lang.ref.WeakReference;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import dev.skm4.quick.SKM4Quick;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.FilePackResources;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * Entity Model Features lists its two model folders once, but then still asks every one of the 230 packs for each file
 * that was not in the list, thousands of times. A file missing from the complete list is not there.
 */
public final class EmfFiles {
    /** The packs are held weakly: after a reload the game lets go of them, and with them of ModernFix's table of all their files. */
    private record Listing(List<WeakReference<PackResources>> packs, Set<ResourceLocation> found) {
        boolean isOf(List<PackResources> now) {
            if (now.size() != packs.size()) return false;
            for (int i = 0; i < now.size(); i++) if (packs.get(i).get() != now.get(i)) return false;
            return true;
        }
    }

    private static final Map<String, Listing> LISTINGS = new ConcurrentHashMap<>();
    private static volatile boolean told;

    private EmfFiles() {}

    public static void listed(String folder, List<PackResources> packs, Set<ResourceLocation> found) {
        LISTINGS.put(folder, new Listing(packs.stream().map(WeakReference::new).toList(), Set.copyOf(found)));
    }

    /** Zip files and mod jars tell upper from lower case, so list and lookup agree. Plain Windows folders do not, and mods can add packs of their own kind. */
    private static boolean exact(PackResources pack) {
        return pack.getClass() == FilePackResources.class || pack.getClass() == PathPackResources.class && pack.packId().startsWith("mod/");
    }

    /** True only when it is certain that no pack has this file. */
    public static boolean absent(ResourceManager manager, ResourceLocation file) {
        String path = file.getPath();
        Listing l = path.startsWith("emf/cem/") ? LISTINGS.get("emf/cem") : path.startsWith("optifine/cem/") ? LISTINGS.get("optifine/cem") : null;
        // .mcmeta files are never in a list
        if (l == null || path.endsWith(".mcmeta") || l.found.contains(file)) return false;
        // a reload opens new packs, which makes the old list worthless
        List<PackResources> packs = manager.listPacks().toList();
        if (!l.isOf(packs)) return false;
        // the packs whose list may differ from what they give out are still asked
        for (PackResources p : packs) if (!exact(p) && p.getResource(PackType.CLIENT_RESOURCES, file) != null) return false;
        if (!told) {
            told = true;
            SKM4Quick.LOG.info("[SKM4 Quick] Entity models: missing files are answered from the list, only {} of {} packs are still asked", packs.stream().filter(p -> !exact(p)).count(), packs.size());
        }
        return true;
    }
}
