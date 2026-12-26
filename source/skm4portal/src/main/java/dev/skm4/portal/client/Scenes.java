package dev.skm4.portal.client;

import dev.skm4.portal.PortalNet;
import dev.skm4.portal.SKM4Portal;
import dev.skm4.portal.Theme;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderHighlightEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;

/**
 * Plays the scenes. The player's own one takes the view and the keys, those of others are only their figures.
 * Nothing in here may ever keep somebody from playing: whatever is wrong, the scene is over and the view is normal again.
 */
public final class Scenes {
    /** In seconds. PATIENCE: for the world around the portal to be drawn once the loading screen is gone. LONGEST: for all of the loading. */
    private static final float PATIENCE = 5, LONGEST = 20, COVER = 0.28F, SKIP = 0.18F;

    private static final Map<Integer, Show> SHOWS = new HashMap<>();
    /** The player's own. */
    private static Show mine;
    private static Stage stage;
    private static ClientLevel level;
    private static float waited, looked, there, cover, knock, skip = -1;
    private static Theme hold;
    private static float held;
    private static boolean jumpUp;
    private static long last;
    private static int strikes;

    private Scenes() {}

    public static void register() {
        var bus = NeoForge.EVENT_BUS;
        bus.addListener((RenderFrameEvent.Pre e) -> guard("A step", Scenes::step));
        bus.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> { clear(); strikes = 0; });
        bus.addListener(EventPriority.LOWEST, (MovementInputUpdateEvent e) -> {
            if (!busy()) return;
            var in = e.getInput();
            in.forwardImpulse = in.leftImpulse = 0;
            in.up = in.down = in.left = in.right = in.jumping = in.shiftKeyDown = false;
        });
        bus.addListener((InputEvent.InteractionKeyMappingTriggered e) -> { if (busy()) { e.setSwingHand(false); e.setCanceled(true); } });
        bus.addListener((RenderHandEvent e) -> { if (busy()) e.setCanceled(true); });
        bus.addListener((RenderHighlightEvent.Block e) -> { if (busy()) e.setCanceled(true); });
        bus.addListener((RenderNameTagEvent e) -> { if (acting(e.getEntity()) != null) e.setCanRender(TriState.FALSE); });
        bus.addListener(EventPriority.HIGHEST, (RenderGuiEvent.Pre e) -> {
            if (!busy() && cover <= 0 || e.isCanceled()) return;
            if (busy()) e.setCanceled(true);
            guard("The frame", () -> draw(e.getGuiGraphics()));
        });
        bus.addListener((ViewportEvent.ComputeFov e) -> { if (busy() && e.usedConfiguredFov()) e.setFOV(Mth.lerp(ownView(), stage == null ? 60 : stage.lens(), e.getFOV())); });
        bus.addListener((RenderLevelStageEvent e) -> {
            // Fabulous graphics draw particles into a picture of their own, where added light would turn dark.
            if (SHOWS.isEmpty() || e.getStage() != (Minecraft.useShaderTransparency() ? RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES : RenderLevelStageEvent.Stage.AFTER_WEATHER)) return;
            Vec3 cam = e.getCamera().getPosition();
            guard("The portal", () -> { for (Show s : SHOWS.values()) if (s.on()) Skin.draw(s, s.pose(), cam, Minecraft.getInstance().renderBuffers().bufferSource()); });
        });
    }

    static void guard(String what, Runnable r) {
        if (strikes >= 3) return;
        try {
            r.run();
        } catch (RuntimeException | LinkageError e) {
            SKM4Portal.LOG.error("[SKM4 Portal] {} failed ({} of 3, then there are no scenes until the next join)", what, ++strikes, e);
            clear();
        }
    }

    // ---- messages ----

    public static void hold(PortalNet.Hold p) { if (strikes < 3) { hold = p.theme(); held = 0; } }

    public static void begin(PortalNet.Begin p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || strikes >= 3) return;
        guard("The start", () -> {
            boolean own = p.who() == mc.player.getId();
            if (own) end(false);
            level = mc.level;
            Show s = new Show(p.who(), p.theme(), p.brief(), p.site(), 1);
            SHOWS.put(p.who(), s);
            if (!own) return;
            mine = s;
            stage = null;
            waited = looked = there = 0;
            skip = -1;
            hold = null;
            cover = 1;
            jumpUp = still = false;
        });
    }

    public static void cue(PortalNet.Cue p) {
        Show s = SHOWS.get(p.who());
        if (s == null) { if (Minecraft.getInstance().player != null && p.who() == Minecraft.getInstance().player.getId()) hold = null; }
        else if (p.go()) { if (s != mine && !s.on()) s.t = 0; }
        else if (s == mine) guard("The end", () -> end(false));
        else drop(s);
    }

    // ---- the course of things ----

    /** The view and the keys belong to the scene. */
    public static boolean busy() { return mine != null || hold != null; }

    public static Show acting(Entity e) {
        Show s = SHOWS.isEmpty() ? null : SHOWS.get(e.getId());
        return s != null && s.on() ? s : null;
    }

    /** Still on the other side, or right in front of the lens. */
    public static boolean unseen(Entity e) {
        Show s = SHOWS.isEmpty() ? null : SHOWS.get(e.getId());
        if (s != null) return !s.on() || s == mine && near;
        // Somebody who happens to stand right in front of the lens.
        return mine != null && mine.on() && lens != null && ownView() < 0.7F && e.getBoundingBox().inflate(0.9).contains(lens);
    }

    private static boolean near;
    private static Vec3 lens;

    private static void drop(Show s) { Fx.door(s, false); SHOWS.remove(s.who); }

    private static void clear() {
        for (Show s : SHOWS.values()) try { Fx.door(s, false); } catch (RuntimeException ignored) { }
        SHOWS.clear();
        mine = null;
        hold = null;
        near = false;
        cover = 0;
    }

    /** The own scene is over, whatever the reason. */
    private static void end(boolean tell) {
        if (mine == null) return;
        Show s = mine;
        mine = null;
        near = false;
        drop(s);
        Minecraft mc = Minecraft.getInstance();
        if (tell && mc.getConnection() != null) PortalNet.report(mc.getConnection(), PortalNet.State.DONE);
        while (mc.options.keyJump.consumeClick()) { }
    }

    static void knock(Show s, float size) { if (s == mine) knock = Math.max(knock, size * Minecraft.getInstance().options.screenEffectScale().get().floatValue()); }

    private static void step() {
        long now = System.nanoTime();
        // A game that hangs for a moment must not swallow half of the scene.
        float real = (now - last) / 1.0e9F, dt = Math.min(0.06F, real);
        last = now;
        if (SHOWS.isEmpty() && hold == null) { cover = Math.max(0, cover - dt / COVER); return; }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) { clear(); return; }
        if (hold != null && (held += Math.min(real, 0.5F)) > 5) hold = null;
        if (!SHOWS.isEmpty() && level != mc.level) { clear(); return; }
        for (Iterator<Show> it = SHOWS.values().iterator(); it.hasNext(); ) {
            Show s = it.next();
            if (s == mine) continue;
            if (s.on()) s.step(dt); else if ((s.late += real) > LONGEST) s.t = s.act.end;
            if (s.over() || mc.level.getEntity(s.who) == null && s.late > 2) { Fx.door(s, false); it.remove(); }
        }
        if (mine == null) { if (hold == null) cover = Math.max(0, cover - dt / COVER); return; }
        if (!mine.on()) { waiting(mc, Math.min(real, 0.5F)); return; }
        cover = Math.max(0, cover - dt / COVER);
        knock *= (float) Math.exp(-dt * 9);
        if (!mc.options.keyJump.isDown()) jumpUp = true;
        // Not watching any more: hurt, dead, moved, in a menu, on a horse.
        if (mc.screen != null || !fits(mc) || mc.player.hurtTime > 0 || mc.player.position().distanceToSqr(mine.site.land()) > 9) { end(true); return; }
        if (skip >= 0) { skip += dt; if (skip > SKIP) { end(true); return; } }
        mine.step(dt);
        if (mine != null && mine.over()) end(true);
    }

    private static boolean fits(Minecraft mc) { return mc.player.isAlive() && !mc.player.isSpectator() && !mc.player.isPassenger() && mc.getCameraEntity() == mc.player; }

    /** Whoever knows the way does not want to wait for a film. */
    private static float patience() { return !mine.brief ? PATIENCE : mine.theme == Theme.DEEP ? 4 : 2; }

    private static void waiting(Minecraft mc, float dt) {
        waited += dt;
        cover = 1;
        if (!fits(mc) || waited > (mine.brief ? 7 : LONGEST)) { noRoom(mc); return; }
        if (mc.screen != null || mc.getOverlay() != null) return;
        looked += dt;
        Vec3 land = mine.site.land();
        if (mc.player.position().distanceToSqr(land) > 4 || !mc.level.hasChunkAt(BlockPos.containing(land))) { if (looked > patience()) noRoom(mc); return; }
        if (stage == null && !pick()) { if (looked > 1) noRoom(mc); return; }
        Shot.Look l = look(0);
        Vec3 cam = l.focus().subtract(Vec3.directionFromRotation(l.pitch(), l.yaw()).scale(l.dist()));
        boolean drawn = true;
        for (Vec3 v : new Vec3[] {land, land.add(0, -1, 0), mine.site.gate(), mine.site.gate().add(0, 2, 0), cam, cam.add(0, -1.5, 0)}) drawn &= mc.level.isOutsideBuildHeight(BlockPos.containing(v)) || mc.levelRenderer.isSectionCompiled(BlockPos.containing(v));
        // A portal that was only just built needs a moment until it is in the picture.
        there = mine.site.block().isAir() || mc.level.getBlockState(BlockPos.containing(mine.site.gate().add(0, 0.1, 0))).is(mine.site.block().getBlock()) ? there + dt : 0;
        // With the command there may be no portal at all, so this wait has an end.
        drawn &= there > (mine.theme == Theme.DEEP ? 0.5F : 0.05F) || looked > patience() * 0.6F;
        if (looked < (mine.brief ? 0.08F : 0.25F) || !drawn && looked < patience()) return;
        if (!drawn) { noRoom(mc); return; }
        // Once more, now that everything is there.
        if (!pick()) { noRoom(mc); return; }
        SKM4Portal.LOG.debug("[SKM4 Portal] {} starts {} s after the loading screen, camera {}", mine.theme, looked, stage);
        mine.t = 0;
        while (mc.options.keyJump.consumeClick()) { }
        mc.player.spinningEffectIntensity = mc.player.oSpinningEffectIntensity = 0;
        if (mc.getConnection() != null) PortalNet.report(mc.getConnection(), PortalNet.State.STARTED);
    }

    /** Finds the place for the camera. The figure turns towards it, so the course of the scene depends on the side. */
    private static boolean pick() {
        Show left = new Show(mine.who, mine.theme, mine.brief, mine.site, 1), right = new Show(mine.who, mine.theme, mine.brief, mine.site, -1);
        stage = Stage.find(left, right);
        if (stage == null) return false;
        mine = stage.side() > 0 ? left : right;
        SHOWS.put(mine.who, mine);
        return true;
    }

    /** No scene this time. The server does not count it, so it comes on the next journey. */
    private static void noRoom(Minecraft mc) {
        SKM4Portal.LOG.info("[SKM4 Portal] No scene this time: {}", looked > patience() ? "the world was not there in time" : "no room for a camera (" + Stage.last + ")");
        if (mc.getConnection() != null) PortalNet.report(mc.getConnection(), PortalNet.State.NO_ROOM);
        end(false);
    }

    // ---- keys ----

    /** All keys of the game end up here while a scene plays. True: the game does not get them. */
    public static boolean keys(Minecraft mc) {
        if (!busy()) return false;
        boolean jump = false;
        while (mc.options.keyJump.consumeClick()) jump = true;
        for (KeyMapping k : mc.options.keyMappings) while (k.consumeClick()) { }
        // A step is enough to get out of a short one, but not a key that was held down since before the journey.
        boolean step = mine != null && mine.brief && walks(mc);
        if (!walks(mc)) still = true;
        if ((jump && jumpUp || step && still) && mine != null && mine.on() && skip < 0) skip = 0;
        return true;
    }

    private static boolean still;

    private static boolean walks(Minecraft mc) { var o = mc.options; return o.keyUp.isDown() || o.keyDown.isDown() || o.keyLeft.isDown() || o.keyRight.isDown(); }

    // ---- the view ----

    public record View(Vec3 pos, float yaw, float pitch, boolean self) {}

    private static Shot.Look look(float t) {
        return Shot.at(mine.act, t, mine.site.gate(), mine.site.yaw(), mine.site.land(), mine.site.tall(), stage.side(), Minecraft.getInstance().player.getXRot(), stage.off(), stage.down(), stage.far());
    }

    private static float ownView() { return mine == null || !mine.on() || stage == null ? 0 : Math.max(skip >= 0 ? Shot.smooth(skip / SKIP) : 0, Shot.smooth((mine.t - mine.act.back) / (mine.act.end - mine.act.back))); }

    /** Null: the player's own eyes. */
    public static View view(float partial) {
        if (mine == null || stage == null) return null;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return null;
        Shot.Look l = look(Math.max(0, mine.t));
        Vec3 look = Vec3.directionFromRotation(l.pitch(), l.yaw());
        float dist = l.dist() > 0.05F ? Stage.free(l.focus(), look, l.dist()) : l.dist();
        // The focus ends where the figure's eyes are, the view has to end in the player's.
        Vec3 eye = mc.player.getEyePosition(partial), focus = l.focus().add(eye.subtract(mine.site.land().add(0, 1.62, 0)).scale(l.k()));
        Vec3 pos = focus.subtract(look.scale(dist)).add(0, knock * Math.sin(mine.t * 46), 0);
        float yaw = l.yaw(), pitch = l.pitch() + knock * 9 * (float) Math.cos(mine.t * 39);
        float turn = Mth.wrapDegrees(mc.player.getViewYRot(partial) - mine.site.yaw()) * l.k();
        yaw += turn;
        if (skip >= 0) {
            float k = Shot.smooth(skip / SKIP);
            pos = pos.lerp(eye, k);
            yaw = Mth.rotLerp(k, yaw, mc.player.getViewYRot(partial));
            pitch = Mth.lerp(k, pitch, mc.player.getViewXRot(partial));
        }
        boolean self = pos.distanceTo(eye) > 0.95;
        near = !self && ownView() > 0;
        lens = pos;
        return new View(pos, yaw, pitch, self);
    }

    // ---- on top ----

    private static int colour() {
        Theme t = mine != null ? mine.theme : hold;
        if (t == null) return tint;
        return tint = switch (t) { case NETHER -> 0x2A0B3A; case END, DROP -> 0x07060F; case ELYTHIA -> 0x16313A; case THORAXIS -> 0x2A1030; case CAVARYN -> 0x33190A; case DEEP -> 0x06222E; case OTHER -> 0x15101F; };
    }

    private static int tint;

    private static void draw(GuiGraphics g) {
        int w = g.guiWidth(), h = g.guiHeight();
        if (mine != null && mine.on()) {
            int bar = Math.round(h * 0.075F * (1 - ownView()));
            g.fill(0, 0, w, bar, 0xFF000000);
            g.fill(0, h - bar, w, h, 0xFF000000);
            if (!mine.brief && mine.t > 0.5F && ownView() == 0) {
                Minecraft mc = Minecraft.getInstance();
                Component c = Component.translatable("skm4portal.skip", mc.options.keyJump.getTranslatedKeyMessage());
                g.drawString(mc.font, c, w - 24 - mc.font.width(c), h - bar / 2 - 4, 0x90FFF6DC, false);
            }
        }
        float a = hold != null ? 1 : cover;
        if (a > 0.004F) g.fill(0, 0, w, h, (int) (255 * a * a * (3 - 2 * a)) << 24 | colour());
    }
}
