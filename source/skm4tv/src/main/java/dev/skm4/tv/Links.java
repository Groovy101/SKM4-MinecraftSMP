package dev.skm4.tv;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Free addresses are never kept, sent or opened: only the id of a video or the name of a Twitch channel. Used by the game and again by the server. */
public final class Links {
    private Links() {}
    /** The longest text that is looked at. */
    public static final int LONGEST = 200;

    private static final Pattern VIDEO = Pattern.compile("[A-Za-z0-9_-]{11}"), NAME = Pattern.compile("[A-Za-z0-9_]{3,25}");
    private static final String REST = "(?:[/?&#].*)?";
    private static final Pattern WATCH = Pattern.compile("(?:https?://)?(?:www\\.|m\\.|music\\.)?youtube\\.com/watch/?\\?(?:[^#]*&)?v=([A-Za-z0-9_-]{11})(?:[&#].*)?", Pattern.CASE_INSENSITIVE);
    private static final Pattern SHORT = Pattern.compile("(?:https?://)?(?:youtu\\.be/|(?:www\\.|m\\.)?youtube\\.com/(?:shorts|live)/)([A-Za-z0-9_-]{11})" + REST, Pattern.CASE_INSENSITIVE);
    private static final Pattern TWITCH = Pattern.compile("(?:https?://)?(?:www\\.|m\\.)?twitch\\.tv/([A-Za-z0-9_]{3,25})" + REST, Pattern.CASE_INSENSITIVE);
    /** Pages of Twitch that are not channels. */
    private static final java.util.Set<String> PAGES = java.util.Set.of("videos", "directory", "settings", "downloads", "login", "signup", "search", "jobs", "store", "turbo", "subscriptions", "inventory", "wallet", "friends", "popout", "embed", "clip", "clips");

    public record Found(Channel channel, String id) {}

    /** What the text means, or null. */
    public static Found read(String text) {
        if (text == null || text.length() > LONGEST) return null;
        String s = text.strip();
        Matcher m = WATCH.matcher(s);
        if (m.matches() || (m = SHORT.matcher(s)).matches()) return new Found(Channel.YOUTUBE, m.group(1));
        m = TWITCH.matcher(s);
        String name = m.matches() ? m.group(1) : s.startsWith("@") ? s.substring(1) : s;
        name = twitch(name);
        return name.isEmpty() || PAGES.contains(name) ? null : new Found(Channel.TWITCH, name);
    }

    /** The id if it is one, or nothing. For everything that comes from a file or from the net. */
    public static String video(String id) { return id != null && VIDEO.matcher(id).matches() ? id : ""; }
    public static String twitch(String name) { return name != null && NAME.matcher(name).matches() ? name.toLowerCase(Locale.ROOT) : ""; }

    /** The address that is opened, put together here and nowhere else. */
    public static String address(Channel c, String id) {
        return switch (c) {
            case YOUTUBE -> video(id).isEmpty() ? null : "https://www.youtube.com/watch?v=" + id;
            case TWITCH -> twitch(id).isEmpty() ? null : "https://www.twitch.tv/" + id;
            case TRAILER, CCTV -> null;
        };
    }
}
