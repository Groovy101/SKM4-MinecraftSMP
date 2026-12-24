package dev.skm4.core.jail;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.skm4.core.SKM4Core;
import dev.skm4.core.guard.GuardConfig;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/** /bail for prisoners, and /guard jail set | remove | put | release | list for operators. */
@EventBusSubscriber(modid = SKM4Core.MODID)
public final class JailCommands {
    private JailCommands() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("bail")
                .executes(c -> {
                    if (JailManager.openWindow(c.getSource().getPlayerOrException())) return 1;
                    c.getSource().sendFailure(Component.translatable("message.skm4core.jail.free"));
                    return 0;
                })
                .then(Commands.literal("pay").executes(c -> JailManager.payBail(c.getSource().getPlayerOrException()) ? 1 : 0)));
        event.getDispatcher().register(Commands.literal("guard").requires(s -> s.hasPermission(2)).then(jail()));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> jail() {
        return Commands.literal("jail")
                .then(Commands.literal("set").executes(c -> {
                    ServerPlayer admin = c.getSource().getPlayerOrException();
                    JailData data = JailData.get(c.getSource().getServer());
                    data.cell = JailData.Spot.of(admin);
                    data.setDirty();
                    int r = (int) Math.round(GuardConfig.get().cellBlocks);
                    say(c.getSource(), "Cell set here. Prisoners can't get more than " + r + " blocks away from this spot (cellBlocks in guard.json).");
                    return 1;
                }))
                .then(Commands.literal("remove").executes(c -> {
                    JailData data = JailData.get(c.getSource().getServer());
                    for (UUID id : new ArrayList<>(data.prisoners.keySet())) JailManager.release(c.getSource().getServer(), id);
                    data.cell = null;
                    data.setDirty();
                    say(c.getSource(), "Cell removed and everyone released. Without a cell the guard only warns players who fight.");
                    return 1;
                }))
                .then(Commands.literal("put").then(Commands.argument("player", EntityArgument.player())
                        .executes(c -> put(c.getSource(), EntityArgument.getPlayer(c, "player"), GuardConfig.get().jailMinutes))
                        .then(Commands.argument("minutes", DoubleArgumentType.doubleArg(0.1, 1440))
                                .executes(c -> put(c.getSource(), EntityArgument.getPlayer(c, "player"), DoubleArgumentType.getDouble(c, "minutes"))))))
                .then(Commands.literal("release").then(Commands.argument("name", StringArgumentType.word())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(JailData.get(c.getSource().getServer()).prisoners.values().stream().map(p -> p.name), b))
                        .executes(c -> {
                            String name = StringArgumentType.getString(c, "name");
                            UUID id = JailData.get(c.getSource().getServer()).prisoners.entrySet().stream()
                                    .filter(e -> e.getValue().name.equalsIgnoreCase(name)).map(Map.Entry::getKey).findFirst().orElse(null);
                            if (id == null || !JailManager.release(c.getSource().getServer(), id)) {
                                c.getSource().sendFailure(Component.literal(name + " is not in jail."));
                                return 0;
                            }
                            say(c.getSource(), "Released " + name + ".");
                            return 1;
                        })))
                .then(Commands.literal("list").executes(c -> {
                    var prisoners = JailData.get(c.getSource().getServer()).prisoners.values();
                    String names = prisoners.stream().map(p -> p.name + " " + JailManager.clock(p.ticks)
                            + (p.victim == null ? "" : " (attacked " + p.victimName + ")")).collect(Collectors.joining(", "));
                    c.getSource().sendSuccess(() -> Component.literal(prisoners.isEmpty() ? "The cell is empty." : "In the cell: " + names), false);
                    return prisoners.size();
                }));
    }

    private static int put(CommandSourceStack source, ServerPlayer player, double minutes) {
        if (JailData.get(source.getServer()).cell == null) {
            source.sendFailure(Component.literal("There is no cell yet. Stand in it and use /guard jail set."));
            return 0;
        }
        if (JailManager.isHeld(player)) {
            source.sendFailure(Component.literal(player.getGameProfile().getName() + " is already held."));
            return 0;
        }
        // No bail: an admin had a reason.
        JailManager.lockUp(player, minutes, 0, JailData.Spot.of(player), null, "");
        say(source, player.getGameProfile().getName() + " is in jail for " + minutes + " minutes.");
        return 1;
    }

    private static void say(CommandSourceStack source, String text) {
        source.sendSuccess(() -> Component.literal(text), true);
    }
}
