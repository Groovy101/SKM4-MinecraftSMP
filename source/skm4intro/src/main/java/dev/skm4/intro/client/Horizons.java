package dev.skm4.intro.client;

import dev.skm4.intro.SKM4Intro;
import net.neoforged.fml.ModList;

/** Distant Horizons draws far land from its own memory. A new player has none yet, only pieces with holes, so it rests during the film. Its settings are not touched. */
final class Horizons {
    private static boolean hidden;

    private Horizons() {}

    static void show(boolean on) {
        if (on != hidden || !ModList.get().isLoaded("distanthorizons")) return;
        try {
            Object configs = Class.forName("com.seibel.distanthorizons.api.DhApi$Delayed").getField("configs").get(null);
            if (configs == null) return;
            Object graphics = call("com.seibel.distanthorizons.api.interfaces.config.IDhApiConfig", configs, "graphics");
            Object drawing = call("com.seibel.distanthorizons.api.interfaces.config.client.IDhApiGraphicsConfig", graphics, "renderingEnabled");
            var value = Class.forName("com.seibel.distanthorizons.api.interfaces.config.IDhApiConfigValue");
            if (on) value.getMethod("clearValue").invoke(drawing); else value.getMethod("setValue", Object.class).invoke(drawing, false);
            hidden = !on;
        } catch (ReflectiveOperationException | LinkageError e) {
            hidden = false;
            SKM4Intro.LOG.info("[SKM4 Intro] Distant Horizons could not be asked: {}", e.toString());
        }
    }

    private static Object call(String type, Object on, String name) throws ReflectiveOperationException { return Class.forName(type).getMethod(name).invoke(on); }
}
