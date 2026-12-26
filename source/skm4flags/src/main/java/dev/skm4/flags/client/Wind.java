package dev.skm4.flags.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LightLayer;

/** One wind for the whole world. It turns slowly, gets stronger in rain and thunder, and comes in gusts that run across the land. */
public final class Wind {
    private Wind() {}
    /** Time as the wind counts it: faster when it blows harder. It never jumps. */
    private static double time, before;
    private static float strength = 0.35F, was = 0.35F;
    static float x = 1, z;
    static double now;
    /** Seconds that always run at the same pace, for lamps. */
    static double clock;
    static float force;

    static void tick(ClientLevel l) {
        before = time;
        was = strength;
        float want = 0.35F + 0.35F * l.getRainLevel(1) + 0.45F * l.getThunderLevel(1);
        strength += (want - strength) * 0.02F;
        time += 0.05 * (0.65 + strength);
        if (time > 100000) { time -= 100000; before -= 100000; }
        double a = l.getDayTime() * 0.0004 + 0.7 * Math.sin(l.getDayTime() * 0.0011);
        x = (float) Math.cos(a);
        z = (float) Math.sin(a);
    }
    static void frame(float part) { now = Mth.lerp(part, before, time); force = Mth.lerp(part, was, strength); clock = net.minecraft.Util.getMillis() % 10000000L / 1000.0; }

    /** How hard it blows here right now, 0 to about 1.3. open: how much of the sky is seen, 0 to 1. */
    static float at(double px, double pz, float open) {
        double g = Math.sin(now * 0.9 - (px * x + pz * z) * 0.12) * 0.5 + Math.sin(now * 0.37 + px * 0.05 - pz * 0.07) * 0.5;
        return force * (0.08F + 0.92F * open) * (float) (1 + 0.35 * g);
    }
    static float open(ClientLevel l, BlockPos p) { return l.dimensionType().hasSkyLight() ? l.getBrightness(LightLayer.SKY, p) / 15F : 0.3F; }
}
