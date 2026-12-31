package dev.skm4.peek.client;

import dev.skm4.peek.SKM4Peek;
import dev.skm4.peek.Board;
import dev.skm4.peek.Kind;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.fml.ModList;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

/** Small questions to other mods. Each one is looked up once, and simply answers "no" when the mod is not there or has changed. */
final class Compat {
    private static final Object NO = new Object();
    private static Object afk, arrest, shadow, station, showing, sodium, keys;

    private Compat() {}

    private static boolean there(String mod) {
        return ModList.get().isLoaded(mod);
    }

    /** AFK Station's own idea of being away. */
    static boolean afk() {
        if (afk == NO) return false;
        try {
            if (afk == null) {
                afk = NO;
                if (!there("afkstation")) return false;
                afk = Class.forName("net.zynwro.afkstation.AFKStationCore").getField("isAfk");
            }
            return ((Field) afk).getBoolean(null);
        } catch (ReflectiveOperationException | RuntimeException e) {
            afk = failed("AFK Station", e);
            return false;
        }
    }

    /** SKM4 Core holds the arms of somebody under arrest. */
    static boolean arrested(LivingEntity entity) {
        if (arrest == NO) return false;
        try {
            if (arrest == null) {
                arrest = NO;
                if (!there("skm4core")) return false;
                arrest = MethodHandles.lookup().findStatic(Class.forName("dev.skm4.core.client.ArrestClient"), "hidesHeldItems", MethodType.methodType(boolean.class, LivingEntity.class));
            }
            return (boolean) ((MethodHandle) arrest).invokeExact(entity);
        } catch (Throwable e) {
            arrest = failed("SKM4 Core", e);
            return false;
        }
    }

    /** Shader packs draw the world a second time for its shadows; holograms cast none. */
    static boolean shadowPass() {
        if (shadow == NO) return false;
        try {
            if (shadow == null) {
                shadow = NO;
                if (!there("iris")) return false;
                Object api = Class.forName("net.irisshaders.iris.api.v0.IrisApi").getMethod("getInstance").invoke(null);
                MethodHandle h = MethodHandles.publicLookup().findVirtual(Class.forName("net.irisshaders.iris.api.v0.IrisApi"), "isRenderingShadowPass", MethodType.methodType(boolean.class));
                shadow = h.bindTo(api).asType(MethodType.methodType(boolean.class));
            }
            return (boolean) ((MethodHandle) shadow).invokeExact();
        } catch (Throwable e) {
            shadow = failed("Iris", e);
            return false;
        }
    }

    static Object unwrap(Screen screen) {
        if (station == NO || !screen.getClass().getName().startsWith("dev.ftb.mods.ftblibrary.ui.")) return screen;
        try {
            if (station == null) station = Class.forName("dev.ftb.mods.ftblibrary.ui.IScreenWrapper").getMethod("getGui");
            Object real = ((Method) station).invoke(screen);
            return real == null ? screen : real;
        } catch (ReflectiveOperationException | RuntimeException e) {
            station = failed("FTB Library", e);
            return screen;
        }
    }

    /** What is on this window, null if nobody can tell. SKM4 Core knows its own windows. */
    static Board board(Screen screen, Kind kind) {
        String name = screen.getClass().getName();
        if (name.equals(SodiumBoard.SCREEN)) return sodium(screen, kind);
        if (name.startsWith("net.minecraft.client.gui.screens.")) return WidgetBoard.read(screen, kind);
        if (showing == NO || !name.startsWith("dev.skm4.core.")) return null;
        try {
            if (showing == null) {
                showing = NO;
                showing = MethodHandles.publicLookup().findStatic(Class.forName("dev.skm4.core.client.Showing"), "of", MethodType.methodType(CompoundTag.class, Screen.class));
            }
            CompoundTag told = (CompoundTag) ((MethodHandle) showing).invokeExact(screen);
            return told == null ? null : Board.of(told, kind, I18n::exists);
        } catch (Throwable e) {
            showing = failed("SKM4 Core about its windows", e);
            return null;
        }
    }

    private static Board sodium(Screen screen, Kind kind) {
        if (sodium == NO) return null;
        try {
            if (sodium == null) sodium = new SodiumBoard();
            return ((SodiumBoard) sodium).read(screen, kind);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            sodium = failed("Sodium", e);
            return null;
        }
    }

    /** What a button says. SKM4 Menu puts keys with plain letters in front of the buttons of the pause menu; the button behind it has the word of the language file. */
    static Component label(AbstractWidget button) {
        if (keys == NO || !button.getClass().getName().equals("dev.skm4.menu.KeyButton")) return button.getMessage();
        try {
            if (keys == null) {
                Field pairs = Class.forName("dev.skm4.menu.Pause").getDeclaredField("pairs");
                pairs.setAccessible(true);
                keys = pairs;
            }
            for (Object pair : (List<?>) ((Field) keys).get(null)) if (part(pair, "key") == button) return ((AbstractWidget) part(pair, "real")).getMessage();
        } catch (ReflectiveOperationException | RuntimeException e) {
            keys = failed("SKM4 Menu", e);
        }
        return button.getMessage();
    }

    private static Object part(Object pair, String name) throws ReflectiveOperationException {
        Method m = pair.getClass().getDeclaredMethod(name);
        m.setAccessible(true);
        return m.invoke(pair);
    }

    private static Object failed(String mod, Throwable e) {
        SKM4Peek.LOG.warn("Could not ask {}: {}", mod, e.toString());
        return NO;
    }
}
