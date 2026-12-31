package dev.skm4.intro.client;

import java.util.regex.Pattern;

/** Which commands carry a password. Nothing of Minecraft in here, so that tools/timelines.sh can try it. */
public final class Secret {
    /** MixAuth 1.4.0 knows login, register, auth changepassword and auth setpassword. The short names are what people know from other servers: they do nothing here, but the password has been typed. */
    private static final Pattern PASSWORD = Pattern.compile("\\s*/[/\\s]*(login|l|register|reg|auth\\s+(changepassword|setpassword))\\s+\\S.*", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    private Secret() {}

    /** line: as it was typed into the chat, with its slash. */
    public static boolean carries(String line) { return PASSWORD.matcher(line).matches(); }
}
