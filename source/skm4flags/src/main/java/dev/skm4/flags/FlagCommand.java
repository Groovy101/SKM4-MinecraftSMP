package dev.skm4.flags;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.text.SimpleDateFormat;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Predicate;

/** /flags for operators: who hung what where, and taking it away. */
final class FlagCommand {
    private FlagCommand() {}
    private static final int PAGE = 10;

    static void register(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("flags").requires(s -> s.hasPermission(2))
                .then(Commands.literal("near").executes(c -> near(c.getSource(), 16)).then(Commands.argument("blocks", IntegerArgumentType.integer(1, 256)).executes(c -> near(c.getSource(), IntegerArgumentType.getInteger(c, "blocks")))))
                .then(Commands.literal("list").then(Commands.argument("player", StringArgumentType.word()).suggests((c, b) -> {
                            Index.of(c.getSource().getServer()).all().stream().map(Index.Entry::name).distinct().filter(n -> n.toLowerCase(Locale.ROOT).startsWith(b.getRemainingLowerCase())).limit(50).forEach(b::suggest);
                            return b.buildFuture();
                        }).executes(c -> show(c.getSource(), by(StringArgumentType.getString(c, "player")), 1))
                        .then(Commands.argument("page", IntegerArgumentType.integer(1)).executes(c -> show(c.getSource(), by(StringArgumentType.getString(c, "player")), IntegerArgumentType.getInteger(c, "page"))))))
                .then(Commands.literal("find").then(Commands.argument("text", StringArgumentType.greedyString()).executes(c -> {
                    String t = StringArgumentType.getString(c, "text").toLowerCase(Locale.ROOT);
                    return show(c.getSource(), x -> x.text().toLowerCase(Locale.ROOT).contains(t), 1);
                })))
                .then(Commands.literal("remove").then(Commands.argument("id", net.minecraft.commands.arguments.UuidArgument.uuid()).executes(c -> {
                    UUID id = net.minecraft.commands.arguments.UuidArgument.getUuid(c, "id");
                    return remove(c.getSource(), x -> x.id().equals(id));
                })))
                .then(Commands.literal("removenear").then(Commands.argument("blocks", IntegerArgumentType.integer(1, 64)).executes(c -> {
                    int r = IntegerArgumentType.getInteger(c, "blocks");
                    return remove(c.getSource(), within(c.getSource(), r));
                })))
                .then(Commands.literal("removeall").then(Commands.argument("player", StringArgumentType.word()).executes(c -> remove(c.getSource(), by(StringArgumentType.getString(c, "player")))))));
    }

    /** Where players see it, also on a flying craft. */
    private static Vec3 seen(CommandSourceStack s, Index.Entry x) {
        var l = s.getServer().getLevel(x.dim());
        return l == null ? x.at().getCenter() : dev.skm4.flags.compat.Craft.toWorld(l, x.at().getCenter());
    }
    private static Predicate<Index.Entry> by(String name) { return x -> x.name().equalsIgnoreCase(name); }
    private static Predicate<Index.Entry> within(CommandSourceStack s, int r) {
        Vec3 p = s.getPosition();
        return x -> x.dim() == s.getLevel().dimension() && seen(s, x).distanceToSqr(p) <= r * r;
    }

    /** Also finds lines that only pass by. */
    private static int near(CommandSourceStack s, int r) {
        Vec3 p = s.getPosition();
        java.util.Set<UUID> ids = new java.util.HashSet<>();
        for (Hung h : s.getLevel().getEntitiesOfClass(Hung.class, net.minecraft.world.phys.AABB.ofSize(p, 2 * r + 200, 1000, 2 * r + 200)))
            if (h.places().size() > 1 ? Curve.near(h.places(), h.spec().get(Dial.SLACK), 1, p) <= r * r : h.position().distanceToSqr(p) <= r * r) ids.add(h.getUUID());
        return show(s, x -> ids.contains(x.id()) || within(s, r).test(x), 1);
    }

    private static int show(CommandSourceStack s, Predicate<Index.Entry> which, int page) {
        Vec3 p = s.getPosition();
        List<Index.Entry> l = Index.of(s.getServer()).all().stream().filter(which).sorted(Comparator.comparingDouble((Index.Entry x) -> x.dim() == s.getLevel().dimension() ? seen(s, x).distanceToSqr(p) : Double.MAX_VALUE)).toList();
        if (l.isEmpty()) { s.sendFailure(Component.literal("No flags or banners found.")); return 0; }
        int pages = (l.size() + PAGE - 1) / PAGE, at = Math.min(page, pages);
        s.sendSystemMessage(Component.literal(l.size() + " found, page " + at + " of " + pages + ", nearest first").withStyle(ChatFormatting.GOLD));
        SimpleDateFormat when = new SimpleDateFormat("yyyy-MM-dd HH:mm");
        for (Index.Entry x : l.subList((at - 1) * PAGE, Math.min(l.size(), at * PAGE))) {
            net.minecraft.core.BlockPos b = net.minecraft.core.BlockPos.containing(seen(s, x));
            String place = b.getX() + " " + b.getY() + " " + b.getZ();
            MutableComponent c = Component.literal(x.name()).withStyle(ChatFormatting.YELLOW)
                    .append(Component.literal(" " + x.kind().item.replace('_', ' ')).withStyle(ChatFormatting.GRAY))
                    .append(Component.literal(x.text().isBlank() ? "" : " \"" + x.text() + "\"").withStyle(ChatFormatting.WHITE))
                    .append(Component.literal(" [" + place + "]").withStyle(st -> st.withColor(ChatFormatting.AQUA).withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, "/execute in " + x.dim().location() + " run tp @s " + place))
                            .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(x.dim().location() + "\n" + when.format(new Date(x.time())) + (x.editor().isEmpty() ? "" : "\nlast changed by " + x.editor()) + "\nClick to go there")))))
                    .append(Component.literal(" [remove]").withStyle(st -> st.withColor(ChatFormatting.RED).withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, "/flags remove " + x.id()))));
            s.sendSystemMessage(c);
        }
        return l.size();
    }

    private static int remove(CommandSourceStack s, Predicate<Index.Entry> which) {
        Index index = Index.of(s.getServer());
        List<Index.Entry> l = index.all().stream().filter(which).toList();
        if (l.isEmpty()) { s.sendFailure(Component.literal("No flags or banners found.")); return 0; }
        for (Index.Entry x : l) {
            index.doom(s.getServer(), x);
            SKM4Flags.LOG.info("{} removed a {} of {} at {}: \"{}\"", s.getTextName(), x.kind().item, x.name(), x.at().toShortString(), x.text());
        }
        s.sendSuccess(() -> Component.literal("Removed " + l.size() + " from the world. Pieces in places that are not loaded go as soon as they are."), true);
        return l.size();
    }
}
