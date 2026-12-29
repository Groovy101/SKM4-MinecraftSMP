package dev.skm4.flow;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.ProgressScreen;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector3f;

/**
 * You, outside of the world: standing on the school field in the title screen. When you join, the wind takes you off the field
 * in a swirl of petals, before the picture goes inside the school, and brings you back in the world. After leaving you land here again.
 */
final class Guest {
    private enum Place { AWAY, FIELD }

    private static final float BUILD = 1700, RAISE = 340, WAVE = 2050, SWEEP = 620, WAIT_SKIN = 2500;
    /** Vanishing when joining. The body is gone after half of it, just before the camera of the school picture starts to move. */
    private static final float VANISH = 1000;
    /** Between two greetings while nothing happens in the title screen. */
    private static final float AGAIN = 21000;

    private static Place place = Place.AWAY;
    private static double last;
    /** Own time in milliseconds. A picture that came late does not make the figure jump, it goes on from where it was. */
    private static double clock;
    private static double born = -1, gone = -1, greet = -1, opened;
    private static boolean seen, landed, joining, held, vanishing;

    private Guest() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (ScreenEvent.Opening e) -> {
            Screen to = e.getNewScreen();
            if (to instanceof ConnectScreen || to instanceof LevelLoadingScreen) joining = true;
            else if (to instanceof ProgressScreen && e.getCurrentScreen() != null && Minecraft.getInstance().level == null) joining = true;
            else if (to instanceof TitleScreen || to instanceof DisconnectedScreen || to instanceof JoinMultiplayerScreen) joining = false;
        });
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> { joining = false; if (e.getPlayer() != null) Face.remember(e.getPlayer()); });
    }

    /** Joining a world, from the click until the loading screen closes. Portals and teleports do not count. */
    static boolean loading() {
        Screen s = Minecraft.getInstance().screen;
        return joining && (s instanceof ConnectScreen || s instanceof ReceivingLevelScreen || s instanceof ProgressScreen || s instanceof LevelLoadingScreen);
    }

    /** The world is there. */
    static void arrived() { joining = false; place = Place.AWAY; born = gone = -1; }

    /** Left the world: the figure waits until the sheet over the title screen opens. */
    static void cameBack(PlayerSkin s) { Face.set(s); place = Place.AWAY; held = true; seen = false; }

    static void show() { held = false; }

    private static Place wanted() {
        Minecraft mc = Minecraft.getInstance();
        if (!FlowConfig.companion() || held) return Place.AWAY;
        return mc.level == null && mc.screen instanceof TitleScreen && mc.getOverlay() == null ? Place.FIELD : Place.AWAY;
    }

    private static void move(Place to) {
        if (to == place) return;
        if (to == Place.FIELD) {
            gone = -1;
            // The first time the wind brings you, and so it does after it has taken you away. Coming back from the options, you simply still stand there.
            boolean there = seen && !vanishing;
            born = there ? clock - BUILD - 5000 : clock + 120;
            greet = there ? -1 : born + BUILD + 260;
            landed = there;
            seen = true;
            vanishing = false;
        } else {
            gone = clock;
            vanishing = loading();
            if (vanishing) {
                Flow.sound(SoundEvents.PHANTOM_FLAP, 1.25F, 0.35F);
                Flow.sound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.2F, 0.7F);
            }
        }
        opened = clock;
        place = to;
    }

    static boolean busy() { return place != Place.AWAY || gone >= 0; }

    /** Called for every picture, those in between included. */
    static void step() {
        if (Minecraft.getInstance().screen instanceof TitleScreen && Minecraft.getInstance().getOverlay() == null) Warm.start();
        double now = Flow.now();
        double passed = Mth.clamp(now - last, 0, 250);
        last = now;
        clock += passed;
        Place to = wanted();
        // The own skin comes from the network. A short wait looks better than changing clothes in front of everybody.
        if (to != Place.AWAY && place == Place.AWAY && !Face.ready() && Face.waited() < WAIT_SKIN) return;
        if (to == Place.FIELD && place == Place.AWAY && !seen && opening()) return;
        move(to);
        if (gone >= 0 && clock - gone > sweep()) { gone = -1; born = -1; }
    }

    private static float sweep() { return vanishing ? VANISH : SWEEP; }

    private static double waiting = -1;

    /** Right after the start the school picture opens with an animation of its own. The figure comes when that is through. */
    private static boolean opening() {
        if (waiting < 0) waiting = clock;
        if (clock - waiting > 4500) return false;
        try {
            var m = Class.forName("dev.skm4.core.client.FancyMenuBridge").getDeclaredMethod("finished", String.class);
            m.setAccessible(true);
            return !(Boolean) m.invoke(null, "bell.apng");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return false;
        }
    }

    private static float past(double since) { return (float) (clock - since); }

    static void draw(GuiGraphics g) {
        if (born < 0 || clock < born) return;
        Minecraft mc = Minecraft.getInstance();
        PlayerSkin skin = Face.skin();
        int w = g.guiWidth(), h = g.guiHeight();
        float t = past(born), build = Math.min(1, t / BUILD), after = t - BUILD, time = (float) (clock / 1000);
        float off = gone >= 0 ? Flow.clamp(past(gone) / sweep()) : 0;
        if (build >= 1 && !landed) { landed = true; Flow.sound(SoundEvents.CHICKEN_EGG, 1.3F, 0.4F); }
        if (place == Place.FIELD && after > 0 && (greet < 0 && past(opened) > AGAIN || greet >= 0 && past(greet) > AGAIN)) greet = clock;

        // On the free grass, right of the buttons and bigger than the two runners behind, in the 480 x 270 grid the school pictures are drawn in.
        float x = w * 297 / 480F, feet = h * 264 / 270F, px = h * 84 / 270F / 32F;
        double mx = mc.mouseHandler.xpos() * w / mc.getWindow().getScreenWidth(), my = mc.mouseHandler.ypos() * h / mc.getWindow().getScreenHeight();
        float s = after > 0 ? 0.2F * (float) Math.exp(-after / 140) * Mth.cos(after / 40) : 0;
        // The greeting: a breath in, the arm comes up past its place and settles, four easy waves, and down again.
        float g0 = greet < 0 ? -1 : past(greet), up = g0 <= 0 ? 0 : g0 < RAISE ? Flow.pop(g0 / RAISE) : 1 - Flow.smooth((g0 - RAISE - WAVE) / 480);
        float beat = g0 <= 0 ? 0 : Flow.clamp((g0 - RAISE * 0.6F) / 200) * Flow.clamp((RAISE + WAVE - g0) / 200) * Mth.sin((g0 - RAISE * 0.6F) / 290 * Mth.PI);
        float breath = Mth.sin(time / 0.9F), hop = g0 > 0 && g0 < 300 ? Mth.sin(g0 / 300 * Mth.PI) * 1.6F : 0;
        // The wind already lifts the feet a little while it takes the rest.
        if (vanishing) hop += 5 * Flow.smooth(off / 0.5F);
        float lookX = (float) Mth.clamp((mx - x) / w * 90, -40, 40), lookY = (float) Mth.clamp((my - (feet - 28 * px)) / h * 60, -25, 25);
        float awake = Flow.smooth(after / 400);

        PoseStack ps = g.pose();
        ps.pushPose();
        float solid = Flow.smooth((build - 0.5F) * 2) * (1 - Flow.smooth(off * 1.8F));
        if (solid > 0) shadow(g, x, feet, px, solid);
        ps.translate(x, feet - hop * px, 300);
        // z is turned round, as the game does for figures in menus. Without it the skin would be a mirror image.
        ps.scale(px * (1 + s), px * (1 - s), -px);
        ps.mulPose(Axis.XP.rotationDegrees(6));
        ps.mulPose(Axis.YP.rotationDegrees(-12));
        // The weight goes over to the other leg while the arm is up.
        ps.mulPose(Axis.ZP.rotationDegrees(up * 2.5F + beat * 0.8F));
        ps.translate(0, -24, 0);
        Skin.Stance st = Skin.Stance.head(-lookX * awake, lookY * awake + breath * awake);
        st.headTilt = -up * 7 - beat * 2;
        st.lift = up * 154 + beat * 17 + (1 - up) * awake * (3 + breath * 1.5F);
        st.rightSwing = (1 - up) * awake * breath * 2;
        st.leftOut = awake * (3 + breath * 1.5F) + up * 7 + beat * 2;
        st.leftSwing = -awake * breath * 2;
        g.flush();
        RenderSystem.setShaderLights(new Vector3f(-0.35F, -0.55F, 0.8F).normalize(), new Vector3f(0.5F, -0.2F, 0.85F).normalize());
        RenderType type = RenderType.entityCutoutNoCull(skin.texture());
        Skin.draw(ps, g.bufferSource().getBuffer(type), Skin.cells(skin), off > 0 ? Style.own().wind().leave(off) : build < 1 ? Style.own().wind().form(build) : Skin.STILL,
                0xF000F0, st, Skin.Look.PLAIN);
        g.bufferSource().endBatch(type);
        float light = Glow.strength();
        Glow.faceScreen();
        if (light > 0) {
            var glow = g.bufferSource().getBuffer(Glow.TYPE);
            if (build < 1) Skin.halo(ps, glow, Skin.cells(skin), Style.own().wind()::form, build, px, Style.own().wind().light, light);
            float bloom = off > 0 ? Flow.smooth(off / 0.12F) * (1 - Flow.smooth((off - 0.2F) / 0.6F)) : build < 1 ? Flow.smooth((build - 0.8F) / 0.2F) : 1 - Flow.out(after / 700);
            ps.pushPose();
            ps.translate(0, 8, 0);
            Glow.add(ps, glow, px * 34, Style.own().wind().light, 0.75F * bloom * light);
            ps.popPose();
            g.bufferSource().endBatch(Glow.TYPE);
        }
        ps.popPose();

        float block = px * 17, ticks = after / 50;
        if (off > 0) wind(g, x, feet, block, Petals.Act.SCATTER, off, light, 0, 0);
        else if (ticks < Reveal.LIFE) wind(g, x, feet, block, build < 1 ? Petals.Act.GATHER : Petals.Act.FALL, build < 1 ? build : ticks, light, -12 - lookX * awake, lookY * awake);
        Lighting.setupFor3DItems();
    }

    private static void wind(GuiGraphics g, float x, float feet, float block, Petals.Act act, float when, float light, float look, float down) {
        Outfit o = Style.own();
        boolean stands = act == Petals.Act.FALL, blows = !stands || when < Petals.FALL;
        PoseStack ps = g.pose();
        ps.pushPose();
        ps.translate(x, feet, 300);
        ps.mulPose(Axis.XP.rotationDegrees(-8));
        ps.scale(block, -block, block);
        g.flush();
        if (blows) o.wind().solid(ps, g.bufferSource().getBuffer(o.wind().type()), act, when, false, 0xF000F0, false);
        g.bufferSource().endBatch();
        if (stands && o.reveal() != Reveal.NONE) o.reveal().draw(ps, g.bufferSource().getBuffer(Parts.solid()), when, -12, look, down, 0xF000F0, o.wind().light, o.wind().trim);
        g.bufferSource().endBatch();
        if (light > 0) {
            var glow = g.bufferSource().getBuffer(Glow.TYPE);
            if (blows) o.wind().shine(ps, glow, act, when, false, block, light, false);
            if (stands) o.reveal().shine(ps, glow, when, -12, block, light, o.wind().light, o.wind().trim);
            g.bufferSource().endBatch(Glow.TYPE);
        }
        ps.popPose();
    }

    private static void shadow(GuiGraphics g, float x, float feet, float px, float a) {
        for (int i = 0; i < 3; i++) {
            int r = Math.round(px * (9 - i * 2)), v = Math.max(1, Math.round(px * (2 - i * 0.5F)));
            g.fill((int) x - r, (int) feet - v, (int) x + r, (int) feet + v, Flow.argb(0.13F * a, 0x102010));
        }
    }
}
