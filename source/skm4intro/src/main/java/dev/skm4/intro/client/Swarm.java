package dev.skm4.intro.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Blocks in the air, each turned and sized on its own, written anew for every picture. Good for up to some thousand; what stands still belongs into a Build.
 *  Use: new, block() as often as needed, then draw() exactly once. */
public final class Swarm {
    public static final int BRIGHT = LightTexture.FULL_BRIGHT, DAY = LightTexture.pack(0, 15);
    /** In the air, in the sun. */
    private static final int SUNNY = LightTexture.pack(12, 15);
    private static final float[][] AXES = {{0, 1, 0}, {1, 0, 0}, {0.7F, 0.7F, 0}, {0, 0.7F, 0.7F}, {-0.6F, 0.5F, 0.62F}, {0.58F, 0.58F, -0.58F}, {0, 0, 1}, {-0.7F, 0, 0.7F}};

    private final WorldDraw w;
    private final Vec3 sun;
    private final ByteBufferBuilder[] memory = new ByteBufferBuilder[3];
    private final BufferBuilder[] into = new BufferBuilder[3];
    /** From the axes of the thing drawn to those of the world, and where it is. */
    private float cos = 1, sin, scale = 1;
    private double ox, oy, oz;
    private final float[] m = new float[9];

    /** sun: direction to the sun, or null for the plain light of the game. */
    public Swarm(WorldDraw w, Vec3 sun) { this.w = w; this.sun = sun; ox = -w.cam().x; oy = -w.cam().y; oz = -w.cam().z; }

    /** Everything after this is meant in the coordinates of a thing that stands at this origin, turned by yaw. */
    public Swarm in(Vec3 origin, float yaw, float scale) {
        cos = Mth.cos(-yaw * Mth.DEG_TO_RAD);
        sin = Mth.sin(-yaw * Mth.DEG_TO_RAD);
        this.scale = scale;
        ox = origin.x - w.cam().x;
        oy = origin.y - w.cam().y;
        oz = origin.z - w.cam().z;
        return this;
    }

    /** x, y, z: its middle. turn: radians around one of a few axes, chosen by spin. sx, sy, sz: 1 is a whole block. light: DAY, or BRIGHT if it glows. */
    public void block(BlockState s, double x, double y, double z, int spin, float turn, float sx, float sy, float sz, int light) {
        place(spin, turn, sx, sy, sz);
        double a = x * scale, b = z * scale;
        put(Shape.of(s, spin & 3), (float) (a * cos + b * sin + ox), (float) (y * scale + oy), (float) (b * cos - a * sin + oz), null, null, null, 0, light, 1);
    }

    public void block(BlockState s, Vec3 at, int spin, float turn, float size, int light) { block(s, at.x, at.y, at.z, spin, turn, size, size, size, light); }

    /** A part of a machine, see Gears. at: its middle, or in the axes of the thing. axis: 0 x, 1 y, 2 z, along which its shaft lies and around which it turns. */
    public void part(String name, Vec3 at, int axis, float turn, float size) {
        Shape s = Shape.part(name, -1);
        if (s == null) return;
        float c = Mth.cos(turn) * size, q = Mth.sin(turn) * size;
        switch (axis) {
            case 0 -> { m[0] = 0; m[1] = size; m[2] = 0; m[3] = -c; m[4] = 0; m[5] = -q; m[6] = -q; m[7] = 0; m[8] = c; }
            case 1 -> { m[0] = c; m[1] = 0; m[2] = q; m[3] = 0; m[4] = size; m[5] = 0; m[6] = -q; m[7] = 0; m[8] = c; }
            default -> { m[0] = c; m[1] = 0; m[2] = q; m[3] = q; m[4] = 0; m[5] = -c; m[6] = 0; m[7] = size; m[8] = 0; }
        }
        at(s, at.x, at.y, at.z);
    }
    /** The same model upright, turned like block(). */
    public void part(String name, double x, double y, double z, int spin, float turn, float sx, float sy, float sz) {
        Shape s = Shape.part(name, -1);
        if (s == null) return;
        place(spin, turn, sx, sy, sz);
        at(s, x, y, z);
    }
    /** Turned around x, and laid down along x first if around is 0. back: turned by half around y after that. */
    public void part(String name, double x, double y, double z, int around, float turn, boolean back) {
        if (around == 0) { part(name, new Vec3(x, y, z), 0, turn, 1); return; }
        Shape s = Shape.part(name, -1);
        if (s == null) return;
        place(1, turn, 1, 1, 1);
        if (back) for (int i : new int[] {0, 1, 2, 6, 7, 8}) m[i] = -m[i];
        at(s, x, y, z);
    }
    public void belt(String name, int step, double x, double y, double z, float up, float length) {
        Shape s = Shape.part(name, step);
        if (s == null) return;
        place(1, up, 1, 1, length);
        at(s, x, y, z);
    }

    private void at(Shape s, double x, double y, double z) {
        double a = x * scale, b = z * scale;
        put(s, (float) (a * cos + b * sin + ox), (float) (y * scale + oy), (float) (b * cos - a * sin + oz), null, null, null, 0, DAY, 1);
    }

    /** The turn and size of the next block, in the axes of the thing. */
    private void place(int spin, float turn, float sx, float sy, float sz) {
        float[] a = AXES[spin & 7];
        float c = Mth.cos(turn), s = Mth.sin(turn), d = 1 - c, x = a[0], y = a[1], z = a[2];
        m[0] = (c + x * x * d) * sx; m[1] = (x * y * d - z * s) * sy; m[2] = (x * z * d + y * s) * sz;
        m[3] = (y * x * d + z * s) * sx; m[4] = (c + y * y * d) * sy; m[5] = (y * z * d - x * s) * sz;
        m[6] = (z * x * d - y * s) * sx; m[7] = (z * y * d + x * s) * sy; m[8] = (c + z * z * d) * sz;
    }

    /** For Build: a block of its own that is on its way. x, y, z: its middle in the axes of the thing; colors and lights: what it will look like in its place, taken over with home. */
    public void part(Shape s, float x, float y, float z, int spin, float turn, float size, int[] colors, int[] lights, int[] near, int standing, float home) {
        place(spin, turn, size, size, size);
        float a = x * scale, b = z * scale;
        put(s, (float) (a * cos + b * sin + ox), (float) (y * scale + oy), (float) (b * cos - a * sin + oz), colors, lights, near, standing, DAY, home);
    }

    private void put(Shape shape, float x, float y, float z, int[] colors, int[] lights, int[] near, int standing, int light, float home) {
        for (int q = 0; q < shape.sides.length; q++) {
            Shape.Side s = shape.sides[q];
            if (s.layer() == Shape.GLASS == w.solid() || near != null && home >= 1 && near[q] >= 0 && near[q] < standing) continue;
            float n0 = s.nx(), n1 = s.ny(), n2 = s.nz();
            float nx = m[0] * n0 + m[1] * n1 + m[2] * n2, ny = m[3] * n0 + m[4] * n1 + m[5] * n2, nz = m[6] * n0 + m[7] * n1 + m[8] * n2;
            float l = Mth.invSqrt(nx * nx + ny * ny + nz * nz + 1.0e-9F);
            nx *= l; ny *= l; nz *= l;
            if (!s.shade()) { nx = 0; ny = 1; nz = 0; }
            int c = home >= 1 && colors != null ? 0 : (shape.glow > 7 || light == BRIGHT) ? 0xFF000000 | s.tint() : Shape.color(nx, ny, nz, sun, 1, 1, s.tint());
            BufferBuilder to = to(s.layer());
            float[] v = s.v();
            for (int i = 0; i < 4; i++) {
                float vx = v[i * 5] - 0.5F, vy = v[i * 5 + 1] - 0.5F, vz = v[i * 5 + 2] - 0.5F;
                float a = (m[0] * vx + m[1] * vy + m[2] * vz) * scale, h = (m[3] * vx + m[4] * vy + m[5] * vz) * scale, b = (m[6] * vx + m[7] * vy + m[8] * vz) * scale;
                int color = c, glow = shape.glow > 7 ? BRIGHT : light == DAY && sun != null ? SUNNY : light;
                if (colors != null && colors[q * 4 + i] != 0) {
                    color = home >= 1 ? colors[q * 4 + i] : home <= 0 ? c : Shape.mix(c, colors[q * 4 + i], home);
                    if (home >= 0.5F) glow = lights[q * 4 + i];
                } else if (c == 0) {
                    color = Shape.color(nx, ny, nz, sun, 1, 1, s.tint());
                }
                to.addVertex(x + a * cos + b * sin, y + h, z + b * cos - a * sin, color, v[i * 5 + 3], v[i * 5 + 4], 0, glow, nx, ny, nz);
            }
        }
    }

    private BufferBuilder to(int layer) {
        if (into[layer] == null) into[layer] = new BufferBuilder(memory[layer] = new ByteBufferBuilder(1 << 18), VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
        return into[layer];
    }

    /** Puts all of them on the picture. The Swarm is used up then. */
    public void draw() {
        var view = RenderSystem.getModelViewStack();
        view.pushMatrix();
        view.mul(w.pose().last().pose());
        RenderSystem.applyModelViewMatrix();
        try {
            for (int i = 0; i < 3; i++) {
                MeshData mesh = into[i] == null ? null : into[i].build();
                if (mesh != null) Shape.LAYERS[i].draw(mesh);
            }
        } finally {
            for (ByteBufferBuilder b : memory) if (b != null) b.close();
            view.popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
    }
}
