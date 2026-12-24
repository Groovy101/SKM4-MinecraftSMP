package dev.skm4.fair.server;

import dev.skm4.fair.FairNet;
import dev.skm4.fair.Findings;
import dev.skm4.fair.SKM4Fair;
import java.io.IOException;
import java.lang.reflect.Method;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Asks every player's game to check itself, waits for the answer, and tells the admins. Server thread only, except where noted. */
public final class FairServer {
    private static final class Session {
        long nonce;
        long askedAt;
        boolean answered;
        int misses;
        long nextAsk;
        /** Reports in the current minute, so nobody can keep the server busy with them. */
        int reports;
        long reportMinute;
        boolean told;
    }

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private static final Map<String, Told> TOLD = new HashMap<>();
    private static MinecraftServer server;
    private static int ticks;
    private static Method pendingAuth;

    private FairServer() {
    }

    public static void register(IEventBus bus) {
        bus.addListener(FairServer::starting);
        bus.addListener(FairServer::stopped);
        bus.addListener(FairServer::tick);
        bus.addListener(FairServer::left);
        bus.addListener(FairCommands::register);
        Mining.register(bus);
    }

    /** From LevelMixin: some tools of other mods break blocks without the usual event. */
    public static void dugByTool(ServerPlayer sp, ServerLevel level, BlockPos pos) {
        Mining.dug(sp, level, pos, level.getBlockState(pos));
    }

    /** Null in single player, where there is nobody to check. */
    static MinecraftServer server() {
        return server;
    }

    private static void starting(ServerAboutToStartEvent event) {
        if (!event.getServer().isDedicatedServer()) {
            return;
        }
        server = event.getServer();
        SESSIONS.clear();
        TOLD.clear();
        FairConfig.load();
        Flags.load(server);
        Approved.start();
        pendingAuth = null;
        if (ModList.get().isLoaded("mixauth")) {
            try {
                pendingAuth = Class.forName("io.github.truscdo.mixauth.offline.OfflineAuthSessionService").getMethod("getPendingAuth", ServerPlayer.class);
            } catch (ReflectiveOperationException | LinkageError e) {
                SKM4Fair.LOG.warn("[SKM4 fair play] MixAuth has changed; players are checked before they log in. {}", e.toString());
            }
        }
    }

    private static void stopped(ServerStoppedEvent event) {
        if (server != null) {
            Flags.saveIfNeeded();
            server = null;
        }
    }

    private static void left(PlayerEvent.PlayerLoggedOutEvent event) {
        SESSIONS.remove(event.getEntity().getUUID());
    }

    /** With MixAuth anybody can stand here under a friend's name until the password is in. Nothing may stick to that name before. */
    public static boolean isReallyThem(ServerPlayer sp) {
        if (pendingAuth == null) {
            return true;
        }
        try {
            return pendingAuth.invoke(null, sp) == null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return true;
        }
    }

    private static void tick(ServerTickEvent.Post event) {
        if (server == null || ++ticks % 20 != 0) {
            return;
        }
        long now = System.currentTimeMillis();
        FairConfig cfg = FairConfig.get();
        for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
            if (!isReallyThem(sp)) {
                continue;
            }
            Session s = SESSIONS.computeIfAbsent(sp.getUUID(), k -> new Session());
            if (!s.told && sp.hasPermissions(2)) {
                tellOpen(sp);
            }
            s.told = true;
            if (s.nonce == 0 || s.answered && s.nextAsk > 0 && now >= s.nextAsk) {
                ask(sp, s);
            } else if (!s.answered && now - s.askedAt > cfg.answerSeconds * 1000L) {
                s.misses++;
                Flags.Person p = Flags.of(sp.getUUID(), sp.getGameProfile().getName());
                p.silent = true;
                Flags.touch();
                if (s.misses == 2) {
                    Judge.silent(p);
                }
                ask(sp, s);
            }
        }
        TOLD.values().forEach(Told::flush);
        if (ticks % (20 * 60 * 10) == 0) {
            TOLD.values().removeIf(t -> t.waiting.isEmpty() && now - t.last > 60_000);
            Approved.refresh(false);
        }
        if (ticks % (20 * 30) == 0) {
            Flags.saveIfNeeded();
        }
        if (ticks % (20 * 60 * 5) == 0) {
            Mining.save();
        }
    }

    private static void ask(ServerPlayer sp, Session s) {
        do {
            s.nonce = RANDOM.nextLong();
        } while (s.nonce == 0);
        s.askedAt = System.currentTimeMillis();
        s.answered = false;
        PacketDistributor.sendToPlayer(sp, new FairNet.Ask(s.nonce));
    }

    /** An admin pressed "Check now". */
    static boolean check(ServerPlayer sp) {
        if (!isReallyThem(sp)) {
            return false;
        }
        ask(sp, SESSIONS.computeIfAbsent(sp.getUUID(), k -> new Session()));
        return true;
    }

    /** The game answers when asked, and again on its own whenever its packs or shaders change. */
    public static void report(ServerPlayer sp, FairNet.Report r) {
        if (server == null) {
            return;
        }
        Session s = SESSIONS.get(sp.getUUID());
        if (s == null || s.nonce != r.nonce() || !isReallyThem(sp)) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now / 60_000 != s.reportMinute) {
            s.reportMinute = now / 60_000;
            s.reports = 0;
        }
        if (++s.reports > 20) {
            return;
        }
        Findings f;
        try {
            f = FairNet.unpack(r.data(), Findings.class);
            Judge.tidy(f);
        } catch (IOException | RuntimeException e) {
            SKM4Fair.LOG.warn("[SKM4 fair play] {} sent a report that can't be read: {}", sp.getGameProfile().getName(), e.toString());
            return;
        }
        s.answered = true;
        s.misses = 0;
        int min = FairConfig.get().recheckMinutes;
        // Not on the dot, so nobody can switch a pack off just in time.
        s.nextAsk = min == 0 ? 0 : now + (long) (min * 60_000L * (0.6 + 0.8 * RANDOM.nextDouble()));
        Judge.report(sp, f);
    }

    static boolean waiting(UUID id) {
        Session s = SESSIONS.get(id);
        return s != null && !s.answered;
    }

    // ---- telling the admins ----

    /** Evidence of x-ray: a line and a sound for every admin who is online, and always the log. */
    static void alert(String player, List<Flags.Flag> flags) {
        for (Flags.Flag f : flags) {
            SKM4Fair.LOG.warn("[SKM4 fair play] {} flagged: {}. {}", player, f.title, f.detail);
        }
        tellSoon(player, flags, true);
    }

    /** Things to look at: one line for all of them, so nobody learns to ignore the chat. */
    static void alertYellow(String player, List<Flags.Flag> flags, boolean chat) {
        for (Flags.Flag f : flags) {
            SKM4Fair.LOG.warn("[SKM4 fair play] {} has something to look at: {}. {}", player, f.title, f.detail);
        }
        if (chat) {
            tellSoon(player, flags, false);
        }
    }

    /** One line a minute for each player and colour, or a changed client could fill the chat. What comes in between is told together, later. */
    private static void tellSoon(String player, List<Flags.Flag> flags, boolean red) {
        if (!flags.isEmpty()) {
            Told t = TOLD.computeIfAbsent((red ? "!" : "?") + player, k -> new Told(player, red));
            t.waiting.addAll(flags);
            t.flush();
        }
    }

    private static final class Told {
        final String player;
        final boolean red;
        final List<Flags.Flag> waiting = new ArrayList<>();
        long last;

        Told(String player, boolean red) {
            this.player = player;
            this.red = red;
        }

        void flush() {
            long now = System.currentTimeMillis();
            if (waiting.isEmpty() || now - last < 60_000) {
                return;
            }
            last = now;
            Flags.Flag first = waiting.getFirst();
            int n = waiting.size();
            tell(player, n == 1 ? Judge.clean(first.title, 100) : red ? Judge.clean(first.title, 80) + " and " + (n - 1) + " more" : n + " things to look at",
                String.join("\n", waiting.stream().limit(10).map(f -> Judge.clean(n == 1 && red ? f.detail : f.title, 300)).toList()), red);
            waiting.clear();
        }
    }

    private static void tell(String player, String text, String hover, boolean red) {
        MutableComponent line = head().append(Component.literal(player).withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD))
            .append(Component.literal(": " + text + " ").withStyle(red ? ChatFormatting.RED : ChatFormatting.YELLOW)).append(look(player, hover));
        for (ServerPlayer op : server.getPlayerList().getPlayers()) {
            if (op.hasPermissions(2) && isReallyThem(op)) {
                op.sendSystemMessage(line);
                if (red) {
                    op.connection.send(new ClientboundSoundPacket(SoundEvents.NOTE_BLOCK_PLING, SoundSource.MASTER, op.getX(), op.getY(), op.getZ(), 0.6F, 0.8F, 0L));
                }
            }
        }
    }

    /** What an admin missed while away. */
    private static void tellOpen(ServerPlayer op) {
        long red = Flags.all().values().stream().filter(p -> p.level() == Flags.RED).count();
        long yellow = Flags.all().values().stream().filter(p -> p.level() == Flags.YELLOW).count();
        if (red + yellow == 0) {
            return;
        }
        String text = red > 0 ? red + (red == 1 ? " player" : " players") + " flagged for x-ray" + (yellow > 0 ? ", " + yellow + " more to look at " : " ")
            : yellow + (yellow == 1 ? " player" : " players") + " to look at ";
        op.sendSystemMessage(head().append(Component.literal(text).withStyle(red > 0 ? ChatFormatting.RED : ChatFormatting.YELLOW)).append(look("", "Opens the Fair play page of /admin")));
    }

    private static MutableComponent head() {
        return Component.literal("[Fair play] ").withStyle(ChatFormatting.GOLD);
    }

    private static Component look(String player, String hover) {
        return Component.literal("[Look]").withStyle(st -> st.withColor(ChatFormatting.AQUA).withUnderlined(true)
            .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, ("/fairplay " + (player.isEmpty() ? "" : "show " + player)).trim()))
            .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(hover))));
    }
}
