package dev.skm4.tv.client;

import java.net.URI;
import java.util.List;
import java.util.Set;

/**
 * Where the browser of the TV may go. The Chromium in MCEF is old and runs without web security, so everything that is not needed for the two players is refused.
 * Plain Java without the game, so that tools/check.mjs and the try-out in a folder beside the source use the very same list.
 */
public final class Fence {
    private Fence() {}
    /** These and everything under them. */
    private static final List<String> SITES = List.of("youtube.com", "youtube-nocookie.com", "googlevideo.com", "ytimg.com", "ggpht.com",
            "twitch.tv", "ttvnw.net", "jtvnw.net", "twitchcdn.net", "live-video.net",
            // The adverts of Twitch. Its player tests whether they are blocked.
            "amazon-adsystem.com");
    /** Exactly these: scripts, letters and the adverts of YouTube, which its player asks for. */
    private static final Set<String> HELPERS = Set.of("www.google.com", "www.gstatic.com", "ssl.gstatic.com", "fonts.gstatic.com", "fonts.googleapis.com",
            "jnn-pa.googleapis.com", "googleads.g.doubleclick.net", "static.doubleclick.net");

    private static URI read(String url) {
        // Only what is before the question mark: the rest may hold letters that Java does not accept, and says nothing about the place.
        int q = url.indexOf('?'), h = url.indexOf('#');
        int end = q < 0 ? h : h < 0 ? q : Math.min(q, h);
        try { return URI.create(end < 0 ? url : url.substring(0, end)); } catch (IllegalArgumentException e) { return null; }
    }
    private static String host(URI u, String... schemes) {
        if (u == null || u.getScheme() == null || u.getHost() == null || u.getRawUserInfo() != null) return null;
        return List.of(schemes).contains(u.getScheme()) ? u.getHost().toLowerCase(java.util.Locale.ROOT) : null;
    }

    /** Sent with the page of a player. YouTube refuses an embedded player without it (error 153), and it must not name youtube.com itself (152). */
    public static final String REFERER = "https://dev.skm4.tv/";
    /** The address of the player for an id or name that {@code Links} has checked. It starts silent: only the game sets how loud it is. */
    public static String embed(boolean twitch, String id, long seconds) {
        return twitch ? "https://player.twitch.tv/?channel=" + id + "&parent=dev.skm4.tv&autoplay=true&muted=true"
                : "https://www.youtube-nocookie.com/embed/" + id + "?autoplay=1&mute=1&controls=0&disablekb=1&fs=0&rel=0&iv_load_policy=3&playsinline=1&start=" + Math.max(0, seconds);
    }

    /** The page in the browser itself: only the two players. */
    public static boolean page(String url) {
        if (url == null) return false;
        URI u = read(url);
        String host = host(u, "https");
        if (host == null || u.getPath() == null) return false;
        return (host.equals("www.youtube.com") || host.equals("www.youtube-nocookie.com")) && u.getPath().startsWith("/embed/") || host.equals("player.twitch.tv") && u.getPath().equals("/");
    }

    /** Anything that a page loads, frames included. */
    public static boolean load(String url) {
        if (url == null) return false;
        if (url.startsWith("data:") || url.startsWith("blob:https://") || url.equals("about:blank")) return true;
        String host = host(read(url), "https", "wss");
        if (host == null) return false;
        if (HELPERS.contains(host)) return true;
        for (String site : SITES) if (host.equals(site) || host.endsWith("." + site)) return true;
        return false;
    }
}
