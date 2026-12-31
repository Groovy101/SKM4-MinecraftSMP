package dev.skm4.flow;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import org.slf4j.Logger;

@Mod(value = Flow.ID, dist = Dist.CLIENT)
public final class Flow {
    public static final String ID = "skm4flow";
    static final Logger LOG = LogUtils.getLogger();
    static final int CREAM = 0xFFF6DC, GOLD = 0xF2B01E, MAROON = 0x4A1210;
    /** Below 1 plays everything that runs on the wall clock slower. For filming only. */
    private static final double CLOCK = Double.parseDouble(System.getProperty("skm4flow.clock", "1"));

    public Flow(net.neoforged.bus.api.IEventBus bus, ModContainer mod) {
        Sheet.register(bus);
        mod.registerConfig(ModConfig.Type.CLIENT, FlowConfig.SPEC);
        mod.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingIn e) -> STRIKES.clear());
        Bodies.register();
        Arrival.register();
        Departure.register();
        Roster.register();
        Guest.register();
        Pulse.register();
        Cover.register();
    }

    /** Milliseconds, for the parts that play while no world is ticking. */
    static double now() { return System.nanoTime() / 1.0e6 * CLOCK; }

    static float clamp(float x) { return Mth.clamp(x, 0F, 1F); }

    static float smooth(float x) { x = clamp(x); return x * x * x * (x * (x * 6 - 15) + 10); }

    static float out(float x) { x = 1 - clamp(x); return 1 - x * x * x; }

    static float in(float x) { x = clamp(x); return x * x * x; }

    /** Goes a little past the mark and settles: the "pop". */
    static float pop(float x) { x = clamp(x) - 1; return 1 + 2.7F * x * x * x + 1.7F * x * x; }

    static int argb(float alpha, int rgb) { return (int) (clamp(alpha) * 255) << 24 | rgb & 0xFFFFFF; }

    static void sound(SoundEvent s, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(s, pitch, volume));
    }

    private static final java.util.Map<String, Integer> STRIKES = new java.util.HashMap<>();

    /** This part failed three times and rests until the next join. Whatever waits for it must not be started. */
    static boolean off(String what) { return STRIKES.getOrDefault(what, 0) >= 3; }

    /** Nothing in here may ever cost somebody their game: on any error everything is put back to normal. */
    static void guard(String what, Runnable r) {
        if (off(what)) return;
        try {
            r.run();
        } catch (RuntimeException | LinkageError e) {
            failed(what, e);
        }
    }

    /** The same for a question. No, if it can't be answered. */
    static boolean ask(String what, java.util.function.BooleanSupplier q) {
        if (off(what)) return false;
        try {
            return q.getAsBoolean();
        } catch (RuntimeException | LinkageError e) {
            failed(what, e);
            return false;
        }
    }

    private static void failed(String what, Throwable e) {
        int n = STRIKES.merge(what, 1, Integer::sum);
        LOG.error("[SKM4 Flow] {} failed ({} of 3, then it stays off until the next join)", what, n, e);
        Arrival.stop();
        Departure.abort();
        Bodies.clear();
        Cover.clear();
        Roster.clear();
    }
}
