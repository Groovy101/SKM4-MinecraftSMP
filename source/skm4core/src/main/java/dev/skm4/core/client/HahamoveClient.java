package dev.skm4.core.client;

import dev.skm4.core.SKM4Core;
import dev.skm4.core.SkmRegistry;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/** Hahamove on the client: the window, the rider and the van. Calling is /hahamove only (no key, it can cost a fee). */
public final class HahamoveClient {
    private HahamoveClient() {}

    @EventBusSubscriber(modid = SKM4Core.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        private Setup() {}

        @SubscribeEvent
        public static void screens(RegisterMenuScreensEvent e) {
            e.register(SkmRegistry.PARCEL_MENU.get(), ParcelScreen::new);
        }

        @SubscribeEvent
        public static void renderers(EntityRenderersEvent.RegisterRenderers e) {
            e.registerEntityRenderer(SkmRegistry.HAHAMOVE_RIDER.get(), HahamoveRiderRenderer::new);
            e.registerEntityRenderer(SkmRegistry.HAHAMOVE_VAN.get(), HahamoveVanRenderer::new);
        }
    }
}
