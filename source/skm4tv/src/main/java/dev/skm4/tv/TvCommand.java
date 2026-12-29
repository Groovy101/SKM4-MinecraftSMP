package dev.skm4.tv;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.function.Consumer;

/** /tv for operators and the console: does everything that the remote does. */
final class TvCommand {
    private TvCommand() {}

    static void register(RegisterCommandsEvent e) {
        var set = Commands.argument("pos", BlockPosArgument.blockPos())
                .then(Commands.literal("power")
                        .then(Commands.literal("on").executes(c -> change(c, t -> t.power(true))))
                        .then(Commands.literal("off").executes(c -> change(c, t -> t.power(false)))))
                .then(Commands.literal("channel").then(Commands.argument("number", IntegerArgumentType.integer(1, SKM4Tv.channels().size())).executes(c -> { int n = IntegerArgumentType.getInteger(c, "number"); return change(c, t -> t.channel(Channel.of(n))); })))
                .then(Commands.literal("volume").then(Commands.argument("percent", IntegerArgumentType.integer(0, 100)).executes(c -> { int n = IntegerArgumentType.getInteger(c, "percent"); return change(c, t -> t.volume(n)); })))
                .then(Commands.literal("locked").then(Commands.argument("locked", BoolArgumentType.bool()).executes(c -> { boolean b = BoolArgumentType.getBool(c, "locked"); return change(c, t -> t.lock(b)); })))
                .then(Commands.literal("youtube").then(Commands.argument("link", StringArgumentType.greedyString()).executes(c -> link(c, Channel.YOUTUBE, StringArgumentType.getString(c, "link")))))
                .then(Commands.literal("twitch").then(Commands.argument("name", StringArgumentType.greedyString()).executes(c -> link(c, Channel.TWITCH, StringArgumentType.getString(c, "name")))));
        var place = Commands.literal("place");
        place.then(kind("tv"));
        place.then(kind("big_tv"));
        e.getDispatcher().register(Commands.literal("tv").requires(s -> s.hasPermission(2))
                .then(Commands.literal("set").then(set))
                .then(Commands.literal("info").then(Commands.argument("pos", BlockPosArgument.blockPos()).executes(c -> change(c, t -> {}))))
                .then(place));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> kind(String kind) {
        var pos = Commands.argument("pos", BlockPosArgument.blockPos());
        for (Direction d : Direction.Plane.HORIZONTAL) {
            var facing = Commands.literal(d.getSerializedName()).executes(c -> put(c, kind, d, false));
            if (kind.equals("big_tv")) facing.then(Commands.literal("wall").executes(c -> put(c, kind, d, false))).then(Commands.literal("stand").executes(c -> put(c, kind, d, true)));
            pos.then(facing);
        }
        return Commands.literal(kind).then(pos);
    }

    private static TvEntity tv(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        BlockPos at = BlockPosArgument.getLoadedBlockPos(c, "pos");
        TvEntity t = TvBlock.at(c.getSource().getLevel(), at);
        if (t == null) c.getSource().sendFailure(Component.literal("There is no TV at " + at.toShortString() + "."));
        return t;
    }
    private static int change(CommandContext<CommandSourceStack> c, Consumer<TvEntity> what) throws CommandSyntaxException {
        TvEntity t = tv(c);
        if (t == null) return 0;
        what.accept(t);
        c.getSource().sendSuccess(() -> Component.literal("TV at " + t.getBlockPos().toShortString() + ": " + (t.on() ? "on" : "off") + ", channel " + t.channel().number() + " (" + t.channel().name().toLowerCase(java.util.Locale.ROOT) + "), volume " + t.volume() + "%" + (t.locked() ? ", locked" : "")
                + ", YouTube " + or(t.link(Channel.YOUTUBE)) + ", Twitch " + or(t.link(Channel.TWITCH)) + ", owner " + or(t.ownerName())), true);
        return 1;
    }
    private static String or(String s) { return s.isEmpty() ? "none" : s; }

    private static int link(CommandContext<CommandSourceStack> c, Channel want, String text) throws CommandSyntaxException {
        Links.Found f = Links.read(text);
        if (f == null || f.channel() != want) { c.getSource().sendFailure(Component.literal(want == Channel.YOUTUBE ? "This is not a link to a YouTube video." : "This is not a Twitch channel.")); return 0; }
        return change(c, t -> t.link(f));
    }

    private static int put(CommandContext<CommandSourceStack> c, String kind, Direction d, boolean stands) throws CommandSyntaxException {
        BlockPos at = BlockPosArgument.getLoadedBlockPos(c, "pos");
        ServerLevel l = c.getSource().getLevel();
        if (kind.equals("tv")) {
            if (!l.getBlockState(at).canBeReplaced()) return full(c);
            l.setBlock(at, SKM4Tv.TV.get().defaultBlockState().setValue(TvBlock.FACING, d), Block.UPDATE_ALL);
        } else {
            for (int i = 0; i < BigTvBlock.PARTS; i++) { BlockPos p = BigTvBlock.place(at, d, i); if (!l.isLoaded(p) || l.isOutsideBuildHeight(p) || !l.getBlockState(p).canBeReplaced()) return full(c); }
            BlockState s = SKM4Tv.BIG_TV.get().defaultBlockState().setValue(TvBlock.FACING, d).setValue(BigTvBlock.STANDS, stands);
            BigTvBlock.fill(l, at, s);
        }
        return change(c, t -> {});
    }
    private static int full(CommandContext<CommandSourceStack> c) { c.getSource().sendFailure(Component.literal("There is no room for the TV.")); return 0; }
}
