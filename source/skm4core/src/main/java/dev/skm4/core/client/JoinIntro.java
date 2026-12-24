package dev.skm4.core.client;

import dev.skm4.core.SKM4Core;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * The entrance after joining the server, a "switch" camera: the view starts high above the player looking straight down,
 * in a washed-out warm grade, while the world loads. Then two sudden drops, each landing with a thump, a shake and a bright
 * pulse, the second at a slant; a cut to a still world shot near the player in full colour, wobbling slightly like a
 * hand-held camera; and a hard cut into the player's own eyes.
 * Black bars, a SKM4 card and a loading ring while it plays; no walking.
 * The whooshes are Grand Teleport's own sounds, played by their ids from that mod (nothing copied); without it, silent.
 * Off in config/skm4core-client.toml (joinIntro).
 */
public final class JoinIntro {
    private JoinIntro() {}

    /**
     * Heights over the eyes: sky shot, then after each drop, as parts of the sky height. The sky height follows the
     * render distance: the game draws nothing much further below the camera than that.
     */
    private static final double[] HEIGHT = {1, 0.4, 0.15};
    private static double sky = 100;
    private static final int DROPS = 2;
    /** The sky shot lasts at least this, and longer while the world loads or a window is open (at most SKY_MAX). */
    private static final int SKY_MIN = 50, SKY_MAX = 300;
    /** After the sky shot: each closer shot lasts HOLD ticks (creeping in), then the world shot SCENE ticks. Cuts are instant. */
    private static final int HOLD = 26, SCENE = 44;
    /** Grand Teleport's thump peaks 2 ticks in, its camera whoosh 14 ticks in. */
    private static final int THUMP_LEAD = 2, CAMERA_LEAD = 14;
    private static final ResourceLocation SHADER = SKM4Core.id("shaders/post/join_switch.json");

    private static boolean pending, shader;
    /** Ticks since the start; the sky shot ends at skyEnd (-1 while it still runs). */
    private static int tick = -1, tickO = -1, skyEnd = -1;
    private static float spin;
    /** The world shot after the drops: where the camera stands and where it looks. */
    private static Vec3 sceneCam = Vec3.ZERO;
    private static float sceneYaw, scenePitch;
    private static Travel travel;

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingIn e) -> pending = ClientConfig.joinIntro());
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> stop());
        NeoForge.EVENT_BUS.addListener(JoinIntro::onTick);
        NeoForge.EVENT_BUS.addListener(JoinIntro::onMove);
        NeoForge.EVENT_BUS.addListener(JoinIntro::onGui);
        NeoForge.EVENT_BUS.addListener(JoinIntro::onFrame);
        NeoForge.EVENT_BUS.addListener((RenderHandEvent e) -> { if (active()) e.setCanceled(true); });
        NeoForge.EVENT_BUS.addListener((RenderGuiLayerEvent.Pre e) -> { if (active()) e.setCanceled(true); });
    }

    static boolean active() {
        return tick >= 0;
    }

    private static int dropStart(int i) { return skyEnd + i * HOLD; }
    private static int sceneStart() { return dropStart(DROPS); }
    private static int end() { return sceneStart() + SCENE; }

    private static void stop() {
        pending = false;
        tick = tickO = skyEnd = -1;
        if (travel != null) travel.fade();
        travel = null;
        Minecraft mc = Minecraft.getInstance();
        if (shader) {
            shader = false;
            PostChain chain = mc.gameRenderer.currentEffect();
            if (chain != null && chain.getName().equals(SHADER.toString())) mc.gameRenderer.shutdownEffect();
        }
    }

    // ---- timeline --------------------------------------------------------------------------------

    /** A window is open over the sky shot (the rules letter, the pause menu): wait there. */
    private static boolean held(Minecraft mc) {
        return mc.screen != null && !(mc.screen instanceof ChatScreen);
    }

    /** The ground under the player and round it is built, so the sky shot shows the world and not empty sky. */
    private static boolean loaded(Minecraft mc) {
        BlockPos p = mc.player.blockPosition();
        int r = (int) Math.min(40, sky * 0.4);
        for (int[] o : new int[][]{{0, 0}, {r, 0}, {-r, 0}, {0, r}, {0, -r}})
            if (!mc.levelRenderer.isSectionCompiled(p.offset(o[0], 0, o[1]))) return false;
        return mc.levelRenderer.countRenderedSections() >= 12;
    }

    private static void onTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            if (tick >= 0) stop();
            return;
        }
        if (pending && !(mc.screen instanceof ReceivingLevelScreen)) {
            pending = false;
            tick = tickO = 0;
            skyEnd = -1;
            spin = mc.player.getYRot() + 35; // the map turned on the diagonal
            sky = Mth.clamp(mc.options.getEffectiveRenderDistance() * 16 * 0.8, 50, 160);
            travel = new Travel();
            if (travel.ok()) mc.getSoundManager().play(travel);
            else travel = null;
            startShader(mc);
        }
        if (tick < 0) return;
        tickO = tick;
        if (skyEnd < 0) {
            tick++;
            if (skyEnd >= 0) sound(mc, "teleport.zoom_in_short"); // set just now, THUMP_LEAD before the first cut
            // The cut comes a moment later, so the thump can lead into it.
            if (tick >= SKY_MAX || (tick >= SKY_MIN && loaded(mc) && !held(mc))) skyEnd = tick + THUMP_LEAD;
            return;
        }
        tick++;
        for (int i = 1; i < DROPS; i++) if (tick == dropStart(i) - THUMP_LEAD) sound(mc, "teleport.zoom_in_short");
        if (tick == sceneStart() - 1) pickScene(mc);
        if (tick == sceneStart() - THUMP_LEAD) sound(mc, "teleport.zoom_in_long");
        if (tick == end() - CAMERA_LEAD) {
            sound(mc, "teleport.camera_in");
            if (travel != null) travel.fade();
        }
        if (tick >= end()) stop();
    }

    private static float time(float partial) {
        return Mth.lerp(partial, tickO, tick);
    }

    private static float ease(float x) {
        x = Mth.clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }

    /**
     * The world shot: a camera standing still near the player, a little above head height, looking over the area the
     * player is in (them small and off to one side). The first direction with a clear view wins.
     */
    private static void pickScene(Minecraft mc) {
        Vec3 eye = mc.player.getEyePosition();
        float base = mc.player.getYRot() + 150;
        sceneCam = eye.add(0, 2, 0);
        sceneYaw = base;
        scenePitch = 10;
        for (double dist : new double[]{14, 10, 7, 4}) {
            for (int k = 0; k < 12; k++) {
                float an = base + k * 30;
                double a = Math.toRadians(an);
                Vec3 cam = eye.add(-Math.sin(a) * dist, 1.4 + dist * 0.12, Math.cos(a) * dist);
                var hit = mc.level.clip(new net.minecraft.world.level.ClipContext(eye, cam, net.minecraft.world.level.ClipContext.Block.VISUAL,
                        net.minecraft.world.level.ClipContext.Fluid.NONE, mc.player));
                if (hit.getType() != net.minecraft.world.phys.HitResult.Type.MISS) continue;
                sceneCam = cam;
                Vec3 look = eye.subtract(0, 0.6, 0).subtract(cam).normalize();
                // Off to one side, so the shot is about the place more than the player.
                sceneYaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z)) + 14;
                scenePitch = (float) Math.toDegrees(Math.asin(-look.y)) - 2;
                return;
            }
        }
    }

    /** Which shot we are in (0 sky, 1 and 2 the closer ones) and the ticks since it started (999-free: sky counts from 0). */
    private static float[] stage(float t) {
        if (skyEnd < 0 || t < skyEnd) return new float[]{0, t};
        for (int i = DROPS - 1; i >= 0; i--) {
            float since = t - dropStart(i);
            if (since >= 0) return new float[]{i + 1, since};
        }
        return new float[]{0, t};
    }

    /** Height in a shot: a slow creep in, quicker at first and then easing off (about 20 percent in all). */
    private static double height(float[] st) {
        double creep = 1 - 0.2 * (1 - Math.exp(-st[1] / 32.0));
        return HEIGHT[(int) st[0]] * sky * creep;
    }

    // ---- camera ----------------------------------------------------------------------------------

    /** Where the camera goes this frame, or null to leave it alone. */
    public static DashCam.Pose pose(Vec3 eyes, float yaw, float pitch, float partial) {
        if (tick < 0) return null;
        float t = time(partial);
        // Fixed heading: the shots only creep in, they never turn.
        float skyYaw = spin;
        if (skyEnd >= 0 && t >= sceneStart()) {
            // The world shot: the camera stands still, only a slight hand-held wobble; then the hard cut into the eyes.
            float u = t - sceneStart();
            float wy = 0.55F * Mth.sin(u * 0.11F) + 0.25F * Mth.sin(u * 0.29F + 1.3F);
            float wp = 0.35F * Mth.sin(u * 0.13F + 2.1F) + 0.15F * Mth.sin(u * 0.37F + 0.4F);
            Vec3 bob = new Vec3(0.02 * Mth.sin(u * 0.17F), 0.02 * Mth.sin(u * 0.21F + 1), 0.02 * Mth.sin(u * 0.15F + 2));
            return new DashCam.Pose(sceneCam.add(bob), sceneYaw + wy, scenePitch + wp, Boolean.TRUE);
        }
        float[] st = stage(t);
        double h = height(st);
        // A short shake right after each cut.
        float since = st[0] > 0 ? st[1] : 999, shake = since < 8 ? (float) Math.exp(-since * 0.45) : 0;
        double sx = shake * 0.035 * h * Mth.sin(since * 2.7F), sz = shake * 0.03 * h * Mth.cos(since * 3.3F);
        float sp = shake * 1.2F * Mth.sin(since * 3.9F);
        // The last of the closer shots looks down at a slant, the player still in the middle of the picture.
        float camPitch = (int) st[0] >= 2 ? 58F : 89.9F;
        double back = h / Math.tan(Math.toRadians(camPitch));
        double ya = Math.toRadians(skyYaw);
        Vec3 at = eyes.add(Math.sin(ya) * back + sx, h, -Math.cos(ya) * back + sz);
        return new DashCam.Pose(at, skyYaw, camPitch + Math.min(0, sp), Boolean.TRUE);
    }

    // ---- look: shader, flash, bars, card ---------------------------------------------------------

    /** Colour drain (1 in the sky, 0 back in the eyes) and the landing pulse. */
    private static float[] look(float t) {
        float desat = 1, flash = 0;
        if (skyEnd >= 0) {
            float[] st = stage(t);
            if (st[0] > 0) flash = 0.45F * (float) Math.exp(-st[1] * 0.55);
            // The look thins out as the camera comes down.
            desat = new float[]{1F, 0.8F, 0.45F}[(int) st[0]];
            if (t >= sceneStart()) {
                // Full colour from the cut, with a pulse on the cut itself.
                desat = 0;
                flash = 0.55F * (float) Math.exp(-(t - sceneStart()) * 0.5);
            }
        }
        // Fade in from black at the very start.
        if (t < 10) flash = 0;
        return new float[]{desat, flash};
    }

    private static boolean irisShaders() {
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            Object o = api.getMethod("getInstance").invoke(null);
            return (boolean) api.getMethod("isShaderPackInUse").invoke(o);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void startShader(Minecraft mc) {
        shader = false;
        if (irisShaders()) return; // a shader pack replaces the vanilla post effects: the GUI tint stands in
        try {
            mc.gameRenderer.loadEffect(SHADER);
            shader = mc.gameRenderer.currentEffect() != null;
        } catch (Exception ex) {
            SKM4Core.LOG.warn("[SKM4] Join entrance shader failed: {}", ex.toString());
        }
    }

    private static void onFrame(RenderFrameEvent.Pre e) {
        if (tick < 0 || !shader) return;
        PostChain chain = Minecraft.getInstance().gameRenderer.currentEffect();
        if (chain == null || !chain.getName().equals(SHADER.toString())) {
            shader = false;
            return;
        }
        float[] l = look(time(e.getPartialTick().getGameTimeDeltaPartialTick(false)));
        chain.setUniform("Desat", l[0]);
        chain.setUniform("Flash", l[1]);
        chain.setUniform("Time", (tick + e.getPartialTick().getGameTimeDeltaPartialTick(false)) / 20F);
    }

    private static void onGui(RenderGuiEvent.Post e) {
        if (tick < 0) return;
        Minecraft mc = Minecraft.getInstance();
        float t = time(e.getPartialTick().getGameTimeDeltaPartialTick(false));
        GuiGraphics g = e.getGuiGraphics();
        int w = g.guiWidth(), h = g.guiHeight();
        float[] l = look(t);
        if (!shader) {
            // No post effect: a maroon-gold wash (SKM4 colours) and the cream pulse drawn over the picture instead.
            g.fill(0, 0, w, h, ((int) (l[0] * 0x60) << 24) | 0x7A3A12);
            if (l[1] > 0.01F) g.fill(0, 0, w, h, ((int) (l[1] * 200) << 24) | 0xFFF6DC);
        }
        // Up from black.
        if (t < 10) g.fill(0, 0, w, h, ((int) ((1 - t / 10) * 255) << 24));
        // Black bars, sliding away during the swoop.
        float bars = 1;
        int bar = (int) (h * 0.1F * bars);
        if (bar > 0) {
            g.fill(0, 0, w, bar, 0xFF000000);
            g.fill(0, h - bar, w, h, 0xFF000000);
        }
        // Loading ring while the world builds under the sky shot.
        if (skyEnd < 0 && tick >= SKY_MIN - 10) {
            int cx = w - 28, cy = h - bar - 22;
            for (int i = 0; i < 8; i++) {
                double an = i * Math.PI / 4;
                float lit = ((i - t * 0.4F) % 8 + 8) % 8 / 8F;
                int a = (int) (60 + 195 * lit);
                int x = cx + (int) Math.round(Math.cos(an) * 7), y = cy + (int) Math.round(Math.sin(an) * 7);
                g.fill(x - 1, y - 1, x + 2, y + 2, (a << 24) | 0xFFFFFF);
            }
            String txt = held(mc) ? "Waiting" : "Loading the world";
            g.drawString(mc.font, txt, cx - 14 - mc.font.width(txt), cy - 4, 0xFFFFF6DC, true);
        }
        // The card: fades in after a moment, out as the swoop starts.
        float end = skyEnd >= 0 ? end() : Float.MAX_VALUE;
        float a = Math.min(ease((t - 12) / 14F), 1 - ease((t - end + 8) / 8F));
        if (a <= 0.02F) return;
        int alpha = Math.max(4, (int) (a * 255)) << 24;
        int x = 24, y = h - bar - 56;
        g.fill(x, y, x + 3, y + 42, 0xFFD84A | alpha);
        g.pose().pushPose();
        g.pose().translate(x + 10, y, 0);
        g.pose().scale(3, 3, 1);
        g.drawString(mc.font, "SKM4", 0, 0, 0xFFF6DC | alpha, true);
        g.pose().popPose();
        String name = mc.player != null ? mc.player.getGameProfile().getName() : "";
        g.drawString(mc.font, "Welcome, " + name, x + 10, y + 26, 0xFFD84A | alpha, true);
        int online = mc.getConnection() != null ? mc.getConnection().getOnlinePlayers().size() : 1;
        g.drawString(mc.font, online + (online == 1 ? " player online" : " players online"), x + 10, y + 36, 0xEFE0B4 | alpha, true);
    }

    // ---- sound -----------------------------------------------------------------------------------

    /**
     * One of Grand Teleport's sounds, or null without that mod. It never registers them (it plays them straight from its
     * sounds.json by id), so a registry lookup finds nothing: build the event from the id, as it does itself.
     */
    private static SoundEvent gtp(String name) {
        if (!net.neoforged.fml.ModList.get().isLoaded("gtalike_teleport")) return null;
        return SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath("gtalike_teleport", name));
    }

    private static void sound(Minecraft mc, String name) {
        SoundEvent s = gtp(name);
        if (s != null) mc.getSoundManager().play(SimpleSoundInstance.forUI(s, 1F, 0.9F));
    }

    private static void onMove(MovementInputUpdateEvent e) {
        if (!active()) return;
        var in = e.getInput();
        in.forwardImpulse = in.leftImpulse = 0;
        in.up = in.down = in.left = in.right = in.jumping = in.shiftKeyDown = false;
    }

    /** Grand Teleport's long whoosh under the sky shot and drops, faded out at the cut into the eyes. */
    private static final class Travel extends AbstractTickableSoundInstance {
        private boolean fading;

        Travel() {
            super(soundOrEmpty(), SoundSource.MASTER, SoundInstance.createUnseededRandom());
            relative = true;
            attenuation = Attenuation.NONE;
            volume = 0.7F;
            looping = true;
        }

        private static SoundEvent soundOrEmpty() {
            SoundEvent s = gtp("teleport.teleport");
            return s != null ? s : net.minecraft.sounds.SoundEvents.EMPTY;
        }

        boolean ok() {
            return gtp("teleport.teleport") != null;
        }

        void fade() {
            fading = true;
        }

        @Override
        public void tick() {
            if (!fading) return;
            volume -= 0.05F;
            if (volume <= 0) stop();
        }
    }
}
