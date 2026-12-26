package dev.skm4.flags.client;

import dev.skm4.flags.SKM4Flags;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.item.Item;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = SKM4Flags.MODID, dist = Dist.CLIENT)
public final class Client {
    public Client(IEventBus bus) {
        bus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(SKM4Flags.HUNG.get(), HungRenderer::new));
        bus.addListener((RegisterClientReloadListenersEvent e) -> e.registerReloadListener((ResourceManagerReloadListener) m -> Atlas.forget()));
        bus.addListener((RegisterClientExtensionsEvent e) -> e.registerItem(new IClientItemExtensions() {
            private Toys toys;
            @Override public BlockEntityWithoutLevelRenderer getCustomRenderer() { if (toys == null) toys = new Toys(); return toys; }
        }, SKM4Flags.PIECES.values().stream().map(i -> i.get()).toArray(Item[]::new)));
        var game = NeoForge.EVENT_BUS;
        game.addListener((ClientTickEvent.Post e) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null && !mc.isPaused()) Wind.tick(mc.level);
            Hands.tick(mc);
        });
        game.addListener((RenderFrameEvent.Pre e) -> { Atlas.nextFrame(); Wind.frame(e.getPartialTick().getGameTimeDeltaPartialTick(false)); });
        game.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> Hands.forget());
        game.addListener(Hands::click);
        game.addListener(Hands::wheel);
        game.addListener(Hands::draw);
        game.addListener((RenderGuiEvent.Post e) -> Hands.hint(e.getGuiGraphics()));
        game.addListener((CustomizeGuiOverlayEvent.DebugText e) -> { if (Minecraft.getInstance().getDebugOverlay().showDebugScreen()) e.getRight().add("SKM4 Flags: " + HungRenderer.drawn + " drawn, " + Atlas.state()); HungRenderer.drawn = 0; });
    }
}
