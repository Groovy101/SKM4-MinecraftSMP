package dev.skm4.fair.server;

import com.mojang.brigadier.arguments.StringArgumentType;
import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** /fairplay opens the page; on the console it prints the same. /fairplay me is for everybody. */
final class FairCommands {
    private FairCommands() {
    }

    static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("fairplay")
            .executes(c -> c.getSource().hasPermission(2) ? list(c.getSource()) : me(c.getSource()))
            .then(Commands.literal("me").executes(c -> me(c.getSource())))
            .then(Commands.literal("show").requires(s -> s.hasPermission(2))
                .then(Commands.argument("player", StringArgumentType.greedyString())
                    .suggests((c, b) -> SharedSuggestionProvider.suggest(Flags.all().values().stream().map(p -> p.name), b))
                    .executes(c -> show(c.getSource(), StringArgumentType.getString(c, "player")))))
            .then(Commands.literal("check").requires(s -> s.hasPermission(2))
                .then(Commands.argument("player", StringArgumentType.greedyString())
                    .suggests((c, b) -> SharedSuggestionProvider.suggest(c.getSource().getOnlinePlayerNames(), b))
                    .executes(c -> check(c.getSource(), StringArgumentType.getString(c, "player")))))
            .then(Commands.literal("reload").requires(s -> s.hasPermission(3)).executes(c -> {
                FairConfig.load();
                Approved.start();
                say(c.getSource(), "Settings read again. The pack's mod list is being read.", ChatFormatting.GRAY);
                return 1;
            })));
    }

    private static int list(CommandSourceStack s) {
        if (none(s) || s.getEntity() instanceof ServerPlayer sp && FairAdmin.open(sp, "")) {
            return 1;
        }
        int n = 0;
        for (Flags.Person p : Flags.all().values()) {
            for (Flags.Flag f : p.flags) {
                if (f.open()) {
                    say(s, (f.level == Flags.RED ? "[x-ray] " : "[look] ") + p.name + ": " + f.title, f.level == Flags.RED ? ChatFormatting.RED : ChatFormatting.YELLOW);
                    n++;
                }
            }
        }
        if (n == 0) {
            say(s, "Nobody is flagged.", ChatFormatting.GRAY);
        }
        return n;
    }

    private static int show(CommandSourceStack s, String name) {
        if (none(s) || s.getEntity() instanceof ServerPlayer sp && FairAdmin.open(sp, name)) {
            return 1;
        }
        List<Flags.Person> all = FairAdmin.named(name).stream().map(Flags.all()::get).toList();
        if (all.isEmpty()) {
            say(s, name + " was never checked.", ChatFormatting.GRAY);
        }
        all.forEach(p -> print(s, p));
        return all.size();
    }

    private static int me(CommandSourceStack s) {
        if (none(s) || !(s.getEntity() instanceof ServerPlayer sp)) {
            return 0;
        }
        // Not what was found: a cheater would try until it says nothing.
        Flags.Person p = Flags.all().get(sp.getUUID());
        say(s, p == null || p.checked == 0 ? "Your game wasn't checked yet." : "Your game was checked " + FairAdmin.ago(p.checked) + ".", ChatFormatting.WHITE);
        say(s, "This server looks for x-ray. Your game sends the names and fingerprints of its mods, packs and shaders, a few settings that matter "
            + "for x-ray, and how it draws blocks. You can read all of it in logs/skm4fair-report.json in your game folder. "
            + "The server also counts how buried ore is found. Questions? Ask an admin.", ChatFormatting.GRAY);
        return 1;
    }

    private static int check(CommandSourceStack s, String name) {
        ServerPlayer sp = s.getServer().getPlayerList().getPlayerByName(name);
        if (none(s) || sp == null || !FairServer.check(sp)) {
            say(s, name + " isn't online, or hasn't logged in yet.", ChatFormatting.RED);
            return 0;
        }
        say(s, "Asked " + name + "'s game to check itself.", ChatFormatting.GRAY);
        return 1;
    }

    private static void print(CommandSourceStack s, Flags.Person p) {
        UUID id = Flags.all().entrySet().stream().filter(e -> e.getValue() == p).findFirst().orElseThrow().getKey();
        say(s, p.name + ": " + FairAdmin.status(p, id, s.getServer().getPlayerList().getPlayer(id) != null, p.level()), ChatFormatting.WHITE);
        for (Flags.Flag f : p.flags) {
            say(s, (f.open() ? "- " : "- (fine, says " + f.dismissedBy + ") ") + f.title + ". " + f.detail + (f.active ? "" : " Not there at the last check."), !f.open() ? ChatFormatting.GRAY : f.level == Flags.RED ? ChatFormatting.RED : ChatFormatting.YELLOW);
        }
        if (!p.extras.isEmpty()) {
            say(s, "Also in use: " + String.join(", ", p.extras), ChatFormatting.GRAY);
        }
        String m = Mining.summary(p.mining);
        if (!m.isEmpty()) {
            say(s, m, ChatFormatting.GRAY);
        }
    }

    /** Single player has nobody to check. */
    private static boolean none(CommandSourceStack s) {
        if (FairServer.server() != null) {
            return false;
        }
        say(s, "The fair play check only runs on the server.", ChatFormatting.GRAY);
        return true;
    }

    private static void say(CommandSourceStack s, String text, ChatFormatting colour) {
        s.sendSystemMessage(Component.literal(text).withStyle(colour));
    }
}
