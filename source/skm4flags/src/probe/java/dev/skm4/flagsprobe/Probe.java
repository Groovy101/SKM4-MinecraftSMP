package dev.skm4.flagsprobe;

import com.mojang.brigadier.arguments.*;
import dev.skm4.flags.*;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** Helpers for tests: real clicks on the server at an exact place, and pieces from the ready-made sets. */
@Mod("skm4flagsprobe")
public final class Probe {
    public Probe() { NeoForge.EVENT_BUS.addListener(Probe::commands); }

    private static void commands(RegisterCommandsEvent e) {
        var d = e.getDispatcher();
        // pclick <player> <sneak> <x y z of the hit> <face>
        d.register(Commands.literal("pclick").requires(s -> s.hasPermission(2)).then(Commands.argument("p", EntityArgument.player()).then(Commands.argument("sneak", BoolArgumentType.bool()).then(Commands.argument("spec", StringArgumentType.greedyString()).executes(c -> {
            ServerPlayer p = EntityArgument.getPlayer(c, "p");
            String[] a = StringArgumentType.getString(c, "spec").trim().split("\\s+");
            click(p, BoolArgumentType.getBool(c, "sneak"), Double.parseDouble(a[0]), Double.parseDouble(a[1]), Double.parseDouble(a[2]), Direction.byName(a[3]));
            return 1;
        })))));
        // pset <player> <set number> <piece number>
        d.register(Commands.literal("pset").requires(s -> s.hasPermission(2)).then(Commands.argument("p", EntityArgument.player()).then(Commands.argument("set", IntegerArgumentType.integer(0)).then(Commands.argument("n", IntegerArgumentType.integer(0)).executes(c -> {
            var s = Presets.ALL.get(IntegerArgumentType.getInteger(c, "set"));
            var l = s.pieces();
            ItemStack i = FlagItem.of(l.get(IntegerArgumentType.getInteger(c, "n") % l.size()));
            i.setCount(16);
            EntityArgument.getPlayer(c, "p").setItemInHand(InteractionHand.MAIN_HAND, i);
            c.getSource().sendSystemMessage(Component.literal(s.name() + " " + l.size() + " pieces: " + i.getHoverName().getString()));
            return l.size();
        })))));
        // pmany <player> <n>: n lines of bunting in rows of 16, each 8 blocks long, fixed to the ground posts that it sets itself
        d.register(Commands.literal("pmany").requires(s -> s.hasPermission(2)).then(Commands.argument("p", EntityArgument.player()).then(Commands.argument("n", IntegerArgumentType.integer(1, 2000)).executes(c -> {
            ServerPlayer p = EntityArgument.getPlayer(c, "p");
            int n = IntegerArgumentType.getInteger(c, "n"), ok = 0;
            BlockPos at = p.blockPosition().offset(-40, 0, 6);
            for (int i = 0; i < n; i++) {
                BlockPos a = at.offset((i % 9) * 9, 2 + (i / 9 % 4), (i / 36) * 2), b = a.offset(8, 0, 0);
                for (BlockPos x : new BlockPos[] {a, b}) p.serverLevel().setBlockAndUpdate(x, net.minecraft.world.level.block.Blocks.OAK_FENCE.defaultBlockState());
                var sets = Presets.ALL.get(i % Presets.ALL.size()).pieces().stream().filter(s -> s.kind().line).toList();
                Spec s = sets.isEmpty() ? Presets.plain(Kind.BUNTING) : sets.get(i / 9 % sets.size());
                Hung h = Hung.create(p.level(), s, java.util.List.of(new Point(a.getCenter(), a.getCenter(), Direction.UP), new Point(b.getCenter(), b.getCenter(), Direction.UP)), 0, p);
                if (p.level().addFreshEntity(h)) ok++;
            }
            int k = ok;
            c.getSource().sendSystemMessage(Component.literal("hung " + k));
            return k;
        }))));
        // pgallery <player>: every kind and every set, hung by real clicks. Row 0 = plain ones, then one row for each set, 16 blocks apart along z from 100
        d.register(Commands.literal("pgallery").requires(s -> s.hasPermission(2)).then(Commands.argument("p", EntityArgument.player()).executes(c -> {
            ServerPlayer p = EntityArgument.getPlayer(c, "p");
            java.util.List<java.util.List<Spec>> rows = new java.util.ArrayList<>();
            java.util.List<Spec> plain = new java.util.ArrayList<>();
            for (Kind k : Kind.ALL) plain.add(Presets.plain(k));
            rows.add(plain);
            for (var x : Presets.ALL) rows.add(x.pieces());
            for (int r = 0; r < rows.size(); r++) {
                int x = 0, z = 100 + r * 16;
                for (Spec s : rows.get(r)) { x += hang(p, s, x, -60, z) + 2; }
                System.out.println("PROBE row " + r + " " + (r == 0 ? "plain" : Presets.ALL.get(r - 1).name()) + " z " + z + " wide " + x);
            }
            return 1;
        })));
        // pcraft <from> <to>: makes a craft of everything in the box
        d.register(Commands.literal("pcraft").requires(s -> s.hasPermission(2)).then(Commands.argument("a", net.minecraft.commands.arguments.coordinates.BlockPosArgument.blockPos()).then(Commands.argument("b", net.minecraft.commands.arguments.coordinates.BlockPosArgument.blockPos()).executes(c -> {
            BlockPos a = net.minecraft.commands.arguments.coordinates.BlockPosArgument.getBlockPos(c, "a"), b = net.minecraft.commands.arguments.coordinates.BlockPosArgument.getBlockPos(c, "b");
            var l = new java.util.ArrayList<BlockPos>();
            for (BlockPos x : BlockPos.betweenClosed(a, b)) if (!c.getSource().getLevel().getBlockState(x).isAir()) l.add(x.immutable());
            var r = dev.ryanhcode.sable.api.SubLevelAssemblyHelper.assembleBlocks(c.getSource().getLevel(), l.getFirst(), l, new dev.ryanhcode.sable.companion.math.BoundingBox3i(Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ()), Math.max(a.getX(), b.getX()), Math.max(a.getY(), b.getY()), Math.max(a.getZ(), b.getZ())));
            System.out.println("PROBE craft of " + l.size() + ": " + r);
            return 1;
        }))));
        // passemble <pos>: turns the lever of an assembler, also of one on a craft
        d.register(Commands.literal("passemble").requires(s -> s.hasPermission(2)).then(Commands.argument("x", com.mojang.brigadier.arguments.IntegerArgumentType.integer()).then(Commands.argument("y", com.mojang.brigadier.arguments.IntegerArgumentType.integer()).then(Commands.argument("z", com.mojang.brigadier.arguments.IntegerArgumentType.integer()).executes(c -> {
            var be = c.getSource().getLevel().getBlockEntity(new BlockPos(com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "x"), com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "y"), com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "z")));
            try { be.getClass().getMethod("assembleOrDisassemble").invoke(be); c.getSource().sendSuccess(() -> net.minecraft.network.chat.Component.literal("turned"), false); }
            catch (Exception x) { c.getSource().sendFailure(net.minecraft.network.chat.Component.literal("failed: " + (x.getCause() == null ? x : x.getCause()))); }
            return 1;
        })))));
        // precipes: every recipe of ours, and whether another recipe has the same grid
        d.register(Commands.literal("precipes").requires(s -> s.hasPermission(2)).executes(c -> {
            var m = c.getSource().getServer().getRecipeManager();
            var level = c.getSource().getLevel();
            for (var r : m.getAllRecipesFor(RecipeType.CRAFTING)) {
                if (!r.id().getNamespace().equals("skm4flags")) continue;
                int w = r.value() instanceof net.minecraft.world.item.crafting.ShapedRecipe s ? s.getWidth() : 3;
                var in = r.value().getIngredients();
                var items = in.stream().map(x -> x.isEmpty() ? ItemStack.EMPTY : x.getItems().length == 0 ? new ItemStack(net.minecraft.world.item.Items.BARRIER) : x.getItems()[0].copy()).collect(java.util.stream.Collectors.toCollection(java.util.ArrayList::new));
                while (items.size() % w != 0) items.add(ItemStack.EMPTY);
                var grid = net.minecraft.world.item.crafting.CraftingInput.of(w, items.size() / w, items);
                var all = m.getRecipesFor(RecipeType.CRAFTING, grid, level);
                String line = r.id().getPath() + ": makes " + (all.isEmpty() ? "NOTHING" : all.stream().map(x -> x.id() + "=" + x.value().assemble(grid, level.registryAccess())).toList());
                System.out.println("PROBE recipe " + line);
            }
            return 1;
        }));
    }

    /** Builds something to hold on to and hangs the piece there. Returns how wide it is. */
    static int hang(ServerPlayer p, Spec s, int x, int y, int z) {
        var l = p.serverLevel();
        var fence = net.minecraft.world.level.block.Blocks.OAK_FENCE.defaultBlockState();
        var wall = net.minecraft.world.level.block.Blocks.SMOOTH_SANDSTONE.defaultBlockState();
        ItemStack i = FlagItem.of(s);
        i.setCount(4);
        p.setItemInHand(InteractionHand.MAIN_HAND, i);
        Kind k = s.kind();
        if (k.line) {
            int w = k == Kind.LETTERS ? Math.max(6, (int) Math.ceil(s.word().length() * (s.blocks(Dial.WIDTH) + s.blocks(Dial.GAP)) + 0.6)) : k == Kind.WIDE ? Math.max(6, (int) (s.blocks(Dial.HEIGHT) * 5)) : 8;
            for (int h = 0; h < 5; h++) { l.setBlockAndUpdate(new BlockPos(x, y + h, z), fence); l.setBlockAndUpdate(new BlockPos(x + w, y + h, z), fence); }
            click(p, false, x + 0.5, y + 4.6, z + 0.375, Direction.NORTH);
            click(p, false, x + w + 0.5, y + 4.6, z + 0.375, Direction.NORTH);
            return w;
        }
        int w = (int) Math.ceil(s.blocks(Dial.WIDTH)) + 1;
        p.setYRot(180);
        if (k == Kind.POLE || k == Kind.SMALL) {
            l.setBlockAndUpdate(new BlockPos(x, y - 1, z), wall);
            if (k == Kind.SMALL) l.setBlockAndUpdate(new BlockPos(x, y, z), wall);
            p.setYRot(0);
            click(p, true, x + 0.5, k == Kind.SMALL ? y + 1 : y, z + 0.5, Direction.UP);
            return w;
        }
        if (k == Kind.STREAMER) { for (int h = 0; h < 5; h++) l.setBlockAndUpdate(new BlockPos(x, y + h, z + 1), wall); l.setBlockAndUpdate(new BlockPos(x, y + 4, z), wall); click(p, false, x + 0.5, y + 4, z + 0.5, Direction.DOWN); return 1; }
        for (int a = 0; a <= w; a++) for (int h = 0; h < 6; h++) l.setBlockAndUpdate(new BlockPos(x + a, y + h, z + 1), wall);
        p.setYRot(k == Kind.WALL ? 40 : 0);
        click(p, false, x + (w + 1) / 2.0, k == Kind.WALL ? y + 2.5 : y + 4.7, z + 1, Direction.NORTH);
        return w;
    }

    private static void click(ServerPlayer p, boolean sneak, double x, double y, double z, Direction f) {
        Vec3 at = new Vec3(x, y, z);
        BlockPos b = BlockPos.containing(at.subtract(Vec3.atLowerCornerOf(f.getNormal()).scale(0.01)));
        p.setShiftKeyDown(sneak);
        var r = p.gameMode.useItemOn(p, p.level(), p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(at, f, b, false));
        p.setShiftKeyDown(false);
        System.out.println("PROBE click " + b.toShortString() + " " + f + " -> " + r);
    }
}
