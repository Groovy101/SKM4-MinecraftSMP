package dev.skm4.cam.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.skm4.cam.SKM4Cam;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderBlockScreenEffectEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.client.settings.KeyConflictContext;

import java.util.Set;

@EventBusSubscriber(modid = SKM4Cam.MODID, value = Dist.CLIENT)
public final class CamClient {
    private static final KeyMapping KEY = new KeyMapping("key.skm4cam.toggle", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM,
        InputConstants.KEY_F4, "key.categories.misc");

    private static final Set<ResourceLocation> HIDDEN = Set.of(VanillaGuiLayers.EXPERIENCE_BAR, VanillaGuiLayers.EXPERIENCE_LEVEL,
        VanillaGuiLayers.CAMERA_OVERLAYS);

    /** Null while freecam is off. */
    private static CamEntity cam;
    private static LocalPlayer body;
    private static boolean crouched, right, left, forward, back, up, down, atEdge;
    /** The body's red-flash timer. It only ever jumps up when something hurts it. */
    private static int hurt;
    /** True only while a frame is being drawn from inside rock. */
    private static boolean sawThrough;

    private CamClient() {
    }

    @SubscribeEvent
    public static void keys(RegisterKeyMappingsEvent event) {
        event.register(KEY);
    }

    public static boolean active() {
        return cam != null;
    }

    /** Only the server's answer to /freecam gets here. */
    public static void toggle() {
        if (cam != null) {
            stop("off");
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        // Somebody else already moved the camera: spectating, a cutscene.
        if (mc.player == null || !mc.player.isAlive() || mc.getCameraEntity() != mc.player) {
            return;
        }
        // The teleport animation has the camera, and puts its own settings back when it is done. Or the place you just
        // arrived at is still loading.
        if (!mc.smartCull || !mc.level.getChunkSource().hasChunk(mc.player.chunkPosition().x, mc.player.chunkPosition().z)) {
            say(Component.translatable("msg.skm4cam.busy"));
            return;
        }
        // Modded rides read the movement keys themselves, so flying the camera would also drive them.
        Entity ride = mc.player.getRootVehicle();
        if (ride != mc.player && !BuiltInRegistries.ENTITY_TYPE.getKey(ride.getType()).getNamespace().equals("minecraft")) {
            say(Component.translatable("msg.skm4cam.ride"));
            return;
        }
        body = mc.player;
        // In the air or in a seat, sneaking would sink or get off instead.
        crouched = body.isShiftKeyDown() && body.onGround() && !body.isPassenger();
        hurt = body.hurtTime;
        right = left = forward = back = up = down = atEdge = false;
        cam = new CamEntity(body);
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        mc.setCameraEntity(cam);
        say(Component.translatable("msg.skm4cam.on", KEY.getTranslatedKeyMessage()));
    }

    private static void stop(String why) {
        Minecraft mc = Minecraft.getInstance();
        boolean mine = mc.getCameraEntity() == cam;
        cam = null;
        body = null;
        if (mine && mc.player != null) {
            mc.setCameraEntity(mc.player);
        }
        if (why != null) {
            say(Component.translatable("msg.skm4cam." + why));
        }
    }

    private static void say(Component text) {
        Minecraft.getInstance().gui.setOverlayMessage(text, false);
    }

    /** Holding the key down counts as pressing it once. */
    @SubscribeEvent
    public static void held(InputEvent.Key event) {
        if (event.getAction() == InputConstants.REPEAT && KEY.matches(event.getKey(), event.getScanCode())) {
            drain(KEY);
        }
    }

    private static void drain(KeyMapping key) {
        while (key.consumeClick()) {
        }
    }

    @SubscribeEvent
    public static void before(ClientTickEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        while (KEY.consumeClick()) {
            if (cam != null) {
                stop("off");
            } else if (mc.player != null && mc.player.hasPermissions(SKM4Cam.LEVEL)) {
                mc.player.connection.sendCommand("freecam");
            }
        }
        if (cam == null) {
            return;
        }
        // Look, don't touch: these would act from the body, on things the camera points at.
        var o = mc.options;
        for (KeyMapping k : new KeyMapping[]{o.keyAttack, o.keyUse, o.keyPickItem, o.keyDrop, o.keySwapOffhand, o.keyTogglePerspective}) {
            k.setDown(false);
            drain(k);
        }
        for (KeyMapping k : o.keyHotbarSlots) {
            drain(k);
        }
    }

    /** Mods that watch the mouse itself (Create's schematics, for one) must not get these clicks either. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void click(InputEvent.MouseButton.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (cam == null || mc.screen != null || !mc.mouseHandler.isMouseGrabbed() || event.getAction() != InputConstants.PRESS) {
            return;
        }
        var o = mc.options;
        int b = event.getButton();
        if (o.keyAttack.matchesMouse(b) || o.keyUse.matchesMouse(b) || o.keyPickItem.matchesMouse(b)) {
            event.setCanceled(true);
        }
    }

    /** The hotbar is hidden, so scrolling would change the body's item without you noticing. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void scroll(InputEvent.MouseScrollingEvent event) {
        if (cam != null) {
            event.setCanceled(true);
        }
    }

    /** The movement keys fly the camera. The body gets none of them, and keeps crouching if it was. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void input(MovementInputUpdateEvent event) {
        if (cam == null || event.getEntity() != body) {
            return;
        }
        Input in = event.getInput();
        right = in.right;
        left = in.left;
        forward = in.up;
        back = in.down;
        up = in.jumping;
        down = Minecraft.getInstance().options.keyShift.isDown();
        in.up = in.down = in.left = in.right = in.jumping = false;
        in.forwardImpulse = in.leftImpulse = 0F;
        in.shiftKeyDown = crouched;
    }

    @SubscribeEvent
    public static void after(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (cam == null || mc.isPaused()) {
            return;
        }
        // Respawned, changed dimension, left the server, or something else took the camera.
        if (mc.player != body || mc.level != cam.level() || mc.getCameraEntity() != cam) {
            stop(null);
        } else if (!body.isAlive() || body.hurtTime > hurt) {
            stop("hurt");
        } else if (!body.hasPermissions(SKM4Cam.LEVEL) || !cam.loaded(cam.position())) {
            stop("off");
        } else {
            hurt = body.hurtTime;
            boolean moved = cam.fly(axis(right, left), axis(up, down), axis(forward, back), mc.options.keySprint.isDown());
            if (!moved && !atEdge) {
                say(Component.translatable("msg.skm4cam.edge"));
            }
            atEdge = !moved;
        }
    }

    /**
     * Inside rock the game would draw nothing at all, so there it has to draw everything. Only for the length of a
     * frame: other mods save and restore the same switch.
     */
    @SubscribeEvent
    public static void frame(RenderFrameEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (cam != null && mc.level != null && mc.smartCull) {
            BlockPos eyes = BlockPos.containing(cam.getEyePosition());
            sawThrough = mc.level.getBlockState(eyes).isSolidRender(mc.level, eyes);
            mc.smartCull = !sawThrough;
        }
    }

    @SubscribeEvent
    public static void frameDone(RenderFrameEvent.Post event) {
        if (sawThrough) {
            sawThrough = false;
            Minecraft.getInstance().smartCull = true;
        }
    }

    private static float axis(boolean plus, boolean minus) {
        return (plus ? 1F : 0F) - (minus ? 1F : 0F);
    }

    /** The mouse turns the camera instead of the body. Returns true when it did. */
    public static boolean turn(Entity who, double yaw, double pitch) {
        if (cam == null || who != body) {
            return false;
        }
        cam.turn(yaw, pitch);
        return true;
    }

    /** First in line, because Carry On draws what you carry in this event. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void hand(RenderHandEvent event) {
        if (cam != null) {
            event.setCanceled(true);
        }
    }

    /** Until you have moved out of it, you would see your own head from the inside. */
    public static boolean insideOwnHead(Entity who) {
        return cam != null && who == body && cam.getEyePosition().distanceToSqr(body.getEyePosition()) < 1;
    }

    /** Water, fire or rock in front of the body's eyes, not the camera's. */
    @SubscribeEvent
    public static void inTheEyes(RenderBlockScreenEffectEvent event) {
        if (cam != null) {
            event.setCanceled(true);
        }
    }

    /** The game hides hearts and hotbar by itself, but forgets the XP bar and what the body wears or freezes in. */
    @SubscribeEvent
    public static void layers(RenderGuiLayerEvent.Pre event) {
        if (cam != null && HIDDEN.contains(event.getName())) {
            event.setCanceled(true);
        }
    }
}
