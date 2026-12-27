package dev.skm4.tv.compat;

import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

/** The blocks of a flying craft (Sable) are kept far away and only shown where players see them. This turns one place into the other. */
public final class Craft {
    private static final boolean SABLE = ModList.get().isLoaded("sable");
    private Craft() {}

    /** Where players see this place. */
    public static Vec3 toWorld(Level level, Vec3 at) { return SABLE ? Hook.out(level, at) : at; }

    private static final class Hook {
        static Vec3 out(Level l, Vec3 a) { return dev.ryanhcode.sable.Sable.HELPER.getContaining(l, a) != null ? dev.ryanhcode.sable.Sable.HELPER.projectOutOfSubLevel(l, a) : a; }
    }
}
