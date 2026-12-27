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
        if (mc.level == null) { ALL.clear(); Trailer.lead = null; Voice.end(); Clock.forget(); return; }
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
        Voice.tick(mc, heard, loud);
    }
    static int count() { return ALL.size(); }
}
