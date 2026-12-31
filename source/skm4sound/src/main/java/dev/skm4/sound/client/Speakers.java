package dev.skm4.sound.client;

import dev.skm4.sound.Net;
import dev.skm4.sound.SKM4Sound;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Which speakers are near enough to be heard. Worked out on the main thread, read by the sound threads. */
final class Speakers {
    private Speakers() {}
    /** More at once cost more and make it muddy: the nearest four carry the sound. */
    private static final int MOST = 4;
    static volatile Net.Plan plan = new Net.Plan(List.of(), List.of());
    /** Zone to its nearest speakers, nearest first; -1 = of all zones. */
    static volatile Map<Integer, List<Net.Speaker>> near = Map.of();

    static void tick(Minecraft mc) {
        if (mc.level == null || mc.player == null || mc.player.tickCount % 5 != 0) return;
        Net.Plan p = plan;
        if (p.speakers().isEmpty()) { near = Map.of(); return; }
        Vec3 ear = mc.gameRenderer.getMainCamera().getPosition();
        var here = mc.level.dimension().location();
        List<Net.Speaker> all = new ArrayList<>();
        for (Net.Speaker s : p.speakers()) if (s.dimension().equals(here) && s.at().closerToCenterThan(ear, range(s.zone()))) all.add(s);
        all.sort(Comparator.comparingDouble(s -> s.at().distToCenterSqr(ear)));
        Map<Integer, List<Net.Speaker>> n = new HashMap<>();
        for (Net.Speaker s : all) for (int z : new int[]{s.zone(), -1}) { List<Net.Speaker> l = n.computeIfAbsent(z, k -> new ArrayList<>()); if (l.size() < MOST) l.add(s); }
        near = n;
    }
    static void forget() { near = Map.of(); plan = new Net.Plan(List.of(), List.of()); Out.forget(); }

    static Net.ZoneInfo zone(int id) { for (Net.ZoneInfo z : plan.zones()) if (z.id() == id) return z; return null; }
    static int range(int zone) { Net.ZoneInfo z = zone(zone); return z == null ? 36 : z.range(); }
    static float mic(int zone) { Net.ZoneInfo z = zone(zone); return z == null ? 1 : z.mic() / 100F; }
    static float music(int zone) { Net.ZoneInfo z = zone(zone); return z == null ? .6F : z.music() / 100F; }

    /** An ordinary sound of the game, so that also somebody without voice chat hears the chime. */
    static void chime(boolean open) {
        Minecraft mc = Minecraft.getInstance();
        for (Net.Speaker s : near.getOrDefault(-1, List.of())) {
            BlockPos at = s.at();
            mc.getSoundManager().play(new SimpleSoundInstance((open ? SKM4Sound.OPEN : SKM4Sound.CLOSE).get().getLocation(), SoundSource.RECORDS, .55F * s.volume() / 100F, 1, RandomSource.create(), false, 0, SoundInstance.Attenuation.LINEAR, at.getX() + .5, at.getY() + .5, at.getZ() + .5, false));
        }
    }
}
