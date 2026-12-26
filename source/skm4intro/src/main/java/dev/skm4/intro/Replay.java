package dev.skm4.intro;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * Films that somebody asks for, with /intro. The body stays where it is and nothing is given, taken or remembered. It is no shelter either: it can't begin in a fight,
 * in jail, on a horse and so on, whoever is hurt is back in the game at once, and there is a pause between two films. Only mobs that have not seen the player yet leave them alone.
 */
final class Replay {
    /** After a blow, given or taken, for so long. */
    private static final long FIGHT_MILLIS = 10_000;
    /** Between the end of one film and the next. */
    private static final long PAUSE_MILLIS = 15_000;
    /** The client has so long to begin, and then so long to be done. */
    private static final long BEGIN_MILLIS = 20_000, FILM_MILLIS = 240_000;

    /** until: after that it counts as over, whatever the client says. It stays in the list all the same, so that a late word from the client is not taken for one about the first showing. */
    private record Show(Films film, Vec3 at, long until, boolean on) {}

    private static final Map<UUID, Show> SHOWS = new HashMap<>();
    private static final Map<UUID, Long> FOUGHT = new HashMap<>(), ENDED = new HashMap<>();
    private static final MethodHandle JAILED = jail();

    private Replay() {}

    static void register() {
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(EventPriority.LOWEST, (LivingDamageEvent.Post e) -> {
            if (e.getNewDamage() <= 0) return;
            if (e.getEntity() instanceof ServerPlayer p) fought(p);
            if (e.getSource().getEntity() instanceof ServerPlayer p && p != e.getEntity()) fought(p);
        });
        bus.addListener((LivingChangeTargetEvent e) -> { if (e.getNewAboutToBeSetTarget() instanceof ServerPlayer p && watching(p)) e.setCanceled(true); });
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> { UUID id = e.getEntity().getUUID(); SHOWS.remove(id); FOUGHT.remove(id); ENDED.remove(id); });
    }

    /** Ends the film for the server at once, whatever the client does. */
    private static void fought(ServerPlayer p) {
        FOUGHT.put(p.getUUID(), System.currentTimeMillis());
        SHOWS.computeIfPresent(p.getUUID(), (id, s) -> new Show(s.film, s.at, 0, s.on));
    }

    /** The command. */
    static int ask(CommandSourceStack s, Films film) throws CommandSyntaxException {
        ServerPlayer p = s.getPlayerOrException();
        String no = refusal(p, film);
        if (no != null) { s.sendFailure(Component.literal(no)); return 0; }
        SHOWS.put(p.getUUID(), new Show(film, p.position(), System.currentTimeMillis() + BEGIN_MILLIS, false));
        IntroServer.play(p, film);
        return 1;
    }

    /** Why not now, in words for the player, or null. */
    private static String refusal(ServerPlayer p, Films film) {
        String again = " Then type /" + film.id + " again.";
        if (!IntroServer.reaches(p, film)) return "Your game doesn't have this film yet. Restart it to update the pack.";
        if (busy(p) || IntroServer.watching(p)) return "The film is already starting.";
        if (p.isDeadOrDying()) return "You can't watch the film while you are dead.";
        if (p.isSpectator()) return "You can't watch the film as a spectator.";
        if (jailed(p)) return "You can't watch the film while you are arrested or in jail.";
        long now = System.currentTimeMillis(), left = FIGHT_MILLIS - (now - FOUGHT.getOrDefault(p.getUUID(), 0L));
        if (left > 0) return "You can't watch the film in a fight. Wait " + seconds(left) + "." + again;
        if (!p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(32), m -> m.getTarget() == p).isEmpty()) return "Something is after you. Get away from it first." + again;
        if (p.isPassenger()) return "You can't watch the film while you are riding. Get off first." + again;
        if (p.isSleeping()) return "You can't watch the film in bed. Get up first." + again;
        if (p.isOnFire() || p.isInLava() || p.isInPowderSnow || p.isUnderWater() || p.getAirSupply() < p.getMaxAirSupply()) return "You are not safe here. Find a safe place first." + again;
        if (p.isFallFlying() || !p.onGround() && !p.getAbilities().flying) return "Stand on the ground first." + again;
        left = PAUSE_MILLIS - (now - ENDED.getOrDefault(p.getUUID(), 0L));
        return left > 0 ? "You have just watched it. Wait " + seconds(left) + "." + again : null;
    }

    private static String seconds(long millis) { long s = (millis + 999) / 1000; return s == 1 ? "1 second" : s + " seconds"; }

    /** The client's word. Gives back the film that was asked for, or null if none was: then it is the one for somebody new. */
    static Films state(ServerPlayer p, int state) {
        Show s = SHOWS.get(p.getUUID());
        if (s == null) return null;
        if (state == IntroServer.WATCHING) {
            if (!s.on && busy(p)) SHOWS.put(p.getUUID(), new Show(s.film, p.position(), System.currentTimeMillis() + FILM_MILLIS, true));
        } else {
            SHOWS.remove(p.getUUID());
            if (s.on) ENDED.put(p.getUUID(), System.currentTimeMillis());
        }
        return s.film;
    }

    /** Asked for or running. */
    static boolean busy(ServerPlayer p) { Show s = SHOWS.get(p.getUUID()); return s != null && s.until > System.currentTimeMillis(); }

    /** Running, and the body is still where it was. */
    private static boolean watching(ServerPlayer p) { Show s = SHOWS.get(p.getUUID()); return s != null && s.on && s.until > System.currentTimeMillis() && p.position().distanceToSqr(s.at) < 9; }

    /** SKM4 Core's jail, if there is one. */
    private static MethodHandle jail() {
        if (!ModList.get().isLoaded("skm4core")) return null;
        try {
            return MethodHandles.publicLookup().findStatic(Class.forName("dev.skm4.core.jail.JailManager"), "isHeld", MethodType.methodType(boolean.class, Entity.class));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            SKM4Intro.LOG.warn("[SKM4 Intro] SKM4 Core's jail can't be asked, so /intro also works in there: {}", e.toString());
            return null;
        }
    }

    private static boolean jailed(ServerPlayer p) {
        if (JAILED == null) return false;
        try {
            return (boolean) JAILED.invokeExact((Entity) p);
        } catch (Throwable t) {
            return false;
        }
    }
}
