package dev.skm4.core.jail;

import io.github.lightman314.lightmanscurrency.api.money.MoneyAPI;
import io.github.lightman314.lightmanscurrency.api.money.value.MoneyValue;
import io.github.lightman314.lightmanscurrency.api.money.value.builtin.CoinValue;
import io.github.lightman314.lightmanscurrency.api.money.value.holder.IMoneyHolder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;

/** Lightman's Currency, if it is installed. Amounts are in its smallest coin: 10 copper = 1 iron, 10 iron = 1 gold, and so on. */
public final class Coins {
    private static final boolean PRESENT = ModList.get().isLoaded("lightmanscurrency");

    private Coins() {}

    public static boolean present() {
        return PRESENT;
    }

    public static Component text(long amount) {
        return PRESENT ? Api.value(amount).getText() : Component.literal(String.valueOf(amount));
    }

    public static boolean has(ServerPlayer player, long amount) {
        return PRESENT && Api.has(player, amount);
    }

    /** Takes the whole amount from purse, wallet and so on, or nothing. */
    public static boolean take(ServerPlayer player, long amount) {
        return PRESENT && Api.take(player, amount);
    }

    /** Returns what did not fit. */
    public static long give(ServerPlayer player, long amount) {
        return PRESENT ? Api.give(player, amount) : amount;
    }

    /** RM12 or RM12.50: always two decimals for sen, unlike Lightman's Currency's own text (RM0.5). */
    public static String rm(long sen) {
        if (sen < 0) return "-" + rm(-sen);
        return sen % 100 == 0 ? "RM" + (sen / 100) : String.format("RM%d.%02d", sen / 100, sen % 100);
    }

    /** What the player can spend: wallet and anything else Lightman's Currency counts, in sen. */
    public static long balance(ServerPlayer player) {
        return PRESENT ? Api.balance(player) : 0;
    }

    /** True if the whole amount would fit (a wallet with room). Changes nothing. */
    public static boolean canReceive(ServerPlayer player, long amount) {
        return PRESENT && Api.canReceive(player, amount);
    }

    /** Apart, so the other mod's classes are only loaded when it is there. */
    private static final class Api {
        static MoneyValue value(long amount) {
            return CoinValue.fromNumber("main", amount);
        }

        static IMoneyHolder money(ServerPlayer player) {
            return MoneyAPI.getApi().GetPlayersMoneyHandler(player);
        }

        static boolean has(ServerPlayer player, long amount) {
            return money(player).extractMoney(value(amount), true).isEmpty();
        }

        static boolean take(ServerPlayer player, long amount) {
            return has(player, amount) && money(player).extractMoney(value(amount), false).isEmpty();
        }

        static long balance(ServerPlayer player) {
            long sum = 0;
            for (MoneyValue v : money(player).getStoredMoney().allValues()) {
                if (v instanceof CoinValue c && "main".equals(c.getChain())) sum += c.getCoreValue();
            }
            return sum;
        }

        static boolean canReceive(ServerPlayer player, long amount) {
            return money(player).insertMoney(value(amount), true).isEmpty();
        }

        static long give(ServerPlayer player, long amount) {
            return money(player).insertMoney(value(amount), false).getCoreValue();
        }
    }
}
