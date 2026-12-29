package dev.skm4.tv.client;

import com.cinemamod.mcef.MCEF;
import com.cinemamod.mcef.MCEFBrowser;
import com.cinemamod.mcef.MCEFClient;
import com.cinemamod.mcef.MCEFDownloader;
import com.cinemamod.mcef.MCEFPlatform;
import com.cinemamod.mcef.internal.MCEFDownloadListener;
import dev.skm4.tv.Clock;
import dev.skm4.tv.SKM4Tv;
import net.minecraft.client.Minecraft;
import org.cef.browser.CefBrowser;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/** Everything that touches the mod MCEF. Never load this class without it. */
final class Mcef {
    private Mcef() {}

    // ---- before the game has started ----

    /**
     * MCEF would load its browser at the start of the game and block the title screen with its own window. This keeps it asleep until a player asks for video:
     * it takes "failed" for "nothing to do", and "skip-download" (also written to config/mcef/mcef.properties for the next start) keeps it from loading.
     */
    static void sleep() {
        var settings = MCEF.getSettings();
        // Without the config of the pack MCEF may have begun to load already; then its files are left alone until it has finished.
        mayLoad = !settings.isSkipDownload();
        if (mayLoad) settings.setSkipDownload(true);
        MCEFDownloadListener.INSTANCE.setFailed(true);
        try { Hush.on(); } catch (RuntimeException | LinkageError e) { SKM4Tv.LOG.debug("[SKM4 TV] MCEF stays loud", e); }
    }
    /** At every window that opens MCEF writes "MCEF failed to initialize!" as an error while it sleeps. Only this one line is left out; once its browser runs MCEF no longer writes it, and what goes wrong with loading it is reported by {@link Video}. */
    private static final class Hush extends org.apache.logging.log4j.core.filter.AbstractFilter {
        static void on() { if (org.apache.logging.log4j.LogManager.getLogger("MCEF") instanceof org.apache.logging.log4j.core.Logger l) l.addFilter(new Hush()); }
        private static Result judge(String s) { return s != null && s.equals("MCEF failed to initialize!") ? Result.DENY : Result.NEUTRAL; }
        @Override public Result filter(org.apache.logging.log4j.core.LogEvent e) { return judge(e.getMessage().getFormattedMessage()); }
    }

    // ---- the files of the browser ----

    private static boolean mayLoad;

    private static Path libraries() {
        String p = System.getProperty("mcef.libraries.path");
        return p == null ? null : Path.of(p);
    }
    private static String doing = "";
    private static long moved;
    /**
     * Is MCEF itself still busy with its files (a game without the config of the pack)? Its own "failed" cannot be told from ours, and after a failure it never
     * says "done"; so it also counts as over when nothing has moved for a minute.
     */
    static boolean busy() {
        var l = MCEFDownloadListener.INSTANCE;
        if (!mayLoad || l.isDone()) return false;
        String now = l.getTask() + " " + l.getProgress();
        if (!now.equals(doing)) { doing = now; moved = Clock.now(); }
        return Clock.now() - moved < 60_000;
    }

    private static Path folder() { Path libs = libraries(); return libs == null ? null : libs.resolve(MCEFPlatform.getPlatform().getNormalizedName()); }

    private static volatile String commit;
    /**
     * The version of the browser. MCEF reads the manifest of every mod for it, each time it is asked: that takes so long that it stutters, so it is asked once, while the
     * game starts.
     */
    static String commit() throws IOException {
        String c = commit;
        if (c == null) commit = c = MCEF.getJavaCefCommit();
        return c;
    }

    static boolean present() {
        // Somebody has started it already: then the files are there and in use.
        if (MCEF.isInitialized()) return true;
        Path dir = folder();
        if (dir == null || busy()) return false;
        try { if (!Files.exists(dir.resolve(Load.MARK)) || !Load.complete(dir, commit())) return false; }
        catch (IOException e) { return false; }
        MCEFPlatform p = MCEFPlatform.getPlatform();
        if (p.isMacOS()) return Files.isDirectory(dir.resolve("jcef_app.app"));
        for (String f : p.isWindows() ? new String[] {"jcef.dll", "libcef.dll", "jcef_helper.exe"} : new String[] {"libjcef.so", "libcef.so", "jcef_helper"})
            if (!Files.exists(dir.resolve(f))) return false;
        return true;
    }

    /** The build that MCEF 2.1.6 asks for, and the SHA-256 of its Windows file. Other builds are checked against the list on the server, as MCEF does. */
    private static final String COMMIT = "a78e832f9f13c2c688caea3d04d8b84fcd238d94", WINDOWS = "e98c385542620f31a594d6fc3c38ed6bca8a547e24ced982a1339bb3333668be";
    private static final long MOST = 400L << 20;
    private static final Pattern SHA = Pattern.compile("\\b[0-9a-fA-F]{64}\\b");

    /** Unpacked it is about 270 MB, and the file itself lies beside it until then. */
    private static final long ROOM = 450L << 20;

    /** Loads and unpacks the browser. Runs in its own thread; progress goes from 0 to 100. */
    static void download(java.util.function.IntConsumer progress) throws Exception {
        String commit = commit();
        MCEFPlatform p = MCEFPlatform.getPlatform();
        MCEFDownloader mcef = new MCEFDownloader(MCEF.getSettings().getDownloadMirror(), commit, p);
        Path libs = libraries();
        Files.createDirectories(libs);
        if (Files.getFileStore(libs).getUsableSpace() < ROOM) throw new IOException("less than " + (ROOM >> 20) + " MB free on the disk");
        // Not the name that MCEF knows: it would unpack a file of that name by itself, without noticing when it fails.
        Path part = libs.resolve("skm4tv-browser.part");
        try (var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).followRedirects(HttpClient.Redirect.NORMAL).build()) {
            for (int attempt = 1; ; attempt++) {
                try { fetch(http, mcef, p, commit, part, progress); break; }
                catch (IOException e) {
                    if (attempt == 3) throw e;
                    SKM4Tv.LOG.warn("[SKM4 TV] Loading the browser broke off, trying again: {}", e.toString());
                    Thread.sleep(5000);
                }
            }
            progress.accept(100);
            Load.unpack(part, libs, p.getNormalizedName(), commit);
        } finally { Files.deleteIfExists(part); }
        if (!present()) throw new IOException("the browser could not be unpacked");
    }

    private static void fetch(HttpClient http, MCEFDownloader mcef, MCEFPlatform p, String commit, Path part, java.util.function.IntConsumer progress) throws Exception {
        String want = WINDOWS;
        if (p != MCEFPlatform.WINDOWS_AMD64 || !COMMIT.equals(commit)) {
            var list = http.send(HttpRequest.newBuilder(https(mcef.getJavaCefChecksumDownloadUrl())).timeout(Duration.ofSeconds(30)).build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.ISO_8859_1));
            var m = SHA.matcher(list.body().replace("\0", ""));
            if (list.statusCode() != 200 || !m.find()) throw new IOException("no checksum, status " + list.statusCode());
            want = m.group();
        }
        // This time limit only counts until the answer begins; Load.copy watches the rest.
        var answer = http.send(HttpRequest.newBuilder(https(mcef.getJavaCefDownloadUrl())).timeout(Duration.ofSeconds(30)).build(), HttpResponse.BodyHandlers.ofInputStream());
        if (answer.statusCode() != 200) { answer.body().close(); throw new IOException("status " + answer.statusCode()); }
        long all = answer.headers().firstValueAsLong("Content-Length").orElse(130L << 20);
        var sha = MessageDigest.getInstance("SHA-256");
        try (InputStream in = answer.body(); OutputStream out = new java.security.DigestOutputStream(Files.newOutputStream(part), sha)) {
            Load.copy(in, out, 30_000, MOST, got -> progress.accept((int) Math.min(99, got * 100 / all)));
        }
        if (!HexFormat.of().formatHex(sha.digest()).equalsIgnoreCase(want)) throw new IOException("the checksum is wrong, the file is thrown away");
    }
    private static URI https(String address) throws IOException {
        URI u = URI.create(address);
        if (!"https".equals(u.getScheme())) throw new IOException("not https: " + address);
        return u;
    }

    // ---- the browser ----

    private static final java.util.Map<CefBrowser, Page> PAGES = new ConcurrentHashMap<>();
    /** The TV's own client with the fence on it. Null until then, and without it there is no browser. */
    private static MCEFClient client;

    /** On the render thread. Takes a moment the first time. */
    static boolean start() {
        if (client != null) return true;
        try {
            // Somebody else may have started MCEF already; the fence is ours either way.
            if (!MCEF.isInitialized()) {
                // Cookies stay in memory only, so each start of the game begins without any.
                MCEF.getSettings().setUseCache(false);
                if (!MCEF.initialize()) { distrust(); return false; }
            }
        } catch (RuntimeException | LinkageError e) { distrust(); throw e; }
        MCEFClient own = new MCEFClient(MCEF.getApp().getHandle().createClient());
        Guard.set(own, (b, state) -> { Page p = PAGES.get(b); if (p != null) p.state = state; }, b -> {
            Page p = PAGES.get(b);
            if (p == null) return;
            p.created = true;
            // Closed before Chromium had made it: now it can really be closed.
            if (p.closing) Minecraft.getInstance().tell(p::close);
        });
        client = own;
        return true;
    }
    /** The files do not start: after the next start of the game PLAY ON THE TV loads them again. */
    private static void distrust() {
        Path dir = folder();
        if (dir != null) try { Files.deleteIfExists(dir.resolve(Load.MARK)); }
        catch (IOException e) { SKM4Tv.LOG.warn("[SKM4 TV] {}", e.toString()); }
    }

    /** One browser without a window. */
    static final class Page {
        private final Browser browser;
        private boolean created, closing;
        /** What the page last said about itself: wait, playing, ad, offline, gate or error. */
        volatile String state = "wait";

        Page(String address, int wide, int high) {
            browser = new Browser(address);
            PAGES.put(browser, this);
            browser.setCursorChangeListener(cursor -> {});
            browser.setCloseAllowed();
            browser.createImmediately();
            browser.resize(wide, high);
        }
        int texture() { return browser.getRenderer().getTextureID(); }
        /** Has the browser painted anything yet? */
        boolean painted() { return browser.painted; }
        void resize(int wide, int high) { browser.resize(wide, high); }
        void run(String script) { browser.executeJavaScript(script, "https://dev.skm4.tv/player.js", 0); }
        /** A browser that is closed before it exists would stay until the end of the game, so it waits for its birth. */
        void close() {
            closing = true;
            if (!created) return;
            browser.close();
            PAGES.remove(browser);
        }
    }

    private static final class Browser extends MCEFBrowser {
        boolean painted;
        Browser(String address) { super(client, address, false); }
        @Override public void onPaint(CefBrowser b, boolean popup, java.awt.Rectangle[] dirty, ByteBuffer pixels, int wide, int high) {
            super.onPaint(b, popup, dirty, pixels, wide, high);
            painted = true;
        }
    }
}
