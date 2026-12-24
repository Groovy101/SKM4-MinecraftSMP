package dev.skm4.intro.client;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import net.neoforged.fml.ModList;

/** SKM4 Flow's entrance. Normally it waits for the film, but somebody can type /intro while it is already running. Then the film waits. */
final class Entrance {
    private static final MethodHandle ACTIVE = find();

    private Entrance() {}

    private static MethodHandle find() {
        if (!ModList.get().isLoaded("skm4flow")) return null;
        try {
            var m = Class.forName("dev.skm4.flow.Arrival").getDeclaredMethod("active");
            m.setAccessible(true);
            return MethodHandles.lookup().unreflect(m);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return null;
        }
    }

    static boolean running() {
        if (ACTIVE == null) return false;
        try {
            return (boolean) ACTIVE.invokeExact();
        } catch (Throwable t) {
            return false;
        }
    }
}
