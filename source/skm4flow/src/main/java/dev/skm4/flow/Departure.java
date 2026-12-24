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

/** Leaving: out of the eyes, round to the front, apart into cubes, a cream sheet over the real disconnect, the school menu. */
public final class Departure {
    private static final int BACK = 15, BURST = 11, VEIL = 19, END = 31;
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
            to = Rig.faceShot(4.6F);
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
        if (age == BURST) { if (Bodies.scatter(mc.player)) Bodies.selfGone = true; }
        if (age == VEIL) Cover.veil((END - VEIL) * 50);
        if (age >= END || mc.player.hurtTime > 0) finish();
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
        Rig.Orbit end = new Rig.Orbit(yaw + Mth.wrapDegrees(to.yaw() - yaw) + t * 0.3F, to.pitch() - past * 0.35F, to.dist() + past * 0.02F, true);
        return Rig.Orbit.mix(own, end, Flow.smooth(k * 1.05F - 0.05F), Flow.smooth(k), Flow.smooth(k * 1.1F));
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
        }
    }
}
