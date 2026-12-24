package dev.skm4.core.client;

import dev.skm4.core.SKM4Core;
import dev.skm4.core.SkmRegistry;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid = SKM4Core.MODID, value = Dist.CLIENT)
public final class ClientEvents {
    private ClientEvents() {}

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(SkmRegistry.COURIER.get(), CourierRenderer::new);
        event.registerEntityRenderer(SkmRegistry.GUARD.get(), GuardRenderer::new);
    }
}
