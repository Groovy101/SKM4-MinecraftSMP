package dev.skm4.flags.compat;

import java.lang.reflect.Method;
import net.neoforged.fml.ModList;

/** Iris draws everything a second time for the shadows of a shader pack. Those need no folds and no fine cords. */
public final class Shadows {
    private static Object iris;
    private static Method pass;
    static {
        if (ModList.get().isLoaded("iris")) try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            pass = api.getMethod("isRenderingShadowPass");
            iris = api.getMethod("getInstance").invoke(null);
        } catch (ReflectiveOperationException | LinkageError e) { pass = null; }
    }
    private Shadows() {}

    public static boolean now() {
        if (pass == null) return false;
        try { return (Boolean) pass.invoke(iris); } catch (ReflectiveOperationException e) { pass = null; return false; }
    }
}
