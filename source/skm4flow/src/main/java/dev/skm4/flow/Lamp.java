package dev.skm4.flow;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.minecraft.world.level.Level;

/** Real light on floor, walls and players around a special entrance. SKM4 Light makes it, 1.0.1 or newer; without it nothing is lit up. */
final class Lamp {
    private Lamp() {}

    private static final String LIGHTS = "dev.skm4.light.client.Lights";
    private static final MethodHandle PUT = find("lamp", MethodType.methodType(void.class, long.class, double.class, double.class, double.class, float.class)),
            MIX = find("mix", MethodType.methodType(int.class, int.class, Level.class, double.class, double.class, double.class));

    private static MethodHandle find(String name, MethodType type) {
        try {
            return MethodHandles.publicLookup().findStatic(Class.forName(LIGHTS), name, type);
        } catch (ReflectiveOperationException | LinkageError e) {
            return null;
        }
    }

    /** Has to be said again in every tick, otherwise it goes out. level: 0 to 14, like a block of the game. */
    static void put(long id, double x, double y, double z, float level) {
        if (PUT != null) try {
            PUT.invokeExact(id, x, y, z, level);
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    /** The light of the game at a place, together with all lamps. */
    static int mix(int light, Level level, double x, double y, double z) {
        if (PUT == null || MIX == null) return light;
        try {
            return (int) MIX.invokeExact(light, level, x, y, z);
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
    }
}
