package dev.skm4.flow;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

/** Joining: the loading picture breaks into tiles, the camera glides down, the player builds up, the view slips into the eyes. */
public final class Arrival {
    private enum Phase { SKY, GLIDE, FACE, ENTER }

    private static final int GLIDE = 30, FACE = 26, ENTER = 14;
    /** The figure starts this long before the camera has arrived. */
    private static final int EARLY = 28;
    /** The sky view gives up waiting for the terrain after this many ticks. */
    private static final int SKY_MAX = 160;
    private static final float BARS = 0.1F, FACE_DISTANCE = 3.6F;

    private static boolean pending;
    /** The game opens its loading screen twice in a row when joining. Only the last one closing counts. */
    private static Screen latest;
    private static Phase phase;
    private static int age, all, skyWait, steps;
    private static ClientLevel level;
    private static Rig.Orbit from, to;
    private static float sky, spin, loaded, loadedO;
    private static boolean roofed;
    private static int flashAt = -1;
    /** The figure has begun to build, or there is none and the plain player is shown. */
    private static int built = -1;

    private Arrival() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingIn e) -> { stop(); pending = FlowConfig.arrival() && coreWants(); });
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> stop());
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Opening e) -> latest = e.getNewScreen());
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Closing e) -> {
            if (pending && !replaced(e.getScreen()) && e.getScreen() instanceof ReceivingLevelScreen) Flow.guard("The loading picture", () -> { Cover.breakPicture(); Guest.arrived(); });
        });
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> Flow.guard("The entrance", Arrival::tick));
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderFrameEvent.Post e) -> steps = 0);
        NeoForge.EVENT_BUS.addListener((MovementInputUpdateEvent e) -> {
            if (!active()) return;
            var in = e.getInput();
            in.forwardImpulse = in.leftImpulse = 0;
            in.up = in.down = in.left = in.right = in.jumping = in.shiftKeyDown = false;
        });
        NeoForge.EVENT_BUS.addListener((InputEvent.InteractionKeyMappingTriggered e) -> {
            if (active()) { e.setSwingHand(false); e.setCanceled(true); }
        });
        NeoForge.EVENT_BUS.addListener((InputEvent.Key e) -> {
            Minecraft mc = Minecraft.getInstance();
            if (active() && all > 5 && phase != Phase.ENTER && mc.screen == null && e.getAction() == GLFW.GLFW_PRESS
                    && mc.options.keyJump.matches(e.getKey(), e.getScanCode())) skip();
        });
        NeoForge.EVENT_BUS.addListener((RenderHandEvent e) -> { if (active()) e.setCanceled(true); });
        // Stopped at the very first moment, because some mods do not draw their displays as a layer of the game's own.
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (RenderGuiEvent.Pre e) -> {
            if (!active() || e.isCanceled()) return;
            e.setCanceled(true);
            Flow.guard("Drawing the entrance", () -> draw(e.getGuiGraphics(), e.getPartialTick().getGameTimeDeltaPartialTick(false)));
        });
        NeoForge.EVENT_BUS.addListener((ViewportEvent.ComputeFov e) -> {
            if (!active() || !e.usedConfiguredFov()) return;
            double own = Minecraft.getInstance().options.fov().get();
            float k = phase == Phase.ENTER ? Flow.smooth((age + (float) e.getPartialTick()) / ENTER) : 0;
            e.setFOV(Mth.lerp(k, 60, k > 0 ? e.getFOV() : own));
        });
    }

    /** This loading screen only makes room for the next one, the world is not there yet. */
    public static boolean replaced(Screen closing) { return closing instanceof ReceivingLevelScreen && latest instanceof ReceivingLevelScreen && latest != closing; }

    /** Asked by the core's own entrance: true makes it stand back. */
    public static boolean replacesCore() { return !asking && FlowConfig.arrival(); }

    private static boolean asking;

    /** The core's option "joinIntro" still counts, so a player who switched entrances off gets none from here either. */
    private static boolean coreWants() {
        asking = true;
        try {
            return (Boolean) Class.forName("dev.skm4.core.client.ClientConfig").getMethod("joinIntro").invoke(null);
        } catch (ReflectiveOperationException | LinkageError e) {
            return true;
        } finally {
            asking = false;
        }
    }

    /** Until the body forms in the wind nobody stands there, not even a shadow: the first sight of yourself is being built. */
    static boolean unseen() { return active() && (built < 0 || all - built < 14) && Bodies.fits(Minecraft.getInstance().player); }

    /** Asked for everybody in the world, once per frame. */
    public static boolean onlyWind(net.minecraft.world.entity.Entity e) {
        return e instanceof net.minecraft.client.player.AbstractClientPlayer && Bodies.onlyWind(e.getUUID());
    }

    static boolean active() { return phase != null; }

    static void stop() {
        pending = false;
        password = 0;
        if (phase == null) return;
        phase = null;
        level = null;
        flashAt = -1;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) Bodies.drop(mc.player.getUUID());
    }

    /** Straight into the game, over the breaking picture so that it is still not a hard cut. */
    private static void skip() {
        Flow.guard("Skipping the entrance", Cover::breakPicture);
        stop();
    }

    /** Called when the last cube has landed and the real player stands there. */
    static void popped() { if (active()) flashAt = all; }

    /** A server with passwords keeps players as blind spectators until they have typed theirs. Their entrance comes right after that. */
    private static final int PASSWORD = 6000;
    private static int password;
    private static boolean blind;

    private static void afterPassword(Minecraft mc) {
        password--;
        if (mc.player.isSpectator()) { blind |= mc.player.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS); return; }
        password = 0;
        // Everybody else in this mode is a real spectator who is simply done watching.
        if (!blind || mc.screen != null && !(mc.screen instanceof ChatScreen)) return;
        Cover.breakPicture();
        start(mc);
    }

    private static void early(String why) {
        Minecraft mc = Minecraft.getInstance();
        boolean waits = mc.player != null && mc.player.isSpectator() && phase == Phase.SKY;
        Flow.LOG.info("[SKM4 Flow] The entrance ended early: {}", why);
        stop();
        if (waits) { password = PASSWORD; blind = false; }
    }

    private static void next(Phase p) { phase = p; age = 0; }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) { if (active()) stop(); return; }
        if (pending && !(mc.screen instanceof ReceivingLevelScreen)) { pending = false; start(mc); return; }
        if (password > 0 && !active()) { afterPassword(mc); return; }
        if (!active() || mc.isPaused()) return;
        // Anything that needs the player now goes first.
        if (mc.level != level || mc.player.isDeadOrDying() || mc.player.hurtTime > 0 || mc.player.isSpectator()) { early(mc.player.hurtTime > 0 ? "hurt" : mc.player.isSpectator() ? "spectator" : "another world, or not alive"); return; }
        if (mc.getCameraEntity() != null && mc.getCameraEntity() != mc.player) { early("another camera took over"); return; }
        boolean busy = mc.screen != null && !(mc.screen instanceof ChatScreen);
        if (busy && phase != Phase.SKY) { early("a screen opened: " + mc.screen.getClass().getName()); return; }
        // After a hiccup the game makes up for the lost ticks all at once. The camera must not jump then, it goes on from where it was.
        if (++steps > 5) return;
        age++;
        all++;
        switch (phase) {
            case SKY -> {
                loadedO = loaded;
                float real = progress(mc);
                loaded += (real - loaded) * 0.35F;
                if (!busy) skyWait++;
                if (!busy && (real >= 1 && age >= 12 || skyWait >= SKY_MAX)) glide(mc);
            }
            case GLIDE -> {
                if (age == GLIDE - EARLY) build(mc);
                if (age >= GLIDE) { from = to; next(Phase.FACE); }
            }
            case FACE -> { if (age >= FACE) { from = drift(age); next(Phase.ENTER); Flow.sound(SoundEvents.PHANTOM_FLAP, 1.5F, 0.35F); } }
            case ENTER -> { if (age >= ENTER) stop(); }
        }
    }

    private static void start(Minecraft mc) {
        next(Phase.SKY);
        all = skyWait = 0;
        built = -1;
        flashAt = -1;
        level = mc.level;
        loaded = loadedO = 0;
        spin = mc.player.getYRot() + 60;
        sky = Mth.clamp(mc.options.getEffectiveRenderDistance() * 16 * 0.5F, 40, 90);
        // In a cave, a building deep down or the Nether there is no sky to come from.
        roofed = mc.level.dimensionType().hasCeiling() || !mc.level.dimensionType().hasSkyLight();
        if (roofed) to = Rig.faceShot(FACE_DISTANCE);
        Roster.begin();
    }

    private static void glide(Minecraft mc) {
        from = aerial(age);
        to = Rig.faceShot(FACE_DISTANCE);
        to = new Rig.Orbit(from.yaw() + Mth.wrapDegrees(to.yaw() - from.yaw()), to.pitch(), to.dist(), true);
        next(Phase.GLIDE);
        if (roofed || !clear(mc)) {
            // Something is in the way of the glide: change places behind the breaking picture instead of flying through it.
            Cover.breakPicture();
            from = to;
            next(Phase.FACE);
            age = -(GATHER_WAIT);
            build(mc);
        } else {
            Flow.sound(SoundEvents.ELYTRA_FLYING, 1.6F, 0.12F);
        }
    }

    private static final int GATHER_WAIT = 28;

    private static void build(Minecraft mc) {
        built = all;
        // Riding, swimming, asleep: no figure of cubes, but the greeting still belongs to this moment.
        if (!Bodies.gather(mc.player)) popped();
    }

    private static boolean clear(Minecraft mc) {
        Vec3 eye = mc.player.getEyePosition();
        for (int i = 0; i <= 14; i++) {
            Rig.Orbit o = gliding(i / 14F);
            if (Rig.free(eye, Vec3.directionFromRotation(o.pitch(), o.yaw()), o.dist()) < o.dist() - 0.5F) return false;
        }
        return true;
    }

    private static float progress(Minecraft mc) {
        BlockPos p = mc.player.blockPosition();
        int r = roofed ? 12 : (int) Math.min(36, sky * 0.45F), done = 0, n = 0;
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++, n++)
            if (mc.levelRenderer.isSectionCompiled(p.offset(x * r, 0, z * r))) done++;
        return done / (float) n;
    }

    private static Rig.Orbit aerial(float t) {
        if (roofed) return new Rig.Orbit(to.yaw() + t * 0.28F, to.pitch(), to.dist(), true);
        return new Rig.Orbit(spin + t * 0.5F, 76, sky * (1 - 0.15F * (1 - (float) Math.exp(-t / 40))), false);
    }

    private static Rig.Orbit gliding(float k) {
        return Rig.Orbit.mix(from, new Rig.Orbit(to.yaw(), to.pitch(), to.dist(), false), Flow.smooth(k), Flow.smooth((k - 0.25F) / 0.75F), Flow.smooth(k));
    }

    private static Rig.Orbit drift(float t) {
        t = Math.max(0, t);
        return new Rig.Orbit(from.yaw() + t * 0.28F, from.pitch(), from.dist() * (1 - t * 0.002F), true);
    }

    static Rig.Orbit orbit(float partial) {
        if (phase == null) return null;
        float t = age + partial;
        return switch (phase) {
            case SKY -> aerial(t);
            case GLIDE -> gliding(t / GLIDE);
            case FACE -> drift(t);
            case ENTER -> {
                float yaw = Rig.ownYaw(partial), k = t / ENTER;
                Rig.Orbit own = new Rig.Orbit(from.yaw() + Mth.wrapDegrees(yaw - from.yaw()), Rig.ownPitch(partial), 0, true);
                yield Rig.Orbit.mix(from, own, Flow.smooth(k * 1.12F), Flow.smooth(k * 1.12F), Flow.smooth(k));
            }
        };
    }

    private static void draw(GuiGraphics g, float partial) {
        int w = g.guiWidth(), h = g.guiHeight();
        float t = all + partial;
        float leave = phase == Phase.ENTER ? Flow.smooth((age + partial) / ENTER) : 0;
        if (phase == Phase.SKY || phase == Phase.GLIDE) {
            // Mist over what has not loaded yet. It thins out as the terrain really arrives.
            float have = phase == Phase.GLIDE ? 1 : Mth.lerp(partial, loadedO, loaded);
            float gone = phase == Phase.GLIDE ? Flow.clamp(1 - (age + partial) / 10) : 1;
            float mist = (0.16F + 0.74F * (1 - have)) * gone;
            g.fill(0, 0, w, h, Flow.argb(mist, Flow.CREAM));
        }
        if (flashAt >= 0) {
            float f = 0.5F * FlowConfig.flash() * (float) Math.exp(-(t - flashAt) * 0.42);
            if (f > 0.01F) g.fill(0, 0, w, h, Flow.argb(f, Flow.CREAM));
        }
        int bar = Math.round(h * BARS * (1 - leave));
        g.fill(0, 0, w, bar, 0xFF000000);
        g.fill(0, h - bar, w, h, 0xFF000000);
        Roster.draw(g, t, 1 - Flow.clamp(leave * 2.5F), Math.round(h * BARS), flashAt >= 0 ? t - flashAt : -1);
        var font = Minecraft.getInstance().font;
        if (phase == Phase.SKY && age > 8) {
            boolean busy = Minecraft.getInstance().screen != null && !(Minecraft.getInstance().screen instanceof ChatScreen);
            Component c = Component.translatable(busy ? "skm4flow.waiting" : "skm4flow.loading");
            int len = 90, x = w - 24 - len, y = h - Math.round(h * BARS) - 18;
            g.drawString(font, c, w - 24 - font.width(c), y - 11, Flow.CREAM | 0xFF000000, true);
            g.fill(x, y, x + len, y + 3, 0x80000000);
            g.fill(x, y, x + Math.round(len * Mth.lerp(partial, loadedO, loaded)), y + 3, 0xFF000000 | Flow.GOLD);
        }
        if (all > 6 && leave == 0) {
            Component c = Component.translatable("skm4flow.skip", Minecraft.getInstance().options.keyJump.getTranslatedKeyMessage());
            g.drawString(font, c, w - 24 - font.width(c), h - Math.round(h * BARS / 2) - 4, 0x90FFF6DC, false);
        }
    }
}
