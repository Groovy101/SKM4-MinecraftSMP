package dev.skm4.portal;

import com.mojang.brigadier.arguments.StringArgumentType;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.DimensionArgument;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** /portalscene, for operators. */
final class PortalCommand {
    private static final String SHORT = "_short";

    private PortalCommand() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> e.getDispatcher().register(Commands.literal("portalscene").requires(s -> s.hasPermission(2))
                .executes(c -> status(c.getSource()))
                .then(Commands.literal("play").executes(c -> play(c.getSource(), c.getSource().getPlayerOrException(), null))
                        .then(Commands.argument("scene", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(Arrays.stream(Theme.values()).flatMap(t -> java.util.stream.Stream.of(name(t), name(t) + SHORT)), b))
                                .executes(c -> play(c.getSource(), c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "scene")))
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(c -> play(c.getSource(), EntityArgument.getPlayer(c, "player"), StringArgumentType.getString(c, "scene"))))))
                .then(Commands.literal("seen").then(Commands.argument("player", EntityArgument.player()).executes(c -> {
                    ServerPlayer p = EntityArgument.getPlayer(c, "player");
                    List<String> l = Arrivals.seen(p);
                    say(c.getSource(), p.getGameProfile().getName() + (l.isEmpty() ? " has not seen a scene yet." : " has seen: " + String.join(", ", l)));
                    return l.size();
                })))
                .then(Commands.literal("reset").then(Commands.argument("player", EntityArgument.player())
                        .executes(c -> reset(c.getSource(), EntityArgument.getPlayer(c, "player"), null))
                        .then(Commands.argument("dimension", DimensionArgument.dimension())
                                .executes(c -> reset(c.getSource(), EntityArgument.getPlayer(c, "player"), DimensionArgument.getDimension(c, "dimension").dimension().location())))))
                .then(Commands.literal("on").executes(c -> { PortalConfig.enabled(true); return status(c.getSource()); }))
                .then(Commands.literal("off").executes(c -> { PortalConfig.enabled(false); return status(c.getSource()); }))
                .then(Commands.literal("short").then(Commands.argument("on", com.mojang.brigadier.arguments.BoolArgumentType.bool()).executes(c -> { PortalConfig.again(com.mojang.brigadier.arguments.BoolArgumentType.getBool(c, "on")); return status(c.getSource()); })))
                .then(Commands.literal("leaveout").then(Commands.argument("dimension", DimensionArgument.dimension())
                        .executes(c -> { PortalConfig.leaveOut(DimensionArgument.getDimension(c, "dimension").dimension().location(), true); return status(c.getSource()); })))
                .then(Commands.literal("allow").then(Commands.argument("dimension", DimensionArgument.dimension())
                        .executes(c -> { PortalConfig.leaveOut(DimensionArgument.getDimension(c, "dimension").dimension().location(), false); return status(c.getSource()); })))));
    }

    private static String name(Theme t) { return t.name().toLowerCase(Locale.ROOT); }

    private static void say(CommandSourceStack s, String text) { s.sendSuccess(() -> Component.literal(text), false); }

    private static int status(CommandSourceStack s) {
        List<String> out = PortalConfig.leftOut();
        say(s, "Portal scenes are " + (PortalConfig.enabled() ? "on" : "off") + (out.isEmpty() ? "." : ", but not in " + String.join(", ", out) + ".") + (PortalConfig.again() ? " Later journeys: a short scene." : " Later journeys: none."));
        return PortalConfig.enabled() ? 1 : 0;
    }

    private static int reset(CommandSourceStack s, ServerPlayer p, ResourceLocation dimension) {
        Arrivals.reset(p, dimension);
        say(s, p.getGameProfile().getName() + " will see " + (dimension == null ? "all long portal scenes" : "the long scene of " + dimension) + " again on the next journey.");
        return 1;
    }

    /** Plays a scene where the player stands, at the portal next to them if there is one. Nothing is remembered. */
    private static int play(CommandSourceStack s, ServerPlayer p, String scene) {
        Theme theme = null;
        boolean brief = scene != null && scene.endsWith(SHORT);
        if (brief) scene = scene.substring(0, scene.length() - SHORT.length());
        if (scene != null) {
            for (Theme t : Theme.values()) if (name(t).equals(scene)) theme = t;
            if (theme == null) { s.sendFailure(Component.literal("No such scene. There is: " + String.join(", ", Arrays.stream(Theme.values()).map(PortalCommand::name).toList()))); return 0; }
        }
        if (!PortalNet.reaches(p)) { s.sendFailure(Component.literal(p.getGameProfile().getName() + " plays without this mod.")); return 0; }
        if (!Site.fits(p)) { s.sendFailure(Component.literal("Not while riding, flying, sleeping or watching.")); return 0; }
        if (theme == null) { var b = Site.near(p.serverLevel(), p.position(), Theme.OTHER); theme = Theme.of(p.level().dimension(), b == null ? null : p.serverLevel().getBlockState(b).getBlock()); }
        Site site = theme.falls() ? Site.above(p.serverLevel(), p.position(), p.getYRot()) : Site.find(p.serverLevel(), p.position(), theme, List.of());
        if (site == null && !theme.falls()) site = Site.made_up(p.serverLevel(), p.position(), p.getYRot(), theme);
        if (site == null) { s.sendFailure(Component.literal("The ceiling is too low here.")); return 0; }
        Arrivals.begin(p, theme, site, true, brief);
        return 1;
    }
}
