package dev.skm4.core.courier;

import dev.skm4.core.SKM4Core;
import dev.skm4.core.SkmRegistry;
import dev.skm4.core.net.SkmNetwork;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.core.component.DataComponents;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Decides when a player's courier comes by (unsigned issue, safe moment), follows the visit,
 * snoozes when ignored, and records signatures.
 */
@EventBusSubscriber(modid = SKM4Core.MODID)
public final class CourierManager {
    private CourierManager() {}

    static final class State {
        long loginTick;
        int sessionVisits;
        long snoozeUntil;
        long lastHurt = -10000, lastAttack = -10000;
        CourierEntity courier;
        long courierSince;
        long lastReminder, readingSince;
        boolean reading, preview, stoppedForSession, wasUnsafe;
    }

    private static final Map<UUID, State> STATES = new HashMap<>();
    private static NewsletterConfig config = new NewsletterConfig();

    public static NewsletterConfig config() { return config; }

    public static void reload() {
        config = NewsletterConfig.load();
        for (State s : STATES.values()) {
            s.stoppedForSession = false;
            s.sessionVisits = 0;
            s.snoozeUntil = 0;
        }
        SKM4Core.LOG.info("[SKM4] Newsletter '{}' loaded (enabled={}).", config.id, config.enabled);
    }

    public static NewsletterData data(MinecraftServer s) {
        return s.overworld().getDataStorage().computeIfAbsent(NewsletterData.factory(), NewsletterData.NAME);
    }

    private static State state(ServerPlayer p) {
        return STATES.computeIfAbsent(p.getUUID(), k -> {
            State s = new State();
            s.loginTick = p.server.getTickCount();
            return s;
        });
    }

    // ---- events ----------------------------------------------------------------------------------

    @SubscribeEvent
    public static void onStarted(ServerStartedEvent e) {
        STATES.clear();
        reload();
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            State s = new State();
            s.loginTick = p.server.getTickCount();
            STATES.put(p.getUUID(), s);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        State s = STATES.remove(e.getEntity().getUUID());
        if (s != null && s.courier != null) s.courier.discard();
    }

    @SubscribeEvent
    public static void onChangeDim(PlayerEvent.PlayerChangedDimensionEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            State s = STATES.get(p.getUUID());
            if (s != null && s.courier != null) {
                s.courier.discard();
                s.courier = null;
                s.reading = false;
                s.sessionVisits = Math.max(0, s.sessionVisits - 1);
                s.snoozeUntil = p.server.getTickCount() + 200;
            }
        }
    }

    @SubscribeEvent
    public static void onHurt(LivingIncomingDamageEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && !(p instanceof net.neoforged.neoforge.common.util.FakePlayer)) state(p).lastHurt = p.server.getTickCount();
    }

    @SubscribeEvent
    public static void onAttack(AttackEntityEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && !(p instanceof net.neoforged.neoforge.common.util.FakePlayer)) state(p).lastAttack = p.server.getTickCount();
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post e) {
        MinecraftServer server = e.getServer();
        long now = server.getTickCount();
        if (now % 10 != 0 || !config.enabled) return;
        NewsletterData data = data(server);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            State s = state(p);
            if (s.courier != null && s.courier.isRemoved()) {
                s.courier = null;
                s.reading = false;
            }
            boolean signed = data.hasSigned(p.getUUID(), config.id);
            if (s.courier == null && (signed || s.stoppedForSession)) continue;
            if (s.reading) {
                // The client normally answers; if it never does (screen replaced, modified client), give up after 3 minutes.
                if (now - s.readingSince > 3600 && s.courier != null) {
                    s.reading = false;
                    ignored(p, s, now);
                }
                continue;
            }
            boolean safe = isSafe(p, s, now);
            if (s.courier != null) {
                if (!safe) {
                    // Danger: the courier backs off and comes back when it's calm. Not counted as ignored.
                    s.courier.leave(0);
                    s.courier = null;
                    s.sessionVisits = Math.max(0, s.sessionVisits - 1);
                    s.snoozeUntil = now + 200;
                    s.wasUnsafe = true;
                    p.displayClientMessage(Component.translatable("msg.skm4core.courier.danger").withStyle(ChatFormatting.GRAY), true);
                    continue;
                }
                if (now - s.courierSince > config.followSeconds * 20L) {
                    ignored(p, s, now);
                    continue;
                }
                if (s.courier.phase() == CourierEntity.Phase.WAIT && now - s.lastReminder > config.reminderSeconds * 20L) {
                    s.lastReminder = now;
                    s.courier.remind();
                    p.displayClientMessage(Component.literal("✉ ").withStyle(ChatFormatting.GOLD)
                            .append(Component.translatable("msg.skm4core.courier.remind", config.courierName).withStyle(ChatFormatting.YELLOW)), true);
                }
                continue;
            }
            if (signed || s.stoppedForSession) continue;
            if (now < s.loginTick + config.loginDelaySeconds * 20L || now < s.snoozeUntil) continue;
            if (!safe || p.containerMenu != p.inventoryMenu) {
                s.wasUnsafe = !safe;
                continue;
            }
            spawn(p, s, data, now);
        }
    }

    private static void ignored(ServerPlayer p, State s, long now) {
        s.courier.leave(2);
        s.courier = null;
        s.snoozeUntil = now + config.snoozeMinutes * 1200L;
        if (s.sessionVisits >= config.maxVisitsPerSession) {
            s.stoppedForSession = true;
            p.sendSystemMessage(Component.literal("✉ ").withStyle(ChatFormatting.GOLD)
                    .append(Component.translatable("msg.skm4core.courier.gave_up", config.courierName).withStyle(ChatFormatting.GRAY)));
        } else {
            p.sendSystemMessage(Component.literal("✉ ").withStyle(ChatFormatting.GOLD)
                    .append(Component.translatable("msg.skm4core.courier.later", config.courierName, config.snoozeMinutes).withStyle(ChatFormatting.GRAY)));
        }
    }

    static boolean isSafe(ServerPlayer p, State s, long now) {
        if (p.isSpectator() || p.isSleeping() || p.isFallFlying() || p.isInLava() || p.isOnFire()
                || p.isUnderWater() || p.isDeadOrDying()) return false;
        if (p.getHealth() < p.getMaxHealth() * 0.4F) return false;
        if (now - s.lastHurt < 300 || now - s.lastAttack < 200) return false;
        if (!p.onGround() && !p.getAbilities().flying && !p.isPassenger() && !p.isInWater()) return false;
        ServerLevel level = p.serverLevel();
        boolean threat = !level.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(12, 6, 12),
                m -> m.isAlive() && m instanceof Enemy && (m.getTarget() == p || m.distanceToSqr(p) < 49)).isEmpty();
        if (threat) return false;
        return level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(48),
                le -> le.isAlive() && le.getType().is(Tags.EntityTypes.BOSSES)).isEmpty();
    }

    public static boolean spawn(ServerPlayer p, State s, NewsletterData data, long now) {
        ServerLevel level = p.serverLevel();
        CourierEntity c = SkmRegistry.COURIER.get().create(level);
        if (c == null) return false;
        c.setup(p);
        level.addFreshEntity(c);
        s.courier = c;
        s.courierSince = now;
        s.lastReminder = now;
        s.sessionVisits++;
        data.visits.merge(p.getUUID(), 1, Integer::sum);
        data.setDirty();
        p.displayClientMessage(Component.literal("✉ ").withStyle(ChatFormatting.GOLD)
                .append(Component.translatable("msg.skm4core.courier.incoming", config.courierName).withStyle(ChatFormatting.YELLOW)), true);
        return true;
    }

    /** Admin: send a courier now, ignoring cooldowns (still needs the player to be safe). */
    public static boolean sendNow(ServerPlayer p) {
        State s = state(p);
        if (s.courier != null) return false;
        s.stoppedForSession = false;
        s.snoozeUntil = 0;
        s.lastHurt = -10000;
        s.lastAttack = -10000;
        return spawn(p, s, data(p.server), p.server.getTickCount());
    }

    // ---- interaction ------------------------------------------------------------------------------

    public static void onInteract(ServerPlayer p, CourierEntity courier) {
        State s = state(p);
        if (s.courier != courier) s.courier = courier;
        s.reading = true;
        s.readingSince = p.server.getTickCount();
        s.preview = false;
        courier.setPhase(CourierEntity.Phase.READING);
        open(p, courier.getId(), false, s);
    }

    public static void preview(ServerPlayer p) {
        State s = state(p);
        s.preview = true;
        open(p, -1, true, s);
    }

    private static void open(ServerPlayer p, int courierId, boolean preview, State s) {
        NewsletterData data = data(p.server);
        List<String> dialogue = Dialogue.build(p, config, data, s.sessionVisits, preview);
        if (dialogue.size() > 60) dialogue = new java.util.ArrayList<>(dialogue.subList(dialogue.size() - 60, dialogue.size()));
        String json = NewsletterConfig.GSON.toJson(config);
        if (json.length() > 250_000) {
            SKM4Core.LOG.error("[SKM4] newsletter.json is too large to send ({} chars); shorten it.", json.length());
            s.reading = false;
            return;
        }
        PacketDistributor.sendToPlayer(p, new SkmNetwork.OpenNewsletter(json, dialogue,
                p.getGameProfile().getName(), courierId, preview, s.sessionVisits));
    }

    public static void onAction(ServerPlayer p, SkmNetwork.NewsletterAction action) {
        State s = state(p);
        long now = p.server.getTickCount();
        switch (action.action()) {
            case "sign" -> {
                if (!s.reading && !s.preview) return; // only accepted while the newsletter is actually open
                s.reading = false;
                if (s.preview) {
                    s.preview = false;
                    p.displayClientMessage(Component.translatable("msg.skm4core.courier.preview_signed").withStyle(ChatFormatting.GRAY), true);
                    return;
                }
                if (!config.id.equals(action.newsletterId())) return;
                NewsletterData data = data(p.server);
                if (data.hasSigned(p.getUUID(), config.id)) return;
                data.signed.put(p.getUUID(), new NewsletterData.Signature(config.id, p.getGameProfile().getName(), System.currentTimeMillis()));
                data.setDirty();
                if (s.courier != null) s.courier.leave(1);
                s.courier = null;
                p.sendSystemMessage(Component.literal("✔ ").withStyle(ChatFormatting.GREEN)
                        .append(Component.translatable("msg.skm4core.courier.signed", config.title, config.courierName).withStyle(ChatFormatting.GREEN)));
                if (config.keepsakeBook) giveKeepsake(p);
                SKM4Core.LOG.info("[SKM4] {} signed newsletter {}", p.getGameProfile().getName(), config.id);
            }
            case "later" -> {
                s.reading = false;
                if (s.preview) {
                    s.preview = false;
                    return;
                }
                if (s.courier != null) {
                    s.courier.setPhase(CourierEntity.Phase.WAIT);
                    ignored(p, s, now);
                }
            }
            default -> {}
        }
    }

    private static void giveKeepsake(ServerPlayer p) {
        LetterLanguage bm = LetterLanguage.BM;
        String date = new SimpleDateFormat("d MMM yyyy", bm.locale).format(new Date());
        List<Filterable<Component>> pages = new ArrayList<>();
        StringBuilder cover = new StringBuilder();
        cover.append("§l").append(fill(config.title, p)).append("§r\n§7").append(fill(config.issue, p))
                .append("\n").append(fill(config.date, p)).append("§r\n\n").append("Salinan simpanan untuk §o")
                .append(p.getGameProfile().getName()).append("§r.");
        pages.add(Filterable.passThrough(Component.literal(cover.toString())));
        for (NewsletterConfig.Section sec : config.sections) {
            StringBuilder page = new StringBuilder("§l" + fill(sec.heading, p) + "§r\n\n");
            for (String line : sec.lines) {
                String l = fill(line, p);
                if (page.length() + l.length() > 240) {
                    pages.add(Filterable.passThrough(Component.literal(page.toString())));
                    page = new StringBuilder();
                }
                page.append(l).append("\n\n");
            }
            pages.add(Filterable.passThrough(Component.literal(page.toString().trim())));
        }
        StringBuilder rules = new StringBuilder();
        List<String> all = new ArrayList<>();
        for (int i = 0; i < config.rules.size(); i++) all.add("§4" + (i + 1) + ".§r " + config.rules.get(i) + "\n");
        if (config.rulesNote != null && !config.rulesNote.isBlank()) all.add(config.rulesNote);
        all.addAll(config.terms);
        for (String t : all) {
            String l = fill(t, p);
            if (rules.length() + l.length() > 190) {
                pages.add(Filterable.passThrough(Component.literal(rules.toString())));
                rules = new StringBuilder();
            }
            rules.append(l).append("\n");
        }
        if (!rules.isEmpty()) pages.add(Filterable.passThrough(Component.literal(rules.toString())));
        pages.add(Filterable.passThrough(Component.literal("§l" + bm.consent + "§r\n\n" + fill(config.signPrompt, p)
                + "\n\n§1§o" + p.getGameProfile().getName() + "§r\n§7" + date)));
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        String title = fill(config.title, p).replaceAll("§.", "");
        if (title.length() > 32) title = title.substring(0, 32);
        book.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(Filterable.passThrough(title), config.courierName, 0, pages, true));
        if (!p.getInventory().add(book)) p.drop(book, false);
    }

    /** Applies &-colour codes and placeholders. */
    public static String fill(String text, ServerPlayer p) {
        if (text == null) return "";
        String out = text.replace("{player}", p.getGameProfile().getName())
                .replace("{server}", config.serverName)
                .replace("{courier}", config.courierName)
                .replace("{online}", String.valueOf(p.server.getPlayerCount()));
        return out.replaceAll("&([0-9a-fk-orA-FK-OR])", "§$1");
    }

    // ---- admin helpers ---------------------------------------------------------------------------

    /**
     * For announcements: every online player who has not signed the current issue gets Pak Suharto right away, skipping
     * the login wait and any snooze. Players who are not safe this moment get him as soon as they are. Returns how many
     * he is walking to now.
     */
    public static int deliverToAll(MinecraftServer server) {
        NewsletterData data = data(server);
        int now = 0;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (data.hasSigned(p.getUUID(), config.id)) continue;
            State s = state(p);
            s.loginTick = -1_000_000;
            s.stoppedForSession = false;
            s.sessionVisits = 0;
            s.snoozeUntil = 0;
            if (s.courier == null && isSafe(p, s, server.getTickCount()) && sendNow(p)) now++;
        }
        return now;
    }

    public static void reset(ServerPlayer p) {
        NewsletterData data = data(p.server);
        data.signed.remove(p.getUUID());
        data.setDirty();
        State s = state(p);
        s.stoppedForSession = false;
        s.sessionVisits = 0;
        s.snoozeUntil = 0;
    }

    public static void resetAll(MinecraftServer server) {
        NewsletterData data = data(server);
        data.signed.clear();
        data.setDirty();
        for (State s : STATES.values()) {
            s.stoppedForSession = false;
            s.sessionVisits = 0;
            s.snoozeUntil = 0;
        }
    }
}
