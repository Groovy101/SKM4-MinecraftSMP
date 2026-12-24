package dev.skm4.core.courier;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.skm4.core.SKM4Core;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.Collection;

/** /newsletter reload | preview | send <players> | status | reset <players> | resetall. Operators only. */
@EventBusSubscriber(modid = SKM4Core.MODID)
public final class NewsletterCommands {
    private NewsletterCommands() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> d = event.getDispatcher();
        d.register(Commands.literal("newsletter").requires(s -> s.hasPermission(2))
                .then(Commands.literal("reload").executes(c -> {
                    CourierManager.reload();
                    NewsletterConfig cfg = CourierManager.config();
                    c.getSource().sendSuccess(() -> Component.literal("Newsletter '" + cfg.id + "' loaded"
                            + (cfg.enabled ? "." : " but disabled (check the file).")), true);
                    return 1;
                }))
                .then(Commands.literal("preview").executes(c -> {
                    CourierManager.preview(c.getSource().getPlayerOrException());
                    return 1;
                }))
                .then(Commands.literal("send").then(Commands.argument("players", EntityArgument.players()).executes(c -> {
                    Collection<ServerPlayer> ps = EntityArgument.getPlayers(c, "players");
                    int n = 0;
                    for (ServerPlayer p : ps) if (CourierManager.sendNow(p)) n++;
                    int sent = n;
                    int skipped = ps.size() - sent;
                    c.getSource().sendSuccess(() -> Component.literal("Courier sent to " + sent + " player(s)"
                            + (skipped > 0 ? "; " + skipped + " already had one on the way." : ".")), true);
                    return sent;
                })))
                .then(Commands.literal("status").executes(c -> {
                    var data = CourierManager.data(c.getSource().getServer());
                    String id = CourierManager.config().id;
                    long signed = data.signed.values().stream().filter(s -> s.issue().equals(id)).count();
                    StringBuilder unsigned = new StringBuilder();
                    for (ServerPlayer p : c.getSource().getServer().getPlayerList().getPlayers()) {
                        if (!data.hasSigned(p.getUUID(), id)) unsigned.append(p.getGameProfile().getName()).append(' ');
                    }
                    c.getSource().sendSuccess(() -> Component.literal("Issue '" + id + "': " + signed + " signature(s). Online and not signed: "
                            + (unsigned.isEmpty() ? "nobody" : unsigned.toString().trim())), false);
                    return (int) signed;
                }))
                .then(Commands.literal("reset").then(Commands.argument("players", EntityArgument.players()).executes(c -> {
                    for (ServerPlayer p : EntityArgument.getPlayers(c, "players")) CourierManager.reset(p);
                    c.getSource().sendSuccess(() -> Component.literal("Signature cleared; the courier will visit again."), true);
                    return 1;
                })))
                .then(Commands.literal("resetall").executes(c -> {
                    CourierManager.resetAll(c.getSource().getServer());
                    c.getSource().sendSuccess(() -> Component.literal("All signatures cleared."), true);
                    return 1;
                })));
    }

    @SuppressWarnings("unused")
    private static ServerPlayer self(CommandSourceStack s) throws CommandSyntaxException {
        return s.getPlayerOrException();
    }
}
