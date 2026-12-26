package dev.skm4.intro.client;

import net.minecraft.client.renderer.LightTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** For the lab. */
public final class Swarm {
    public static final int BRIGHT = LightTexture.FULL_BRIGHT, DAY = LightTexture.pack(0, 15);
    private static final float[][] AXES = {{0, 1, 0}, {1, 0, 0}, {0.7F, 0.7F, 0}, {0, 0.7F, 0.7F}, {-0.6F, 0.5F, 0.62F}, {0.58F, 0.58F, -0.58F}, {0, 0, 1}, {-0.7F, 0, 0.7F}};
    private Vec3 origin = Vec3.ZERO;
    private float yaw, scale = 1;
    private final WorldDraw w;
    public Swarm(WorldDraw w, Vec3 sun) { this.w = w; }
    public Swarm in(Vec3 origin, float yaw, float scale) { this.origin = origin; this.yaw = yaw; this.scale = scale; return this; }
    public void block(BlockState s, double x, double y, double z, int spin, float turn, float sx, float sy, float sz, int light) {
        if (!w.solid()) return;
        float[] a = AXES[spin & 7];
        Vec3 near = scale == 1 && yaw == 0 ? new Vec3(x, y, z) : Vec3.ZERO;
        Matrix4f m = new Matrix4f().rotateY(-yaw * Mth.DEG_TO_RAD).scale(scale).translate((float) (x - near.x), (float) (y - near.y), (float) (z - near.z)).rotate(new org.joml.Quaternionf().rotateAxis(turn, a[0], a[1], a[2])).scale(sx, sy, sz).translate(-0.5F, -0.5F, -0.5F);
        Shape q = Shape.of(s);
        Raster.box(m, origin.add(near), 0, 0, 0, q.box, q.rgb, 0, 0);
    }
    public void block(BlockState s, Vec3 at, int spin, float turn, float size, int light) { block(s, at.x, at.y, at.z, spin, turn, size, size, size, light); }
    public void part(String name, Vec3 at, int axis, float turn, float size) {}
    public void part(String name, double x, double y, double z, int spin, float turn, float sx, float sy, float sz) {}
    public void part(String name, double x, double y, double z, int around, float turn, boolean back) {}
    public void belt(String name, int step, double x, double y, double z, float up, float length) {}
    public void draw() {}
}
