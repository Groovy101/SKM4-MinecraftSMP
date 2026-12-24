package dev.skm4.core.admin;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import dev.skm4.core.SKM4Core;
import dev.skm4.core.SkmRegistry;
import dev.skm4.core.courier.CourierManager;
import dev.skm4.core.guard.GuardEntity;
import dev.skm4.core.legendary.EventConfig;
import dev.skm4.core.legendary.Legend;
import dev.skm4.core.legendary.LegendaryData;
import dev.skm4.core.legendary.LegendaryManager;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.UserBanList;
import net.minecraft.server.players.UserBanListEntry;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.nio.file.Files;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Server side of the /admin window. Every packet is checked here: the sender must be an operator (level 2), and each button
 * needs the level of its command ({@link AdminActions}). Buttons run the same command the admin could type, as the admin, so
 * the command checks its own rights as well. Everything an admin does is written to the server log.
 */
@EventBusSubscriber(modid = SKM4Core.MODID)
public final class AdminServer {
    private AdminServer() {}

    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{1,16}");
    private static final Set<String> RADII = Set.of("5", "10", "25", "50", "100");
    private static final Set<String> HOURS = Set.of("1", "6", "24", "168", "720");
    private static final Set<String> WHAT = Set.of("all", "broke", "placed", "chests", "items");
    private static final Set<String> MUTE = Set.of("10m", "1h", "1d", "*");
    private static final Set<String> BAN_DAYS = Set.of("1", "7", "30", "0");
    private static final Set<String> RANKS = Set.of("vip", "admin");
    private static final Set<String> JAIL_MINUTES = Set.of("5", "15", "60", "1440");
    private static final String LOGP = "[SKM4 admin] ";

    @SubscribeEvent
    public static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("admin").requires(s -> s.hasPermission(2)).executes(c -> {
            open(c.getSource().getPlayerOrException());
            return 1;
        }));
    }

    public static void open(ServerPlayer p) {
        JsonObject o = new JsonObject();
        o.addProperty("level", level(p));
        JsonObject mods = new JsonObject();
        for (String m : AdminActions.MODS) mods.addProperty(m, ModList.get().isLoaded(m));
        o.add("mods", mods);
        o.addProperty("self", p.getGameProfile().getName());
        PacketDistributor.sendToPlayer(p, new AdminNet.Open(o.toString()));
    }

    private static int level(ServerPlayer p) {
        return p.server.getProfilePermissions(p.getGameProfile());
    }

    private static final Map<UUID, Long> LAST_REFUSED = new HashMap<>();

    private static boolean allowed(ServerPlayer p, String what) {
        if (p.hasPermissions(2)) return true;
        long now = System.currentTimeMillis();
        Long last = LAST_REFUSED.get(p.getUUID());
        if (last == null || now - last > 60_000) { // at most one line per player and minute
            LAST_REFUSED.put(p.getUUID(), now);
            SKM4Core.LOG.warn(LOGP + "{} sent an admin panel packet ({}) without operator rights. Ignored.", p.getGameProfile().getName(), clean(what));
        }
        return false;
    }

    /** For the log: no line breaks or other control characters, so nobody can fake log lines. */
    private static String clean(String s) {
        s = s.replaceAll("\\p{Cntrl}", "?");
        return s.length() > 200 ? s.substring(0, 200) : s;
    }

    // ---------------------------------------------------------------------------------------------- newsletter editor

    private static JsonObject news(MinecraftServer server) {
        var cfg = CourierManager.config();
        var data = CourierManager.data(server);
        JsonObject o = new JsonObject();
        o.addProperty("letter", dev.skm4.core.courier.NewsletterConfig.GSON.toJson(cfg));
        o.addProperty("signed", data.signed.values().stream().filter(s -> s.issue().equals(cfg.id)).count());
        o.addProperty("online", server.getPlayerCount());
        o.addProperty("enabled", cfg.enabled);
        return o;
    }

    public static void newsSave(ServerPlayer admin, AdminNet.NewsSave s) {
        if (!allowed(admin, "news_save " + s.mode())) return;
        String mode = s.mode();
        if (!Set.of("save", "publish", "deliver").contains(mode)) return;
        AdminNet.Act fake = new AdminNet.Act(s.id(), "news_save", List.of());
        dev.skm4.core.courier.NewsletterConfig c;
        try {
            c = dev.skm4.core.courier.NewsletterConfig.GSON.fromJson(s.json(), dev.skm4.core.courier.NewsletterConfig.class);
            var old = CourierManager.config();
            // The editor can't switch these; keep what the file says.
            c.id = old.id;
            c.enabled = old.enabled;
            c.courierName = old.courierName;
            c.serverName = old.serverName;
            if (!mode.equals("save")) {
                c.id = "issue-" + java.time.LocalDateTime.now(java.time.ZoneId.of("Asia/Kuala_Lumpur"))
                        .format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
            }
            c = dev.skm4.core.courier.NewsletterConfig.sanitize(c);
            dev.skm4.core.courier.NewsletterConfig.save(c);
        } catch (Exception e) {
            result(admin, fake, false, "Not saved: " + clean(String.valueOf(e.getMessage())), "");
            return;
        }
        CourierManager.reload();
        SKM4Core.LOG.info(LOGP + "{}: newsletter {} ({})", admin.getGameProfile().getName(), mode, c.id);
        String text = switch (mode) {
            case "save" -> "Saved. Players who already signed this issue don't see the changes; new readers do.";
            case "publish" -> "Published as a new issue. Pak Suharto brings it to every player, also the ones who signed before.";
            default -> {
                int now = CourierManager.deliverToAll(admin.server);
                yield "Published. Pak Suharto is walking to " + now + " player(s) now; the rest get him as soon as they are safe.";
            }
        };
        JsonObject extra = new JsonObject();
        extra.addProperty("issue", c.id);
        result(admin, fake, true, text, extra.toString());
    }

    // ---------------------------------------------------------------------------------------------- queries

    public static void query(ServerPlayer admin, AdminNet.Query q) {
        if (!allowed(admin, "query " + q.kind())) return;
        try {
            switch (q.kind()) {
                case "players" -> reply(admin, q, players(admin.server), List.of());
                case "player" -> reply(admin, q, player(admin, name(q.args(), 0)), List.of());
                case "deaths" -> reply(admin, q, deaths(admin.server, name(q.args(), 0)), List.of());
                case "death" -> death(admin, q);
                case "blocks" -> blocks(admin, q);
                case "tools" -> reply(admin, q, tools(admin), List.of());
                case "news" -> reply(admin, q, news(admin.server), List.of());
                default -> SKM4Core.LOG.warn(LOGP + "unknown query {} from {}", q.kind(), admin.getGameProfile().getName());
            }
        } catch (IllegalArgumentException e) {
            JsonObject err = new JsonObject();
            err.addProperty("error", e.getMessage());
            reply(admin, q, err, List.of());
        } catch (RuntimeException e) {
            SKM4Core.LOG.error(LOGP + "query " + clean(q.kind()) + " failed", e);
            JsonObject err = new JsonObject();
            err.addProperty("error", "That failed on the server: " + e);
            reply(admin, q, err, List.of());
        }
    }

    private static void reply(ServerPlayer admin, AdminNet.Query q, JsonObject json, List<ItemStack> items) {
        PacketDistributor.sendToPlayer(admin, new AdminNet.Data(q.id(), q.kind(), json.toString(), items));
    }

    private static JsonObject players(MinecraftServer server) {
        JsonArray arr = new JsonArray();
        Set<UUID> seen = new HashSet<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            seen.add(p.getUUID());
            arr.add(playerRow(p.getGameProfile(), true));
        }
        List<GameProfile> offline = new ArrayList<>();
        Path dir = server.getWorldPath(LevelResource.PLAYER_DATA_DIR);
        try (Stream<Path> files = Files.list(dir)) {
            files.map(f -> f.getFileName().toString()).filter(n -> n.endsWith(".dat")).forEach(n -> {
                try {
                    UUID id = UUID.fromString(n.substring(0, n.length() - 4));
                    if (seen.add(id) && server.getProfileCache() != null) server.getProfileCache().get(id).ifPresent(offline::add);
                } catch (IllegalArgumentException ignored) {
                }
            });
        } catch (Exception e) {
            SKM4Core.LOG.warn(LOGP + "could not list player data: {}", e.toString());
        }
        offline.sort(Comparator.comparing(g -> g.getName().toLowerCase()));
        for (GameProfile g : offline.subList(0, Math.min(400, offline.size()))) arr.add(playerRow(g, false));
        JsonObject o = new JsonObject();
        o.add("players", arr);
        o.addProperty("online", seen.size() - offline.size());
        return o;
    }

    private static JsonObject playerRow(GameProfile g, boolean online) {
        JsonObject r = new JsonObject();
        r.addProperty("name", g.getName());
        r.addProperty("uuid", g.getId().toString());
        r.addProperty("online", online);
        return r;
    }

    /**
     * A player by name, only from what this server knows: online players, then the players with saved data. Never asks Mojang
     * (name lookups by name can block and, on this offline-mode server, would give premium players the wrong UUID).
     */
    private static Optional<GameProfile> profile(MinecraftServer server, String name) {
        ServerPlayer p = server.getPlayerList().getPlayerByName(name);
        if (p != null) return Optional.of(p.getGameProfile());
        if (server.getProfileCache() == null) return Optional.empty();
        try (Stream<Path> files = Files.list(server.getWorldPath(LevelResource.PLAYER_DATA_DIR))) {
            for (Path f : (Iterable<Path>) files::iterator) {
                String n = f.getFileName().toString();
                if (!n.endsWith(".dat")) continue;
                try {
                    Optional<GameProfile> g = server.getProfileCache().get(UUID.fromString(n.substring(0, n.length() - 4)));
                    if (g.isPresent() && g.get().getName().equalsIgnoreCase(name)) return g;
                } catch (IllegalArgumentException ignored) {
                }
            }
        } catch (Exception e) {
            SKM4Core.LOG.warn(LOGP + "could not list player data: {}", e.toString());
        }
        return Optional.empty();
    }

    private static JsonObject player(ServerPlayer admin, String name) {
        MinecraftServer server = admin.server;
        GameProfile g = profile(server, name).orElseThrow(() -> new IllegalArgumentException("Nobody called " + name + " has played here."));
        JsonObject o = new JsonObject();
        o.addProperty("name", g.getName());
        o.addProperty("uuid", g.getId().toString());
        ServerPlayer p = server.getPlayerList().getPlayer(g.getId());
        o.addProperty("online", p != null);
        if (p != null) {
            o.addProperty("where", dimName(p.level().dimension().location().toString()) + " " + p.getBlockX() + " " + p.getBlockY() + " " + p.getBlockZ());
            o.addProperty("fly", p.getAbilities().mayfly);
            o.addProperty("health", Math.round(p.getHealth()) + "/" + Math.round(p.getMaxHealth()));
            o.addProperty("jailed", dev.skm4.core.jail.JailManager.isHeld(p));
        } else {
            Vec3 pos = offlinePos(server, g.getId());
            String dim = offlineDim(server, g.getId());
            if (pos != null) o.addProperty("where", dimName(dim) + " " + (int) Math.floor(pos.x) + " " + (int) Math.floor(pos.y) + " " + (int) Math.floor(pos.z) + " (last seen)");
        }
        o.addProperty("op", server.getProfilePermissions(g));
        UserBanListEntry ban = server.getPlayerList().getBans().get(g);
        if (ban != null) {
            o.addProperty("ban", (ban.getExpires() == null ? "Banned for good" : "Banned until " + new SimpleDateFormat("d MMM HH:mm").format(ban.getExpires()))
                    + (ban.getReason() != null ? ": " + ban.getReason() : ""));
        }
        return o;
    }

    private static CompoundTag playerData(MinecraftServer server, UUID id) {
        Path f = server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(id + ".dat");
        if (!Files.exists(f)) return null;
        try {
            return NbtIo.readCompressed(f, NbtAccounter.unlimitedHeap());
        } catch (Exception e) {
            return null;
        }
    }

    private static Vec3 offlinePos(MinecraftServer server, UUID id) {
        CompoundTag t = playerData(server, id);
        if (t == null || !t.contains("Pos")) return null;
        ListTag pos = t.getList("Pos", 6);
        return pos.size() == 3 ? new Vec3(pos.getDouble(0), pos.getDouble(1), pos.getDouble(2)) : null;
    }

    private static String offlineDim(MinecraftServer server, UUID id) {
        CompoundTag t = playerData(server, id);
        return t != null && t.contains("Dimension") ? t.getString("Dimension") : "minecraft:overworld";
    }

    private static String dimName(String id) {
        return switch (id) {
            case "minecraft:overworld" -> "Overworld";
            case "minecraft:the_nether" -> "Nether";
            case "minecraft:the_end" -> "End";
            default -> id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
        };
    }

    private static JsonObject deaths(MinecraftServer server, String name) {
        JsonObject o = new JsonObject();
        if (!GraveCheck.present()) {
            o.addProperty("error", "The Gravestone mod is not on this server.");
            return o;
        }
        GameProfile g = profile(server, name).orElseThrow(() -> new IllegalArgumentException("Nobody called " + name + " has played here."));
        JsonArray arr = new JsonArray();
        for (GraveCheck.DeathInfo d : GraveCheck.deaths(server, g.getId(), System.currentTimeMillis() - 30L * 24 * 3600 * 1000, false)) {
            arr.add(deathJson(d));
        }
        o.add("deaths", arr);
        o.addProperty("name", g.getName());
        return o;
    }

    private static JsonObject deathJson(GraveCheck.DeathInfo d) {
        JsonObject r = new JsonObject();
        r.addProperty("id", d.id().toString());
        r.addProperty("time", d.time());
        r.addProperty("where", dimName(d.dimension()) + " " + d.deathPos().getX() + " " + d.deathPos().getY() + " " + d.deathPos().getZ());
        r.addProperty("stacks", d.stacks());
        r.addProperty("xp", d.xp());
        if (d.grave() != null) r.addProperty("grave", d.grave().getX() + " " + d.grave().getY() + " " + d.grave().getZ());
        if (!d.known()) r.addProperty("unknown", true);
        return r;
    }

    private static void death(ServerPlayer admin, AdminNet.Query q) {
        JsonObject o = new JsonObject();
        if (!GraveCheck.present()) throw new IllegalArgumentException("The Gravestone mod is not on this server.");
        UUID id = uuid(q.args(), 0);
        List<ItemStack> items = GraveCheck.items(admin.server, id);
        if (items == null) throw new IllegalArgumentException("That death is no longer saved.");
        o.addProperty("id", id.toString());
        reply(admin, q, o, items);
    }

    private static void blocks(ServerPlayer admin, AdminNet.Query q) {
        if (!BlockHistory.present()) throw new IllegalArgumentException("GriefLogger is not on this server.");
        String where = pick(q.args(), 0, Set.of("me", "look"));
        int radius = Integer.parseInt(pick(q.args(), 1, RADII));
        int hours = Integer.parseInt(pick(q.args(), 2, HOURS));
        String what = pick(q.args(), 3, WHAT);
        String player = q.args().size() > 4 && !q.args().get(4).isEmpty() ? name(q.args(), 4) : "";
        BlockPos center = admin.blockPosition();
        if (where.equals("look")) {
            HitResult hit = admin.pick(64, 1, false);
            if (!(hit instanceof BlockHitResult bh) || hit.getType() != HitResult.Type.BLOCK) throw new IllegalArgumentException("Look at a block first (up to 64 blocks away).");
            center = bh.getBlockPos();
        }
        BlockPos c = center;
        ServerLevel level = admin.serverLevel();
        Map<Integer, String> ids = player.isEmpty() ? null : BlockHistory.userIds(player);
        CommandSourceStack src = admin.createCommandSourceStack();
        MinecraftServer server = admin.server;
        CompletableFuture.supplyAsync(() -> BlockHistory.lookup(src, level, c, radius, hours, what, player, ids), Util.backgroundExecutor())
                .whenComplete((json, err) -> server.execute(() -> {
                    JsonObject o = json != null ? json : new JsonObject();
                    if (err != null) {
                        SKM4Core.LOG.warn(LOGP + "block history lookup failed", err);
                        o.addProperty("error", "The lookup failed: " + err.getMessage());
                    }
                    o.addProperty("center", c.getX() + " " + c.getY() + " " + c.getZ());
                    o.addProperty("dim", level.dimension().location().toString());
                    reply(admin, q, o, List.of());
                }));
    }

    private static JsonObject tools(ServerPlayer admin) {
        MinecraftServer server = admin.server;
        JsonObject o = new JsonObject();
        // backups
        Path backups = backupDir();
        try (Stream<Path> s = Files.exists(backups) ? Files.list(backups) : Stream.empty()) {
            s.filter(f -> f.toString().endsWith(".zip")).max(Comparator.comparingLong(f -> f.toFile().lastModified()))
                    .ifPresent(f -> o.addProperty("lastBackup", f.toFile().lastModified()));
        } catch (Exception ignored) {
        }
        o.addProperty("backupCron", backupSetting("backup_cron"));
        o.addProperty("backupKeep", backupSetting("max_backups"));
        // guards
        JsonArray guards = new JsonArray();
        for (ServerLevel level : server.getAllLevels()) {
            for (GuardEntity g : level.getEntities(SkmRegistry.GUARD.get(), e -> true)) {
                JsonObject r = new JsonObject();
                r.addProperty("where", dimName(level.dimension().location().toString()) + " " + g.getBlockX() + " " + g.getBlockY() + " " + g.getBlockZ());
                r.addProperty("distance", level == admin.level() ? (int) g.distanceTo(admin) : -1);
                guards.add(r);
            }
        }
        o.add("guards", guards);
        // newsletter
        var news = CourierManager.config();
        var data = CourierManager.data(server);
        o.addProperty("issue", news.id);
        o.addProperty("signed", data.signed.values().stream().filter(s -> s.issue().equals(news.id)).count());
        JsonArray unsigned = new JsonArray();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) if (!data.hasSigned(p.getUUID(), news.id)) unsigned.add(p.getGameProfile().getName());
        o.add("unsigned", unsigned);
        // events
        JsonArray events = new JsonArray();
        LegendaryData ld = LegendaryManager.data(server);
        for (EventConfig.EventDef def : LegendaryManager.config().events) {
            JsonObject r = new JsonObject();
            r.addProperty("id", def.id);
            r.addProperty("name", def.name);
            LegendaryData.Active a = ld.active.get(def.id);
            if (a != null) r.addProperty("left", Math.max(0, a.end - System.currentTimeMillis()));
            events.add(r);
        }
        o.add("events", events);
        JsonArray weapons = new JsonArray();
        for (Legend l : Legend.values()) weapons.add(l.key);
        o.add("weapons", weapons);
        // online
        JsonArray online = new JsonArray();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) online.add(p.getGameProfile().getName());
        o.add("online", online);
        o.addProperty("max", server.getMaxPlayers());
        double mspt = server.getAverageTickTimeNanos() / 1_000_000.0;
        o.addProperty("tps", Math.min(20.0, mspt > 0 ? 1000.0 / mspt : 20.0));
        return o;
    }

    private static Path backupDir() {
        String loc = backupSetting("backup_location");
        return Path.of(loc.isEmpty() ? "." : loc).resolve("backups");
    }

    private static String backupSetting(String key) {
        try {
            String s = Files.readString(Path.of("config", "ftbbackups2.json"));
            Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*\"?([^\",\\n]*)\"?").matcher(s);
            return m.find() ? m.group(1).trim() : "";
        } catch (Exception e) {
            return "";
        }
    }

    // ---------------------------------------------------------------------------------------------- actions

    public static void act(ServerPlayer admin, AdminNet.Act a) {
        if (!allowed(admin, "action " + a.action())) {
            result(admin, a, false, "Only operators can use the admin panel.", "");
            return;
        }
        AdminActions.Spec spec = AdminActions.ALL.get(a.action());
        if (spec == null) {
            result(admin, a, false, "Unknown button.", "");
            return;
        }
        if (!admin.hasPermissions(spec.level())) {
            SKM4Core.LOG.warn(LOGP + "{} pressed {} without operator level {}. Refused.", admin.getGameProfile().getName(), a.action(), spec.level());
            result(admin, a, false, "This needs operator level " + spec.level() + ".", "");
            return;
        }
        if (!spec.mod().isEmpty() && !ModList.get().isLoaded(spec.mod())) {
            result(admin, a, false, "The mod for this (" + spec.mod() + ") is not on this server.", "");
            return;
        }
        SKM4Core.LOG.info(LOGP + "{}: {} {}", admin.getGameProfile().getName(), a.action(), clean(String.join(" ", a.args())));
        try {
            doAct(admin, a);
        } catch (IllegalArgumentException e) {
            result(admin, a, false, e.getMessage(), "");
        } catch (RuntimeException e) {
            SKM4Core.LOG.error(LOGP + a.action() + " failed", e);
            result(admin, a, false, "That failed on the server: " + e, "");
        }
    }

    private static void doAct(ServerPlayer admin, AdminNet.Act a) {
        MinecraftServer server = admin.server;
        List<String> args = a.args();
        switch (a.action()) {
            case "goto" -> {
                String n = name(args, 0);
                ServerPlayer t = server.getPlayerList().getPlayerByName(n);
                if (t != null) {
                    admin.teleportTo(t.serverLevel(), t.getX(), t.getY(), t.getZ(), t.getYRot(), t.getXRot());
                    result(admin, a, true, "Teleported to " + n + ".", "");
                } else {
                    GameProfile g = profile(server, n).orElseThrow(() -> new IllegalArgumentException("Nobody called " + n + " has played here."));
                    Vec3 pos = offlinePos(server, g.getId());
                    ServerLevel level = level(server, offlineDim(server, g.getId()));
                    if (pos == null || level == null) throw new IllegalArgumentException("No saved position for " + n + ".");
                    admin.teleportTo(level, pos.x, pos.y, pos.z, admin.getYRot(), admin.getXRot());
                    result(admin, a, true, "Teleported to where " + n + " logged out.", "");
                }
            }
            case "spawn" -> {
                ServerPlayer t = online(server, name(args, 0));
                ServerLevel ow = server.overworld();
                BlockPos s = ow.getSharedSpawnPos();
                t.teleportTo(ow, s.getX() + 0.5, s.getY(), s.getZ() + 0.5, t.getYRot(), t.getXRot());
                t.sendSystemMessage(Component.literal("An admin sent you to spawn.").withStyle(ChatFormatting.GRAY));
                result(admin, a, true, "Sent " + t.getGameProfile().getName() + " to spawn.", "");
            }
            case "invsee" -> run(admin, a, "invsee " + name(args, 0));
            case "ender" -> run(admin, a, "enderchest player " + name(args, 0));
            case "near" -> run(admin, a, "near " + name(args, 0));
            case "mute" -> {
                String n = name(args, 0);
                String dur = pick(args, 1, MUTE);
                String reason = reason(args, 2);
                boolean ok = run(admin, a, "mute " + n + " " + dur);
                ServerPlayer t = server.getPlayerList().getPlayerByName(n);
                if (ok && t != null && !reason.isEmpty()) t.sendSystemMessage(Component.literal("Reason: " + reason).withStyle(ChatFormatting.RED));
            }
            case "unmute" -> run(admin, a, "unmute " + name(args, 0));
            case "kick" -> {
                String reason = reason(args, 1);
                run(admin, a, "kick " + name(args, 0) + (reason.isEmpty() ? "" : " " + reason));
            }
            case "ban" -> ban(admin, a);
            case "unban" -> run(admin, a, "pardon " + name(args, 0));
            case "heal", "feed", "extinguish", "fly" -> run(admin, a, a.action() + " " + name(args, 0));
            case "rank_add" -> run(admin, a, "ftbranks add " + name(args, 0) + " " + pick(args, 1, RANKS));
            case "rank_remove" -> run(admin, a, "ftbranks remove " + name(args, 0) + " " + pick(args, 1, RANKS));
            case "whitelist" -> run(admin, a, "auth whitelist add " + pick(args, 1, Set.of("ONLINE", "OFFLINE")) + " " + name(args, 0));
            case "ib_open" -> run(admin, a, "inventory ui");
            case "death_restore" -> restoreDeath(admin, a);
            case "death_copy" -> {
                UUID id = uuid(args, 0);
                GraveCheck.DeathInfo d = GraveCheck.death(server, id);
                if (d == null) throw new IllegalArgumentException("That death is no longer saved.");
                SKM4Core.LOG.warn(LOGP + "{} copied the items of a death ({}) into their own inventory; these items now exist twice{}.",
                        admin.getGameProfile().getName(), id, d.grave() != null ? " (grave still at " + d.grave().toShortString() + ")" : "");
                run(admin, a, "restoreinventory " + admin.getGameProfile().getName() + " " + id + " add"); // /restore belongs to another mod in the pack
            }
            case "death_goto" -> {
                GraveCheck.DeathInfo d = GraveCheck.death(server, uuid(args, 0));
                if (d == null) throw new IllegalArgumentException("That death is no longer saved.");
                ServerLevel level = level(server, d.dimension());
                if (level == null) throw new IllegalArgumentException("That world is not loaded.");
                BlockPos to = d.grave() != null ? d.grave() : d.deathPos();
                admin.teleportTo(level, to.getX() + 0.5, to.getY() + 1, to.getZ() + 0.5, admin.getYRot(), admin.getXRot());
                result(admin, a, true, d.grave() != null ? "At the grave." : "At the death spot (the grave is gone).", "");
            }
            case "gl_inspect" -> run(admin, a, "gl inspect");
            case "gl_rollback" -> rollback(admin, a);
            case "gl_undo" -> run(admin, a, "gl rollback undo");
            case "backup_now" -> run(admin, a, "backup start");
            case "guard_place" -> run(admin, a, "guard place");
            case "guard_remove" -> run(admin, a, "guard remove");
            case "guard_reload" -> run(admin, a, "guard reload");
            case "news_send" -> run(admin, a, "newsletter send " + name(args, 0));
            case "news_reset" -> run(admin, a, "newsletter reset " + name(args, 0));
            case "news_resetall" -> run(admin, a, "newsletter resetall");
            case "news_status" -> run(admin, a, "newsletter status");
            case "news_reload" -> run(admin, a, "newsletter reload");
            case "event_start" -> run(admin, a, "legendary event start " + eventId(args, 0));
            case "event_stop" -> run(admin, a, "legendary event stop " + eventId(args, 0));
            case "legend_give" -> {
                String weapon = args.size() > 1 ? args.get(1) : "";
                if (Legend.byKey(weapon) == null) throw new IllegalArgumentException("Pick a weapon.");
                run(admin, a, "legendary give " + name(args, 0) + " " + weapon + " Granted by an admin");
            }
            case "winners" -> run(admin, a, "legendary winners");
            // the jail belongs to Pak Suharto; an admin arrest has no bail, so it can't be bribed away
            case "jail" -> run(admin, a, "guard jail put " + online(server, name(args, 0)).getGameProfile().getName() + " " + pick(args, 1, JAIL_MINUTES));
            case "release" -> run(admin, a, "guard jail release " + name(args, 0));
            case "jail_set" -> run(admin, a, "guard jail set");
            case "jail_list" -> run(admin, a, "guard jail list");
            default -> result(admin, a, false, "Unknown button.", "");
        }
    }

    private static void ban(ServerPlayer admin, AdminNet.Act a) {
        MinecraftServer server = admin.server;
        String n = name(a.args(), 0);
        int days = Integer.parseInt(pick(a.args(), 1, BAN_DAYS));
        String reason = reason(a.args(), 2);
        GameProfile g = profile(server, n).orElseThrow(() -> new IllegalArgumentException("Nobody called " + n + " has played here."));
        if (server.getProfilePermissions(g) > 0) {
            throw new IllegalArgumentException(n + " is an operator. Take the operator rights away first.");
        }
        Date until = days == 0 ? null : new Date(System.currentTimeMillis() + days * 24L * 3600 * 1000);
        UserBanList bans = server.getPlayerList().getBans();
        bans.add(new UserBanListEntry(g, null, admin.getGameProfile().getName(), until, reason.isEmpty() ? "Banned by an admin" : reason));
        String text = (until == null ? "You are banned from this server." : "You are banned until " + new SimpleDateFormat("d MMM yyyy HH:mm").format(until) + ".")
                + (reason.isEmpty() ? "" : "\nReason: " + reason);
        ServerPlayer t = server.getPlayerList().getPlayer(g.getId());
        if (t != null) t.connection.disconnect(Component.literal(text));
        String msg = "Banned " + n + (until == null ? " for good" : " for " + days + (days == 1 ? " day" : " days")) + (reason.isEmpty() ? "." : ": " + reason);
        SKM4Core.LOG.info(LOGP + msg);
        for (ServerPlayer op : server.getPlayerList().getPlayers()) if (op != admin && op.hasPermissions(2)) op.sendSystemMessage(Component.literal("[" + admin.getGameProfile().getName() + ": " + msg + "]").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        result(admin, a, true, msg, "");
    }

    private static void restoreDeath(ServerPlayer admin, AdminNet.Act a) {
        MinecraftServer server = admin.server;
        UUID id = uuid(a.args(), 0);
        boolean force = a.args().size() > 2 && a.args().get(2).equals("force");
        GraveCheck.DeathInfo d = GraveCheck.death(server, id);
        if (d == null) throw new IllegalArgumentException("That death is no longer saved.");
        ServerPlayer t = online(server, name(a.args(), 1));
        // any grave of a death since then counts: a later grave can hold these items too
        GraveCheck.DeathInfo live = GraveCheck.liveGraveAfter(server, t.getUUID(), d.time());
        if (live != null) d = live;
        if (live != null && !force) {
            JsonObject x = new JsonObject();
            x.addProperty("card", "grave");
            x.addProperty("death", id.toString());
            x.addProperty("name", t.getGameProfile().getName());
            x.addProperty("grave", d.grave().getX() + " " + d.grave().getY() + " " + d.grave().getZ());
            x.addProperty("dim", dimName(d.dimension()));
            x.addProperty("stacks", d.stacks());
            result(admin, a, false, "Not restored: the grave is still there.", x.toString());
            return;
        }
        if (force && live != null) SKM4Core.LOG.warn(LOGP + "{} restored a death of {} while its grave at {} still exists (items now exist twice).",
                admin.getGameProfile().getName(), t.getGameProfile().getName(), d.grave().toShortString());
        run(admin, a, "restoreinventory " + t.getGameProfile().getName() + " " + id + " replace"); // /restore belongs to another mod in the pack
    }

    private static void rollback(ServerPlayer admin, AdminNet.Act a) {
        List<String> args = a.args();
        String[] c = args.size() > 0 ? args.get(0).split(" ") : new String[0];
        if (c.length != 3) throw new IllegalArgumentException("Look up first, then roll back.");
        BlockPos center = new BlockPos(Integer.parseInt(c[0]), Integer.parseInt(c[1]), Integer.parseInt(c[2]));
        if (!admin.level().dimension().location().toString().equals(args.size() > 5 ? args.get(5) : "") || center.distSqr(admin.blockPosition()) > 200 * 200) {
            throw new IllegalArgumentException("Go back to the place you looked up (same world, within 200 blocks).");
        }
        String radius = pick(args, 1, RADII), hours = pick(args, 2, HOURS), what = pick(args, 3, WHAT);
        if (what.equals("items")) throw new IllegalArgumentException("Dropped and picked up items can't be rolled back.");
        String player = args.size() > 4 && !args.get(4).isEmpty() ? name(args, 4) : "";
        String kind = what.equals("chests") ? " i" : what.equals("broke") || what.equals("placed") ? " b" : "";
        String cmd = "gl rollback " + (player.isEmpty() ? "" : "u:" + player + " ") + "t:" + hours + "h r:" + radius + kind;
        run(admin, a, cmd, Vec3.atCenterOf(center));
    }

    // ---------------------------------------------------------------------------------------------- helpers

    private static boolean run(ServerPlayer admin, AdminNet.Act a, String command) {
        return run(admin, a, command, null);
    }

    /** Runs a command as the admin. Its messages still reach the admin's chat and are also shown in the window. */
    private static boolean run(ServerPlayer admin, AdminNet.Act a, String command, Vec3 at) {
        Capture cap = new Capture(admin);
        boolean[] ok = {false};
        CommandSourceStack stack = admin.createCommandSourceStack().withSource(cap).withCallback((success, r) -> ok[0] |= success);
        if (at != null) stack = stack.withPosition(at);
        admin.server.getCommands().performPrefixedCommand(stack, command);
        String text = cap.lines.isEmpty() ? (ok[0] ? "Done." : "Done, see chat.") : String.join(" ", cap.lines);
        result(admin, a, ok[0] || cap.lines.isEmpty(), text, "");
        return ok[0];
    }

    private static final class Capture implements CommandSource {
        final ServerPlayer admin;
        final List<String> lines = new ArrayList<>();

        Capture(ServerPlayer admin) { this.admin = admin; }

        @Override
        public void sendSystemMessage(Component c) {
            if (lines.size() < 12) lines.add(c.getString().replace('\n', ' ').replace('\r', ' '));
            admin.sendSystemMessage(c);
        }

        @Override public boolean acceptsSuccess() { return true; }
        @Override public boolean acceptsFailure() { return true; }
        @Override public boolean shouldInformAdmins() { return true; }
    }

    private static void result(ServerPlayer admin, AdminNet.Act a, boolean ok, String text, String extra) {
        PacketDistributor.sendToPlayer(admin, new AdminNet.Result(a.id(), ok, text.length() > 4000 ? text.substring(0, 4000) : text, extra));
    }

    private static String name(List<String> args, int i) {
        String s = args.size() > i ? args.get(i) : "";
        if (!NAME.matcher(s).matches()) throw new IllegalArgumentException("Pick a player first.");
        return s;
    }

    private static String pick(List<String> args, int i, Set<String> allowed) {
        String s = args.size() > i ? args.get(i) : "";
        if (!allowed.contains(s)) throw new IllegalArgumentException("Bad choice: " + s);
        return s;
    }

    private static UUID uuid(List<String> args, int i) {
        try {
            return UUID.fromString(args.size() > i ? args.get(i) : "");
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Pick a death first.");
        }
    }

    /** Free text for reasons: one line, printable, at most 100 characters. */
    private static String reason(List<String> args, int i) {
        String s = args.size() > i ? args.get(i) : "";
        s = s.replaceAll("[\\p{Cntrl}§]", "").trim();
        return s.length() > 100 ? s.substring(0, 100) : s;
    }

    private static String eventId(List<String> args, int i) {
        String s = args.size() > i ? args.get(i) : "";
        if (LegendaryManager.find(s) == null) throw new IllegalArgumentException("No such event: " + s);
        return s;
    }

    private static ServerPlayer online(MinecraftServer server, String name) {
        ServerPlayer t = server.getPlayerList().getPlayerByName(name);
        if (t == null) throw new IllegalArgumentException(name + " must be online for this.");
        return t;
    }

    private static ServerLevel level(MinecraftServer server, String dim) {
        ResourceLocation id = ResourceLocation.tryParse(dim);
        return id == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
    }
}
