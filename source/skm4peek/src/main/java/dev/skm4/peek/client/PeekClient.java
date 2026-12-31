package dev.skm4.peek.client;

import com.mojang.brigadier.arguments.StringArgumentType;
import dev.skm4.peek.Net;
import dev.skm4.peek.SKM4Peek;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ContainerScreenEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;

import java.util.Locale;

@Mod(value = SKM4Peek.ID, dist = Dist.CLIENT)
public class PeekClient {
    /** For filming on a slow machine: animations run at this fraction of their speed. */
    static final double CLOCK = Double.parseDouble(System.getProperty("skm4peek.clock", "1"));
    /** Seconds, for things that wobble. Small enough that a float still counts single frames. */
    static double time() {
        return (Util.getMillis() % 3_600_000L) * CLOCK / 1000.0;
    }

    private static boolean naming;
    private static Screen named;

    public PeekClient(IEventBus bus, ModContainer container) {
        Net.client = new Peers();
        container.registerConfig(ModConfig.Type.CLIENT, PeekSettings.SPEC);
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        Screens.load();
        bus.addListener((ModConfigEvent.Loading e) -> Screens.forget());
        bus.addListener((ModConfigEvent.Reloading e) -> Screens.forget());
        bus.addListener((RegisterClientReloadListenersEvent e) -> e.registerReloadListener((ResourceManagerReloadListener) m -> PanelPainter.forget()));
        bus.addListener((RegisterGuiLayersEvent e) -> e.registerBelow(VanillaGuiLayers.CAMERA_OVERLAYS, ResourceLocation.fromNamespaceAndPath(SKM4Peek.ID, "boxes"), Boxes::draw));
        bus.addListener((FMLClientSetupEvent e) -> e.enqueueWork(PeekClient::later));
        NeoForge.EVENT_BUS.register(PeekClient.class);
    }

    private static void later() {
        if (!ModList.get().isLoaded("entity_model_features")) return;
        try {
            EmfBridge.start();
        } catch (Throwable e) {
            SKM4Peek.LOG.warn("Could not hook into Entity Model Features; arms may sway a little", e);
        }
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Reporter.tick();
        Screen screen = Minecraft.getInstance().screen;
        if (naming && screen != named && screen != null) {
            Object real = Compat.unwrap(screen);
            Screens.What what = Screens.of(screen);
            String line = real.getClass().getName() + " @" + real.getClass().getModule().getName() + " = " + what.kind() + (what.panel() ? "" : what.board() ? " (told in words)" : " (icon only)");
            SKM4Peek.LOG.info("Screen: {}", line);
            if (Minecraft.getInstance().player != null) Minecraft.getInstance().player.sendSystemMessage(Component.literal(line));
        }
        named = screen;
    }

    @SubscribeEvent
    public static void frame(RenderFrameEvent.Pre event) {
        Poser.inScreen = false;
        Peers.frame();
    }

    @SubscribeEvent
    public static void world(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        if (!Compat.shadowPass()) Boxes.seen(event.getModelViewMatrix(), event.getProjectionMatrix(), event.getCamera().getPosition());
        if ((Peers.SEEN.isEmpty() && Flights.none()) || Compat.shadowPass()) return;
        Minecraft mc = Minecraft.getInstance();
        WorldView.zoom = event.getProjectionMatrix().m11();
        // The stage's own stack is empty: the camera's turn is already in the view matrix.
        WorldView.draw(new com.mojang.blaze3d.vertex.PoseStack(), event.getCamera().getPosition(), event.getFrustum(), mc.renderBuffers().bufferSource());
    }

    /** Another mod draws something else in place of this player, a disguise for example: then the hologram must not give them away. */
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void replaced(RenderPlayerEvent.Pre event) {
        if (!Poser.inScreen && !PanelPainter.drawingDoll) Peers.drawn(event.getEntity(), event.isCanceled());
    }

    @SubscribeEvent
    public static void name(RenderNameTagEvent event) {
        if (PanelPainter.drawingDoll) event.setCanRender(TriState.FALSE);
    }

    // ---- our own screens ----

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void before(ScreenEvent.Render.Pre event) {
        Poser.inScreen = true;
        if (event.getScreen() instanceof AbstractContainerScreen<?> s) Recorder.begin(s);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void drawn(ContainerScreenEvent.Render.Foreground event) {
        if (Recorder.on) Recorder.finish(event.getContainerScreen());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void after(ScreenEvent.Render.Post event) {
        Poser.inScreen = false;
        if (Recorder.on && event.getScreen() instanceof AbstractContainerScreen<?> s) Recorder.finish(s);
        if (event.getScreen() instanceof ChatScreen) Overlays.chat(event.getGuiGraphics(), event.getScreen().height);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public static void clicked(ScreenEvent.MouseButtonPressed.Pre event) {
        Reporter.click();
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public static void typed(ScreenEvent.CharacterTyped.Pre event) {
        Reporter.key(event.getScreen());
    }

    @SubscribeEvent
    public static void key(InputEvent.Key event) {
        Reporter.input();
    }

    @SubscribeEvent
    public static void button(InputEvent.MouseButton.Pre event) {
        Reporter.input();
    }

    @SubscribeEvent
    public static void wheel(InputEvent.MouseScrollingEvent event) {
        Reporter.input();
    }

    @SubscribeEvent
    public static void joined(ClientPlayerNetworkEvent.LoggingIn event) {
        Reporter.reset();
    }

    @SubscribeEvent
    public static void left(ClientPlayerNetworkEvent.LoggingOut event) {
        Reporter.reset();
        Peers.reset();
    }

    @SubscribeEvent
    public static void commands(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("peek")
                .then(Commands.literal("share").then(Commands.argument("what", StringArgumentType.word())
                        .suggests((c, b) -> {
                            for (var s : PeekSettings.Share.values()) b.suggest(s.name().toLowerCase(Locale.ROOT));
                            return b.buildFuture();
                        })
                        .executes(c -> {
                            PeekSettings.Share share;
                            try {
                                share = PeekSettings.Share.valueOf(StringArgumentType.getString(c, "what").toUpperCase(Locale.ROOT));
                            } catch (IllegalArgumentException e) {
                                c.getSource().sendFailure(Component.translatable("skm4peek.command.unknown"));
                                return 0;
                            }
                            PeekSettings.SHARE.set(share);
                            PeekSettings.SHARE.save();
                            c.getSource().sendSuccess(() -> Component.translatable("skm4peek.command.share." + share.name().toLowerCase(Locale.ROOT)), false);
                            return 1;
                        })))
                .then(Commands.literal("on").executes(c -> show(c.getSource(), true)))
                .then(Commands.literal("off").executes(c -> show(c.getSource(), false)))
                .then(Commands.literal("boxes").then(Commands.literal("on").executes(c -> boxes(c.getSource(), true))).then(Commands.literal("off").executes(c -> boxes(c.getSource(), false))))
                .then(Commands.literal("names").executes(c -> {
                    naming = !naming;
                    c.getSource().sendSuccess(() -> Component.translatable(naming ? "skm4peek.command.names.on" : "skm4peek.command.names.off"), false);
                    return 1;
                })));
    }

    private static int boxes(net.minecraft.commands.CommandSourceStack source, boolean on) {
        PeekSettings.BOXES.set(on);
        PeekSettings.BOXES.save();
        if (!on) Boxes.clear();
        source.sendSuccess(() -> Component.translatable(on ? "skm4peek.command.boxes.on" : "skm4peek.command.boxes.off"), false);
        return 1;
    }

    private static int show(net.minecraft.commands.CommandSourceStack source, boolean on) {
        PeekSettings.PANELS.set(on);
        PeekSettings.PANELS.save();
        source.sendSuccess(() -> Component.translatable(on ? "skm4peek.command.on" : "skm4peek.command.off"), false);
        return 1;
    }
}
