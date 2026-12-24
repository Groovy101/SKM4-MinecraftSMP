package dev.skm4.core.legendary;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import dev.skm4.core.SKM4Core;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.Map;

/**
 * /legendary give|list|winners|reload|claim and /legendary event list|start|stop|status.
 * Everything except claim needs permission level 2 (operator).
 */
@EventBusSubscriber(modid = SKM4Core.MODID)
public final class LegendaryCommands {
    private LegendaryCommands() {}

    private static final SuggestionProvider<CommandSourceStack> WEAPONS = (ctx, b) ->
            SharedSuggestionProvider.suggest(Arrays.stream(Legend.values()).map(l -> l.key), b);
    private static final SuggestionProvider<CommandSourceStack> EVENTS = (ctx, b) ->
            SharedSuggestionProvider.suggest(LegendaryManager.config().events.stream().map(e -> e.id), b);

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> d = event.getDispatcher();
        d.register(Commands.literal("legendary")
                .then(Commands.literal("claim").executes(LegendaryCommands::claim))
                .then(Commands.literal("give").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("weapon", StringArgumentType.word()).suggests(WEAPONS)
                                        .executes(c -> give(c, "Granted by an admin"))
                                        .then(Commands.argument("reason", StringArgumentType.greedyString())
                                                .executes(c -> give(c, StringArgumentType.getString(c, "reason")))))))
                .then(Commands.literal("list").requires(s -> s.hasPermission(2)).executes(LegendaryCommands::list))
                .then(Commands.literal("winners").requires(s -> s.hasPermission(2)).executes(LegendaryCommands::winners))
                .then(Commands.literal("reload").requires(s -> s.hasPermission(2)).executes(c -> {
                    LegendaryManager.reload();
                    c.getSource().sendSuccess(() -> Component.literal("Reloaded " + LegendaryManager.config().events.size()
                            + " event(s) from config/skm4core/legendary_events.json"), true);
                    return 1;
                }))
                .then(Commands.literal("event").requires(s -> s.hasPermission(2))
                        .then(Commands.literal("list").executes(LegendaryCommands::eventList))
                        .then(Commands.literal("status").executes(LegendaryCommands::eventStatus))
                        .then(Commands.literal("start")
                                .then(Commands.argument("id", StringArgumentType.word()).suggests(EVENTS)
                                        .executes(c -> start(c, -1))
                                        .then(Commands.argument("hours", DoubleArgumentType.doubleArg(0.05, 24 * 60))
                                                .executes(c -> start(c, DoubleArgumentType.getDouble(c, "hours"))))))
                        .then(Commands.literal("stop")
                                .then(Commands.argument("id", StringArgumentType.word()).suggests(EVENTS)
                                        .executes(LegendaryCommands::stop)))));
    }

    private static int claim(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        int n = LegendaryManager.claim(p);
        c.getSource().sendSuccess(() -> Component.literal(n > 0 ? "Claimed " + n + " prize(s)." : "Nothing to claim (or no free slot).")
                .withStyle(n > 0 ? ChatFormatting.GREEN : ChatFormatting.GRAY), false);
        return n;
    }

    private static int give(CommandContext<CommandSourceStack> c, String reason) throws CommandSyntaxException {
        ServerPlayer target = EntityArgument.getPlayer(c, "player");
        Legend legend = Legend.byKey(StringArgumentType.getString(c, "weapon"));
        if (legend == null) {
            c.getSource().sendFailure(Component.literal("Unknown weapon. Use one of: " + String.join(", ",
                    Arrays.stream(Legend.values()).map(l -> l.key).toList())));
            return 0;
        }
        ItemStack given = LegendaryManager.grant(target, new ItemStack(LegendaryManager.legendItem(legend)), reason);
        LegendInfo info = given.get(dev.skm4.core.SkmRegistry.LEGEND_INFO.get());
        c.getSource().sendSuccess(() -> Component.literal("Gave ").append(given.getHoverName())
                .append(" #" + (info != null ? String.format("%03d", info.serial()) : "?") + " to " + target.getGameProfile().getName()), true);
        return 1;
    }

    private static int list(CommandContext<CommandSourceStack> c) {
        CommandSourceStack s = c.getSource();
        s.sendSuccess(() -> Component.literal("Legendary weapons (admin / event only):").withStyle(ChatFormatting.GOLD), false);
        for (Legend l : Legend.values()) {
            s.sendSuccess(() -> Component.literal(" - ").append(new ItemStack(LegendaryManager.legendItem(l)).getHoverName())
                    .append(Component.literal("  skm4core:" + l.key + "  " + l.damage + " dmg, " + l.speed + " speed, ability "
                            + (l.cooldownTicks / 20) + "s").withStyle(ChatFormatting.GRAY)), false);
        }
        return 1;
    }

    private static int winners(CommandContext<CommandSourceStack> c) {
        var data = LegendaryManager.data(c.getSource().getServer());
        if (data.winners.isEmpty()) {
            c.getSource().sendSuccess(() -> Component.literal("No event prizes awarded yet."), false);
            return 0;
        }
        SimpleDateFormat f = new SimpleDateFormat("d MMM yyyy HH:mm");
        for (LegendaryData.Winner w : data.winners) {
            c.getSource().sendSuccess(() -> Component.literal(f.format(new Date(w.time())) + "  " + w.player() + "  "
                    + w.reward() + " #" + String.format("%03d", w.serial()) + "  (" + w.event() + ")"), false);
        }
        return data.winners.size();
    }

    private static int eventList(CommandContext<CommandSourceStack> c) {
        var data = LegendaryManager.data(c.getSource().getServer());
        for (EventConfig.EventDef def : LegendaryManager.config().events) {
            boolean on = data.active.containsKey(def.id);
            String sched = def.schedule != null ? "  weekly " + def.schedule.day + " " + String.format("%02d:%02d", def.schedule.hour, def.schedule.minute) : "";
            c.getSource().sendSuccess(() -> Component.literal((on ? "[RUNNING] " : "") + def.id + " - " + def.name)
                    .withStyle(on ? ChatFormatting.GREEN : ChatFormatting.YELLOW)
                    .append(Component.literal("  reward " + def.reward + ", chance " + def.chance + ", max " + def.maxDrops + sched)
                            .withStyle(ChatFormatting.GRAY)), false);
        }
        return LegendaryManager.config().events.size();
    }

    private static int eventStatus(CommandContext<CommandSourceStack> c) {
        var data = LegendaryManager.data(c.getSource().getServer());
        if (data.active.isEmpty()) {
            c.getSource().sendSuccess(() -> Component.literal("No event is running. Nothing legendary can drop right now."), false);
            return 0;
        }
        for (Map.Entry<String, LegendaryData.Active> e : data.active.entrySet()) {
            EventConfig.EventDef def = LegendaryManager.find(e.getKey());
            long left = e.getValue().end - System.currentTimeMillis();
            c.getSource().sendSuccess(() -> Component.literal(e.getKey() + ": " + e.getValue().drops + "/" + (def != null ? def.maxDrops : "?")
                    + " dropped, " + LegendaryManager.formatDuration(Math.max(0, left)) + " left"), false);
        }
        return data.active.size();
    }

    private static int start(CommandContext<CommandSourceStack> c, double hours) {
        String id = StringArgumentType.getString(c, "id");
        EventConfig.EventDef def = LegendaryManager.find(id);
        if (def == null) {
            c.getSource().sendFailure(Component.literal("No event '" + id + "' in config/skm4core/legendary_events.json"));
            return 0;
        }
        MinecraftServer server = c.getSource().getServer();
        if (!LegendaryManager.start(server, def, hours > 0 ? hours : def.durationHours)) {
            c.getSource().sendFailure(Component.literal(def.name + " is already running. Stop it first to restart it."));
            return 0;
        }
        c.getSource().sendSuccess(() -> Component.literal("Started " + def.name), true);
        return 1;
    }

    private static int stop(CommandContext<CommandSourceStack> c) {
        String id = StringArgumentType.getString(c, "id");
        boolean ok = LegendaryManager.stop(c.getSource().getServer(), id, false);
        if (!ok) c.getSource().sendFailure(Component.literal("'" + id + "' is not running."));
        return ok ? 1 : 0;
    }
}
