package dev.skm4.flow;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.common.NeoForge;

/** The cube figures in the world: yours, and those of players who join or leave where you can see it. */
final class Bodies {
    static final int GATHER = 36, SCATTER = 28, SQUASH = 9, SPARKS = 22;
    static final ResourceLocation WHITE = ResourceLocation.withDefaultNamespace("textures/misc/white.png");
    private static final double SEEN_FROM = 80;
    /**
     * So many figures of other players at once, coming and going together. All of it is worked out anew for every picture, so when a hiccup of the server lets thirty people in at the same
     * moment, thirty figures would be a slide show. Whoever is over it simply stands there, or is simply gone, and is announced as always. The own figure never counts.
     */
    private static final int FIGURES = 12;
    /** The same for special entrances of others, each of which takes much longer to draw than a figure. Whoever is over it comes and goes in the wind. What is left of one after the landing counts too, because it is still drawn. */
    private static final int SPECIALS = 6;

    private static final class Body {
        final UUID id;
        /** Not final: a skin is downloaded after its player has joined, and must not turn up only when the figure is done. */
        PlayerSkin skin;
        final boolean gather;
        Vec3 pos;
        float yaw, headYaw, headPitch, scale;
        int age;

        Body(AbstractClientPlayer p, boolean gather) {
            id = p.getUUID(); this.gather = gather;
            follow(p);
        }

        Body(Last l) {
            id = l.id; skin = l.skin; gather = false; pos = l.pos; yaw = l.yaw; headYaw = l.headYaw; headPitch = l.headPitch; scale = l.scale;
        }

        void follow(AbstractClientPlayer p) {
            skin = p.getSkin();
            pos = p.position(); yaw = p.yBodyRot; headYaw = Mth.wrapDegrees(p.getYHeadRot() - p.yBodyRot); headPitch = p.getXRot();
            // Sneaking makes the box lower, not the player smaller.
            if (scale == 0 || p.getPose() == Pose.STANDING) scale = p.getBbHeight() / 1.8F;
        }

        /** Played instead of the wind, or null. */
        Play play;

        int life() { return play != null ? play.scene.before : gather ? GATHER : SCATTER; }
    }

    private record Last(UUID id, PlayerSkin skin, Vec3 pos, float yaw, float headYaw, float headPitch, float scale, long tick) {}

    private static final class Pop {
        final UUID id; final Vec3 at; final float scale; final int seed; int age;
        Pop(UUID id, Vec3 at, float scale) { this.id = id; this.at = at; this.scale = scale; seed = id.hashCode() ^ (int) (at.x * 31); }
    }

    /** A scene that is running: with the figure until it lands, and then what is left of it. */
    private static final class Play {
        final UUID id; final Scene scene; final Room room; final float yaw, scale; final Scene.Set set = new Scene.Set();
        /** begun: where the player stood at the beginning. */
        Vec3 pos, begun;
        int age;
        /** The figure is not where the player stood any more. Only on the way out. */
        boolean away;

        /** p: null when they have left already. */
        Play(Body b, AbstractClientPlayer p, String name, Scene s, float turned) {
            id = b.id; scene = s; pos = begun = b.pos; yaw = turned; scale = b.scale;
            var level = Minecraft.getInstance().level;
            Room r = Room.of(level, pos, yaw, p);
            room = scale == 1 ? r : new Room(r.up() / scale, r.front() / scale, r.back() / scale, r.left() / scale, r.right() / scale);
            set.seed = id.getLeastSignificantBits() ^ level.getGameTime() / 20;
            set.x = pos.x;
            set.z = pos.z;
            set.turned = -yaw * Mth.DEG_TO_RAD;
            set.here = Sheet.under(BlockPos.containing(pos.x, pos.y - 0.2, pos.z));
            set.name = name.toUpperCase(java.util.Locale.ROOT);
        }
    }

    private static final List<Play> PLAYS = new ArrayList<>();
    private static final org.joml.Vector3f LAMP = new org.joml.Vector3f();

    /** The own scene, for the camera: t, or -1 without one. */
    static float sceneTime(UUID id, float partial) {
        for (Play p : PLAYS) if (p.id.equals(id)) return p.age + between(id, partial);
        return -1;
    }

    static void sceneCamera(UUID id, float t, Scene.Cam c) { for (Play p : PLAYS) if (p.id.equals(id)) p.scene.camera(t, p.room, c); }

    static float sceneYaw(UUID id) {
        for (Play p : PLAYS) if (p.id.equals(id)) return p.yaw;
        return 0;
    }

    private static final List<Body> BODIES = new ArrayList<>();
    private static final List<Pop> POPS = new ArrayList<>();
    /** The admins' crown: floats down over the head when they have arrived, and is gone after about two seconds. */
    private static final int CROWN = 52;
    private static final class Crown { final UUID id; int age; Crown(UUID id) { this.id = id; } }
    private static final List<Crown> CROWNS = new ArrayList<>();
    /** What appears on those who have just arrived, and what stays on the ground where they came. */
    private static final class Worn { final UUID id; final Outfit outfit; int age; Worn(UUID id, Outfit outfit) { this.id = id; this.outfit = outfit; } }
    private static final class Left { final Vec3 at; final float yaw, scale; final Outfit outfit; final boolean admin; int age; Left(Body b, Outfit o) { admin = Admins.KNOWN.contains(b.id); at = b.pos; yaw = b.yaw; scale = b.scale; outfit = o; } }
    private static final List<Worn> WORN = new ArrayList<>();
    private static final List<Left> LEFT = new ArrayList<>();
    private static final Map<UUID, Last> LAST = new HashMap<>();
    /** Since which tick somebody is not in the list. */
    private static final Map<UUID, Long> MISSING = new HashMap<>();
    /** Players who just joined. They are announced when they stand there, or soon after if they are not in sight. */
    private static final Map<UUID, Arriving> ARRIVING = new HashMap<>();
    private static final List<Line> LINES = new ArrayList<>();
    /** Ticks a newcomer gets to come in sight, and the longest a chat line is held back once their own game is ready. */
    private static final int SIGHT = 6, HELD = 140;

    private static final class Arriving {
        final String name; final PlayerInfo info; final long since; boolean building;
        /** They stand there already, because there were too many figures. It stays like that, or somebody who has been seen whole would vanish and form after all. */
        boolean plain;
        Arriving(PlayerInfo info, long since) { name = info.getProfile().getName(); this.info = info; this.since = since; info.getSkin(); /* starts the download */ }
    }

    /** A line of the chat, "joined the game" or an advancement, held back until its player is there. */
    private record Line(Component text, String name, long since) {
        /** The account name is written into the line for shift-clicking, also when a nickname is shown. */
        boolean of(String player) { return name.isEmpty() ? text.getString().contains(player) : name.equals(player); }
    }

    private static String nameIn(TranslatableContents t) {
        String s = t.getArgs().length > 0 && t.getArgs()[0] instanceof Component c ? c.getStyle().getInsertion() : null;
        return s == null ? "" : s;
    }

    private static Map<UUID, PlayerInfo> online;
    private static net.minecraft.client.multiplayer.ClientLevel world;
    private static long ticks;
    private static int settled;
    /** Set between the start and the end of drawing one player. */
    private static boolean pushed;
    private static float lift;
    /** Set while the own player has flown apart: the real one stays hidden until the game is left. */
    static boolean selfGone;

    private static final String TICK = "Player petals", DRAW = "Drawing player petals";

    private Bodies() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> Flow.guard(TICK, Bodies::tick));
        NeoForge.EVENT_BUS.addListener((RenderFrameEvent.Pre e) -> Flow.guard(TICK, Bodies::leavers));
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingIn e) -> { LINES.clear(); clear(); Admins.KNOWN.clear(); });
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> { LINES.clear(); clear(); });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (ClientChatReceivedEvent.System e) -> {
            if (e.isOverlay() || !FlowConfig.friends() && !speaks() || Flow.off(TICK) || Minecraft.getInstance().level == null
                    || !(e.getMessage().getContents() instanceof TranslatableContents t)) return;
            if (t.getKey().startsWith("multiplayer.player.joined")) {
                LINES.add(new Line(e.getMessage(), nameIn(t), ticks));
                e.setCanceled(true);
            } else if (t.getKey().equals("multiplayer.player.left")) {
                // Gone again before the body was done: first "joined", then "left", or everybody would think they are here.
                String name = nameIn(t);
                if (heldBack(new Line(e.getMessage(), name, ticks))) {
                    // Nobody has seen them or read that they came: their game never got as far as that. Then nobody has to read that they left either.
                    LINES.removeIf(l -> l.name.equals(name));
                    e.setCanceled(true);
                } else sayNow(l -> l.name.equals(name));
            } else if (t.getKey().startsWith("chat.type.advancement.")) {
                // The game hands out the first ones while they still load. "Has made the advancement" comes behind their "joined", or not at all if they never get in.
                Line l = new Line(e.getMessage(), nameIn(t), ticks);
                if (heldBack(l) || !l.name.isEmpty() && LINES.stream().anyMatch(o -> o.name.equals(l.name))) {
                    LINES.add(l);
                    e.setCanceled(true);
                }
            }
        });
        NeoForge.EVENT_BUS.addListener((RenderLevelStageEvent e) -> {
            if (BODIES.isEmpty() && PLAYS.isEmpty() && POPS.isEmpty() && CROWNS.isEmpty() && WORN.isEmpty() && LEFT.isEmpty()) return;
            boolean solid = e.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES;
            // Light goes on top of water, glass and everybody standing behind, so it comes after them. In Fabulous graphics that
            // stage draws into a picture of its own where added light would turn into dark squares: there it stays with the bodies.
            boolean light = e.getStage() == (Minecraft.useShaderTransparency() ? RenderLevelStageEvent.Stage.AFTER_ENTITIES : RenderLevelStageEvent.Stage.AFTER_PARTICLES);
            if (!solid && !light) return;
            Vec3 cam = e.getCamera().getPosition();
            float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
            if (solid) Flow.guard(DRAW, () -> render(own(e.getPoseStack()), cam, partial, e.getFrustum()));
            if (light) Flow.guard("Drawing their light", () -> shine(own(e.getPoseStack()), cam, partial, e.getFrustum()));
        });
        NeoForge.EVENT_BUS.addListener((RenderPlayerEvent.Pre e) -> {
            if (Flow.ask("Who is only a figure", () -> hidden(e.getEntity().getUUID()))) e.setCanceled(true);
        });
        // Last of all, and not at all if anybody cancelled: then there is no Post either, and the pose would never be put back.
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (RenderPlayerEvent.Pre e) -> Flow.guard("The landing of a player", () -> {
            Pop pop = popOf(e.getEntity().getUUID());
            boolean squash = pop != null && pop.age < SQUASH;
            lift = Math.max(crownOf(e.getEntity().getUUID(), e.getPartialTick()) * 0.36F, wornOf(e.getEntity().getUUID(), e.getPartialTick())) * e.getEntity().getBbHeight() / 1.8F;
            pushed = squash || lift > 0;
            if (pushed) e.getPoseStack().pushPose();
            if (squash) {
                float t = pop.age + between(pop.id, e.getPartialTick());
                float s = 0.2F * (float) Math.exp(-t * 0.35) * Mth.cos(t * 1.25F);
                e.getPoseStack().scale(1 + s, 1 - s, 1 + s);
            }
        }));
        // The name makes room for the crown and comes down again with it. It is the last thing drawn of a player.
        NeoForge.EVENT_BUS.addListener((RenderNameTagEvent e) -> { if (pushed && lift > 0) e.getPoseStack().translate(0, lift, 0); });
        // Not guarded: what was pushed must be put back, also when the part above has been switched off in between.
        NeoForge.EVENT_BUS.addListener((RenderPlayerEvent.Post e) -> {
            if (pushed) e.getPoseStack().popPose();
            pushed = false;
            lift = 0;
        });
    }

    /** A pose stack of our own: if drawing ever breaks off half way, the game's own stack is still in order. */
    private static PoseStack own(PoseStack game) {
        PoseStack ps = new PoseStack();
        ps.last().pose().set(game.last().pose());
        ps.last().normal().set(game.last().normal());
        return ps;
    }

    static void clear() {
        Comers.OTHERS.clear();
        BODIES.clear(); PLAYS.clear(); POPS.clear(); CROWNS.clear(); WORN.clear(); LEFT.clear(); LAST.clear(); MISSING.clear(); ARRIVING.clear();
        // Nothing said may get lost, except when the chat is going away with the server anyway.
        sayNow(l -> true);
        online = null; settled = 0; selfGone = false; world = null;
    }

    /** Only a standing player looks like the figure. Riding, swimming or sleeping, the plain picture is better. */
    static boolean fits(AbstractClientPlayer p) {
        return !Flow.off(TICK) && !Flow.off(DRAW) && p.getPose() == Pose.STANDING && !p.isPassenger() && !p.isInvisible() && !p.isSpectator() && !Disguise.on(p);
    }

    /**
     * Asked every tick while somebody forms. That a joiner is invisible, rides or crawls arrives a moment after the player: then the
     * figure makes room at once, above all so that it never gives away somebody who is invisible.
     */
    private static boolean stillFits(AbstractClientPlayer p) {
        return (p.getPose() == Pose.STANDING || p.getPose() == Pose.CROUCHING) && !p.isPassenger() && !p.isInvisible() && !p.isSpectator() && !p.isDeadOrDying() && !Disguise.on(p);
    }

    /**
     * A special entrance takes up to five seconds, and so long nobody else sees the player. Whoever already walks away, hits or is hit does not wait for the end of it: then
     * they have to be seen.
     */
    private static boolean busy(Body b, AbstractClientPlayer p) {
        if (b.play == null || b.age < 4 || Arrival.rests(b.id)) return false;
        double x = p.getX() - b.play.begun.x, z = p.getZ() - b.play.begun.z;
        return p.hurtTime > 0 || p.swinging || x * x + z * z > 0.8 * 0.8;
    }

    static boolean gather(AbstractClientPlayer p) { return gather(p, p.yBodyRot); }

    /** turned: which way a scene looks. */
    static boolean gather(AbstractClientPlayer p, float turned) {
        if (!fits(p)) return false;
        Body b = new Body(p, true);
        Outfit o = Style.of(b.id);
        // Back again before the scene they left with is over.
        drop(b.id);
        if (o.scene() != Scene.NONE && stage(b.id)) PLAYS.add(b.play = new Play(b, p, p.getGameProfile().getName(), o.scene(), turned));
        return BODIES.add(b);
    }

    /** Away again. turned: which way a scene looks. */
    static boolean scatter(AbstractClientPlayer p, float turned) { return fits(p) && leave(new Body(p, false), p, p.getGameProfile().getName(), turned); }

    /** With a special entrance they leave as they came, everybody else in the wind. */
    private static boolean leave(Body b, AbstractClientPlayer p, String name, float turned) {
        drop(b.id);
        Scene out = Style.of(b.id).scene().exit();
        if (out != Scene.NONE && stage(b.id)) PLAYS.add(b.play = new Play(b, p, name, out, turned));
        return BODIES.add(b);
    }

    private static boolean self(UUID id) { return Minecraft.getInstance().player != null && Minecraft.getInstance().player.getUUID().equals(id); }

    /** Is there room for one more figure? What still plays of the same player makes way for the new one, so it doesn't count. */
    private static boolean room(UUID id) { return self(id) || BODIES.stream().filter(b -> !b.id.equals(id) && !self(b.id)).count() < FIGURES; }

    /** And for one more special entrance? */
    private static boolean stage(UUID id) { return self(id) || PLAYS.stream().filter(p -> !p.id.equals(id) && !self(p.id)).count() < SPECIALS; }

    static void drop(UUID id) { BODIES.removeIf(b -> b.id.equals(id)); PLAYS.removeIf(p -> p.id.equals(id)); }

    /** This server says when somebody is really there. */
    private static boolean speaks() { return Minecraft.getInstance().getConnection() != null && Comers.speaks(Minecraft.getInstance().getConnection()); }

    /** On the server already, but their own game is still loading: they are not to be seen until their entrance begins there too. See Comer. */
    static boolean held(UUID id) {
        if (Flow.off(TICK)) return false;
        Arriving a = ARRIVING.get(id);
        return Comers.OTHERS.waits(id, ticks, a == null || a.building ? -1 : a.since, a != null && speaks());
    }

    /** Is this line about somebody who is not to be seen yet? */
    private static boolean heldBack(Line l) {
        for (var e : ARRIVING.entrySet()) if (l.of(e.getValue().name) && held(e.getKey())) return true;
        var c = Minecraft.getInstance().getConnection();
        for (UUID id : Comers.OTHERS.waiting()) {
            PlayerInfo i = c == null ? null : c.getPlayerInfo(id);
            if (i != null && l.of(i.getProfile().getName()) && held(id)) return true;
        }
        return false;
    }

    private static boolean hidden(UUID id) {
        if (held(id)) return true;
        for (Body b : BODIES) if (b.id.equals(id)) return true;
        return selfGone(id);
    }

    /** The own figure has left, and nothing of it is in the picture any more. */
    private static boolean selfGone(UUID id) {
        if (!selfGone || Minecraft.getInstance().player == null || !Minecraft.getInstance().player.getUUID().equals(id)) return false;
        for (Body b : BODIES) if (b.id.equals(id)) return false;
        return true;
    }

    private static boolean forming(UUID id) {
        for (Body b : BODIES) if (b.gather && b.id.equals(id)) return true;
        return false;
    }

    /** True while nothing of the body has formed yet. */
    static boolean onlyWind(UUID id) {
        for (Body b : BODIES) if (b.id.equals(id)) {
            if (b.gather && b.age < 14) return true;
            // Whoever leaves takes their shadow along.
            if (!b.gather && b.play != null && b.play.away) return true;
        }
        return selfGone(id) || brandNew(id) || held(id);
    }

    /**
     * The game may draw a frame or two between the packet that brings a player and the next tick, where the wind starts.
     * Without this they would flash up, whole and with their name, before the first petal.
     */
    private static boolean brandNew(UUID id) {
        Minecraft mc = Minecraft.getInstance();
        if (online == null || settled < 40 || online.containsKey(id) || !FlowConfig.friends() || Flow.off(TICK) || Flow.off(DRAW) || mc.getConnection() == null || mc.isPaused()) return false;
        PlayerInfo info = mc.getConnection().getPlayerInfo(id);
        return info != null && mc.getConnection().getListedOnlinePlayers().contains(info) && mc.player != null && !mc.player.getUUID().equals(id);
    }

    /** How much of the crown is there, 0 to 1. */
    private static float crownOf(UUID id, float partial) {
        for (Crown c : CROWNS) if (c.id.equals(id)) return Flow.smooth((c.age + between(id, partial)) / 6) * (1 - Flow.smooth((c.age + between(id, partial) - CROWN + 8) / 8));
        return 0;
    }

    private static float wornOf(UUID id, float partial) {
        for (Worn w : WORN) if (w.id.equals(id)) return !(Minecraft.getInstance().level.getPlayerByUUID(id) instanceof AbstractClientPlayer p) || !stillFits(p) ? 0 : w.outfit.reveal().high() * Reveal.there(w.age + between(id, partial));
        return 0;
    }

    /** In between two ticks. The own figure stands still while the entrance does, see Arrival. */
    private static float between(UUID id, float partial) { return Arrival.rests(id) ? 1 : partial; }

    private static Pop popOf(UUID id) {
        for (Pop p : POPS) if (p.id.equals(id)) return p;
        return null;
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.getConnection() == null) return;
        if (mc.isPaused()) return;
        if (mc.level != world) {
            // Through a portal, or back from death: what was playing belongs to the other place.
            world = mc.level;
            BODIES.clear(); PLAYS.clear(); POPS.clear(); CROWNS.clear(); WORN.clear(); LEFT.clear(); LAST.clear();
        }
        ticks++;
        for (Iterator<Body> it = BODIES.iterator(); it.hasNext(); ) {
            Body b = it.next();
            boolean rests = Arrival.rests(b.id);
            if (b.gather) {
                if (mc.level.getPlayerByUUID(b.id) instanceof AbstractClientPlayer p && stillFits(p) && !busy(b, p)) b.follow(p);
                else {
                    it.remove();
                    PLAYS.remove(b.play);
                    if (b.id.equals(mc.player.getUUID())) Arrival.popped();
                    continue;
                }
                if (b.play != null && (rests || b.age < 4)) b.play.begun = b.pos;
                if (rests) continue;
                if (b.play == null) {
                    Noise.gather(Style.of(b.id).wind(), b.age, Noise.at(b.pos));
                    lit(b.id, b.pos, 11 * Flow.smooth(b.age / (float) GATHER));
                } else b.play.pos = b.pos;
            } else if (b.play != null) {
                // Whoever leaves in the air falls on, and the scene with them, like the camera.
                if (b.id.equals(mc.player.getUUID())) b.play.pos = b.pos = mc.player.position();
                Doll d = b.play.set.doll.rest();
                b.play.scene.figure(b.age, b.play.room, d);
                b.play.away = d.gone || d.x * d.x + d.z * d.z > 0.16F || d.y < -0.3F || d.y > 1.5F;
            } else if (b.age == 6) {
                chime(b, 0.8F, 0.9F);
                mc.level.playLocalSound(b.pos.x, b.pos.y + 1, b.pos.z, SoundEvents.CHICKEN_EGG, SoundSource.PLAYERS, 0.6F, 0.8F, false);
            }
            if (++b.age >= b.life()) {
                it.remove();
                // A special entrance ends in its own way.
                if (b.play != null) { if (b.gather && b.id.equals(mc.player.getUUID())) Arrival.popped(); }
                else if (b.gather) {
                    POPS.add(new Pop(b.id, b.pos, b.scale));
                    Outfit o = Style.of(b.id);
                    Noise.pop(o.wind(), Noise.at(b.pos));
                    WORN.removeIf(w -> w.id.equals(b.id));
                    if (o.reveal() != Reveal.NONE) WORN.add(new Worn(b.id, o));
                    if (o.mark() != Mark.NONE) LEFT.add(new Left(b, o));
                    if (Admins.KNOWN.contains(b.id) && !o.reveal().head()) {
                        CROWNS.removeIf(c -> c.id.equals(b.id));
                        CROWNS.add(new Crown(b.id));
                        mc.level.playLocalSound(b.pos.x, b.pos.y + 1, b.pos.z, SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, 1.2F, 1.0F, false);
                    }
                    if (b.id.equals(mc.player.getUUID())) Arrival.popped();
                }
            }
        }
        PLAYS.removeIf(p -> {
            if (Arrival.rests(p.id)) return false;
            p.scene.sound(p.age, p.room, Noise.at(p.pos));
            LAMP.set(0, 1.2F, 0);
            float lamp = p.scene.lit(p.age, p.room, LAMP, Glow.hot());
            LAMP.mul(p.scale).rotateY(-p.yaw * Mth.DEG_TO_RAD);
            if (lamp >= 1) Lamp.put(p.id.getMostSignificantBits(), p.pos.x + LAMP.x, p.pos.y + LAMP.y, p.pos.z + LAMP.z, lamp);
            return ++p.age >= p.scene.before + p.scene.after;
        });
        POPS.removeIf(p -> {
            if (Arrival.rests(p.id)) return false;
            lit(p.id, p.at, 11 * (1 - Flow.smooth(p.age / (Petals.FALL * 0.8F))));
            return ++p.age >= Petals.FALL;
        });
        CROWNS.removeIf(c -> !Arrival.rests(c.id) && ++c.age >= CROWN);
        WORN.removeIf(w -> {
            if (Arrival.rests(w.id)) return false;
            if (mc.level.getPlayerByUUID(w.id) instanceof AbstractClientPlayer p && stillFits(p)) w.outfit.reveal().sound(w.age, Noise.at(p.position()));
            return ++w.age >= Reveal.LIFE;
        });
        LEFT.removeIf(l -> { l.outfit.mark().sound(l.age, Noise.at(l.at)); return ++l.age >= Mark.LIFE; });
        watch(mc);
        announceReady();
    }

    private static void chime(Body b, float pitch, float volume) {
        Minecraft.getInstance().level.playLocalSound(b.pos.x, b.pos.y + 1, b.pos.z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, volume, pitch, false);
    }

    /** Who came and who went, read from the player list the server sends anyway. The server needs nothing for this. */
    private static void watch(Minecraft mc) {
        Map<UUID, PlayerInfo> now = new HashMap<>();
        for (PlayerInfo i : mc.getConnection().getListedOnlinePlayers()) now.put(i.getProfile().getId(), i);
        UUID self = mc.player.getUUID();
        // Right after joining the list fills up with everybody who was already there. Those are not arrivals.
        if (online == null || settled < 40) {
            settled++;
        } else {
            for (var e : now.entrySet()) if (!online.containsKey(e.getKey()) && !e.getKey().equals(self)) {
                ARRIVING.put(e.getKey(), new Arriving(e.getValue(), ticks));
            }
            MISSING.keySet().removeAll(now.keySet());
            for (var e : online.entrySet()) if (!now.containsKey(e.getKey()) && !e.getKey().equals(self) && !gone(mc, e.getKey(), e.getValue())) now.put(e.getKey(), e.getValue());
        }
        // Their own entrance has begun: from here on it is as if they had joined just now. Also for those who were in the list before this player came.
        for (UUID id : Comers.OTHERS.freed()) if (now.containsKey(id) && !id.equals(self)) ARRIVING.put(id, new Arriving(now.get(id), ticks));
        online = now;
        for (AbstractClientPlayer p : mc.level.players()) {
            UUID id = p.getUUID();
            // Where they stood before they became a barrel is nobody's business either.
            if (Disguise.on(p) || held(id)) { LAST.remove(id); continue; }
            if (id.equals(self) || p.distanceToSqr(mc.player) > SEEN_FROM * SEEN_FROM) continue;
            Arriving a = ARRIVING.get(id);
            if (a != null && !a.building && !a.plain && FlowConfig.friends()) {
                if (!room(id)) a.plain = true; else if (gather(p)) a.building = true;
            }
            // Whoever is only wind so far has no figure to fall apart yet.
            if (fits(p) && !p.isDeadOrDying() && !forming(id) && !brandNew(id))
                LAST.put(id, new Last(id, p.getSkin(), p.position(), p.yBodyRot, Mth.wrapDegrees(p.getYHeadRot() - p.yBodyRot), p.getXRot(), p.getBbHeight() / 1.8F, ticks));
        }
        if (ticks % 100 == 0) {
            LAST.values().removeIf(l -> ticks - l.tick > 100);
        }
    }

    /**
     * Not in the list any more: true once that really means they left. When a skin is changed, the server takes the player off the
     * list and puts them back, and a tick may fall in between. Then they are still standing there.
     */
    private static boolean gone(Minecraft mc, UUID id, PlayerInfo info) {
        Last l = LAST.get(id);
        boolean there = mc.level.getPlayerByUUID(id) != null, seen = l != null && ticks - l.tick <= 10;
        long missing = ticks - MISSING.computeIfAbsent(id, k -> ticks);
        if (there ? missing < 10 : !seen && missing < 2) return false;
        MISSING.remove(id);
        LAST.remove(id);
        boolean never = held(id);
        Comers.OTHERS.left(id, ticks);
        // Nobody here knows that they were on their way.
        if (never) { ARRIVING.remove(id); return true; }
        announce(id);
        if (FlowConfig.friends() && seen && !Flow.off(DRAW) && room(id)) {
            Body b = new Body(l);
            leave(b, null, info.getProfile().getName(), b.yaw);
        }
        Roster.notice(info, false, Admins.KNOWN.contains(id));
        return true;
    }

    /** Between two ticks too: otherwise a leaver blinks out for a few frames before their figure takes over. */
    private static void leavers() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.getConnection() == null || online == null || settled < 40 || mc.isPaused()) return;
        var listed = mc.getConnection().getListedOnlinePlayers();
        UUID self = mc.player.getUUID();
        online.entrySet().removeIf(e -> !listed.contains(e.getValue()) && !e.getKey().equals(self) && LAST.containsKey(e.getKey())
                && mc.getConnection().getPlayerInfo(e.getKey()) == null && mc.level.getPlayerByUUID(e.getKey()) == null
                && gone(mc, e.getKey(), e.getValue()));
    }

    /** Only what is really over is announced: no figure to wait for any more. */
    private static void announceReady() {
        for (UUID id : List.copyOf(ARRIVING.keySet())) {
            Arriving a = ARRIVING.get(id);
            boolean waiting = held(id) || (a.building ? BODIES.stream().anyMatch(b -> b.gather && b.id.equals(id)) : ticks - a.since < SIGHT);
            if (!waiting) announce(id);
        }
        // Lines of players the list does not show (yet) wait a moment too, the list comes right behind the line.
        sayNow(l -> ticks - l.since >= SIGHT && !heldBack(l)
                && ARRIVING.values().stream().noneMatch(a -> l.of(a.name) && ticks - Math.max(l.since, a.since) < HELD));
    }

    private static void announce(UUID id) {
        Arriving a = ARRIVING.remove(id);
        if (a == null) return;
        sayNow(l -> l.of(a.name));
        Roster.notice(a.info, true, Admins.KNOWN.contains(id));
    }

    /** Out of the list first, then into the chat: if the chat fails, the same line must not come up again and again. */
    private static void sayNow(java.util.function.Predicate<Line> which) {
        List<Line> due = LINES.stream().filter(which).toList();
        LINES.removeAll(due);
        due.forEach(Bodies::say);
    }

    private static void say(Line l) {
        Minecraft mc = Minecraft.getInstance();
        mc.gui.getChat().addMessage(l.text);
        mc.getNarrator().say(l.text);
    }

    /** Out of the picture, nothing has to be drawn. */
    private static boolean seen(Frustum view, Vec3 at, boolean admin) {
        return view == null || view.isVisible(new AABB(at.x - 5, at.y - 1, at.z - 5, at.x + 5, at.y + (admin ? 16 : 9), at.z + 5));
    }

    /** Far away, or when half the server comes back at once, every second petal and no tails: nobody can tell, the computer can. */
    private static boolean sparse(Vec3 at, Vec3 cam) { return BODIES.size() + POPS.size() > 3 || at.distanceToSqr(cam) > 32 * 32; }

    /** Puts the pose where the game puts a player model, in skin pixels. */
    private static void stand(PoseStack ps, Body b, Vec3 cam) {
        ps.translate(b.pos.x - cam.x, b.pos.y - cam.y, b.pos.z - cam.z);
        ps.scale(b.scale, b.scale, b.scale);
        ps.mulPose(Axis.YP.rotationDegrees(180 - b.yaw));
        ps.scale(-0.9375F, -0.9375F, 0.9375F);
        ps.translate(0, -1.501F, 0);
        ps.scale(1 / 16F, 1 / 16F, 1 / 16F);
    }

    /** Everything one could touch: the forming body, the petals, the crown. */
    private static void render(PoseStack ps, Vec3 cam, float partial, Frustum view) {
        Minecraft mc = Minecraft.getInstance();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        Glow.faceCamera();
        Hot.forget();
        // First what lies on the ground: everybody else stands on it.
        for (Left l : LEFT) if (seen(view, l.at, false)) {
            ps.pushPose();
            ps.translate(l.at.x - cam.x, l.at.y - cam.y, l.at.z - cam.z);
            ps.scale(l.scale, l.scale, l.scale);
            l.outfit.mark().draw(ps, buffers.getBuffer(Parts.soft()), l.age + partial, l.yaw, LevelRenderer.getLightColor(mc.level, BlockPos.containing(l.at.add(0, 0.5, 0))), l.outfit.wind().light(l.admin), l.outfit.wind().trim);
            buffers.endBatch(Parts.soft());
            ps.popPose();
        }
        for (Play p : PLAYS) if (inSight(view, p)) scene(ps, buffers, p, cam, partial, 0);
        for (Body b : BODIES) {
            if (b.play != null) { if (inSight(view, b.play)) figure(ps, buffers, b, cam, partial); continue; }
            boolean admin = Admins.KNOWN.contains(b.id);
            if (!seen(view, b.pos, admin)) continue;
            float t = Math.min(1, (b.age + between(b.id, partial)) / b.life());
            int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(b.pos.add(0, 1, 0)));
            RenderType type = RenderType.entityCutoutNoCull(b.skin.texture());
            ps.pushPose();
            stand(ps, b, cam);
            Skin.draw(ps, buffers.getBuffer(type), Skin.cells(b.skin), b.gather ? Style.of(b.id).wind().form(t) : Style.of(b.id).wind().leave(t), light,
                    Skin.Stance.head(b.headYaw, b.headPitch), admin ? Skin.Look.GOLD : Skin.Look.PLAIN);
            buffers.endBatch(type);
            if (admin) {
                RenderType white = RenderType.entityCutoutNoCull(WHITE);
                Skin.draw(ps, buffers.getBuffer(white), Skin.cells(b.skin), b.gather ? Style.of(b.id).wind().form(t) : Style.of(b.id).wind().leave(t), light,
                        Skin.Stance.head(b.headYaw, b.headPitch), Skin.Look.SHELL);
                buffers.endBatch(white);
            }
            ps.popPose();
            petals(Style.of(b.id).wind(), ps, buffers, b.pos, cam, b.scale, b.gather ? Petals.Act.GATHER : Petals.Act.SCATTER, t, admin, light);
        }
        for (Pop p : POPS) {
            boolean admin = Admins.KNOWN.contains(p.id);
            if (seen(view, p.at, admin)) petals(Style.of(p.id).wind(), ps, buffers, p.at, cam, p.scale, Petals.Act.FALL, p.age + between(p.id, partial), admin,
                    LevelRenderer.getLightColor(mc.level, BlockPos.containing(p.at.add(0, 0.5, 0))));
        }
        if (FlowConfig.cubes()) cubes(ps, buffers, cam, partial);
        for (Crown c : CROWNS) crown(ps, buffers, c, cam, partial, false);
        for (Worn w : WORN) worn(ps, buffers, w, cam, partial, view, 0);
        // Seen through, so last.
        for (Play p : PLAYS) if (inSight(view, p)) scene(ps, buffers, p, cam, partial, 1);
    }

    private static boolean inSight(Frustum view, Play p) { return view == null || view.isVisible(new AABB(p.pos.x - 10, p.pos.y - 1, p.pos.z - 10, p.pos.x + 10, p.pos.y + Room.HIGH + 2, p.pos.z + 10)); }

    /** From the pose of the world to the one of a scene. */
    private static Scene.Set open(PoseStack ps, Play p, Vec3 cam, float partial) {
        ps.pushPose();
        ps.translate(p.pos.x - cam.x, p.pos.y - cam.y, p.pos.z - cam.z);
        ps.scale(p.scale, p.scale, p.scale);
        ps.mulPose(Axis.YP.rotationDegrees(-p.yaw));
        var level = Minecraft.getInstance().level;
        p.set.light = Lamp.mix(LevelRenderer.getLightColor(level, BlockPos.containing(p.pos.add(0, 1, 0))), level, p.pos.x, p.pos.y + 1, p.pos.z);
        p.set.few = PLAYS.size() > 3 || p.pos.distanceToSqr(cam) > 32 * 32;
        return p.set.at(p.scene, p.age + between(p.id, partial), p.room, ps);
    }

    /** The other entrances have a lamp too: it gets brighter while the petals come together, and goes out with the last of them. */
    private static void lit(UUID id, Vec3 at, float level) {
        if (level >= 1 && Glow.strength() > 0) Lamp.put(id.getMostSignificantBits(), at.x, at.y + 1.2, at.z, Glow.hot() ? Math.min(14, level * 1.35F) : level);
    }

    /** With a shader pack on, whatever shines by itself is drawn once more as light. */
    private static VertexConsumer heard(VertexConsumer vc) { return Glow.hot() ? new Hot.Ear(vc) : vc; }

    /** pass 0: what lies on the ground and what one could touch. 1: what is seen through. */
    private static void scene(PoseStack ps, MultiBufferSource.BufferSource buffers, Play p, Vec3 cam, float partial, int pass) {
        Scene.Set s = open(ps, p, cam, partial);
        try {
            if (pass == 0) p.scene.ground(ps, heard(buffers.getBuffer(Sheet.soft())), s); else p.scene.soft(ps, buffers.getBuffer(Sheet.soft()), s);
            buffers.endBatch(Sheet.soft());
            if (pass == 0) { p.scene.solid(ps, heard(buffers.getBuffer(Sheet.solid())), s); buffers.endBatch(Sheet.solid()); }
        } finally {
            Scene.done();
            ps.popPose();
        }
    }

    private static void figure(PoseStack ps, MultiBufferSource.BufferSource buffers, Body b, Vec3 cam, float partial) {
        Play p = b.play;
        Scene.Set s = open(ps, p, cam, partial);
        try {
            if (s.doll.gone) return;
            // The player may have turned in the meantime: the figure ends as they stand. On the way out it begins like that.
            float k = b.gather ? Flow.smooth((s.t - p.scene.before + 10) / 10) : 1 - Flow.smooth(s.t / 8);
            s.doll.yaw -= Mth.wrapDegrees(b.yaw - p.yaw) * k;
            s.doll.st.headYaw += b.headYaw * k;
            s.doll.st.headPitch += b.headPitch * k;
            RenderType type = RenderType.entityCutoutNoCull(b.skin.texture());
            p.scene.cut(ps, s);
            Showing.doll(ps, buffers.getBuffer(type), Skin.cells(b.skin), s.doll, s.light);
            buffers.endBatch(type);
        } finally {
            Scene.done();
            ps.popPose();
        }
    }

    private static void petals(Style style, PoseStack ps, MultiBufferSource.BufferSource buffers, Vec3 at, Vec3 cam, float scale, Petals.Act act, float t,
                               boolean admin, int light) {
        ps.pushPose();
        ps.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
        ps.scale(scale, scale, scale);
        style.solid(ps, buffers.getBuffer(style.type()), act, t, admin, light, sparse(at, cam));
        buffers.endBatch(style.type());
        ps.popPose();
    }

    /** Only light: it is added to the finished picture. */
    private static void shine(PoseStack ps, Vec3 cam, float partial, Frustum view) {
        float strength = Glow.strength();
        if (strength <= 0) return;
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        Glow.faceCamera();
        for (Play p : PLAYS) if (inSight(view, p)) {
            Scene.Set s = open(ps, p, cam, partial);
            try {
                p.scene.shine(ps, Glow.light(buffers, Glow.PIXEL), s, p.scale, strength);
                for (int i = 0; i < 2 && p.scene.rays(); i++) {
                    Glow.tint = i == 0;
                    p.scene.rays(ps, Glow.light(buffers, i == 0 ? Glow.TINT : Glow.RAY), s, strength);
                    buffers.endBatch(i == 0 ? Glow.TINT : Glow.RAY);
                }
            } finally {
                Glow.tint = false;
                Scene.done();
                ps.popPose();
            }
        }
        if (Glow.hot() && Hot.any()) Hot.shine(buffers.getBuffer(HotTypes.SHEET));
        buffers.endBatch(Glow.PIXEL);
        VertexConsumer vc = Glow.light(buffers, Glow.TYPE);
        for (Body b : BODIES) {
            if (b.play != null) continue;
            boolean admin = Admins.KNOWN.contains(b.id), sparse = sparse(b.pos, cam);
            if (!seen(view, b.pos, admin)) continue;
            float t = Math.min(1, (b.age + between(b.id, partial)) / b.life());
            if (!sparse) {
                ps.pushPose();
                stand(ps, b, cam);
                Skin.halo(ps, vc, Skin.cells(b.skin), b.gather ? Style.of(b.id).wind()::form : Style.of(b.id).wind()::leave, t, b.scale * 0.9375F / 16,
                        Style.of(b.id).wind().light(admin), strength * (admin ? 1.3F : 1));
                ps.popPose();
            }
            ps.pushPose();
            ps.translate(b.pos.x - cam.x, b.pos.y - cam.y, b.pos.z - cam.z);
            ps.scale(b.scale, b.scale, b.scale);
            Style.of(b.id).wind().shine(ps, vc, b.gather ? Petals.Act.GATHER : Petals.Act.SCATTER, t, admin, b.scale, strength, sparse);
            ps.popPose();
            bodyLight(ps, vc, b, cam, t, admin, strength);
        }
        for (Pop p : POPS) {
            boolean admin = Admins.KNOWN.contains(p.id);
            if (!seen(view, p.at, admin)) continue;
            float t = p.age + between(p.id, partial);
            ps.pushPose();
            ps.translate(p.at.x - cam.x, p.at.y - cam.y, p.at.z - cam.z);
            ps.scale(p.scale, p.scale, p.scale);
            Style.of(p.id).wind().shine(ps, vc, Petals.Act.FALL, t, admin, p.scale, strength, sparse(p.at, cam));
            Style.of(p.id).wind().wave(ps, vc, t, admin, strength);
            ps.popPose();
            if (t < SPARKS) popLight(ps, vc, p, cam, t, admin, strength);
        }
        for (Crown c : CROWNS) crown(ps, buffers, c, cam, partial, true);
        for (Worn w : WORN) worn(ps, buffers, w, cam, partial, view, strength);
        // Without a name on purpose: Iris only listens to this one, and nothing would draw its batches after this stage.
        if (Minecraft.useShaderTransparency()) buffers.endBatch(Glow.TYPE); else buffers.endBatch();
    }

    /** For the option with cubes in the wind. */
    private static void cubes(PoseStack ps, MultiBufferSource.BufferSource buffers, Vec3 cam, float partial) {
        RenderType type = RenderType.entityCutoutNoCull(WHITE);
        VertexConsumer vc = buffers.getBuffer(type);
        for (Body b : BODIES) if (b.gather && Admins.KNOWN.contains(b.id)) shaft(ps, vc, b, cam, b.age + between(b.id, partial));
        for (Pop p : POPS) {
            if (p.age >= SPARKS) continue;
            float k = Math.min(1, (p.age + between(p.id, partial)) / SPARKS);
            RandomSource r = RandomSource.create(p.seed);
            boolean admin = Admins.KNOWN.contains(p.id);
            for (int i = 0; i < (admin ? 60 : 30); i++) {
                double a = r.nextDouble() * Math.PI * 2, up = r.nextDouble() * 1.9 - 0.45;
                double speed = 0.7 + r.nextDouble() * 1.7, rise = r.nextDouble();
                float size = (0.045F + r.nextFloat() * 0.075F) * (1 - Flow.in(k)) * p.scale;
                float spin = r.nextFloat() * 9;
                int tint = 0xFF000000 | ((admin ? r.nextInt(5) > 0 : r.nextInt(3) == 0) ? Flow.GOLD : Flow.CREAM);
                double out = 0.3 + Flow.out(k) * speed * (admin ? 1.5 : 1);
                ps.pushPose();
                ps.translate(p.at.x - cam.x + Math.cos(a) * out * p.scale,
                        p.at.y - cam.y + (0.3 + rise * 1.5 + Flow.out(k) * up - k * k * 0.9) * p.scale,
                        p.at.z - cam.z + Math.sin(a) * out * p.scale);
                ps.mulPose(Axis.YP.rotation(spin * k + (float) a));
                ps.mulPose(Axis.XP.rotation(spin * k));
                Skin.spark(ps, vc, size, tint);
                ps.popPose();
            }
        }
        buffers.endBatch(type);
    }

    private static void cube(PoseStack ps, VertexConsumer vc, double x, double y, double z, float half, float turn, int rgb) {
        if (half < 0.004F) return;
        ps.pushPose();
        ps.translate(x, y, z);
        ps.mulPose(Axis.YP.rotation(turn));
        Skin.spark(ps, vc, half, 0xFF000000 | rgb);
        ps.popPose();
    }

    /** A column of golden cubes pouring down on the place where an admin is being built. */
    private static void shaft(PoseStack ps, VertexConsumer vc, Body b, Vec3 cam, float t) {
        RandomSource r = RandomSource.create(b.id.hashCode());
        float strength = Flow.smooth(t / 5) * Flow.smooth((GATHER - t) / 7);
        for (int i = 0; i < 70; i++) {
            double a = r.nextDouble() * Math.PI * 2, d = 0.55 + r.nextDouble() * 0.5, speed = 0.45 + r.nextDouble() * 0.5;
            double y = 13 - (r.nextDouble() * 13 + t * speed) % 13;
            float half = (0.03F + r.nextFloat() * 0.05F) * strength * (float) Math.min(1, y);
            a += t * 0.05;
            cube(ps, vc, b.pos.x - cam.x + Math.cos(a) * d, b.pos.y - cam.y + y, b.pos.z - cam.z + Math.sin(a) * d, half, (float) a,
                    r.nextInt(4) == 0 ? Flow.CREAM : Flow.GOLD);
        }
    }

    /** The big lights of a body: on the ground, inside it, and the beam of an admin. */
    private static void bodyLight(PoseStack ps, VertexConsumer vc, Body b, Vec3 cam, float t, boolean admin, float strength) {
        int rgb = Style.of(b.id).wind().light(admin);
        float charge = b.gather ? Flow.smooth(t * 1.4F) : 1 - Flow.smooth((t - 0.25F) / 0.6F);
        float full = b.gather ? Flow.smooth((t - 0.78F) / 0.2F) : Flow.smooth(t / 0.2F) * (1 - Flow.smooth((t - 0.3F) / 0.4F));
        ps.pushPose();
        ps.translate(b.pos.x - cam.x, b.pos.y - cam.y, b.pos.z - cam.z);
        Glow.pool(ps, vc, (1.4F + 1.8F * charge) * b.scale, rgb, (0.4F * charge + 0.3F * full) * strength);
        if (admin && b.gather) {
            float beam = Flow.smooth(t * 4) * (1 - Flow.smooth((t - 0.85F) / 0.15F));
            Glow.beam(ps, vc, 1.5F * b.scale, 14, rgb, 0.45F * beam * strength);
            Glow.beam(ps, vc, 0.5F * b.scale, 14, Glow.WARM, 0.55F * beam * strength);
        }
        ps.translate(0, 1.0 * b.scale, 0);
        Glow.add(ps, vc, (1.1F + 0.9F * full) * b.scale, rgb, (0.22F * charge + 0.5F * full) * strength);
        ps.popPose();
    }

    /** The bloom when somebody stands there at last. t in ticks. */
    private static void popLight(PoseStack ps, VertexConsumer vc, Pop p, Vec3 cam, float t, boolean admin, float strength) {
        int rgb = Style.of(p.id).wind().light(admin);
        float k = Math.min(1, t / SPARKS), bloom = (float) Math.exp(-t * 0.3);
        ps.pushPose();
        ps.translate(p.at.x - cam.x, p.at.y - cam.y, p.at.z - cam.z);
        Glow.pool(ps, vc, (2.2F + 3.4F * Flow.out(k)) * p.scale, rgb, 0.75F * (1 - Flow.smooth(k)) * strength);
        ps.translate(0, 1.0 * p.scale, 0);
        Glow.add(ps, vc, (1.7F + 2.2F * Flow.out(t / 6)) * p.scale * (admin ? 1.3F : 1), rgb, 0.85F * bloom * strength);
        // One thin flat streak of light, like a lens catching it.
        Glow.add(ps, vc, (2.5F + 3 * Flow.out(t / 6)) * p.scale, 0.16F * p.scale, 0xFFF6DC, 0.8F * bloom * strength);
        ps.popPose();
    }

    /** strength 0: the thing itself, otherwise its light. It goes along with whoever wears it. */
    private static void worn(PoseStack ps, MultiBufferSource.BufferSource buffers, Worn w, Vec3 cam, float partial, Frustum view, float strength) {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.level.getPlayerByUUID(w.id) instanceof AbstractClientPlayer p) || !stillFits(p) || hidden(w.id)) return;
        if (p == mc.player && !mc.gameRenderer.getMainCamera().isDetached()) return;
        Vec3 at = p.getPosition(partial);
        if (!seen(view, at, false)) return;
        Reveal.few = WORN.size() > 6 || at.distanceToSqr(cam) > 32 * 32;
        float t = w.age + between(w.id, partial), scale = p.getScale(), body = Mth.rotLerp(partial, p.yBodyRotO, p.yBodyRot);
        int main = w.outfit.wind().light(Admins.KNOWN.contains(w.id)), trim = w.outfit.wind().trim;
        ps.pushPose();
        // Whoever sneaks holds the head lower.
        ps.translate(at.x - cam.x, at.y - cam.y - (p.isCrouching() ? 0.24 * scale : 0), at.z - cam.z);
        ps.scale(scale, scale, scale);
        if (strength > 0) w.outfit.reveal().shine(ps, Glow.light(buffers, Glow.TYPE), t, body, scale, strength, main, trim);
        else {
            w.outfit.reveal().draw(ps, buffers.getBuffer(Parts.solid()), t, body, p.getViewYRot(partial), p.getViewXRot(partial), LevelRenderer.getLightColor(mc.level, BlockPos.containing(at.add(0, 1, 0))), main, trim);
            buffers.endBatch(Parts.solid());
        }
        ps.popPose();
    }

    private static final int[] JEWELS = {0xD2322D, 0x2E9E5B, 0x2F6FD0, 0x2E9E5B};

    /** Built from cubes of one pixel, seven to a side like a crown on an item, floating over the head. */
    private static void crown(PoseStack ps, MultiBufferSource.BufferSource buffers, Crown c, Vec3 cam, float partial, boolean onlyLight) {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.level.getPlayerByUUID(c.id) instanceof AbstractClientPlayer p) || p.isInvisible() || hidden(c.id)) return;
        if (p == mc.player && !mc.gameRenderer.getMainCamera().isDetached()) return;
        float t = c.age + between(c.id, partial), come = Flow.out(t / 8), gone = Flow.smooth((t - CROWN + 12) / 12), alpha = Flow.smooth(t / 4) * (1 - gone);
        if (alpha < 0.03F) return;
        Vec3 at = p.getPosition(partial);
        float scale = p.getBbHeight() / 1.8F;
        ps.pushPose();
        ps.translate(at.x - cam.x, at.y - cam.y + p.getBbHeight() + (0.2 + (1 - come) * 0.9 + gone * 0.35 + 0.03 * Mth.sin(t * 0.16F)) * scale, at.z - cam.z);
        if (onlyLight) {
            VertexConsumer glow = Glow.light(buffers, Glow.TYPE);
            float pulse = 0.9F + 0.1F * Mth.sin(t * 0.5F), strength = Glow.strength();
            ps.translate(0, 0.08 * scale, 0);
            Glow.add(ps, glow, 0.62F * scale * pulse, Glow.AMBER, 0.5F * alpha * strength);
            Glow.add(ps, glow, 0.3F * scale * pulse, Glow.WARM, 0.25F * alpha * strength);
            ps.popPose();
            return;
        }
        RenderType type = RenderType.entityTranslucent(WHITE);
        VertexConsumer vc = buffers.getBuffer(type);
        ps.pushPose();
        ps.mulPose(Axis.YP.rotationDegrees(-p.getViewYRot(partial) + t * 2.5F + (1 - come) * 200));
        float px = 0.05F * scale;
        ps.scale(px, px, px);
        int a = (int) (alpha * 255) << 24;
        for (int side = 0; side < 4; side++) {
            ps.pushPose();
            ps.mulPose(Axis.YP.rotationDegrees(side * 90));
            for (int i = 0; i < 6; i++) {
                int high = i == 0 ? 3 : i == 3 ? 4 : i == 1 || i == 5 ? 2 : 1;
                for (int y = 0; y < high; y++) {
                    int rgb = i == 3 && y == 1 ? JEWELS[side] : y == high - 1 && high > 2 ? 0xFFF0A8 : y == 0 ? 0xD98E12 : 0xFFC52E;
                    ps.pushPose();
                    ps.translate(i - 3, y + 0.5F, 3);
                    Skin.spark(ps, vc, 0.5F, a | rgb);
                    ps.popPose();
                }
            }
            ps.popPose();
        }
        ps.popPose();
        buffers.endBatch(type);
        ps.popPose();
    }
}
