package dev.skm4.peek;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.TranslatableContents;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * Something to read on a board: a word of the language file with up to three numbers or other such words in it, never free text. So no name, address or file
 * can get out this way, nobody can write over other heads, and everybody reads it in their own language. An argument that may not be told is empty.
 */
public record Words(String key, List<String> args) {
    public static final int MAX_KEY = 80, MAX_ARGS = 3;
    /** The word that is only its number. */
    public static final String NUMBER = "skm4peek.number";
    // No colon, so that an address with its port does not even look like one; and nothing that starts with a digit
    private static final Pattern KEY = Pattern.compile("[A-Za-z][\\w-]*([./][\\w-]+)*[.]?"), DIGITS = Pattern.compile("-?\\d{1,6}([.,]\\d{1,2})?%?");

    public Words {
        args = List.copyOf(args.size() > MAX_ARGS ? args.subList(0, MAX_ARGS) : args);
    }

    public static boolean isKey(String s) {
        return s.length() <= MAX_KEY && KEY.matcher(s).matches();
    }

    public static boolean isNumber(String s) {
        return DIGITS.matcher(s).matches();
    }

    /** Null if this is not a number that may be told. */
    public static Words number(Object n) {
        String s = String.valueOf(n);
        return isNumber(s) ? new Words(NUMBER, List.of(s)) : null;
    }

    /** What of this text may be told, null for nothing. known: whether the language file has such a word; a key without one would be free text again. */
    public static Words of(Component text, Predicate<String> known) {
        if (text.getContents() instanceof PlainTextContents plain) return number(plain.text());
        if (!(text.getContents() instanceof TranslatableContents t) || !isKey(t.getKey()) || !known.test(t.getKey()) || t.getArgs().length > MAX_ARGS) return null;
        List<String> args = new ArrayList<>(t.getArgs().length);
        for (Object arg : t.getArgs()) args.add(arg(arg, known));
        return new Words(t.getKey(), args);
    }

    private static String arg(Object arg, Predicate<String> known) {
        if (arg instanceof Component c) {
            if (c.getContents() instanceof TranslatableContents t) return t.getArgs().length == 0 && isKey(t.getKey()) && known.test(t.getKey()) ? t.getKey() : "";
            arg = c.getContents() instanceof PlainTextContents plain ? plain.text() : "";
        }
        String s = String.valueOf(arg);
        return isNumber(s) ? s : "";
    }

    static void write(RegistryFriendlyByteBuf buf, Words words) {
        buf.writeUtf(words == null ? "" : words.key, MAX_KEY);
        if (words == null) return;
        buf.writeByte(words.args.size());
        for (String arg : words.args) buf.writeUtf(arg, MAX_KEY);
    }

    /** What comes from a changed game: a bad key is no word at all, a bad argument is an empty one. */
    static Words read(RegistryFriendlyByteBuf buf) {
        String key = buf.readUtf(MAX_KEY);
        if (key.isEmpty()) return null;
        int n = Net.limit(buf.readByte(), MAX_ARGS);
        List<String> args = new ArrayList<>(n);
        for (int i = 0; i < n; i++) args.add(checked(buf.readUtf(MAX_KEY)));
        return isKey(key) ? new Words(key, args) : null;
    }

    static String checked(String arg) {
        return isNumber(arg) || isKey(arg) ? arg : "";
    }
}
