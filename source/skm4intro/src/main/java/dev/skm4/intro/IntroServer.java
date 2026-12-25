package dev.skm4.intro;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Remembers who has seen the film, and looks after new players while they watch: their body stands at the spawn all that time. */
public final class IntroServer {
    /** What a client may report. */
    public static final int WATCHING = 0, DONE = 1, BROKEN_OFF = 2;
    /** Longer than the film, with time to spare: the black card waits for the player's click, and so does the skip question. Then the protection ends, whatever the client says. */
    private static final long SHIELD_MILLIS = 600_000;
    private static final long LANDING_MILLIS = 8_000;
    private static final String KEY = "skm4intro";

    /** After this many tries without an end (a crash, a lost connection) the player is left alone. */
    private static final int TRIES = 3;

    /** until: how long nothing can hurt them. 0: no protection, they asked for the film themselves. at: where the body was left standing. over: they reported the end. */
    private record Watcher(long until, Vec3 at, boolean over) {}

    private static final Map<UUID, Watcher> WATCHERS = new HashMap<>();

    private IntroServer() {}

    static void register() {
        var bus = NeoForge.EVENT_BUS;
        bus.addListener((PlayerEvent.PlayerLoggedInEvent e) -> { if (e.getEntity() instanceof ServerPlayer p) offer(p, false); });
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> WATCHERS.remove(e.getEntity().getUUID()));
        bus.addListener((LivingIncomingDamageEvent e) -> { if (e.getEntity() instanceof ServerPlayer p && shielded(p) && !e.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) e.setCanceled(true); });
        bus.addListener((LivingChangeTargetEvent e) -> { if (e.getNewAboutToBeSetTarget() instanceof ServerPlayer p && shielded(p)) e.setCanceled(true); });
        bus.addListener((RegisterCommandsEvent e) -> e.getDispatcher().register(Commands.literal("intro")
                .executes(c -> again(c.getSource()))
                .then(Commands.literal("reset").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("player", EntityArgument.player()).executes(c -> reset(c.getSource(), EntityArgument.getPlayer(c, "player")))))));
    }

    private static CompoundTag memory(Player p) {
        CompoundTag all = p.getPersistentData();
        // This part of a player's data survives death.
        CompoundTag kept = all.getCompound(Player.PERSISTED_NBT_TAG);
        if (!all.contains(Player.PERSISTED_NBT_TAG)) all.put(Player.PERSISTED_NBT_TAG, kept);
        return kept;
    }

    private static boolean isNew(ServerPlayer p) {
        CompoundTag m = memory(p);
        return m.getInt(KEY) < SKM4Intro.EDITION && (m.getInt(KEY + "_try_edition") != SKM4Intro.EDITION || m.getInt(KEY + "_tries") < TRIES);
    }

    private static boolean offer(ServerPlayer p, boolean asked) {
        if (!p.connection.hasChannel(IntroNet.Offer.TYPE)) return false;
        PacketDistributor.sendToPlayer(p, new IntroNet.Offer(isNew(p), asked));
        return true;
    }

    private static int again(CommandSourceStack s) throws CommandSyntaxException {
        ServerPlayer p = s.getPlayerOrException();
        if (offer(p, true)) {
            // Whoever asks for the film is not protected, also when they are still new here.
            WATCHERS.putIfAbsent(p.getUUID(), new Watcher(0, p.position(), false));
            return 1;
        }
        s.sendFailure(Component.literal("Your game doesn't have SKM4 Intro yet. Restart it to update the pack."));
        return 0;
    }

    private static int reset(CommandSourceStack s, ServerPlayer p) {
        if (p.server.isSingleplayerOwner(p.getGameProfile())) {
            s.sendFailure(Component.literal("In your own world this computer remembers it. Type /intro to watch it again."));
            return 0;
        }
        memory(p).remove(KEY);
        memory(p).remove(KEY + "_tries");
        s.sendSuccess(() -> Component.literal(p.getGameProfile().getName() + " will see the introduction again at the next login."), true);
        return 1;
    }

    static void state(ServerPlayer p, int state) {
        UUID id = p.getUUID();
        if (state == WATCHING) {
            // Only once per login, and only for somebody new: otherwise this would be a way to be invulnerable at will.
            if (WATCHERS.containsKey(id)) return;
            boolean isNew = isNew(p);
            WATCHERS.put(id, new Watcher(isNew ? System.currentTimeMillis() + SHIELD_MILLIS : 0, p.position(), false));
            CompoundTag m = memory(p);
            if (isNew) {
                m.putInt(KEY + "_tries", m.getInt(KEY + "_try_edition") == SKM4Intro.EDITION ? m.getInt(KEY + "_tries") + 1 : 1);
                m.putInt(KEY + "_try_edition", SKM4Intro.EDITION);
            }
            return;
        }
        Watcher w = WATCHERS.get(id);
        if (w == null) return;
        if (state == DONE) memory(p).putInt(KEY, SKM4Intro.EDITION);
        if (w.over) return;
        // Stays in the list until the next login, so the protection can't be asked for twice. It ends a moment later than the film:
        // SKM4 Flow's entrance still has to bring them into their body.
        WATCHERS.put(id, new Watcher(shielded(p) ? Math.min(w.until, System.currentTimeMillis() + LANDING_MILLIS) : 0, w.at, true));
    }

    /** Whoever walks about is not watching, so the protection is only there while the body stands where it was left. */
    private static boolean shielded(ServerPlayer p) {
        Watcher w = WATCHERS.get(p.getUUID());
        return w != null && w.until > System.currentTimeMillis() && p.position().distanceToSqr(w.at) < 9;
    }

    /** Asked by the courier: a letter waits until the film is over. */
    public static boolean busy(ServerPlayer p) { return shielded(p); }
}
