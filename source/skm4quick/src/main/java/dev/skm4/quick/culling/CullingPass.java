package dev.skm4.quick.culling;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;

import com.mojang.blaze3d.platform.NativeImage;

import dev.skm4.quick.SKM4Quick;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;

/**
 * What the two MoreCulling mixins share. MoreCulling runs two passes over all block states at the end of every resource reload,
 * on the render thread: first the culling shape of each state, then the see-through check of each model.
 */
@EventBusSubscriber(modid = "skm4quick", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class CullingPass {
    /** How much of the shape work of a block has to stay in the pass. */
    public enum Work { NOTHING, SHAPE_ONLY, ALL }

    /**
     * Some mods fill a plain HashMap or array inside getShape or getCollisionShape (Yuushya, Paladin's Furniture, Quark posts, Create belts, Decocraft).
     * MoreCulling's pass fills those on one thread before a world is open. Without it several threads would do that at once in the game.
     * So the shape code of mods still runs in the pass; only Minecraft's own shape sums wait.
     */
    private static final ClassValue<Work> WORK = new ClassValue<>() {
        @Override protected Work computeValue(Class<?> block) {
            Work work = Work.NOTHING;
            try {
                for (Class<?> c = block; !c.getName().startsWith("net.minecraft."); c = c.getSuperclass())
                    for (var m : c.getDeclaredMethods())
                        switch (m.getName()) {
                            case "getOcclusionShape", "getCollisionShape", "getBlockSupportShape" -> { return Work.ALL; }
                            case "getShape" -> work = Work.SHAPE_ONLY;
                            default -> {}
                        }
            } catch (Throwable t) { // a method that names a class of a missing mod
                return Work.ALL;
            }
            return work;
        }
    };

    private record Scan(NativeImage image, int minX, int maxX, int minY, int maxY) {}

    /** Answers of the pixel scans, only between the start and the end of the passes. The images do not change in that time. */
    private static final Map<Scan, Boolean> SCANS = new HashMap<>();
    private static Thread passThread; // the only thread that may use SCANS; null outside the passes
    private static int later, now, scansSaved;

    private CullingPass() {}

    public static Work workFor(Class<?> block) {
        if (passThread == null) passThread = Thread.currentThread();
        Work work = WORK.get(block);
        if (work == Work.ALL) now++; else later++;
        return work;
    }

    public static boolean scan(NativeImage image, int minX, int maxX, int minY, int maxY, BooleanSupplier original) {
        if (passThread != Thread.currentThread()) return original.getAsBoolean();
        Scan key = new Scan(image, minX, maxX, minY, maxY);
        Boolean known = SCANS.get(key);
        if (known != null) { scansSaved++; return known; }
        boolean answer = original.getAsBoolean();
        SCANS.put(key, answer);
        return answer;
    }

    /** This event comes after MoreCulling added its two listeners, so this one runs after them. */
    @SubscribeEvent
    static void listeners(RegisterClientReloadListenersEvent event) {
        if (!ModList.get().isLoaded("moreculling")) return;
        event.registerReloadListener((ResourceManagerReloadListener) manager -> {
            if (passThread == null) return;
            SKM4Quick.LOG.info("MoreCulling: shapes of {} block states wait until they are needed, {} made now; {} pixel scans done, {} repeats saved",
                    later, now, SCANS.size(), scansSaved);
            passThread = null;
            SCANS.clear();
            later = now = scansSaved = 0;
        });
    }
}
