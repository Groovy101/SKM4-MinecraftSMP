package dev.skm4.light.client;

import dev.skm4.light.SKM4Light;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;

public final class LightClient {
    private static int strikes;

    private LightClient() {}

    public static void start(ModContainer mod) {
        mod.registerConfig(ModConfig.Type.CLIENT, LightConfig.SPEC);
        mod.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        var bus = NeoForge.EVENT_BUS;
        bus.addListener((ClientPlayerNetworkEvent.LoggingIn e) -> strikes = 0);
        bus.addListener((ClientTickEvent.Post e) -> guard(Lights::tick));
        bus.addListener((RenderFrameEvent.Pre e) -> guard(() -> Lights.frame(e.getPartialTick())));
        // what other mods draw into the world by themselves, like the items on a crafting table
        bus.addListener(EventPriority.HIGHEST, (RenderLevelStageEvent e) -> Lights.drawing = true);
        bus.addListener(EventPriority.LOWEST, (RenderLevelStageEvent e) -> Lights.drawing = false);
        bus.addListener((ChunkEvent.Load e) -> {
            if (e.getLevel() == Minecraft.getInstance().level) Lights.chunkChanged(e.getChunk().getPos().x, e.getChunk().getPos().z);
        });
        bus.addListener((CustomizeGuiOverlayEvent.DebugText e) -> {
            if (Minecraft.getInstance().getDebugOverlay().showDebugScreen()) e.getRight().add(Lights.report());
        });
    }

    /** A light is never worth a crash: after three errors it stays dark until the next join. */
    private static void guard(Runnable r) {
        if (strikes >= 3) return;
        try {
            r.run();
        } catch (RuntimeException | LinkageError e) {
            SKM4Light.LOG.error("[SKM4 Light] Failed ({} of 3, then it stays off until the next join)", ++strikes, e);
            try {
                Lights.clear();
            } catch (RuntimeException | LinkageError again) {
                Volume.erase();
            }
        }
    }
}
