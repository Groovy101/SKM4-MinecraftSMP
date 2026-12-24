package dev.skm4.core.devtest;

import dev.skm4.core.guard.GuardEntity;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** Test only, never in the pack. execute as <player> run gt punch: a real attack on the nearest guard. */
@EventBusSubscriber(modid = "skm4core")
public final class DevTest {
    @SubscribeEvent
    public static void commands(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("gt").then(Commands.literal("punch").executes(c -> {
            var p = c.getSource().getPlayerOrException();
            GuardEntity g = p.serverLevel().getEntitiesOfClass(GuardEntity.class, p.getBoundingBox().inflate(80)).getFirst();
            p.attack(g);
            return 1;
        })).then(Commands.literal("click").executes(c -> {
            var p = c.getSource().getPlayerOrException();
            GuardEntity g = p.serverLevel().getEntitiesOfClass(GuardEntity.class, p.getBoundingBox().inflate(80)).getFirst();
            c.getSource().sendSuccess(() -> Component.literal(p.interactOn(g, net.minecraft.world.InteractionHand.MAIN_HAND) + " " + g.getCustomName()), false);
            return 1;
        })).then(Commands.literal("pose").then(Commands.argument("phase", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0, 4)).executes(c -> {
            var p = c.getSource().getPlayerOrException();
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, new dev.skm4.core.net.SkmNetwork.ArrestState(p.getUUID(), com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "phase"), -1));
            return 1;
        }))).then(Commands.literal("wallet").then(Commands.argument("coins", com.mojang.brigadier.arguments.LongArgumentType.longArg(0)).executes(c -> {
            var p = c.getSource().getPlayerOrException();
            var w = io.github.lightman314.lightmanscurrency.common.attachments.WalletHandler.get(p);
            if (w.getWallet().isEmpty()) w.setWallet(new net.minecraft.world.item.ItemStack(io.github.lightman314.lightmanscurrency.common.core.ModItems.WALLET_NETHERITE.get()));
            var left = io.github.lightman314.lightmanscurrency.api.money.MoneyAPI.getApi().GetPlayersMoneyHandler(p).insertMoney(io.github.lightman314.lightmanscurrency.api.money.value.builtin.CoinValue.fromNumber("main", com.mojang.brigadier.arguments.LongArgumentType.getLong(c, "coins")), false);
            c.getSource().sendSuccess(() -> Component.literal("wallet now " + w.getStoredMoney().getString() + " left " + left.getString()), false);
            return 1;
        }))).then(Commands.literal("backpack").executes(c -> {
            var p = c.getSource().getPlayerOrException();
            boolean ok = com.mrcrayfish.backpacked.BackpackHelper.setBackpackStack(p, new net.minecraft.world.item.ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse("backpacked:backpack"))), 0);
            c.getSource().sendSuccess(() -> Component.literal("backpack " + ok + " " + com.mrcrayfish.backpacked.BackpackHelper.getBackpackStack(p, 0)), false);
            return 1;
        })).then(Commands.literal("info").executes(c -> {
            StringBuilder s = new StringBuilder();
            for (var ent : c.getSource().getLevel().getAllEntities()) if (ent instanceof GuardEntity g)
                s.append(String.format("guard %.1f %.1f %.1f yaw %.0f body %.0f aim %s hp %.0f; ", g.getX(), g.getY(), g.getZ(), g.getYHeadRot(), g.yBodyRot, g.isAiming(), g.getHealth()));
            for (var p : c.getSource().getServer().getPlayerList().getPlayers())
                s.append(String.format("%s %.1f %.1f %.1f hp %.0f; ", p.getGameProfile().getName(), p.getX(), p.getY(), p.getZ(), p.getHealth()));
            c.getSource().sendSuccess(() -> Component.literal(s.toString()), false);
            return 1;
        })));
    }
}
