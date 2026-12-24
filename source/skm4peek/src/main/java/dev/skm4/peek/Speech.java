package dev.skm4.peek;

import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringUtil;

/** What players write in the chat, for the box over their heads. */
public final class Speech {
    private Speech() {}

    /** Called for what really goes out to everybody: whatever stops or changes messages has had its turn by then. */
    public static void said(PlayerChatMessage message, ServerPlayer speaker, ChatType.Bound type) {
        if (!PeekRules.CHAT_BOXES.get() || speaker.hasDisconnected() || !type.chatType().is(ChatType.CHAT)) return;
        String text = clean(message.decoratedContent().getString());
        if (text.isEmpty()) return;
        Net.Said words = new Net.Said(speaker.getUUID(), text);
        for (ServerPlayer p : PeekServer.audience(speaker, PeekRules.BOX_RANGE.get())) if (!p.hasDisconnected() && PeekServer.has(p, Net.Said.TYPE)) p.connection.send(words);
    }

    /** One line, without colour codes or odd characters. */
    private static String clean(String text) {
        String s = StringUtil.filterText(StringUtil.stripColor(text)).strip().replaceAll("\\s+", " ");
        return s.length() > Net.Said.MOST - 1 ? s.substring(0, Net.Said.MOST - 2) + "\u2026" : s;
    }
}
