package dev.skm4.tv.client;

import dev.skm4.tv.Clock;
import dev.skm4.tv.Net;
import dev.skm4.tv.Remote;
import dev.skm4.tv.SKM4Tv;
import dev.skm4.tv.TvEntity;
import dev.skm4.tv.Watch;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.InteractionHand;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@Mod(value = SKM4Tv.MODID, dist = Dist.CLIENT)
public final class Client {
    private static long last = System.nanoTime(), rest;

    public Client(IEventBus bus, ModContainer mod) {
        mod.registerConfig(ModConfig.Type.CLIENT, Settings.SPEC);
        Video.prepare();
        Watch.Hook.now = new Watch() {
            @Override public void added(TvEntity tv) { Sets.add(tv); }
            @Override public void open(BlockPos pos, boolean watch, boolean manage, String owner) { TvScreen.open(pos, watch, manage, owner); }
        };
        bus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerBlockEntityRenderer(SKM4Tv.TV_ENTITY.get(), c -> new TvRenderer()));
        // Resource packs have changed: give every picture back and make it again when it is needed.
        bus.addListener((RegisterClientReloadListenersEvent e) -> e.registerReloadListener((ResourceManagerReloadListener) m -> { Paint.forget(); Card.forget(); Web.forget(); Noise.forget(); Trailer.forget(); Voice.forget(); }));
        var game = NeoForge.EVENT_BUS;
        game.addListener((ClientTickEvent.Post e) -> Sets.tick(Minecraft.getInstance()));
        game.addListener((PlayerInteractEvent.RightClickEmpty e) -> point(e));
        game.addListener((RenderFrameEvent.Pre e) -> frame(Minecraft.getInstance()));
        game.addListener((CustomizeGuiOverlayEvent.DebugText e) -> { if (Minecraft.getInstance().getDebugOverlay().showDebugScreen()) e.getRight().add("SKM4 TV: " + TvRenderer.drawn + " of " + Sets.count() + " drawn"); });
    }

    /** An empty hand clicks into the air: maybe at a Big TV that hangs too high. The server decides. */
    private static void point(PlayerInteractEvent.RightClickEmpty e) {
        var net = Minecraft.getInstance().getConnection();
        if (e.getHand() != InteractionHand.MAIN_HAND || e.getEntity().isSpectator() || net == null || !net.hasChannel(Net.Point.TYPE)) return;
        var hit = Remote.aimed(e.getEntity());
        if (hit == null) return;
        PacketDistributor.sendToServer(new Net.Point(hit.getBlockPos()));
        e.getEntity().swing(InteractionHand.MAIN_HAND);
    }

    private static void frame(Minecraft mc) {
        long t = System.nanoTime();
        if (mc.isPaused()) { rest += t - last; if (rest >= 1_000_000) { Clock.paused += rest / 1_000_000; rest %= 1_000_000; } }
        last = t;
        TvRenderer.drawn = 0;
        // The film never holds up the others: on a slow computer it has a new picture for every frame. Cards and previews are rare.
        Trailer.frame();
        if (!Card.upload()) Web.upload();
    }
}
