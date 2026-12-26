package dev.skm4.intro.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;

/** For the lab: the stranger is drawn in plain daylight, so that one can see what he does. */
public final class Lit {
    public record Lamp(Vec3 at, int rgb, float strength, float reach) {}
    public int rim, warm;
    public float edge, dim, face, crown, beard, chest, right, left, glint = -1;
    public Vec3 from;
    public final List<Lamp> lamps = new ArrayList<>();
    public Lit(String name) {}
    public void close() {}
    public void draw(WorldDraw w, Actor who, float tall) {}
    public Vec3 gleam(WorldDraw w, float k) { return Vec3.ZERO; }
}
