package dev.skm4.intro.client;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.skm4.intro.Films;
import dev.skm4.intro.IntroServer;
import dev.skm4.intro.SKM4Intro;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderHighlightEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.client.event.SelectMusicEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;

/** When the film starts and ends, and everything that has to be put back afterwards. */
public final class Intro {
    /** How long the black card waits for the land to load. */
    private static final double PATIENCE = 30;
    /** The card is already up between the loading screen and the film, but not longer than this: then the player may be needed in the game. */
    private static final double COVER = 15;
    /** A step of the clock is never longer than this, so a hiccup makes the film late instead of jumping. */
    private static final double STEP = 0.25;
    /** Seconds the music is ahead, because the game stood still for a moment. The film runs a quarter faster until it has caught up. */
    private static double behind;
    /** How often the film starts anew when something gets in the way of the black card, and the ticks before it does. A red flash of being hurt lasts ten. */
    private static final int RETRIES = 5, REST = 12;

    /** The server's offer, until the moment is right. */
    private static boolean waiting, asked;
    /** Which film. */
    private static Films which = Films.INTRO;
    /** Ticks in which it could not start although nothing but the player's own doing was in the way. */
    private static int late;
    /** New starts in this login, and the ticks until the next one. */
    private static int retries, rest;
    /** Where the player was a tick ago, while the film waits. */
    private static Vec3 stood;
    private static Film film;
    private static ClientLevel level;
    private static Vec3 body;
    private static FilmScreen screen;
    /** Seconds of the film; below 0 the black card waits for the land. */
    private static float time;
    private static double black, last;
    /** The land was there after this many seconds of the black card, and since then it asks the player to click. Below 0: not yet. */
    private static double asks;
    /** The player has clicked, so the film may begin. */
    private static boolean begun;
    /** Seconds the card was up before the film had started. */
    private static double covered;
    private static View view;
    private static Look.Grade grade = Look.PLAIN;
    private static float sun = -1;
    /** The land is loaded this far around the player. Grows during the film. */
    private static float known;
    /** Fading from the last picture into the game: 1 to 0. */
    private static float after;
    private static boolean failed;
    /** The camera crew holds the clock. Never set in the real game. */
    public static float held = Float.NaN;

    private Intro() {}

    public static void register() {
        var mod = ModLoadingContext.get().getActiveContainer();
        mod.registerConfig(ModConfig.Type.CLIENT, IntroConfig.SPEC);
        mod.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        mod.getEventBus().addListener((net.neoforged.fml.event.lifecycle.FMLClientSetupEvent e) -> e.enqueueWork(PackModels::keepOut));
        var bus = NeoForge.EVENT_BUS;
        bus.addListener((ClientPlayerNetworkEvent.LoggingIn e) -> { STRIKES.clear(); stop(); waiting = false; turned = 0; landed = owes = false; Password.clear(); PlayCard.begin(e.getPlayer().connection); });
        bus.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> { stop(); waiting = false; PlayCard.clear(); Password.clear(); });
        bus.addListener((net.neoforged.neoforge.client.event.ClientChatReceivedEvent.System e) -> guard("The password card", () -> { if (Password.heard(e.getMessage())) e.setCanceled(true); }));
        bus.addListener((ClientTickEvent.Post e) -> guard("The film", Intro::tick));
        bus.addListener((ClientTickEvent.Post e) -> guard("Click to play", PlayCard::tick));
        bus.addListener((ClientTickEvent.Post e) -> guard("The landing", Intro::arrive));
        bus.addListener(EventPriority.HIGHEST, (RenderFrameEvent.Pre e) -> guard("A picture", Intro::frame));
        bus.addListener((RenderHandEvent e) -> { if (playing()) e.setCanceled(true); });
        bus.addListener((RenderHighlightEvent.Block e) -> { if (playing()) e.setCanceled(true); });
        bus.addListener((RenderNameTagEvent e) -> { if (playing()) e.setCanRender(net.neoforged.neoforge.common.util.TriState.FALSE); });
        bus.addListener((SelectMusicEvent e) -> { if (playing()) e.overrideMusic(null); });
        bus.addListener(EventPriority.LOWEST, (ViewportEvent.ComputeFov e) -> { if (view != null) e.setFOV(view.fov()); });
        // Stopped at the very first moment, because some mods do not draw their displays as a layer of the game's own.
        bus.addListener(EventPriority.HIGHEST, (RenderGuiEvent.Pre e) -> {
            if (!hides() || e.isCanceled()) return;
            e.setCanceled(true);
            if (PlayCard.shows()) {
                if (PlayCard.covers()) guard(CARD, () -> PlayCard.draw(e.getGuiGraphics(), e.getGuiGraphics().guiWidth() / 2F, e.getGuiGraphics().guiHeight() / 2F, e.getGuiGraphics().guiWidth(), e.getGuiGraphics().guiHeight()));
                return;
            }
            if (covers()) { guard("The card", () -> Overlay.waiting(e.getGuiGraphics(), (float) (turned + covered), 0, e.getGuiGraphics().guiWidth(), e.getGuiGraphics().guiHeight())); return; }
            guard("The look", () -> { if (time >= 0) Look.apply(grade, time); });
        });
        bus.addListener((RenderGuiEvent.Post e) -> { if (after > 0) flash(e.getGuiGraphics()); });
        bus.addListener((RenderLevelStageEvent e) -> {
            boolean solid = e.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES;
            if (film == null || time < 0 || !solid && e.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER) return;
            if (plain != null) {
                land();
                RenderSystem.setShaderFogColor(plain[0], plain[1], plain[2], plain[3]);
                plain = null;
            }
            guard("Drawing in the world", () -> {
                MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
                // A stack of its own: if a scene breaks off half way, the game's one is still in order.
                var pose = new com.mojang.blaze3d.vertex.PoseStack();
                pose.mulPose(e.getPoseStack().last().pose());
                // With "Fabulous" graphics the weather has a picture of its own here, which knows nothing of the land.
                Minecraft mc = Minecraft.getInstance();
                var weather = !solid && Minecraft.useShaderTransparency() ? mc.levelRenderer.getWeatherTarget() : null;
                if (weather != null) mc.getMainRenderTarget().bindWrite(false);
                RenderSystem.depthMask(true);
                try {
                    film.draw(new WorldDraw(pose, buffers, e.getCamera(), e.getCamera().getPosition(), level, solid), time);
                } finally {
                    buffers.endBatch();
                    if (weather != null) weather.bindWrite(false);
                    RenderSystem.setShaderColor(1, 1, 1, 1);
                }
            });
        });
    }

    /** Nothing in here may ever cost somebody their game: on any error the film ends and everything is put back to normal. */
    static void guard(String what, Runnable r) {
        if (STRIKES.getOrDefault(what, 0) >= MOST) return;
        try {
            r.run();
        } catch (RuntimeException | LinkageError e) {
            int n = STRIKES.merge(what, 1, Integer::sum);
            // One bad picture of the card is no reason to take it away: whoever has to type a password needs it.
            boolean stays = what.equals(CARD) && n < MOST;
            SKM4Intro.LOG.error("[SKM4 Intro] {} failed ({} of {}, then it stays off until the next join){}", what, n, MOST, stays ? "" : ", the film ends here", e);
            if (stays) return;
            int wanted = Password.wanted();
            waiting = false;
            PlayCard.clear();
            Password.clear();
            try {
                end(true);
            } catch (RuntimeException | LinkageError again) {
                SKM4Intro.LOG.error("[SKM4 Intro] Ending it failed too", again);
            }
            inChat(wanted);
        }
    }

    /** How often each part has failed in this login. Without counting, an error that lasts would write itself into the log with every picture. */
    private static final java.util.Map<String, Integer> STRIKES = new java.util.HashMap<>();
    private static final int MOST = 3;
    /** Drawing "Click to play" or the place for the password. */
    static final String CARD = "Drawing the card";

    /** Some part is off. Then neither a card nor the film may come any more: they would stay in front for ever. */
    private static boolean rests() { return STRIKES.values().stream().anyMatch(n -> n >= MOST); }

    /** There is no card for the password after all, so the player has to know what to do instead. wanted: as in Password. */
    private static void inChat(int wanted) {
        Minecraft mc = Minecraft.getInstance();
        if (wanted == Password.NOTHING || !IntroConfig.login() || mc.player == null) return;
        mc.gui.getChat().addMessage(net.minecraft.network.chat.Component.translatable(wanted == Password.LOGIN ? "skm4intro.password.chat.login" : "skm4intro.password.chat.register",
                mc.options.keyChat.getTranslatedKeyMessage()).withStyle(net.minecraft.ChatFormatting.YELLOW));
    }

    /** Also while the black card still waits for the land. */
    public static boolean playing() { return screen != null; }

    /** The film is about to start. Until then the game would show a land that is not there yet, and the player falling through it. */
    private static boolean covers() { return !playing() && waiting && !asked && covered < COVER && ready(); }

    /** Nothing of the game's own displays is to be seen. */
    public static boolean hides() { return playing() || covers() || PlayCard.shows(); }

    /** The loading picture stays, because the card for the password comes next and isn't there yet. */
    public static boolean keepsLoading() { return PlayCard.keepsLoading(); }

    /** Pop-ups wait a little longer: until the light at the end has gone and the entrance goes on. */
    public static boolean quiet() { return hides() || after > 0; }

    /** For the game's camera, where an error would end the game. */
    public static View view() {
        View[] v = {null};
        guard("The camera", () -> v[0] = view != null ? view : PlayCard.view());
        return v[0];
    }

    /** The film for somebody new is coming, as soon as nothing is in its way. */
    static boolean expected() { return waiting; }

    /** Seconds the flower had already been there on the card for the password. The film's card goes on from there. */
    private static double turned;

    static void goOn(float seconds) { turned = seconds; }

    /** The server wants a password (Password.LOGIN, REGISTER), or doesn't any more. min: how long a new one has to be. */
    public static void door(int wanted, int min) {
        if (rests()) { PlayCard.clear(); Password.clear(); inChat(wanted); return; }
        guard("The password card", () -> Password.door(wanted, min));
    }

    /** From a black card into the game. */
    static void light() { after = 1; }

    public static long daytime(long real) { return sun < 0 ? real : (long) sun; }

    /** True while the entrance of SKM4 Flow (or the core's) has to wait: during the film, and in the moment before it starts. */
    public static boolean holdsEntrance() {
        // Also behind the pause screen and whatever is opened from there: the film starts when the player is back in the game.
        Screen open = Minecraft.getInstance().screen;
        return PlayCard.holds() || playing() || waiting && (ready() || !Entrance.running() && open != null && !(open instanceof ChatScreen));
    }

    /** The server's word on whether this player is new. In a world of your own the memory of this computer counts instead. */
    public static void offered(boolean isNew, boolean byCommand) {
        Minecraft mc = Minecraft.getInstance();
        if (playing()) return;
        // Whoever asks for it by themselves gets another try.
        if (byCommand) STRIKES.clear();
        if (rests()) { waiting = false; PlayCard.clear(); return; }
        if (byCommand) PlayCard.clear();
        which = Films.INTRO;
        late = retries = rest = 0;
        covered = 0;
        stood = null;
        if (byCommand) { waiting = asked = true; return; }
        boolean first = mc.hasSingleplayerServer() ? !Seen.already() : isNew;
        waiting = first && IntroConfig.play();
        asked = false;
        // Exactly one of the two cards.
        PlayCard.word(waiting);
    }

    /** The server knows that the player stands in the world and can act. */
    private static boolean landed;

    /** Until this is said, the server keeps the player from harm (Doorway). Whatever way the login went: this is where all of them end. */
    private static void arrive() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        // While the entrance waits high up, perhaps because the player looks at another window, the time of the server's protection doesn't run.
        // It does when they open something of their own up there, like the inventory: that is no waiting any more.
        boolean own = mc.screen != null && !(mc.screen instanceof net.minecraft.client.gui.screens.PauseScreen) && !(mc.screen instanceof ChatScreen) && Entrance.looks();
        if (owes && !PlayCard.busy() && (own || !Entrance.high())) { owes = false; tell(IntroServer.ENTERED); }
        // Whoever still has to type a password begins anew after it.
        if (Password.needed() || mc.player.isSpectator() && mc.player.hasEffect(MobEffects.BLINDNESS)) { landed = false; return; }
        if (landed || mc.screen instanceof net.minecraft.client.gui.screens.ReceivingLevelScreen || PlayCard.busy() || playing() || waiting || Entrance.coming()) return;
        landed = true;
        var c = mc.getConnection();
        if (c != null) dev.skm4.intro.IntroNet.landed(c);
    }

    /** The card or the film is over, but the server hasn't been told yet that the player is on the way in. */
    private static boolean owes;

    static void owes() { owes = true; }

    /** One of the other films, because the player asked for it. */
    public static void offered(String film) {
        Films f = Films.of(film);
        if (playing()) return;
        if (f == null) {
            // The server has a newer list of films than this game.
            tell(IntroServer.BROKEN_OFF);
            Minecraft.getInstance().gui.setOverlayMessage(net.minecraft.network.chat.Component.translatable("skm4intro.unknown"), false);
            return;
        }
        offered(false, true);
        which = f;
    }

    /** Nothing else is going on that the film politely waits for: a loading screen, a menu, a password, an entrance. */
    private static boolean inGame(Minecraft mc) {
        return mc.player != null && mc.screen == null && mc.getOverlay() == null && !Entrance.running() && !(mc.player.isSpectator() && mc.player.hasEffect(MobEffects.BLINDNESS));
    }

    private static boolean ready() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.level != null && !Entrance.running() && mc.player.isAlive() && (mc.screen == null || mc.screen instanceof ChatScreen) && mc.getOverlay() == null
                && mc.getCameraEntity() == mc.player
                // A server with passwords keeps players as blind spectators until they have typed theirs.
                && !mc.player.isSpectator() && !mc.player.hasEffect(MobEffects.BLINDNESS) && !mc.player.isSleeping() && !mc.player.isFallFlying() && mc.player.getVehicle() == null;
    }

    /** For our own work inside the game's drawing of people, where an error can't be caught above. The film ends at the next picture. */
    static void broken(String what, Throwable e) {
        if (!failed) SKM4Intro.LOG.error("[SKM4 Intro] {} failed, the film ends here", what, e);
        failed = true;
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (!playing()) {
            // The card goes first, and is over a tick after a password in the chat. Otherwise it would come again after the film.
            if (waiting && !asked && (PlayCard.busy() || !still(mc))) return;
            if (waiting && ready()) {
                // Nobody looks at a window in the background. The game's own pause screen may come up there, and the film starts when they are back.
                if (asked || Entrance.looks()) { waiting = false; start(); }
            }
            else if (waiting && inGame(mc) && ++late > 100) {
                // On a horse, gliding, a spectator: not now. Suddenly in the middle of play would be worse than at the next login.
                waiting = false;
                if (asked) { tell(IntroServer.BROKEN_OFF); mc.gui.setOverlayMessage(net.minecraft.network.chat.Component.translatable("skm4intro.not_now", "/" + which.id), false); }
            }
            return;
        }
        String why = inTheWay(mc);
        if (why != null) { interrupted(why); return; }
        if (mc.screen == null) mc.setScreen(screen);
    }

    /** On a slow connection the player falls through a land that isn't there yet, until the server puts them back. The film waits for that. */
    private static boolean still(Minecraft mc) {
        Vec3 before = stood;
        stood = mc.player == null ? null : mc.player.position();
        // Half a block in a tick: nobody walks or sprints that fast.
        if (before == null || stood == null || stood.distanceToSqr(before) > 0.25) rest = REST;
        return rest == 0 || --rest == 0;
    }

    /** What has come between the player and the film, or null. */
    private static String inTheWay(Minecraft mc) {
        if (mc.player == null) return "no player";
        if (mc.level != level) return "another world";
        if (!mc.player.isAlive()) return "not alive";
        // Somebody new can't be hurt while watching. Whoever asked for the film again can, and then the game goes first.
        if (mc.player.hurtTime > 0) return "hurt, health " + mc.player.getHealth();
        if (mc.player.isSpectator()) return "spectator";
        double far = Math.sqrt(mc.player.position().distanceToSqr(body));
        if (far > 10) return String.format(java.util.Locale.ROOT, "moved %.0f blocks", far);
        return mc.screen != null && mc.screen != screen ? "a screen opened: " + mc.screen.getClass().getName() : null;
    }

    /**
     * Right after joining a lot still happens, and nothing of the film has been seen while the black card is up. So somebody new gets it
     * again a moment later. The server is not told: for it this is still the same try, and the protection goes on.
     */
    private static void interrupted(String why) {
        boolean again = film == null && !asked && retries < RETRIES;
        SKM4Intro.LOG.info("[SKM4 Intro] Interrupted: {}{}", why, again ? ". It starts again in a moment" : "");
        if (!again) {
            end(false);
            if (asked) Minecraft.getInstance().gui.setOverlayMessage(net.minecraft.network.chat.Component.translatable("skm4intro.stopped"), false);
            return;
        }
        retries++;
        stop();
        late = 0;
        stood = null;
        waiting = true;
    }

    private static void start() {
        Minecraft mc = Minecraft.getInstance();
        body = mc.player.position();
        level = mc.level;
        if (!Stage.possible(level)) {
            SKM4Intro.LOG.info("[SKM4 Intro] No open sky here, so there is nothing to film. The next time then.");
            level = null;
            if (asked) { tell(IntroServer.BROKEN_OFF); mc.gui.setOverlayMessage(net.minecraft.network.chat.Component.translatable("skm4intro.no_sky", "/" + which.id), false); }
            return;
        }
        if (!asked && retries == 0 && mc.hasSingleplayerServer() && !Seen.tried()) { level = null; return; }
        time = -1;
        black = 0;
        asks = -1;
        begun = false;
        last = now();
        after = 0;
        failed = false;
        view = above();
        mc.setScreen(screen = new FilmScreen());
        Horizons.show(false);
        tell(IntroServer.WATCHING);
        SKM4Intro.LOG.info("[SKM4 Intro] The film starts");
    }

    /** Straight down on the land while it loads: the game only prepares what the camera can see. From higher than the render distance it sees nothing at all. */
    private static View above() { return new View(body.add(0, Math.min(110, Minecraft.getInstance().options.getEffectiveRenderDistance() * 10), 0), 0, 90, 0, 100); }

    /** After the game and every other mod have decided about the fog of the land. Some of them (Distant Horizons) switch it off altogether. */
    public static void haze() {
        if (film == null || view == null) return;
        land();
        // Up to here only the land, animals and people are drawn, from here on the scene draws with mist of its own.
        float[] own = time < 0 ? null : film.haze(time);
        if (own == null) return;
        if (plain == null) plain = RenderSystem.getShaderFogColor().clone();
        int rgb = (int) own[2];
        RenderSystem.setShaderFogStart(own[0]);
        RenderSystem.setShaderFogEnd(own[1]);
        RenderSystem.setShaderFogColor((rgb >> 16 & 255) / 255F, (rgb >> 8 & 255) / 255F, (rgb & 255) / 255F);
    }

    /** The colour of the mist before a scene put in its own. */
    private static float[] plain;

    private static void land() {
        float far = Math.max(Math.max(60, edge(view)), (float) (view.pos().y - body.y) * 2.2F);
        RenderSystem.setShaderFogStart(far * 0.6F);
        RenderSystem.setShaderFogEnd(far);
        RenderSystem.setShaderFogShape(com.mojang.blaze3d.shaders.FogShape.CYLINDER);
    }

    /** How far the camera can look before the loaded land ends. Haze hides that edge. */
    private static float edge(View v) {
        double cx = v.pos().x - body.x, cz = v.pos().z - body.z, a = v.yaw() * Mth.DEG_TO_RAD, dx = -Math.sin(a), dz = Math.cos(a);
        double along = cx * dx + cz * dz, rest = cx * cx + cz * cz - known * known, under = along * along - rest;
        return rest >= 0 || under < 0 ? 60 : (float) (Math.sqrt(under) - along);
    }

    private static double now() { return System.nanoTime() / 1.0e9; }

    private static void frame() {
        double n = now(), step = Mth.clamp(n - last, 0, STEP), lost = Math.max(0, n - last - step);
        last = n;
        if (after > 0) after = Math.max(0, after - (float) step / 0.9F);
        if (covers()) covered += step;
        if (!playing()) return;
        if (failed) { end(true); return; }
        boolean crew = !Float.isNaN(held);
        if (film == null) {
            black += step;
            // Nobody looks at a window in the background: the card stays until they are back.
            // The rest may follow in the night, where hardly any land is seen. A steep slope beside the camera may even stay hidden from it until then.
            float enough = Mth.lerp(Ease.span((float) black, 2, 7), 0.95F, 0.75F);
            if (asks < 0) {
                if (black < 1.2 || !asked && !Entrance.looks() || loaded() < enough && black < PATIENCE) return;
                asks = black;
            }
            if (!begun) return;
            Minecraft mc = Minecraft.getInstance();
            SKM4Intro.LOG.info("[SKM4 Intro] {} percent of the land was there after {} s", Math.round(loaded() * 100), String.format(java.util.Locale.ROOT, "%.1f", black));
            film = Film.open(which, new Set(level, Stage.survey(level, body), new Cast(level), mc.player.getGameProfile().getName(), body));
            time = 0;
            behind = 0;
            if (!crew) Score.start();
            known = Stage.loaded(level, body) - 12;
            // Looking at the land took a moment, that is not part of the film.
            last = now();
        }
        if (crew) {
            time = held;
        } else if (screen.frozen()) {
            step = 0;
        } else {
            behind = Math.min(4, behind + lost);
            double more = Math.min(behind, step * 0.25);
            behind -= more;
            time += (float) (step + more) * film.pace(time);
        }
        if (time >= Film.end) { end(true); return; }
        Look.ask();
        show(time, !crew);
    }

    private static void show(float t, boolean live) {
        float k = Stage.loaded(level, body) - 12;
        known += Mth.clamp(k - known, -0.5F, 0.5F);
        view = film.frame(t, live);
        sun = film.sun(t);
        grade = film.grade(t);
    }

    /** How much of the land around the middle can be drawn already. */
    private static float loaded() {
        Minecraft mc = Minecraft.getInstance();
        int done = 0, n = 0;
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++, n++) {
            BlockPos p = BlockPos.containing(body.x + x * 24, 0, body.z + z * 24);
            if (mc.levelRenderer.isSectionCompiled(p.atY(level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, p.getX(), p.getZ()) - 1))) done++;
        }
        // Beyond that it is enough that the land is known, it can be drawn while the film already runs.
        int cx = net.minecraft.core.SectionPos.blockToSectionCoord(body.x), cz = net.minecraft.core.SectionPos.blockToSectionCoord(body.z);
        for (int i = 0; i < 8; i++, n++) if (Stage.here(level, cx + Math.round(5 * Mth.cos(i * Mth.PI / 4)), cz + Math.round(5 * Mth.sin(i * Mth.PI / 4)))) done++;
        return done / (float) n;
    }

    /** Called by the film screen, for everything that lies on the picture. */
    static void overlay(GuiGraphics g, int width, int height) {
        guard("The titles", () -> {
            if (!playing()) return;
            if (film == null) { Overlay.waiting(g, (float) (turned + covered + black), asks < 0 ? 0 : Ease.smooth((float) (black - asks), 0, 0.9F), width, height); return; }
            Overlay.bars(g, grade, time, width, height);
            film.overlay(g, time, width, height);
        });
    }

    /** The black card is still up: nothing of the film has been seen, so there is nothing to skip either. */
    static boolean card() { return playing() && film == null; }

    /** The player clicked on the black card. Too early, while the land still loads and the card doesn't ask yet, it does nothing. */
    public static void begin() {
        if (!card() || asks < 0 || begun) return;
        begun = true;
        Score.sound(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(), 1, 0.25F);
    }

    /** The player said yes to the skip question. */
    static void skip() { end(true); }

    /** seen: it counts as watched. Otherwise it comes again at the next login. */
    private static void end(boolean seen) {
        if (!playing()) return;
        Minecraft mc = Minecraft.getInstance();
        SKM4Intro.LOG.info("[SKM4 Intro] The film ends at {} s{}", String.format(java.util.Locale.ROOT, "%.1f", time), seen ? "" : ", broken off");
        try {
            if (seen && which == Films.INTRO && mc.hasSingleplayerServer()) Seen.remember();
            tell(seen ? IntroServer.DONE : IntroServer.BROKEN_OFF);
            if (!asked && !landed) { tell(IntroServer.WAITING); owes = true; }
            // Said once more when this is over, too.
            landed = false;
        } finally {
            if (seen) after = 1;
            stop();
        }
    }

    private static void stop() {
        Film f = film;
        Screen s = screen;
        boolean was = playing();
        film = null;
        screen = null;
        view = null;
        sun = -1;
        grade = Look.PLAIN;
        level = null;
        if (!was) return;
        try {
            if (f != null) f.strike();
        } finally {
            Horizons.show(true);
            Look.close();
            Score.fade();
            Minecraft mc = Minecraft.getInstance();
            mc.getSoundManager().resume();
            if (s != null && mc.screen == s) mc.setScreen(null);
        }
    }

    private static void tell(int state) {
        var c = Minecraft.getInstance().getConnection();
        if (c != null) dev.skm4.intro.IntroNet.report(c, state);
    }

    /** Each part of the display lies above the one before it, so this may not ask what is in front. */
    private static void flash(GuiGraphics g) { g.fill(net.minecraft.client.renderer.RenderType.guiOverlay(), 0, 0, g.guiWidth(), g.guiHeight(), Titles.argb(Ease.smooth(after), Look.CREAM)); }

    /** For the camera crew. */
    public static float time() { return time; }
}
