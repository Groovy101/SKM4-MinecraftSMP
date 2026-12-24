package dev.skm4.core.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.skm4.core.SKM4Core;
import dev.skm4.core.SkmRegistry;
import dev.skm4.core.ride.GerakManager;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Gerak on the client: the car, the ride window, the GPS and the fade to black. */
public final class GerakClient {
    private GerakClient() {}

    private static float fade, fadeO;
    private static boolean fadeOut;
    private static int fadeTicks;

    public static void register() {
        GerakManager.Sink.panel = GerakClient::onPanel;
        GerakManager.Sink.fade = f -> {
            fadeOut = f.out();
            fadeTicks = 0;
            if (fadeOut && Minecraft.getInstance().screen instanceof GerakScreen) Minecraft.getInstance().setScreen(null);
        };
        NeoForge.EVENT_BUS.addListener(GerakClient::onTick);
        NeoForge.EVENT_BUS.addListener(GerakClient::onGui);
        NeoForge.EVENT_BUS.addListener(GerakClient::onMouse);
        GerakGps.register();
    }

    /** Sitting in a Gerak: right-click opens the ride window again (after Close). */
    private static void onMouse(net.neoforged.neoforge.client.event.InputEvent.MouseButton.Pre e) {
        Minecraft mc = Minecraft.getInstance();
        if (e.getButton() != org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_RIGHT || e.getAction() != org.lwjgl.glfw.GLFW.GLFW_PRESS) return;
        if (mc.screen != null || mc.player == null || !(mc.player.getVehicle() instanceof dev.skm4.core.ride.GerakCar)) return;
        if (mc.options.keyPlayerList.isDown()) return; // Tab held: the Tab menu has it
        e.setCanceled(true);
        mc.player.connection.sendCommand("gerak");
    }

    private static void onPanel(GerakManager.Panel panel) {
        Minecraft mc = Minecraft.getInstance();
        JsonObject o = JsonParser.parseString(panel.json()).getAsJsonObject();
        if (o.has("close")) {
            if (mc.screen instanceof GerakScreen) mc.setScreen(null);
            return;
        }
        if (mc.screen instanceof GerakScreen s) s.update(o);
        else if (mc.screen instanceof GerakGpsScreen gps) gps.back().update(o);
        else if (o.get("open").getAsBoolean() && (mc.screen == null || mc.screen instanceof net.minecraft.client.gui.screens.ChatScreen)) {
            mc.setScreen(new GerakScreen(o));
        }
    }

    private static void onTick(ClientTickEvent.Post e) {
        fadeO = fade;
        fade = Mth.approach(fade, fadeOut ? 1 : 0, 1 / 18F);
        // Never stuck black: whatever went wrong on the server, the screen clears after 30 s.
        if (fadeOut && ++fadeTicks > 600) fadeOut = false;
    }

    private static void onGui(RenderGuiEvent.Post e) {
        float f = Mth.lerp(e.getPartialTick().getGameTimeDeltaPartialTick(false), fadeO, fade);
        if (f <= 0.001F) return;
        int a = (int) (Mth.clamp(f, 0, 1) * 255) << 24;
        var g = e.getGuiGraphics();
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), 1000, a);
    }

    @EventBusSubscriber(modid = SKM4Core.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        private Setup() {}

        @SubscribeEvent
        public static void renderers(EntityRenderersEvent.RegisterRenderers e) {
            e.registerEntityRenderer(SkmRegistry.GERAK_CAR.get(), GerakCarRenderer::new);
        }
    }

}
