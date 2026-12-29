package dev.skm4.intro;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Looks after players who are in the world already, but whose own game is still loading, or has "Click to play" or the entrance in front of them. Nothing hurts them for as long
 * as that takes, which is no more than somebody gets who has not joined yet. A changed client can't make a weapon of it: it comes once per login, and whoever does something or walks away is in the game.
 */
final class Doorway {
    /** Everybody online whose game has this mod. How long it lasts is in Shelter. */
    private static final Map<UUID, Shelter> SHELTERS = new HashMap<>();

    /** What the player has been asked for last, see IntroNet.Door. */
    private static final Map<UUID, Integer> ASKED = new HashMap<>();

    private Doorway() {}

    static void register() {
        find();
        var bus = NeoForge.EVENT_BUS;
        bus.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            SHELTERS.remove(e.getEntity().getUUID());
            // A game without this mod never says when it is ready.
            if (e.getEntity() instanceof ServerPlayer p && p.connection.hasChannel(IntroNet.Offer.TYPE)) joins(p);
        });
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> { UUID id = e.getEntity().getUUID(); SHELTERS.remove(id); ASKED.remove(id); TRIED.remove(id); });
        bus.addListener((LivingIncomingDamageEvent e) -> { if (e.getEntity() instanceof ServerPlayer p && here(p) && !e.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) e.setCanceled(true); });
        bus.addListener((LivingChangeTargetEvent e) -> { if (e.getNewAboutToBeSetTarget() instanceof ServerPlayer p && here(p)) e.setCanceled(true); });
        bus.addListener((AttackEntityEvent e) -> forget(e.getEntity()));
        Consumer<PlayerInteractEvent> acts = e -> forget(e.getEntity());
        bus.addListener(PlayerInteractEvent.RightClickItem.class, acts::accept);
        bus.addListener(PlayerInteractEvent.RightClickBlock.class, acts::accept);
        bus.addListener(PlayerInteractEvent.LeftClickBlock.class, acts::accept);
        bus.addListener(PlayerInteractEvent.EntityInteract.class, acts::accept);
        bus.addListener((PlayerTickEvent.Post e) -> { if (e.getEntity() instanceof ServerPlayer p) tick(p); });
    }

    /** In your own world client and server share this memory, so only the server's side counts. */
    private static void forget(Player p) {
        if (!(p instanceof ServerPlayer) || p.isSpectator()) return;
        Shelter s = SHELTERS.get(p.getUUID());
        if (s != null) s.acts();
    }

    private static void joins(ServerPlayer p) { SHELTERS.computeIfAbsent(p.getUUID(), id -> new Shelter(p.connection.hasChannel(IntroNet.Landed.TYPE))).joins(System.currentTimeMillis(), p.getX(), p.getZ()); }

    private static void tick(ServerPlayer p) {
        // A server with passwords keeps players as blind spectators until they have typed theirs. Their time begins after that.
        boolean blind = p.isSpectator() && p.hasEffect(MobEffects.BLINDNESS);
        if (blind || ASKED.containsKey(p.getUUID())) ask(p);
        Shelter s = SHELTERS.get(p.getUUID());
        if (s == null) return;
        // Also for somebody who clicked the card before the password was asked for: they get it once more.
        if (blind && (ASKED.containsKey(p.getUUID()) || s.fresh())) joins(p);
        s.tick(System.currentTimeMillis(), p.getX(), p.getZ());
    }

    /** Tells the client when MixAuth waits for a password, and when it is content. */
    private static void ask(ServerPlayer p) {
        if (PENDING == null || !p.connection.hasChannel(IntroNet.Door.TYPE)) return;
        int wanted = 0, min = 0;
        try {
            Object auth = PENDING.invoke(null, p);
            if (auth != null) {
                wanted = String.valueOf(STAGE.invoke(auth)).equals("REGISTER") ? 2 : 1;
                min = (int) LEAST.invoke(null);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            // Then with the chat, as MixAuth itself does it.
            wanted = 0;
        }
        Integer before = wanted == 0 ? ASKED.remove(p.getUUID()) : ASKED.put(p.getUUID(), wanted);
        if (before == null ? wanted != 0 : before != wanted) PacketDistributor.sendToPlayer(p, new IntroNet.Door(wanted, min));
    }

    /** When a password came last. */
    private static final Map<UUID, Long> TRIED = new HashMap<>();

    /** Hands a password to MixAuth, which counts wrong ones and decides. Straight to its command and past everybody who listens to commands. */
    static void word(ServerPlayer p, String password) {
        Integer wanted = ASKED.get(p.getUUID());
        long now = System.currentTimeMillis();
        if (wanted == null || password.isEmpty() || password.chars().anyMatch(c -> c <= ' ') || now - TRIED.getOrDefault(p.getUUID(), 0L) < 400) return;
        TRIED.put(p.getUUID(), now);
        try {
            p.server.getCommands().getDispatcher().execute(wanted == 2 ? "register " + password + " " + password : "login " + password, p.createCommandSourceStack());
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            // Its words would hold the password.
            SKM4Intro.LOG.warn("[SKM4 Intro] MixAuth did not take a password from the card");
        }
    }

    private static Method PENDING, STAGE, LEAST;

    private static void find() {
        if (!ModList.get().isLoaded("mixauth")) return;
        try {
            Class<?> sessions = Class.forName("io.github.truscdo.mixauth.offline.OfflineAuthSessionService");
            Method pending = sessions.getMethod("getPendingAuth", ServerPlayer.class);
            STAGE = pending.getReturnType().getMethod("stage");
            LEAST = Class.forName("io.github.truscdo.mixauth.AuthServerConfig").getMethod("minPasswordLength");
            PENDING = pending;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            SKM4Intro.LOG.warn("[SKM4 Intro] MixAuth can't be asked, so passwords are typed in the chat: {}", e.toString());
        }
    }

    /** The client's word. */
    static void state(ServerPlayer p, int state) {
        Shelter s = SHELTERS.get(p.getUUID());
        if (s == null) return;
        long now = System.currentTimeMillis();
        if (state == IntroServer.WAITING) s.card(p.getX(), p.getZ());
        else if (state == IntroServer.ENTERED) s.enters(now, p.getX(), p.getZ());
    }

    /** The first film is over, and the player's body stands where it was left. */
    static void watched(ServerPlayer p) {
        Shelter s = SHELTERS.get(p.getUUID());
        if (s != null) s.watched(System.currentTimeMillis(), p.getX(), p.getZ());
    }

    static void landed(ServerPlayer p) {
        Shelter s = SHELTERS.get(p.getUUID());
        if (s != null) s.landed(System.currentTimeMillis(), p.getX(), p.getZ());
    }

    static boolean here(ServerPlayer p) {
        Shelter s = SHELTERS.get(p.getUUID());
        return s != null && s.safe();
    }
}
