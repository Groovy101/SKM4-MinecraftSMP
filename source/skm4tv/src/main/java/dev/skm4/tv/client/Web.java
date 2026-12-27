package dev.skm4.tv.client;

import com.google.gson.JsonParser;
import dev.skm4.tv.Channel;
import dev.skm4.tv.Clock;
import dev.skm4.tv.Links;
import dev.skm4.tv.SKM4Tv;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Flow;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * The preview pictures of YouTube and Twitch. Loads only from three fixed addresses, one after the other and never on the render thread;
 * no cookies, no other header than what Java sends by itself. At most eight pictures are kept.
 */
final class Web {
    private Web() {}
    private static final int KEEP = 8, MOST = 2 << 20;
    /** Twitch makes a new picture every few minutes, and whatever has failed gets another chance after the same time. */
    private static final long AGAIN = 5 * 60_000;
    /** A picture that nobody has looked at for this long may go when another one needs its place. */
    private static final long IDLE = 10_000;

    static final class Entry {
        final Channel channel;
        final String id;
        private final Shot shot;
        private long used, due = Long.MIN_VALUE;
        private boolean asking;
        private volatile String title = "";
        /** The last try has brought a picture. */
        private volatile boolean good;
        private Entry(Channel c, String id, Shot s) { channel = c; this.id = id; shot = s; }
        /** The title of the video or the name of the channel. */
        String title() { return title.isEmpty() ? id : title; }
    }
    private record Done(Entry entry, long pixels) {}

    private static final Shot[] SHOTS = new Shot[KEEP];
    private static final Entry[] ALL = new Entry[KEEP];
    static { for (int i = 0; i < KEEP; i++) SHOTS[i] = new Shot("preview/" + i, true); }
    /** Painted and on the way to the graphics card. One place is enough, because one picture is loaded at a time. */
    private static final AtomicReference<Done> DONE = new AtomicReference<>();
    /** One thread, which ends by itself when there is nothing to load. */
    private static final ThreadPoolExecutor LOADER = new ThreadPoolExecutor(1, 1, 20, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), r -> { Thread t = new Thread(r, "SKM4 TV previews"); t.setDaemon(true); t.setPriority(Thread.MIN_PRIORITY); return t; });
    static { LOADER.allowCoreThreadTimeOut(true); }

    /** What is known about this video or channel, without asking for it. */
    static Entry known(Channel c, String id) {
        for (Entry e : ALL) if (e != null && e.channel == c && e.id.equals(id)) return e;
        return null;
    }
    /** Is this entry still one of the eight? */
    static boolean kept(Entry e) { for (Entry x : ALL) if (x == e) return true; return false; }

    /** The same, and makes room for it if it is new. null: all eight are being looked at. */
    static Entry want(Channel c, String id) {
        Entry e = known(c, id);
        if (e != null) return e;
        long now = Clock.now();
        int best = -1;
        for (int i = 0; i < KEEP; i++) {
            if (ALL[i] == null) { best = i; break; }
            if (now - ALL[i].used > IDLE && (best < 0 || ALL[i].used < ALL[best].used)) best = i;
        }
        if (best < 0) return null;
        SHOTS[best].free();
        e = ALL[best] = new Entry(c, id, SHOTS[best]);
        e.used = now;
        return e;
    }

    /** The picture, or null if there is none yet. near: somebody is close enough to load it. */
    static Shot look(Entry e, boolean near) {
        long now = Clock.now();
        e.used = now;
        if (near && !e.asking && now >= e.due && Settings.PICTURES.get()) {
            e.asking = true;
            LOADER.execute(() -> load(e));
        }
        return e.shot.ready() ? e.shot : null;
    }

    /** On the render thread, at most one per frame. */
    static boolean upload() {
        Done d = DONE.getAndSet(null);
        if (d == null) return false;
        Entry e = d.entry;
        e.asking = false;
        e.due = e.channel == Channel.YOUTUBE && e.good ? Long.MAX_VALUE : Clock.now() + AGAIN;
        if (d.pixels != 0) {
            if (kept(e)) e.shot.put(d.pixels, Canvas.WIDE, Canvas.HIGH);
            MemoryUtil.nmemFree(d.pixels);
        }
        return true;
    }
    static void forget() { for (int i = 0; i < KEEP; i++) { ALL[i] = null; SHOTS[i].free(); } }

    // ---- in the background ----

    private static HttpClient client;

    private static void load(Entry e) {
        long pixels = 0;
        try { pixels = e.channel == Channel.TWITCH ? twitch(e) : youtube(e); }
        catch (Throwable x) { SKM4Tv.LOG.debug("[SKM4 TV] No preview of {} {}", e.channel, e.id, x); }
        Done d = new Done(e, pixels);
        // The last one is still waiting for the next frame.
        while (!DONE.compareAndSet(null, d)) try { Thread.sleep(20); } catch (InterruptedException x) { if (pixels != 0) MemoryUtil.nmemFree(pixels); return; }
    }

    private static long youtube(Entry e) {
        String id = Links.video(e.id);
        byte[] photo = null;
        try { photo = get("https://i.ytimg.com/vi/" + id + "/hqdefault.jpg"); } catch (Exception x) { SKM4Tv.LOG.debug("[SKM4 TV] No picture of the video {}: {}", id, x.toString()); }
        if (e.title.isEmpty()) try {
            byte[] b = get("https://www.youtube.com/oembed?url=" + URLEncoder.encode("https://www.youtube.com/watch?v=" + id, StandardCharsets.UTF_8) + "&format=json");
            if (b != null) e.title = clean(JsonParser.parseString(new String(b, StandardCharsets.UTF_8)).getAsJsonObject().get("title").getAsString());
        } catch (Exception x) { SKM4Tv.LOG.debug("[SKM4 TV] No title of the video {}: {}", id, x.toString()); }
        return paint(e, false, photo);
    }
    private static long twitch(Entry e) {
        byte[] photo;
        boolean before = e.good;
        try { photo = get("https://static-cdn.jtvnw.net/previews-ttv/live_user_" + Links.twitch(e.id) + "-640x360.jpg"); }
        catch (Exception x) {
            SKM4Tv.LOG.debug("[SKM4 TV] No picture of the channel {}: {}", e.id, x.toString());
            // The net is gone for a moment: the last picture stays.
            if (before) return 0;
            return Paint.preview(true, true, e.id, 0, 0, 0);
        }
        // Whoever is not live has no picture; Twitch then answers with another address.
        return paint(e, photo != null, photo);
    }

    private static long paint(Entry e, boolean live, byte[] photo) {
        e.good = false;
        if (photo != null && photo.length > 0) {
            ByteBuffer in = MemoryUtil.memAlloc(photo.length);
            long size = MemoryUtil.nmemAllocChecked(12), p = 0;
            try {
                in.put(photo).flip();
                STBImage.stbi_set_flip_vertically_on_load_thread(0);
                long at = MemoryUtil.memAddress(in);
                // The size first: a small file could say that it is a gigantic picture.
                if (STBImage.nstbi_info_from_memory(at, photo.length, size, size + 4, size + 8) != 0) {
                    int w = MemoryUtil.memGetInt(size), h = MemoryUtil.memGetInt(size + 4);
                    if (w >= 16 && h >= 16 && w <= 1920 && h <= 1920) p = STBImage.nstbi_load_from_memory(at, photo.length, size, size + 4, size + 8, 4);
                    if (p != 0) { e.good = true; return Paint.preview(e.channel == Channel.TWITCH, live, e.title(), p, w, h); }
                }
            } finally {
                if (p != 0) STBImage.nstbi_image_free(p);
                MemoryUtil.nmemFree(size);
                MemoryUtil.memFree(in);
            }
        }
        return Paint.preview(e.channel == Channel.TWITCH, live, e.title(), 0, 0, 0);
    }

    /** No colour codes and no control characters in what comes from outside, and not too long. */
    private static String clean(String s) {
        StringBuilder b = new StringBuilder();
        s.codePoints().filter(c -> c != '\u00A7' && !Character.isISOControl(c) && Character.getType(c) != Character.FORMAT).limit(120).forEach(b::appendCodePoint);
        return b.toString().strip();
    }

    /** The answer, or null if there is no such thing. Fails after five seconds without an answer, ten in all, or more than 2 MB. */
    private static byte[] get(String address) throws Exception {
        if (client == null) client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).followRedirects(HttpClient.Redirect.NEVER).build();
        var asked = client.sendAsync(HttpRequest.newBuilder(URI.create(address)).timeout(Duration.ofSeconds(5)).GET().build(), i -> i.statusCode() == 200 ? new Limited() : HttpResponse.BodySubscribers.replacing(null));
        try { return asked.get(10, TimeUnit.SECONDS).body(); } finally { asked.cancel(true); }
    }

    /** Collects the answer and breaks off when it gets too long. */
    private static final class Limited implements HttpResponse.BodySubscriber<byte[]> {
        private final CompletableFuture<byte[]> body = new CompletableFuture<>();
        private final java.io.ByteArrayOutputStream all = new java.io.ByteArrayOutputStream(1 << 16);
        private Flow.Subscription from;
        @Override public CompletionStage<byte[]> getBody() { return body; }
        @Override public void onSubscribe(Flow.Subscription s) { from = s; s.request(Long.MAX_VALUE); }
        @Override public void onNext(List<ByteBuffer> parts) {
            for (ByteBuffer b : parts) {
                if (all.size() + b.remaining() > MOST) { from.cancel(); body.completeExceptionally(new IOException("more than 2 MB")); return; }
                byte[] x = new byte[b.remaining()];
                b.get(x);
                all.writeBytes(x);
            }
        }
        @Override public void onError(Throwable t) { body.completeExceptionally(t); }
        @Override public void onComplete() { body.complete(all.toByteArray()); }
    }
}
