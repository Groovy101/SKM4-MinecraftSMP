package dev.skm4.tv;

import java.util.List;

/** What a TV can show. How it is drawn is up to dev.skm4.tv.client.Picture. */
public enum Channel {
    TRAILER, YOUTUBE, TWITCH, CCTV;

    public static final List<Channel> ALL = List.of(values());
    /** The number on the remote. */
    public int number() { return ordinal() + 1; }
    public static Channel of(int number) { return ALL.get(Math.clamp(number, 1, ALL.size()) - 1); }
}
