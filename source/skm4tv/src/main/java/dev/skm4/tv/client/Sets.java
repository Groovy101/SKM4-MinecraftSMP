package dev.skm4.tv.client;

import dev.skm4.tv.Channel;
import dev.skm4.tv.Clock;
import dev.skm4.tv.TvEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;

/** All TVs in the loaded part of the world. */
final class Sets {
    private Sets() {}
    private static final ArrayList<TvEntity> ALL = new ArrayList<>();

    static void add(TvEntity tv) { if (!ALL.contains(tv)) ALL.add(tv); }

    static void tick(Minecraft mc) {
        if (mc.level == null) { ALL.clear(); Trailer.lead = null; Voice.end(); Video.end(); Clock.forget(); return; }
        Vec3 camera = mc.gameRenderer.getMainCamera().getPosition();
        TvEntity film = null, heard = null;
        double near = Double.MAX_VALUE, loud = Double.MAX_VALUE;
        for (int i = ALL.size() - 1; i >= 0; i--) {
            TvEntity tv = ALL.get(i);
            if (tv.isRemoved() || tv.getLevel() != mc.level) { ALL.set(i, ALL.getLast()); ALL.removeLast(); continue; }
            View v = View.of(tv);
            v.place(tv, camera);
            if (!tv.on() || tv.channel() != Channel.TRAILER) continue;
            if (v.far < near) { near = v.far; film = tv; }
            if (tv.volume() > 0 && v.far < loud) { loud = v.far; heard = tv; }
        }
        Trailer.lead = film;
        // Only one TV is heard: the nearer of film and video. A film that nobody can hear silences no video.
        boolean filmHeard = heard != null && loud <= 17 * 17 && Settings.SOUND.get() && !Trailer.broken && !Voice.broken;
        double video = Video.tick(mc, filmHeard ? loud : Double.MAX_VALUE);
        Voice.tick(mc, video < loud ? null : heard, loud);
    }
    /** The nearest TV of the world that shows this video, or null. audible: only those whose volume is up. */
    static TvEntity nearest(String key, boolean audible) {
        TvEntity best = null;
        double far = Double.MAX_VALUE;
        for (TvEntity tv : ALL) {
            if (tv.isRemoved() || !tv.on() || audible && tv.volume() == 0 || !Video.key(tv).equals(key)) continue;
            double d = View.of(tv).far;
            if (best == null || d < far) { far = d; best = tv; }
        }
        return best;
    }
    static int count() { return ALL.size(); }
}
