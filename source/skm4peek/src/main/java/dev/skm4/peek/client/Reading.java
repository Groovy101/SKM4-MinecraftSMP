package dev.skm4.peek.client;

import dev.skm4.peek.Kind;
import dev.skm4.peek.Words;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.Arrays;
import java.util.UUID;

/** What the words on a board say in our own language. A word our language file does not have is not shown. */
final class Reading implements BoardSheet.Reader {
    static final Reading IT = new Reading();
    private static final String UNTOLD = "...";
    /** More places than any word has: one without its number shows dots there. */
    private static final int PLACES = 6;

    private Reading() {}

    @Override
    public String read(Words words) {
        if (!I18n.exists(words.key())) return "";
        Object[] args = untold();
        for (int i = 0; i < words.args().size(); i++) {
            String arg = words.args().get(i);
            if (Words.isNumber(arg)) args[i] = arg;
            else if (!arg.isEmpty() && I18n.exists(arg)) args[i] = I18n.get(arg, untold());
        }
        String text = I18n.get(words.key(), args);
        return text.startsWith("Format error") ? "" : ChatFormatting.stripFormatting(text).replace('\n', ' ').strip();
    }

    private static Object[] untold() {
        Object[] args = new Object[PLACES];
        Arrays.fill(args, UNTOLD);
        return args;
    }

    @Override
    public int width(String text) {
        return Minecraft.getInstance().font.width(text);
    }

    @Override
    public String name(UUID player) {
        var connection = Minecraft.getInstance().getConnection();
        PlayerInfo info = connection == null ? null : connection.getPlayerInfo(player);
        return info == null ? I18n.get("skm4peek.somebody") : info.getProfile().getName();
    }

    @Override
    public String item(Item item) {
        return item.getDescription().getString();
    }

    @Override
    public String kind(Kind kind) {
        return kind.label().getString();
    }

    @Override
    public ItemStack icon(Kind kind) {
        return kind.icon();
    }
}
