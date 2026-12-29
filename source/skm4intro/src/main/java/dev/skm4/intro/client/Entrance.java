package dev.skm4.intro.client;

import dev.skm4.intro.SKM4Intro;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import net.neoforged.fml.ModList;

/** SKM4 Flow's entrance. Normally it waits for the film, but somebody can type /intro while it is already running. Then the film waits. */
final class Entrance {
    private static final MethodHandle ACTIVE = find("active"), COMING = find("coming"), HIGH = find("high"), INSIDE = find("inside"), LOOKS = find("looks"), SETTLED = find("settled");

    private Entrance() {}

    private static MethodHandle find(String name) {
        if (!ModList.get().isLoaded("skm4flow")) return null;
        try {
            var m = Class.forName("dev.skm4.flow.Arrival").getDeclaredMethod(name);
            m.setAccessible(true);
            return MethodHandles.lookup().unreflect(m);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            SKM4Intro.LOG.warn("[SKM4 Intro] SKM4 Flow has no Arrival.{}, it is another version: {}", name, e.toString());
            return null;
        }
    }

    /** Whether it is running, or will as soon as nothing is in front any more. */
    static boolean coming() { return COMING == null ? running() : ask(COMING, false); }

    /** It is still to begin, or waits in the sky. */
    static boolean high() { return HIGH != null && ask(HIGH, false); }

    /** The player is below so much land or roof that there is nothing to see from above. */
    static boolean inside() {
        var type = net.minecraft.client.Minecraft.getInstance().level.dimensionType();
        return INSIDE == null ? type.hasCeiling() || !type.hasSkyLight() : ask(INSIDE, false);
    }

    /** Somebody is looking at this window. */
    static boolean looks() {
        boolean told = net.minecraft.client.Minecraft.getInstance().isWindowActive();
        return LOOKS == null ? told : ask(LOOKS, told);
    }

    /** Has the game caught up with the server, so that the entrance would be seen? Yes, if nobody can tell. Asked in every tick in which the player waits for it: that is what its patience is counted by. */
    static boolean settled() { return SETTLED == null || ask(SETTLED, true); }

    static boolean running() { return ACTIVE != null && ask(ACTIVE, false); }

    private static boolean ask(MethodHandle what, boolean otherwise) {
        try {
            return (boolean) what.invokeExact();
        } catch (Throwable t) {
            return otherwise;
        }
    }
}
