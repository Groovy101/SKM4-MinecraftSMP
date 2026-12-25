package dev.skm4.light.client;

import dev.skm4.light.SKM4Light;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.ModList;

/** Hide and seek (SKM4 Props): somebody who is a barrel right now must not glow because of the torch in their hand. */
final class Disguise {
    private static MethodHandle of;
    private static boolean asked;

    private Disguise() {}

    static boolean on(Player p) {
        if (!asked) {
            asked = true;
            if (ModList.get().isLoaded("skm4props")) try {
                of = MethodHandles.publicLookup().unreflect(Class.forName("dev.skm4.props.Props").getMethod("of", Player.class));
            } catch (ReflectiveOperationException | LinkageError e) {
                SKM4Light.LOG.warn("[SKM4 Light] Could not ask SKM4 Props who is disguised: {}", e.toString());
            }
        }
        if (of == null) return false;
        try {
            return (Object) of.invoke(p) != null;
        } catch (Throwable e) {
            of = null;
            SKM4Light.LOG.warn("[SKM4 Light] SKM4 Props did not answer who is disguised: {}", e.toString());
            return false;
        }
    }
}
