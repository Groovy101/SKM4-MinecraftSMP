package dev.skm4.core.money;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.CommandDispatcher;
import dev.skm4.core.SKM4Core;
import dev.skm4.core.jail.Coins;
import dev.skm4.core.jail.JailManager;
import io.netty.buffer.ByteBuf;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Playtime pay: every few minutes online a player gets some money (Lightman's Currency, into the wallet), up to a daily cap.
 * The client shows a small popup for each payment and one when the daily cap is reached (PayToast).
 * The day starts at 19:00 Malaysia time, when the server goes down for its restart, so the cap resets with the restart even if
 * the restart is late or skipped. No pay while AFK (no looking around or using anything for afkMinutes) or in jail.
 * Money that does not fit (no wallet) waits and is paid as soon as the player has one.
 */
@EventBusSubscriber(modid = SKM4Core.MODID)
public final class PlaytimePay {
    private PlaytimePay() {}

    // ---- settings ---------------------------------------------------------------------------------

    /** The pay.json format this code writes. 0 = a file from before configVersion existed (senPerMinute). */
    public static final int CONFIG_VERSION = 2;

    public static final class Config {
        public List<String> _help = List.of(
                "Playtime pay. Money is in sen (Lightman's Currency copper): 100 = RM1 = 1 gold coin.",
                "Every payoutMinutes full minutes online and not AFK pay senPerPayout. 1000 every 10 = RM10 for every 10 minutes of play.",
                "The minutes count up across relogs and restarts and start again at the daily reset.",
                "dailyCapSen: the most anyone earns in one day. 18000 = RM180. The last payout of the day is cut to what is left.",
                "The day starts at resetHour:resetMinute in timeZone (the server's 19:00 restart).",
                "afkMinutes: no pay after this long without looking around, clicking, building or chatting.",
                "configVersion: the file format; leave it as it is.",
                "After a change: /money reload.");
        // 0 when missing, so an old file is recognised; new files are written with CONFIG_VERSION.
        public int configVersion = 0;
        public boolean enabled = true;
        public long senPerPayout = 1000;
        public int payoutMinutes = 10;
        public long dailyCapSen = 18000;
        public int resetHour = 19;
        public int resetMinute = 0;
        public String timeZone = "Asia/Kuala_Lumpur";
        public double afkMinutes = 5;
        public boolean payInJail = false;
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static Config config = new Config();

    public static Config config() {
        return config;
    }

    public static boolean reload() {
        Path p = FMLPaths.CONFIGDIR.get().resolve("skm4core").resolve("pay.json");
        try {
            if (Files.exists(p)) {
                JsonElement json = JsonParser.parseString(Files.readString(p, StandardCharsets.UTF_8));
                if (json == null || !json.isJsonObject()) throw new IllegalStateException("empty file");
                JsonObject o = json.getAsJsonObject();
                Config c = GSON.fromJson(o, Config.class);
                if (c == null) throw new IllegalStateException("empty file");
                boolean migrated = c.configVersion < CONFIG_VERSION;
                if (migrated) migrate(c, o);
                c.payoutMinutes = Math.max(1, Math.min(c.payoutMinutes, 1440));
                c.senPerPayout = Math.max(0, Math.min(c.senPerPayout, 100_000_000));
                c.dailyCapSen = Math.max(0, c.dailyCapSen);
                c.resetHour = Math.floorMod(c.resetHour, 24);
                c.resetMinute = Math.floorMod(c.resetMinute, 60);
                c.afkMinutes = Math.max(0.5, c.afkMinutes);
                ZoneId.of(c.timeZone);
                config = c;
                if (migrated) {
                    Files.writeString(p, GSON.toJson(c), StandardCharsets.UTF_8);
                    SKM4Core.LOG.info("[SKM4] {} updated to format {}: {} every {} min, cap {}.", p, CONFIG_VERSION,
                            Coins.rm(c.senPerPayout), c.payoutMinutes, Coins.rm(c.dailyCapSen));
                }
            } else {
                config = new Config();
                config.configVersion = CONFIG_VERSION;
                Files.createDirectories(p.getParent());
                Files.writeString(p, GSON.toJson(config), StandardCharsets.UTF_8);
            }
            return true;
        } catch (Exception e) {
            SKM4Core.LOG.error("[SKM4] Could not read {}: {}. Playtime pay uses the built-in settings.", p, e.toString());
            config = new Config();
            return false;
        }
    }

    /**
     * Brings a file from before configVersion 2 (pay per minute) up to date. A file that still has the old defaults
     * (RM0.50 a minute, cap RM200) gets the new defaults; one an admin changed keeps its rate (per minute times payoutMinutes)
     * and its cap. The help text is replaced either way.
     */
    private static void migrate(Config c, JsonObject o) {
        Config fresh = new Config();
        c._help = fresh._help;
        c.configVersion = CONFIG_VERSION;
        boolean hasOldRate = o.has("senPerMinute") && o.get("senPerMinute").isJsonPrimitive();
        if (!hasOldRate && o.has("senPerPayout")) return; // already written in the new shape, only the version was missing
        long perMinute = hasOldRate ? o.get("senPerMinute").getAsLong() : 50;
        long cap = o.has("dailyCapSen") && o.get("dailyCapSen").isJsonPrimitive() ? o.get("dailyCapSen").getAsLong() : 20000;
        // Each value the admin left at its old default takes the new default; a changed one is kept.
        c.payoutMinutes = fresh.payoutMinutes;
        c.senPerPayout = perMinute == 50 ? fresh.senPerPayout : Math.max(0, perMinute) * c.payoutMinutes;
        c.dailyCapSen = cap == 20000 ? fresh.dailyCapSen : cap;
    }

    /** Which pay day it is now: the date on which the current day started at the reset time. */
    public static String today() {
        LocalDateTime now = LocalDateTime.now(ZoneId.of(config.timeZone));
        LocalDate day = now.toLocalDate();
        if (now.getHour() * 60 + now.getMinute() < config.resetHour * 60 + config.resetMinute) day = day.minusDays(1);
        return day.toString();
    }

    // ---- saved per player -------------------------------------------------------------------------

    public static final class Data extends SavedData {
        static final class Entry {
            String day = "";
            long paid, owed;
            /** Full active minutes counted toward the next payout. */
            int minutes;
        }

        final Map<UUID, Entry> players = new HashMap<>();

        static Data get(MinecraftServer server) {
            return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(Data::new, Data::load, null), "skm4core_pay");
        }

        Entry entry(UUID id) {
            Entry e = players.computeIfAbsent(id, k -> new Entry());
            String day = today();
            if (!day.equals(e.day)) {
                e.day = day;
                e.paid = 0;
                e.minutes = 0;
                setDirty();
            }
            return e;
        }

        private static Data load(CompoundTag tag, HolderLookup.Provider provider) {
            Data d = new Data();
            CompoundTag all = tag.getCompound("players");
            for (String k : all.getAllKeys()) {
                CompoundTag t = all.getCompound(k);
                Entry e = new Entry();
                e.day = t.getString("day");
                e.paid = t.getLong("paid");
                e.owed = t.getLong("owed");
                e.minutes = t.getInt("minutes");
                try {
                    d.players.put(UUID.fromString(k), e);
                } catch (IllegalArgumentException ignored) {}
            }
            return d;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
            CompoundTag all = new CompoundTag();
            players.forEach((id, e) -> {
                CompoundTag t = new CompoundTag();
                t.putString("day", e.day);
                t.putLong("paid", e.paid);
                t.putLong("owed", e.owed);
                t.putInt("minutes", e.minutes);
                all.put(id.toString(), t);
            });
            tag.put("players", all);
            return tag;
        }
    }

    // ---- activity ---------------------------------------------------------------------------------

    private static final class Seen {
        float yaw, pitch;
        long lastActive;
        int minuteTicks;
        boolean toldAfk, toldWallet;
    }

    private static final Map<UUID, Seen> SEEN = new HashMap<>();

    private static Seen seen(ServerPlayer p) {
        return SEEN.computeIfAbsent(p.getUUID(), k -> {
            Seen s = new Seen();
            s.yaw = p.getYRot();
            s.pitch = p.getXRot();
            s.lastActive = p.server.getTickCount();
            return s;
        });
    }

    private static void active(net.minecraft.world.entity.player.Player player) {
        if (player instanceof ServerPlayer p && !(p instanceof net.neoforged.neoforge.common.util.FakePlayer)) {
            Seen s = seen(p);
            s.lastActive = p.server.getTickCount();
        }
    }

    @SubscribeEvent public static void onBlock(PlayerInteractEvent.RightClickBlock e) { active(e.getEntity()); }
    @SubscribeEvent public static void onItem(PlayerInteractEvent.RightClickItem e) { active(e.getEntity()); }
    @SubscribeEvent public static void onHit(PlayerInteractEvent.LeftClickBlock e) { active(e.getEntity()); }
    @SubscribeEvent public static void onBreak(BlockEvent.BreakEvent e) { active(e.getPlayer()); }
    @SubscribeEvent public static void onChat(net.neoforged.neoforge.event.ServerChatEvent e) { active(e.getPlayer()); }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        SEEN.remove(e.getEntity().getUUID());
        if (e.getEntity() instanceof ServerPlayer p) seen(p);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        SEEN.remove(e.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onStarted(ServerStartedEvent e) {
        SEEN.clear();
        reload();
    }

    // ---- paying -----------------------------------------------------------------------------------

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post e) {
        MinecraftServer server = e.getServer();
        long now = server.getTickCount();
        if (now % 20 != 0) return;
        Config cfg = config;
        Data data = null;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            Seen s = seen(p);
            // Looking around needs a real person at the mouse; being pushed by water does not count.
            // An open chest, shop or other menu also counts: sorting or trading for a while is not AFK.
            if (p.containerMenu != p.inventoryMenu) s.lastActive = now;
            if (Math.abs(p.getYRot() - s.yaw) > 0.5F || Math.abs(p.getXRot() - s.pitch) > 0.5F) {
                s.lastActive = now;
                s.yaw = p.getYRot();
                s.pitch = p.getXRot();
            }
            if (!cfg.enabled || !Coins.present() || p.isSpectator()) continue;
            boolean afk = now - s.lastActive > cfg.afkMinutes * 1200;
            if (afk) {
                if (!s.toldAfk) {
                    s.toldAfk = true;
                    p.displayClientMessage(Component.literal("Playtime pay paused: you look AFK.").withStyle(ChatFormatting.GRAY), true);
                }
                continue;
            }
            s.toldAfk = false;
            if (!cfg.payInJail && JailManager.isHeld(p)) continue;
            if (++s.minuteTicks < 60) continue;
            s.minuteTicks = 0;
            if (data == null) data = Data.get(server);
            pay(p, s, data, cfg);
        }
    }

    /** Called once per full active minute: counts the minute, pays every payoutMinutes, and pays in anything still owed. */
    private static void pay(ServerPlayer p, Seen s, Data data, Config cfg) {
        Data.Entry e = data.entry(p.getUUID());
        long amount = 0;
        boolean reachedCap = false;
        if (e.paid < cfg.dailyCapSen) {
            e.minutes++;
            data.setDirty();
            if (e.minutes >= cfg.payoutMinutes) {
                e.minutes = 0;
                // The last payout of the day is cut to what is left under the cap.
                amount = Math.min(cfg.senPerPayout, cfg.dailyCapSen - e.paid);
                if (amount > 0) {
                    e.paid += amount;
                    e.owed += amount;
                    reachedCap = e.paid >= cfg.dailyCapSen;
                }
            }
        }
        if (e.owed > 0) {
            long given = e.owed - Coins.give(p, e.owed);
            if (given > 0) {
                e.owed -= given;
                data.setDirty();
                s.toldWallet = false;
                toast(p, PayToast.PAID, given);
            } else if (!s.toldWallet) {
                s.toldWallet = true;
                p.sendSystemMessage(Component.literal("💰 Your playtime pay (").append(Component.literal(Coins.rm(e.owed)))
                        .append(") is waiting. Get a coin wallet and it is paid in at the next minute.").withStyle(ChatFormatting.YELLOW));
            }
        }
        // Once, right after the payout that reached the cap, so the client shows it after the payment popup.
        if (reachedCap) toast(p, PayToast.CAP, 0);
    }

    private static void toast(ServerPlayer p, int kind, long amount) {
        // Only to clients that have SKM4 Core (the channel is optional).
        if (p.connection.hasChannel(PayToast.TYPE)) PacketDistributor.sendToPlayer(p, new PayToast(kind, amount));
    }

    // ---- packet -----------------------------------------------------------------------------------

    /** Server -> client: show a pay popup. kind PAID: amount (sen) was paid in; kind CAP: today's limit is reached. */
    public record PayToast(int kind, long amount) implements CustomPacketPayload {
        public static final int PAID = 0, CAP = 1;
        public static final Type<PayToast> TYPE = new Type<>(SKM4Core.id("pay_toast"));
        public static final StreamCodec<ByteBuf, PayToast> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, PayToast::kind, ByteBufCodecs.VAR_LONG, PayToast::amount, PayToast::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    @EventBusSubscriber(modid = SKM4Core.MODID, bus = EventBusSubscriber.Bus.MOD)
    public static final class Net {
        private Net() {}

        @SubscribeEvent
        public static void register(RegisterPayloadHandlersEvent event) {
            PayloadRegistrar r = event.registrar("1").optional();
            r.playToClient(PayToast.TYPE, PayToast.CODEC, (p, ctx) -> ctx.enqueueWork(() -> dev.skm4.core.money.client.PayToastClient.show(p)));
        }
    }

    // ---- /money -----------------------------------------------------------------------------------

    @SubscribeEvent
    public static void commands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> d = event.getDispatcher();
        d.register(Commands.literal("money")
                .executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    Data.Entry e = Data.get(p.server).entry(p.getUUID());
                    Config cfg = config;
                    String every = cfg.payoutMinutes == 1 ? "every minute" : "for every " + cfg.payoutMinutes + " minutes";
                    String today;
                    if (e.paid >= cfg.dailyCapSen) {
                        today = " Today: " + Coins.rm(e.paid) + " earned, daily limit reached.";
                    } else {
                        int left = Math.max(1, cfg.payoutMinutes - e.minutes);
                        today = " Today: " + Coins.rm(e.paid) + " earned; next payout after " + left + (left == 1 ? " more minute" : " more minutes") + " of play.";
                    }
                    Component msg = Component.literal("💰 Playtime pay: " + Coins.rm(cfg.senPerPayout) + " " + every + " you play, up to "
                            + Coins.rm(cfg.dailyCapSen) + " a day; resets at " + String.format("%d:%02d", cfg.resetHour, cfg.resetMinute) + "." + today);
                    if (e.owed > 0) msg = msg.copy().append(Component.literal(" Waiting for a wallet: ").append(Component.literal(Coins.rm(e.owed))));
                    Component out = msg;
                    c.getSource().sendSuccess(() -> out.copy().withStyle(ChatFormatting.GOLD), false);
                    return 1;
                })
                .then(Commands.literal("reload").requires(s -> s.hasPermission(2)).executes(c -> {
                    boolean ok = reload();
                    c.getSource().sendSuccess(() -> Component.literal(ok ? "pay.json loaded." : "pay.json has an error; built-in settings in use."), true);
                    return ok ? 1 : 0;
                })));
    }
}
