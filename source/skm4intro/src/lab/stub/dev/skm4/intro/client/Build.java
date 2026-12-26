package dev.skm4.intro.client;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToDoubleFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** For the lab: the same as the real one to all others, but it hands its blocks to the lab instead of the graphics card. */
public final class Build {
    public interface Flight {
        Vec3 offset(BlockPos p, int i, int n, float k);
        default float share() { return 0.2F; }
        default float turn(BlockPos p, int i, float k) { float r = 1 - k; return r * r * (1.5F + 4 * Ease.noise(i, 5)); }
        default float size(BlockPos p, int i, float k) { return Ease.out(k * 4); }
        default Vec3 leave(BlockPos p, int i, int n, float k) {
            float a = Ease.noise(i, 1) * Mth.TWO_PI, r = k * (2 + 5 * Ease.noise(i, 2));
            return new Vec3(Mth.cos(a) * r, k * (4 + 5 * Ease.noise(i, 3)) - 16 * k * k, Mth.sin(a) * r);
        }
        default float leaveTurn(BlockPos p, int i, float k) { return k * (2 + 5 * Ease.noise(i, 5)); }
        default float leaveSize(BlockPos p, int i, float k) { return 1 - k * k; }
    }

    public final int size;
    private final BlockPos[] at;
    private final Shape[] shape;
    /** Bit by bit: this side is hidden by a full block next to it. */
    private final byte[] shut;
    private float spin = Float.NaN;

    private Build(Plan plan) {
        List<Map.Entry<BlockPos, BlockState>> all = new ArrayList<>(plan.blocks.entrySet());
        java.util.Set<BlockPos> full = new java.util.HashSet<>();
        for (var e : all) if (Shape.of(e.getValue()).full) full.add(e.getKey());
        for (Plan o : plan.others) o.blocks.forEach((p, s) -> { if (Shape.of(s).full) full.add(p); });
        all.removeIf(e -> { for (var d : net.minecraft.core.Direction.values()) if (!full.contains(e.getKey().relative(d))) return false; return true; });
        if (plan.order != null) all.sort(Comparator.comparingDouble(e -> plan.order.applyAsDouble(e.getKey())));
        size = all.size();
        at = new BlockPos[size];
        shape = new Shape[size];
        shut = new byte[size];
        for (int i = 0; i < size; i++) {
            at[i] = all.get(i).getKey();
            shape[i] = Shape.of(all.get(i).getValue());
            for (var d : net.minecraft.core.Direction.values()) if (full.contains(at[i].relative(d))) shut[i] |= 1 << d.get3DDataValue();
        }
    }

    public Build spin(float turn) { spin = turn; return this; }
    public Vec3 place(int i) { return size == 0 ? Vec3.ZERO : Vec3.atCenterOf(at[Mth.clamp(i, 0, size - 1)]); }
    public Build haze(float from, float to) { return this; }
    public Build haze(float from, float to, int rgb) { return this; }
    public int warm(int most) { return most; }
    public void close() {}

    public static final class Plan {
        private final Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
        private ToDoubleFunction<BlockPos> order;
        private Collection<Plan> others = List.of();
        public Plan set(int x, int y, int z, BlockState s) { BlockPos p = new BlockPos(x, y, z); if (s.isAir()) blocks.remove(p); else blocks.put(p, s); return this; }
        public Plan box(int x0, int y0, int z0, int x1, int y1, int z1, BlockState s) {
            for (int y = Math.min(y0, y1); y <= Math.max(y0, y1); y++) for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++)
                for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++) set(x, y, z, s);
            return this;
        }
        public Plan slice(int blocks) { return this; }
        public void each(java.util.function.BiConsumer<BlockPos, BlockState> what) { blocks.forEach(what); }
        public BlockState get(int x, int y, int z) { return blocks.get(new BlockPos(x, y, z)); }
        public Plan order(ToDoubleFunction<BlockPos> by) { order = by; return this; }
        public Plan sun(Vec3 to) { return this; }
        public Plan lift(float k) { return this; }
        public Plan beside(Plan... others) { this.others = List.of(others); return this; }
        public Build done() { return new Build(this); }
    }

    public void draw(WorldDraw w, Vec3 origin, float yaw, float scale, float built, float gone, Flight flight) {
        if (size == 0 || built <= 0 || gone >= 1 || !w.solid()) return;
        float share = flight.share(), gap = (1 - share) / size;
        int landed = built >= 1 ? size : Mth.clamp((int) ((built - share) / gap) + 1, 0, size), off = built >= 1 ? size : Mth.clamp((int) (built / gap) + 1, 0, size);
        int stay = gone <= 0 ? size : size - Mth.clamp((int) (gone / gap) + 1, 0, size), left = gone <= 0 ? size : size - Mth.clamp((int) ((gone - share) / gap) + 1, 0, size);
        int stands = Math.min(landed, stay);
        Matrix4f base = new Matrix4f().rotateY(-yaw * Mth.DEG_TO_RAD).scale(scale);
        if (!Float.isNaN(spin)) base.rotateZ(spin).translate(-0.5F, -0.5F, -0.5F);
        for (int i = 0; i < Math.min(off, left); i++) {
            BlockPos p = at[i];
            if (i < stands) { Raster.box(base, origin, p.getX(), p.getY(), p.getZ(), shape[i].box, shape[i].rgb, shut[i], yaw == 0 && Float.isNaN(spin) ? scale : 0); continue; }
            boolean leaving = i >= stay;
            float k = Ease.clamp(leaving ? (gone - (size - 1 - i) * gap) / share : (built - i * gap) / share);
            float big = leaving ? flight.leaveSize(p, i, k) : flight.size(p, i, k);
            if (big < 0.01F) continue;
            Vec3 o = leaving ? flight.leave(p, i, size, k) : flight.offset(p, i, size, k);
            Matrix4f m = new Matrix4f(base).translate((float) (p.getX() + 0.5 + o.x), (float) (p.getY() + 0.5 + o.y), (float) (p.getZ() + 0.5 + o.z))
                    .rotateY(leaving ? flight.leaveTurn(p, i, k) : flight.turn(p, i, k)).scale(big).translate(-0.5F, -0.5F, -0.5F);
            Raster.box(m, origin, 0, 0, 0, shape[i].box, shape[i].rgb, 0, 0);
        }
    }
}
