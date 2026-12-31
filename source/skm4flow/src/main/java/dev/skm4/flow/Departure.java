package dev.skm4.flow;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ProgressScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Leaving: out of the eyes, round to the front, apart into cubes, a cream sheet over the real disconnect, the school menu. Whoever has a special entrance leaves with
 * the way out that belongs to it, see {@link Scene.Exit}.
 */
public final class Departure {
    private static final int BACK = 15, BURST = 11, VEIL = 19, END = 31;
    /** When the figure begins to go, the sheet to close, and the game to disconnect. */
    private static int burst, veil, end;
    /** The way out that is played, or none. */
    private static Scene scene = Scene.NONE;
    /** In a fight nobody gets extra seconds as a target: hurt this recently, the game is left at once. */
    private static final int DANGER = 100;

    private static Runnable leave;
    private static int age = -1;
    private static int sinceHurt = DANGER;
    private static Rig.Orbit to;
    /** The real disconnect is running. It comes through the same button code, and must not start another exit. */
    private static boolean going;

    private Departure() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> Flow.guard("The exit", Departure::tick));
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingIn e) -> { abort(); sinceHurt = DANGER; });
        // Kicked, or the connection broke, while the exit was playing: the game is already leaving by itself.
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> { if (age >= 0) abort(); });
        NeoForge.EVENT_BUS.addListener((RenderHandEvent e) -> { if (age >= 0) e.setCanceled(true); });
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (RenderGuiEvent.Pre e) -> { if (age >= 0) e.setCanceled(true); });
    }

    /** True: the exit plays and calls the given disconnect when it is done. False: disconnect right now. */
    public static boolean begin(Runnable disconnect) {
        Minecraft mc = Minecraft.getInstance();
        if (going || leave != null || Flow.off("The exit") || !FlowConfig.departure() || mc.player == null || mc.level == null
                // Looking out of something else, like the free camera of admins: there is no way back into the own eyes to film.
                || mc.getCameraEntity() != mc.player
                || mc.player.isDeadOrDying() || sinceHurt < DANGER) return false;
        boolean[] ok = {false};
        Flow.guard("Starting the exit", () -> {
            Arrival.stop();
            scene = Bodies.fits(mc.player) ? Style.of(mc.player.getUUID()).scene().exit() : Scene.NONE;
            boolean special = scene != Scene.NONE;
            burst = BURST;
            veil = special ? burst + scene.before + scene.last() : VEIL;
            end = special ? veil + Scene.VEIL : END;
            ASIDE.clear();
            to = Rig.faceShot(special ? scene.far() : 4.6F);
            leave = disconnect;
            age = 0;
            mc.setScreen(new Curtain());
            Flow.sound(SoundEvents.PHANTOM_FLAP, 1.3F, 0.35F);
            ok[0] = true;
        });
        return ok[0];
    }

    static void abort() {
        leave = null;
        age = -1;
        to = null;
        scene = Scene.NONE;
        Bodies.selfGone = false;
        Cover.liftVeil();
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        sinceHurt = mc.player.hurtTime > 0 ? 0 : Math.min(DANGER, sinceHurt + 1);
        if (age < 0 || leave == null) return;
        // Something else took the screen (a death, a message of the server): the player stays in the game.
        if (!(mc.screen instanceof Curtain)) { if (mc.player.isDeadOrDying() || mc.screen != null) { Cover.clear(); abort(); return; } finish(); return; }
        age++;
        if (age == burst) {
            if (Bodies.scatter(mc.player, scene == Scene.NONE ? mc.player.yBodyRot : Stage.turned(mc.player.yBodyRot, to.yaw()))) Bodies.selfGone = true;
            // Swimming or invisible all of a sudden: there is nothing to look at, so it does not take longer than without a scene.
            else { scene = Scene.NONE; veil = VEIL; end = END; }
        }
        if (age == veil) Cover.veil((end - veil) * 50);
        if (age >= end || mc.player.hurtTime > 0) finish();
    }

    private static void finish() {
        if (leave == null) return;
        Minecraft mc = Minecraft.getInstance();
        Runnable go = leave;
        leave = null;
        PlayerSkin skin = mc.player.getSkin();
        String name = mc.player.getGameProfile().getName();
        Cover.hold(Component.translatable("skm4flow.bye", name));
        // Not in the middle of a tick, exactly like a click on the button.
        mc.tell(() -> {
            abort();
            going = true;
            try {
                go.run();
                if (mc.level == null && mc.screen instanceof JoinMultiplayerScreen && FlowConfig.leaveToTitle()) mc.setScreen(new TitleScreen());
            } finally {
                going = false;
                Cover.release();
            }
            if (mc.level == null) Guest.cameBack(skin);
        });
    }

    static Rig.Orbit orbit(float partial) {
        if (age < 0 || to == null) return null;
        float t = age + partial, k = t / BACK;
        float yaw = Rig.ownYaw(partial);
        Rig.Orbit own = new Rig.Orbit(yaw, Rig.ownPitch(partial), 0, true);
        float past = Math.max(0, t - BACK);
        // A scene takes longer: the camera would end up over its head.
        if (scene != Scene.NONE) past *= 0.25F;
        Rig.Orbit end = new Rig.Orbit(yaw + Mth.wrapDegrees(to.yaw() - yaw) + t * 0.3F, to.pitch() - past * 0.35F, to.dist() + past * 0.02F, true);
        return Rig.Orbit.mix(own, end, Flow.smooth(k * 1.05F - 0.05F), Flow.smooth(k), Flow.smooth(k * 1.1F));
    }

    private static final Scene.Cam CAM = new Scene.Cam();

    /** Where the scene wants the camera to look, or null. */
    static Scene.Cam cam(float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (age < 0 || to == null || scene == Scene.NONE || mc.player == null) return null;
        float t = Bodies.sceneTime(mc.player.getUUID(), partial);
        if (t < 0) return null;
        Bodies.sceneCamera(mc.player.getUUID(), t, CAM.rest());
        return CAM;
    }

    static boolean filmed() { return age >= 0 && to != null && scene != Scene.NONE; }

    /** Who stands before the camera and is left out of the picture, as in the entrance, see Arrival.aside. */
    private static final it.unimi.dsi.fastutil.ints.IntOpenHashSet ASIDE = new it.unimi.dsi.fastutil.ints.IntOpenHashSet();

    static boolean aside(net.minecraft.world.entity.Entity e) {
        net.minecraft.client.player.LocalPlayer me = Minecraft.getInstance().player;
        // Not while the camera still comes out of the eyes: they would vanish before everybody's.
        if (me == null || age < BACK / 2 || e == me || e == me.getVehicle() || !(e instanceof net.minecraft.world.entity.LivingEntity)) return false;
        if (ASIDE.contains(e.getId())) return true;
        if (Math.abs(e.getY() - me.getY()) > 6 || !Stage.inWay(e.getX() - me.getX(), e.getZ() - me.getZ(), to.yaw(), to.dist(), Bodies.sceneTime(me.getUUID(), 0), e.getBbWidth() / 2)) return false;
        ASIDE.add(e.getId());
        return true;
    }

    /** An empty screen, so that no key or click reaches the game. Any of them skips the rest. */
    private static final class Curtain extends ProgressScreen {
        /** One of the game's own waiting screens, so that other mods do not take it for something the player is busy with. */
        Curtain() { super(false); }

        @Override public boolean isPauseScreen() { return false; }
        @Override public boolean shouldCloseOnEsc() { return false; }
        @Override public void renderBackground(GuiGraphics g, int x, int y, float p) {}
        @Override public boolean mouseClicked(double x, double y, int b) { if (age > 3) finish(); return true; }
        @Override public boolean keyPressed(int key, int scan, int mods) { if (age > 3) finish(); return true; }

        @Override public void render(GuiGraphics g, int mx, int my, float p) {
            float partial = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
            int bar = Math.round(height * 0.1F * Flow.smooth((age + partial) / 9));
            g.fill(0, 0, width, bar, 0xFF000000);
            g.fill(0, height - bar, width, height, 0xFF000000);
            if (scene == Scene.NONE || age < BACK || age >= veil) return;
            Component c = Component.translatable("skm4flow.leave");
            g.drawString(font, c, width - 24 - font.width(c), height - Math.round(height * 0.05F) - 4, 0x90FFF6DC, false);
        }
    }
}
