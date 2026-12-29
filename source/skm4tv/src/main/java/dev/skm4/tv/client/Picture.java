package dev.skm4.tv.client;

import dev.skm4.tv.Channel;
import dev.skm4.tv.TvEntity;

import java.util.List;

/**
 * How a channel gets onto the glass. A player for real videos would be one more of these: it returns its own {@link Shot}, which it fills in its own time.
 * Called on the render thread for every TV in every frame, so nothing here may wait or make garbage.
 */
interface Picture {
    /** What to draw now, or null for dark glass. */
    Shot now(TvEntity tv, View view);

    /** From this distance on there are only still cards. */
    double FAR = 32 * 32, LOAD = 24 * 24;

    static Picture of(Channel c) { return Hidden.ALL.get(c.ordinal()); }

    /** A video in the browser, if this game has one and it is playing, otherwise the preview. */
    record Player(Preview preview) implements Picture {
        @Override public Shot now(TvEntity tv, View view) {
            Shot s = view.far < LOAD ? Video.of(tv, view) : null;
            return s != null ? s : preview.now(tv, view);
        }
    }

    /** Only if the cameras cannot be drawn: {@link TvRenderer} asks {@link Cctv} first. */
    Picture NO_SIGNAL = (tv, view) -> Card.NO_SIGNAL.get();

    /** The film in the mod. */
    Picture FILM = (tv, view) -> {
        if (Trailer.broken) return Card.NO_TRAILER.get();
        if (Settings.FPS.get() == 0) return Card.OFF.get();
        if (view.far > FAR) return Card.TRAILER.get();
        Trailer.wanted = true;
        // The first picture takes a moment, and much longer when the film has to be unpacked.
        return Trailer.SHOT.ready() ? Trailer.SHOT : Noise.get();
    };

    /** The preview of a video or a channel; the browser does the rest. */
    record Preview(Channel channel, Card none, Card plain) implements Picture {
        @Override public Shot now(TvEntity tv, View view) {
            String id = tv.link(channel);
            if (id.isEmpty()) return none.get();
            Web.Entry e = view.entry;
            if (e == null || e.channel != channel || !e.id.equals(id) || !Web.kept(e)) view.entry = e = view.far < LOAD ? Web.want(channel, id) : Web.known(channel, id);
            Shot s = e == null ? null : Web.look(e, view.far < LOAD);
            return s != null ? s : plain.get();
        }
    }

    final class Hidden {
        private Hidden() {}
        private static final List<Picture> ALL = List.of(FILM, new Player(new Preview(Channel.YOUTUBE, Card.NO_VIDEO, Card.VIDEO)), new Player(new Preview(Channel.TWITCH, Card.NO_NAME, Card.NAME)), NO_SIGNAL);
    }
}
