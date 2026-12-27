package dev.skm4.tv.compat;

import dev.skm4.tv.SKM4Tv;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.fml.ModList;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/** SKM4 Core's jail, if there is one. */
public final class Jail {
    private Jail() {}
    private static final MethodHandle HELD = find();

    private static MethodHandle find() {
        if (!ModList.get().isLoaded("skm4core")) return null;
        try {
            return MethodHandles.publicLookup().findStatic(Class.forName("dev.skm4.core.jail.JailManager"), "isHeld", MethodType.methodType(boolean.class, Entity.class));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            SKM4Tv.LOG.warn("[SKM4 TV] SKM4 Core's jail can't be asked, so the TV also works in there: {}", e.toString());
            return null;
        }
    }

    /** Arrested or in jail. */
    public static boolean holds(ServerPlayer p) {
        if (HELD == null) return false;
        try { return (boolean) HELD.invokeExact((Entity) p); } catch (Throwable t) { return false; }
    }
}
