package dev.skm4.tv.client;

import net.minecraft.client.resources.language.I18n;

/** What is on the cards. Everything here runs in the background and one after the other. */
final class Paint {
    private Paint() {}
    private static final int W = Canvas.WIDE, H = Canvas.HIGH;

    private static String tr(String k) { String s = Glyphs.shaped(I18n.get("card.skm4tv." + k)); Glyphs.need(s); return s; }

    static synchronized void forget() { Glyphs.forget(); }

    /** A card that never changes. */
    static synchronized long card(Card c) {
        if (c == Card.NO_SIGNAL) return noSignal();
        Canvas p = new Canvas().ground();
        p.text(tr("channel." + c.channel), 24, 22, 1, Canvas.GREY);
        p.middle(tr(c.key + ".title"), c.play ? 58 : 88, 3, Canvas.GOLD);
        if (c.play) p.play(W / 2, 150, 34);
        p.middle(tr(c.key + ".text"), c.play ? 206 : 152, 2, Canvas.CREAM);
        return p.pixels();
    }

    private static long noSignal() {
        Canvas p = new Canvas();
        java.util.Random r = new java.util.Random(9);
        for (int y = 0; y < H; y += 4) for (int x = 0; x < W; x += 4) { int g = 25 + r.nextInt(110); p.fill(x, y, 4, 4, 0xFF000000 | g << 16 | g << 8 | g); }
        p.fill(0, H / 2 - 34, W, 68, 0xE0100C0C);
        p.middle(tr("no_signal.title"), H / 2 - 24, 3, Canvas.CREAM);
        return p.pixels();
    }

    /** The preview of a video or a channel. photo: the loaded picture or 0. */
    static synchronized long preview(boolean twitch, boolean live, String name, long photo, int w, int h) {
        name = Glyphs.shaped(name);
        Glyphs.need(name);
        Canvas p = new Canvas();
        if (photo != 0) p.cover(photo, w, h); else p.ground();
        String[] title = Canvas.lines(name, (W - 32) / 2);
        String tip = tr(photo != 0 ? "watch" : twitch && !live ? "offline" : "no_picture");
        int high = title.length * 34 + 36;
        p.fade(0, H - high - 40, W, 40, 0x00000000, 0xC0000000);
        p.fill(0, H - high, W, high, 0xC0000000);
        for (int i = 0; i < title.length; i++) p.text(title[i], 16, H - high + 2 + i * 34, 2, Canvas.CREAM);
        p.text(Canvas.cut(tip, W - 32), 16, H - 24, 1, Canvas.GOLD);
        p.play(W / 2, (H - high) / 2 + 8, 34);
        // Without a picture nobody knows for sure that the channel is live.
        live &= photo != 0;
        String badge = tr(!twitch ? "channel.2" : live ? "live" : "channel.3");
        int bw = Glyphs.width(badge) + (live ? 32 : 16);
        p.fill(12, 12, bw, 24, live ? Canvas.RED : 0xD02A1A16);
        if (live) p.fill(20, 20, 8, 8, 0xFFFFFFFF);
        p.text(badge, live ? 36 : 20, 16, 1, 0xFFFFFFFF);
        return p.pixels();
    }
}
