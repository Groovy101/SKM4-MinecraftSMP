package dev.skm4.flow;

import dev.skm4.flow.Flight.Phase;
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

/**
 * Joining: the loading picture breaks into tiles, the camera glides down, the player builds up, the view slips into the eyes.
 * When it may begin is decided in Calm, how it goes on in Flight.
 */
public final class Arrival {
    private static final float BARS = 0.1F, FACE_DISTANCE = 3.6F;

    private static boolean pending;
    /** The game opens its loading screen twice in a row when joining. Only the last one closing counts. */
    private static Screen latest;
    private static final Flight FLIGHT = new Flight();
    private static final Flight.Stride STRIDE = new Flight.Stride();
    private static final Calm CALM = new Calm();
    /** This tick counts for the entrance. */
    private static boolean moving;
    /** When joining began, in seconds. */
    private static double joined;
    private static net.minecraft.world.phys.Vec3 stood;
    private static ClientLevel level;
    private static Rig.Orbit from, to;
    /** From the sky to the face. Null: indoors, there is none. */
    private static Way way;
    private static float sky, spin, loaded, loadedO;
    private static boolean roofed;
    private static int flashAt = -1;
    /** The figure has begun to build, or there is none and the plain player is shown. */
    private static int built = -1;
    /** Tells the server when the others may see the player. */
    private static final Comer.Own OWN = new Comer.Own();

    private Arrival() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingIn e) -> { stop(); joined = now(); came = -1; stood = null; mouseX = Minecraft.getInstance().mouseHandler.xpos(); mouseY = Minecraft.getInstance().mouseHandler.ypos(); touched = -100; CALM.reset(joined); OWN.reset(); pending = FlowConfig.arrival(); });
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> stop());
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Opening e) -> latest = e.getNewScreen());
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Closing e) -> {
            if (pending && !replaced(e.getScreen()) && e.getScreen() instanceof ReceivingLevelScreen) Flow.guard("The loading picture", () -> { Cover.breakPicture(); Guest.arrived(); });
        });
        // Before everybody else in this tick, because the figure (Bodies) and the camera have to agree.
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Pre e) -> watch());
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> Flow.guard("The entrance", Arrival::tick));
        // Not in tick(): SKM4 Intro stops that while its card or the film is up. And without a guard that could switch it off: the others would wait for nothing.
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> stands());
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderFrameEvent.Post e) -> { STRIDE.picture(now()); CALM.picture(now()); });
        NeoForge.EVENT_BUS.addListener((MovementInputUpdateEvent e) -> {
            if (!active()) return;
            var in = e.getInput();
            in.forwardImpulse = in.leftImpulse = 0;
            in.up = in.down = in.left = in.right = in.jumping = in.shiftKeyDown = false;
        });
        NeoForge.EVENT_BUS.addListener((InputEvent.InteractionKeyMappingTriggered e) -> {
            if (active()) { e.setSwingHand(false); e.setCanceled(true); }
        });
        NeoForge.EVENT_BUS.addListener((InputEvent.MouseButton.Pre e) -> { if (e.getAction() == GLFW.GLFW_PRESS) touched = now(); });
        NeoForge.EVENT_BUS.addListener((ScreenEvent.KeyPressed.Pre e) -> touched = now());
        NeoForge.EVENT_BUS.addListener((InputEvent.Key e) -> {
            Minecraft mc = Minecraft.getInstance();
            if (active() && FLIGHT.all > 5 && FLIGHT.phase != Phase.ENTER && mc.screen == null && e.getAction() == GLFW.GLFW_PRESS
                    && mc.options.keyJump.matches(e.getKey(), e.getScanCode())) skip();
        });
        NeoForge.EVENT_BUS.addListener((RenderHandEvent e) -> { if (active()) e.setCanceled(true); });
        // Stopped at the very first moment, because some mods do not draw their displays as a layer of the game's own.
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (RenderGuiEvent.Pre e) -> {
            if (!active() || e.isCanceled()) return;
            e.setCanceled(true);
            Flow.guard("Drawing the entrance", () -> draw(e.getGuiGraphics(), partial(e.getPartialTick().getGameTimeDeltaPartialTick(false))));
        });
        NeoForge.EVENT_BUS.addListener((ViewportEvent.ComputeFov e) -> {
            if (!active() || !e.usedConfiguredFov()) return;
            double own = Minecraft.getInstance().options.fov().get();
            float k = FLIGHT.phase == Phase.ENTER ? Flow.smooth((FLIGHT.age + partial((float) e.getPartialTick())) / Flight.ENTER) : 0;
            e.setFOV(Mth.lerp(k, 60, k > 0 ? e.getFOV() : own));
        });
    }

    /** This loading screen only makes room for the next one, the world is not there yet. */
    public static boolean replaced(Screen closing) { return closing instanceof ReceivingLevelScreen && latest instanceof ReceivingLevelScreen && latest != closing; }

    /** Until the body forms in the wind nobody stands there, not even a shadow: the first sight of yourself is being built. */
    static boolean unseen() { return active() && (built < 0 || FLIGHT.all - built < 14) && Bodies.fits(Minecraft.getInstance().player); }

    /** Whoever is not to be drawn, for the game's own drawing of the world, where an error would end the game. */
    public static boolean leftOut(net.minecraft.world.entity.Entity e) { return Flow.ask("Who is in the picture", () -> onlyWind(e) || aside(e)); }

    /** Asked for everybody in the world, once per frame. */
    public static boolean onlyWind(net.minecraft.world.entity.Entity e) {
        return e instanceof net.minecraft.client.player.AbstractClientPlayer && Bodies.onlyWind(e.getUUID());
    }

    /** They are on the server, but their own game has not brought them in yet. */
    public static boolean held(net.minecraft.world.entity.player.Player p) { return Bodies.held(p.getUUID()); }

    /** Who is left out of the picture. They stay out until it is over: coming and going would be seen even more. */
    private static final it.unimi.dsi.fastutil.ints.IntOpenHashSet ASIDE = new it.unimi.dsi.fastutil.ints.IntOpenHashSet();

    /**
     * Whether somebody stands in the picture of the own entrance. The students of the school come to look at whoever arrives, right in front of the camera. Only this
     * player does not see them, and only until the camera goes into the eyes. Asked for every entity, once per frame; SKM4 Core asks it for the speech bubbles.
     */
    public static boolean aside(net.minecraft.world.entity.Entity e) {
        if (Departure.filmed()) return Departure.aside(e);
        if (FLIGHT.phase == null || FLIGHT.phase == Phase.SKY || built < 0 || FLIGHT.phase == Phase.ENTER && FLIGHT.age > Flight.ENTER / 2) {
            if (!ASIDE.isEmpty()) ASIDE.clear();
            return false;
        }
        net.minecraft.client.player.LocalPlayer me = Minecraft.getInstance().player;
        if (me == null || e == me || e == me.getVehicle() || !(e instanceof net.minecraft.world.entity.LivingEntity)) return false;
        if (ASIDE.contains(e.getId())) return true;
        if (FLIGHT.phase == Phase.ENTER || Math.abs(e.getY() - me.getY()) > 6) return false;
        if (!Stage.inWay(e.getX() - me.getX(), e.getZ() - me.getZ(), to.yaw(), wanted(), Bodies.sceneTime(me.getUUID(), 0), e.getBbWidth() / 2)) return false;
        ASIDE.add(e.getId());
        return true;
    }

    static boolean active() { return FLIGHT.phase != null; }

    /** It is running, or will begin as soon as nothing is in front any more. SKM4 Intro asks this. */
    static boolean coming() { return pending || active() || password > 0 && blind; }

    /** The way down to the player has not begun yet. SKM4 Intro asks this too: until then the time in which the server keeps the player from harm must not run out. */
    static boolean high() { return pending || FLIGHT.phase == Phase.SKY || password > 0 && blind; }

    /**
     * Has the game caught up, so that the entrance would be seen from its first moment to its last? Asked by SKM4 Intro in every tick, from the click on its card on:
     * the card stays until then. The time that somebody has waited is counted here, and after Calm.MOST seconds the answer is always yes.
     */
    static boolean settled() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.level != null && CALM.there(now(), land(mc), looks(), mc.getOverlay() == null);
    }

    /** Is somebody looking at this window? SKM4 Intro asks this too. */
    static boolean looks() {
        Minecraft mc = Minecraft.getInstance();
        return Calm.looks(mc.isWindowActive(), focused(mc), now() - touched, mc.options.pauseOnLostFocus);
    }

    /** What the window itself says at this moment. The game only remembers what it was told last. */
    private static boolean focused(Minecraft mc) { return GLFW.glfwGetWindowAttrib(mc.getWindow().getWindow(), GLFW.GLFW_FOCUSED) == GLFW.GLFW_TRUE; }

    /** When a key was pressed or the mouse moved over this window although it is not the one in front, and where the mouse was. */
    private static double touched, mouseX, mouseY;

    private static void touch(Minecraft mc) {
        double x = mc.mouseHandler.xpos(), y = mc.mouseHandler.ypos();
        // The game itself puts the mouse into the middle when a screen opens or closes.
        boolean middle = x == mc.getWindow().getScreenWidth() / 2 && y == mc.getWindow().getScreenHeight() / 2;
        if ((x != mouseX || y != mouseY) && !middle) touched = now();
        mouseX = x;
        mouseY = y;
        if (focused(mc) && !mc.isWindowActive()) {
            // The message that it came to the front was lost. Left like that, the game would not take the mouse and would open its pause menu in front of the entrance.
            mc.setWindowActive(true);
            Flow.LOG.info("[SKM4 Flow] The game took its window for one at the back, although it is in front. That is put right");
        }
        // Only what comes after the window has gone to the back counts, not the keys that sent it there.
        if (mc.isWindowActive()) touched = -100;
    }

    /** From the server: its own time. */
    public static void clock(long time) { CALM.clock(now(), time); }

    /**
     * The game takes its loading screen away after 30 seconds, also when nothing has arrived yet. On a slow connection the word of the server that the player is new,
     * or gets the card with the click, comes later than that, and the entrance would run over an empty world without anybody having clicked. there: the land has really come.
     */
    public static boolean tooSoon(boolean there) {
        Minecraft mc = Minecraft.getInstance();
        if (there || !pending || mc.player == null || mc.level == null || now() - joined > LOADING) return false;
        // The land has come, but isn't drawn: that is what the 30 seconds were made for.
        if (came < 0 && known(mc, mc.player.blockPosition())) came = now();
        return came < 0 || now() - came < DRAWN;
    }

    /** So long the loading screen may stay in all. Then the player gets at least a screen that Escape works on. And so long after the land under the player has come. */
    private static final double LOADING = 120, DRAWN = 5;
    /** When that was. Below 0: not yet. */
    private static double came;

    private static double now() { return System.nanoTime() / 1.0e9; }

    /** In between two ticks. While the entrance stands still, so does its picture. */
    static float partial(float own) { return moving ? own : 1; }

    /** For the own figure: does this tick count? Other players' petals do not wait for anybody. */
    static boolean rests(java.util.UUID who) { return active() && !moving && Minecraft.getInstance().player != null && Minecraft.getInstance().player.getUUID().equals(who); }

    private static void watch() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) touch(mc);
        moving = mc.getOverlay() == null && !mc.isPaused() && STRIDE.step(now());
        Vec3 before = stood;
        stood = mc.player == null ? null : mc.player.position();
        // Half a block in a tick: nobody walks or sprints that fast.
        if (before != null && stood != null && stood.distanceToSqr(before) > 0.25) {
            CALM.moved(now());
            if (active() && FLIGHT.phase != Phase.SKY && stood.distanceToSqr(before) > 256) early("moved by the server");
        }
    }

    static void stop() {
        // Not kept any longer than needed: a whole world hangs on it.
        shutIn = null;
        shutAt = null;
        pending = false;
        password = 0;
        if (FLIGHT.phase == null) return;
        FLIGHT.stop();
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
    static void popped() { if (active()) flashAt = FLIGHT.all; }

    /** A server with passwords keeps players as blind spectators until they have typed theirs. Their entrance comes right after that. */
    private static final int PASSWORD = 6000, SIGHT = 40;
    private static int password;
    private static boolean blind;

    private static void afterPassword(Minecraft mc) {
        password--;
        if (mc.player.isSpectator()) {
            // Some look for their password for a long time. The server decides how long that may take.
            if (mc.player.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS)) { blind = true; password = PASSWORD; }
            // The password was right, and this is an admin who was a spectator before. The sight comes back a moment before the mode, so not at once.
            else if (blind && password > SIGHT) password = SIGHT;
            if (password <= 0) blind = false;
            return;
        }
        password = 0;
        // Everybody else in this mode is a real spectator who is simply done watching.
        if (!blind) return;
        // With another screen in front the entrance waits in the sky until it is closed.
        if (mc.screen == null || mc.screen instanceof ChatScreen) Cover.breakPicture();
        start(mc);
    }

    private static void early(String why) {
        Minecraft mc = Minecraft.getInstance();
        boolean waits = mc.player != null && mc.player.isSpectator();
        Flow.LOG.info("[SKM4 Flow] The entrance ended early: {}", why);
        stop();
        if (waits) { password = PASSWORD; blind = false; }
        CALM.again();
    }

    /** The others get to see the player, and read that they have joined, when the figure begins to form here. */
    private static void stands() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.getConnection() == null) return;
        boolean covered = mc.screen != null && !(mc.screen instanceof ChatScreen) || mc.getOverlay() != null;
        if (OWN.tick(active() && built >= 0, coming(), mc.player.isSpectator(), covered)) Comers.stands(mc.getConnection());
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) { if (active()) stop(); return; }
        if (pending && !(mc.screen instanceof ReceivingLevelScreen)) {
            pending = false;
            // Perhaps they still have to type their password. Then it begins after that.
            if (mc.player.isSpectator()) { password = PASSWORD; blind = false; CALM.again(); } else start(mc);
            return;
        }
        if (password > 0 && !active()) { afterPassword(mc); return; }
        if (!active() || mc.isPaused()) return;
        // Anything that needs the player now goes first.
        if (mc.level != level || mc.player.isDeadOrDying() || mc.player.hurtTime > 0 || mc.player.isSpectator()) { early(mc.player.hurtTime > 0 ? "hurt" : mc.player.isSpectator() ? "spectator" : "another world, or not alive"); return; }
        if (mc.getCameraEntity() != null && mc.getCameraEntity() != mc.player) { early("another camera took over"); return; }
        boolean busy = mc.screen != null && !(mc.screen instanceof ChatScreen);
        if (busy && FLIGHT.phase != Phase.SKY) { early("a screen opened: " + mc.screen.getClass().getName()); return; }
        // The time of waiting goes on also in ticks that don't count.
        boolean ready = false;
        if (FLIGHT.phase == Phase.SKY) {
            // The land above the player may come only now, or the server puts them somewhere else.
            if (roofed != inside()) { if (FLIGHT.age > 1) Cover.breakPicture(); aim(mc); }
            real = land(mc);
            ready = CALM.there(now(), real, looks(), !busy && mc.getOverlay() == null);
        }
        if (!moving) return;
        if (FLIGHT.phase == Phase.SKY) {
            loadedO = loaded;
            loaded += (real - loaded) * 0.35F;
        }
        switch (FLIGHT.step(ready)) {
            case LEAVE -> { Flow.LOG.info("[SKM4 Flow] The entrance goes down to the player: {}, {} percent of the land", CALM, Math.round(real * 100)); glide(mc); Flow.LOG.info("[SKM4 Flow] The camera {}", way == null ? "is indoors" : "comes down on way " + way.bend()); }
            case BUILD -> build(mc);
            case SETTLE -> from = to;
            case OPEN -> { from = drift(FLIGHT.age); FLIGHT.enter(); Flow.sound(SoundEvents.PHANTOM_FLAP, 1.5F, 0.35F); }
            case OVER -> stop();
            default -> {}
        }
    }

    private static float real;

    private static void start(Minecraft mc) {
        FLIGHT.begin();
        built = -1;
        flashAt = -1;
        level = mc.level;
        loaded = loadedO = 0;
        spin = mc.player.getYRot() + 60;
        sky = Sight.sky(mc.options.getEffectiveRenderDistance());
        aim(mc);
        Roster.begin();
    }

    private static void aim(Minecraft mc) {
        roofed = inside();
        if (roofed) to = Rig.faceShot(wanted());
    }

    /** In a cave, a hall deep below the ground or the Nether there is no sky to come from. SKM4 Intro asks this too. */
    static boolean inside() {
        Minecraft mc = Minecraft.getInstance();
        var type = mc.level.dimensionType();
        BlockPos p = mc.player.blockPosition();
        return type.hasCeiling() || !type.hasSkyLight() || known(mc, p) && (Sight.inside(mc.options.getEffectiveRenderDistance(), top(mc, p) - mc.player.getEyeY()) || shut(mc, p));
    }

    /** Walls and roofs all around: no way for the camera from the sky to the player, so it does not begin up there. Asked in every picture, worked out twice a second. */
    private static boolean shut(Minecraft mc, BlockPos p) {
        if (!p.equals(shutAt) || mc.level != shutIn || now() - shutWhen > 0.5) {
            // The mouse still turns the player up there. That must not change the answer again and again.
            if (!p.equals(shutAt) || mc.level != shutIn) shutLook = mc.player.getYRot();
            shutAt = p;
            shutIn = mc.level;
            shutWhen = now();
            shut = down(mc, new Rig.Orbit(shutLook + 60, 76, Sight.sky(mc.options.getEffectiveRenderDistance()), false), shutLook) == null;
        }
        return shut;
    }

    private static boolean shut;
    private static BlockPos shutAt;
    private static ClientLevel shutIn;
    private static double shutWhen;
    private static float shutLook;

    /** What is played when the own figure comes. */
    private static Scene scene() { var p = Minecraft.getInstance().player; return p == null || !Bodies.fits(p) ? Scene.NONE : Style.of(p.getUUID()).scene(); }

    /** How far away the camera wants to be: a limousine needs more than a figure. */
    private static float wanted() { return scene() == Scene.NONE ? FACE_DISTANCE : scene().far(); }

    private static Way down(Minecraft mc, Rig.Orbit start, float look) { return down(mc, start, look, FACE_DISTANCE); }

    private static Way down(Minecraft mc, Rig.Orbit start, float look, float dist) {
        return Way.find(new Way.Spot(start.yaw(), start.pitch(), start.dist()), Rig.faceShots(dist, look), mc.player.getBbHeight() / 1.8F, Rig::clear);
    }

    /** The highest block at this place that one would see from above. */
    private static int top(Minecraft mc, BlockPos p) { return mc.level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, p.getX(), p.getZ()) - 1; }

    private static void glide(Minecraft mc) {
        from = aerial(FLIGHT.age);
        way = null;
        // Turned to a wall in the meantime: then what was found before, or any other side, and the figure is seen from there.
        float look = mc.player.getYRot();
        float far = wanted();
        if (!roofed && far > FACE_DISTANCE + 0.1F) way = down(mc, from, look, far);
        for (float yaw : new float[] {look, shutLook, look + 120, look - 120}) if (way == null && !roofed) way = down(mc, from, yaw);
        // A scene is played in front of the camera, not on its way.
        FLIGHT.early = scene() == Scene.NONE ? Flight.EARLY : Flight.SOON;
        FLIGHT.glide();
        if (way == null) {
            // Indoors the camera is at its place already and just goes on, unless the player has turned away from it. From the sky it only gets here if a wall came up in the last moment. Both behind the breaking picture.
            Rig.Orbit face = Rig.faceShot(far);
            if (!roofed || Math.abs(Mth.wrapDegrees(face.yaw() - from.yaw())) > 60) {
                Cover.breakPicture();
                from = face;
            }
            to = from;
            FLIGHT.face();
            build(mc);
        } else {
            Way.Spot end = way.end();
            to = new Rig.Orbit(end.yaw(), end.pitch(), end.dist(), true);
            Flow.sound(SoundEvents.ELYTRA_FLYING, 1.6F, 0.12F);
        }
    }

    private static void build(Minecraft mc) {
        built = FLIGHT.all;
        FLIGHT.hold = scene().before - (FLIGHT.phase == Phase.GLIDE ? FLIGHT.early : Flight.GATHER_WAIT) - 8 + (scene() != Scene.NONE ? scene().stay() - 18 : Style.of(mc.player.getUUID()).reveal() == Reveal.NONE ? 0 : 18);
        // Riding, swimming, asleep: no figure of cubes, but the greeting still belongs to this moment.
        if (!Bodies.gather(mc.player, Stage.turned(mc.player.yBodyRot, to.yaw()))) { FLIGHT.hold = 0; popped(); }
    }

    /** Has this land come from the server? Not Level.hasChunkAt: in the player's game that always says yes. */
    private static boolean known(Minecraft mc, BlockPos p) {
        return mc.level.getChunkSource().getChunk(net.minecraft.core.SectionPos.blockToSectionCoord(p.getX()), net.minecraft.core.SectionPos.blockToSectionCoord(p.getZ()), net.minecraft.world.level.chunk.status.ChunkStatus.FULL, false) != null;
    }

    /** How much of the land around the player can be drawn already, 0 to 1. */
    private static float land(Minecraft mc) {
        BlockPos p = mc.player.blockPosition();
        boolean inside = inside();
        int chunks = mc.options.getEffectiveRenderDistance(), r = inside ? 12 : Sight.reach(chunks, known(mc, p) ? top(mc, p) - mc.player.getEyeY() : 0), done = 0, n = 0;
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++, n++) {
            BlockPos q = p.offset(x * r, 0, z * r);
            boolean known = known(mc, q), hidden = inside;
            if (!inside) {
                // From above one sees the top of the land. What lies inside a hill at the height of the player may never be drawn at all, and neither may a mountain higher than the camera.
                q = q.atY(top(mc, q));
                hidden = known && Sight.above(chunks, q.getY() - mc.player.getEyeY());
            }
            if (Calm.seen(known, mc.level.isOutsideBuildHeight(q), mc.levelRenderer.isSectionCompiled(q), hidden, x == 0 && z == 0)) done++;
        }
        return done / (float) n;
    }

    private static Rig.Orbit aerial(float t) {
        // To and fro, and not round and round: waiting may take long, and from everywhere else there may be no way down, or only the back to see.
        if (roofed) return new Rig.Orbit(to.yaw() + 12 * Mth.sin(t * 0.0233F), to.pitch(), to.dist(), true);
        return new Rig.Orbit(spin + 25 * Mth.sin(t * 0.02F), 76, sky * (1 - 0.15F * (1 - (float) Math.exp(-t / 40))), false);
    }

    private static Rig.Orbit gliding(float k) {
        Way.Spot s = way.at(k);
        return new Rig.Orbit(s.yaw(), s.pitch(), s.dist(), false);
    }

    private static Rig.Orbit drift(float t) {
        // Indoors it goes on from the circling before without a stop, while the figure still forms.
        t = way == null ? Math.max(0, t + Flight.GATHER_WAIT) : t;
        // A long scene would carry it half around the figure.
        if (t > Flight.FACE) t = Flight.FACE + (t - Flight.FACE) * 0.35F;
        return new Rig.Orbit(from.yaw() + t * 0.28F, from.pitch(), from.dist() * (1 - t * 0.002F), true);
    }

    private static final Scene.Cam CAM = new Scene.Cam();

    /** Where the scene wants the camera to look, or null. how: 0 to 1, how much of that counts now. */
    static Scene.Cam cam(float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (FLIGHT.phase == null || FLIGHT.phase == Phase.SKY || mc.player == null) return null;
        float t = Bodies.sceneTime(mc.player.getUUID(), partial(partial)), age = FLIGHT.age + partial(partial);
        if (t < 0) return null;
        Bodies.sceneCamera(mc.player.getUUID(), t, CAM.rest());
        float k = FLIGHT.phase == Phase.GLIDE ? Flow.smooth((age - Flight.GLIDE + Flight.SOON) / Flight.SOON) : FLIGHT.phase == Phase.ENTER ? 1 - Flow.smooth(age * 1.5F / Flight.ENTER) : 1;
        CAM.x *= k; CAM.y *= k; CAM.z *= k; CAM.shake *= k;
        CAM.near = 1 + (CAM.near - 1) * k;
        return CAM;
    }

    static Rig.Orbit orbit(float partial) {
        if (FLIGHT.phase == null) return null;
        float t = FLIGHT.age + partial(partial);
        return switch (FLIGHT.phase) {
            case SKY -> aerial(t);
            case GLIDE -> gliding(t / Flight.GLIDE);
            case FACE -> drift(t);
            case ENTER -> {
                float yaw = Rig.ownYaw(partial), k = t / Flight.ENTER;
                Rig.Orbit own = new Rig.Orbit(from.yaw() + Mth.wrapDegrees(yaw - from.yaw()), Rig.ownPitch(partial), 0, true);
                yield Rig.Orbit.mix(from, own, Flow.smooth(k * 1.12F), Flow.smooth(k * 1.12F), Flow.smooth(k));
            }
        };
    }

    private static void draw(GuiGraphics g, float partial) {
        int w = g.guiWidth(), h = g.guiHeight();
        Phase phase = FLIGHT.phase;
        int age = FLIGHT.age, all = FLIGHT.all;
        float t = all + partial;
        float leave = phase == Phase.ENTER ? Flow.smooth((age + partial) / Flight.ENTER) : 0;
        boolean indoors = phase == Phase.FACE && way == null && age < 10 - Flight.GATHER_WAIT;
        if (phase == Phase.SKY || phase == Phase.GLIDE || indoors) {
            // Mist over what has not loaded yet. It thins out as the terrain really arrives.
            float have = phase != Phase.SKY ? loaded : Mth.lerp(partial, loadedO, loaded);
            float gone = phase == Phase.SKY ? 1 : Flow.clamp(1 - (age + (indoors ? Flight.GATHER_WAIT : 0) + partial) / 10);
            float mist = (0.16F + 0.74F * (1 - have)) * gone;
            g.fill(0, 0, w, h, Flow.argb(mist, Flow.CREAM));
        }
        if (flashAt >= 0 && scene() == Scene.NONE) {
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
            Calm.Lacks lacks = CALM.lacks(real, looks());
            // The bar only while there is something to load. When all is there and it goes on at once, nothing has to be said.
            String say = lacks == Calm.Lacks.LOOK ? "skm4flow.window" : busy ? "skm4flow.waiting" : lacks == Calm.Lacks.LAND ? "skm4flow.loading" : lacks == Calm.Lacks.MOMENT ? "skm4flow.almost" : null;
            boolean loads = lacks == Calm.Lacks.LAND && !busy;
            int len = 90, x = w - 24 - len, y = h - Math.round(h * BARS) - 18;
            if (say != null) {
                Component c = Component.translatable(say);
                g.drawString(font, c, w - 24 - font.width(c), loads ? y - 11 : y - 5, Flow.CREAM | 0xFF000000, true);
            }
            if (loads) {
                g.fill(x, y, x + len, y + 3, 0x80000000);
                g.fill(x, y, x + Math.round(len * Mth.lerp(partial, loadedO, loaded)), y + 3, 0xFF000000 | Flow.GOLD);
            }
        }
        if (all > 6 && leave == 0) {
            Component c = Component.translatable("skm4flow.skip", Minecraft.getInstance().options.keyJump.getTranslatedKeyMessage());
            g.drawString(font, c, w - 24 - font.width(c), h - Math.round(h * BARS / 2) - 4, 0x90FFF6DC, false);
        }
    }
}
