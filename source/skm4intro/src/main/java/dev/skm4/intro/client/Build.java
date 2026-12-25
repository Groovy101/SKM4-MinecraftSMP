package dev.skm4.intro.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToDoubleFunction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;

/**
 * Something made of blocks that only this film sees. The blocks fly in one by one and can fall apart again.
 * Everything about a block is worked out once in Plan.done(), which may also run in the background. What stands is drawn from the memory of the graphics card in slices of the
 * building order, only blocks that are on their way are written anew for every picture. So any moment can be drawn without knowing the one before.
 */
public final class Build {
    /** How one block gets to its place. */
    public interface Flight {
        /** k: 0 to 1 on the way in, for the block at p with index i of n. Returns the offset from its place, in blocks. */
        Vec3 offset(BlockPos p, int i, int n, float k);

        /** The part of the whole time that one block needs. Small: few are in the air at once. */
        default float share() { return 0.2F; }
        /** Radians that it is still turned. */
        default float turn(BlockPos p, int i, float k) { float r = 1 - k; return r * r * (1.5F + 4 * Ease.noise(i, 5)); }
        default float size(BlockPos p, int i, float k) { return Ease.out(k * 4); }

        /** The same for the way out: thrown outwards, then falling, and getting smaller. */
        default Vec3 leave(BlockPos p, int i, int n, float k) {
            float a = Ease.noise(i, 1) * Mth.TWO_PI, r = k * (2 + 5 * Ease.noise(i, 2));
            return new Vec3(Mth.cos(a) * r, k * (4 + 5 * Ease.noise(i, 3)) - 16 * k * k, Mth.sin(a) * r);
        }
        default float leaveTurn(BlockPos p, int i, float k) { return k * (2 + 5 * Ease.noise(i, 5)); }
        default float leaveSize(BlockPos p, int i, float k) { return 1 - k * k; }
    }

    /** So many blocks go to the graphics card together. */
    private final int cut;
    /** The ones that hold memory of the graphics card at the moment. */
    private static final java.util.Set<Build> HELD = new java.util.HashSet<>();

    static {
        // However the film ends: nothing stays behind in the graphics card.
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> { if (!HELD.isEmpty() && !Intro.playing()) for (Build b : List.copyOf(HELD)) b.close(); });
    }

    public final int size;
    private final BlockPos[] at;
    private final Shape[] shape;
    /** For every side of every block: colour and light of its corners, and the index of the block that hides it (-1: nothing does). */
    private final int[][] color, light, near;
    private final Vec3 sun;
    private final VertexBuffer[][] slices;
    private final boolean[] made;
    private final boolean glass;
    private float hazeFrom = Float.NaN, hazeTo;
    /** Colour of the haze, or -1: the one of the game, warmed by the morning. */
    private int hazeColor = -1;

    private Build(Plan plan) {
        List<Map.Entry<BlockPos, BlockState>> all = new ArrayList<>(plan.blocks.entrySet());
        sun = plan.sun;
        cut = plan.cut;
        Room room = new Room(plan);
        // What nobody can ever see isn't built at all.
        all.removeIf(e -> room.buried(e.getKey()));
        if (plan.order != null) all.sort(Comparator.comparingDouble(e -> plan.order.applyAsDouble(e.getKey())));
        size = all.size();
        at = new BlockPos[size];
        shape = new Shape[size];
        color = new int[size][];
        light = new int[size][];
        near = new int[size][];
        Map<BlockPos, Integer> index = new java.util.HashMap<>(size * 2);
        boolean seeThrough = false;
        for (int i = 0; i < size; i++) {
            at[i] = all.get(i).getKey();
            shape[i] = Shape.of(all.get(i).getValue(), at[i]);
            index.put(at[i], i);
            for (Shape.Side s : shape[i].sides) seeThrough |= s.layer() == Shape.GLASS;
        }
        glass = seeThrough;
        for (int i = 0; i < size; i++) {
            int n = shape[i].sides.length;
            color[i] = new int[n * 4];
            light[i] = new int[n * 4];
            near[i] = new int[n];
            for (int q = 0; q < n; q++) {
                Shape.Side s = shape[i].sides[q];
                Integer other = s.cull() == null ? null : index.get(at[i].relative(s.cull()));
                near[i][q] = other != null && shape[other].full ? other : -1;
                room.paint(at[i], shape[i], s, color[i], light[i], q * 4);
            }
        }
        slices = new VertexBuffer[(size + cut - 1) / cut][];
        made = new boolean[slices.length];
    }

    private float spin = Float.NaN;
    /** From now on it turns like the sails of a mill: around a line towards its south through the middle of the block 0 0 0, which is then at the origin. Radians. */
    public Build spin(float turn) { spin = turn; return this; }

    /** The middle of a block, as seen by the building. */
    public Vec3 place(int i) { return size == 0 ? Vec3.ZERO : Vec3.atCenterOf(at[Mth.clamp(i, 0, size - 1)]); }

    /** Haze of its own instead of the game's, which only reaches as far as the land. Distances in blocks. */
    public Build haze(float from, float to) { hazeFrom = from; hazeTo = to; return this; }
    public Build haze(float from, float to, int rgb) { hazeColor = rgb; return haze(from, to); }

    public static final class Plan {
        private final Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
        private ToDoubleFunction<BlockPos> order;
        private Vec3 sun;
        private float lift;
        private int cut = 256;
        private Collection<Plan> others = List.of();

        public Plan set(int x, int y, int z, BlockState s) {
            BlockPos p = new BlockPos(x, y, z);
            if (s.isAir()) blocks.remove(p); else blocks.put(p, s);
            return this;
        }

        public Plan box(int x0, int y0, int z0, int x1, int y1, int z1, BlockState s) {
            for (int y = Math.min(y0, y1); y <= Math.max(y0, y1); y++) for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++)
                for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++) set(x, y, z, s);
            return this;
        }

        /** Large things that stand still are drawn faster in larger pieces. */
        public Plan slice(int blocks) { cut = blocks; return this; }

        public void each(java.util.function.BiConsumer<BlockPos, BlockState> what) { blocks.forEach(what); }

        public BlockState get(int x, int y, int z) { return blocks.get(new BlockPos(x, y, z)); }

        /** The ones with the smallest number come first. Without this: in the order in which they were set. */
        public Plan order(ToDoubleFunction<BlockPos> by) { order = by; return this; }

        /** Lit from this direction (as seen by the building, before it is turned), with shadows. Without this: like the game's own land. */
        public Plan sun(Vec3 to) { sun = to.normalize(); return this; }

        /** 0 to 1: how much brighter and paler than real its shadows are. At 0.5 and above it shines by itself, like clouds. */
        public Plan lift(float k) { lift = k; return this; }

        /** Others at the same origin that throw their shadows on this one. */
        public Plan beside(Plan... others) { this.others = List.of(others); return this; }

        /** Fences and panes reach out to their neighbours. */
        private void connect() {
            blocks.replaceAll((p, s) -> {
                if (!(s.getBlock() instanceof CrossCollisionBlock)) return s;
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    BlockState o = blocks.get(p.relative(d));
                    s = s.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(d),
                            o != null && (o.getBlock() instanceof CrossCollisionBlock || o.isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)));
                }
                return s;
            });
        }

        public Build done() { connect(); return new Build(this); }
    }

    /** How light falls between the blocks: what is dark, where the sky reaches, where lamps shine, where the sun doesn't. */
    private static final class Room {
        final int x0, y0, z0, w, h, d;
        final byte[] what, sky, lamp, lit;
        final Vec3 sun;
        final float lift;
        static final int FULL = 1, DARK = 2, SHADOW = 4;

        Room(Plan plan) {
            sun = plan.sun;
            lift = plan.lift;
            List<Plan> all = new ArrayList<>(plan.others);
            all.add(plan);
            int[] lo = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE}, hi = {-Integer.MAX_VALUE, -Integer.MAX_VALUE, -Integer.MAX_VALUE};
            for (Plan o : all) for (BlockPos p : o.blocks.keySet()) {
                lo[0] = Math.min(lo[0], p.getX()); lo[1] = Math.min(lo[1], p.getY()); lo[2] = Math.min(lo[2], p.getZ());
                hi[0] = Math.max(hi[0], p.getX()); hi[1] = Math.max(hi[1], p.getY()); hi[2] = Math.max(hi[2], p.getZ());
            }
            if (lo[0] > hi[0]) { Arrays.fill(lo, 0); Arrays.fill(hi, 0); }
            x0 = lo[0] - 2; y0 = lo[1] - 2; z0 = lo[2] - 2;
            w = hi[0] - x0 + 3; h = hi[1] - y0 + 3; d = hi[2] - z0 + 3;
            what = new byte[w * h * d];
            sky = new byte[what.length];
            lamp = new byte[what.length];
            lit = new byte[what.length];
            int[] queue = new int[what.length];
            int n = 0;
            for (Plan o : all) for (var e : o.blocks.entrySet()) {
                Shape s = Shape.of(e.getValue(), 0);
                int i = index(e.getKey().getX(), e.getKey().getY(), e.getKey().getZ());
                what[i] = (byte) ((s.full ? FULL : 0) | (s.dark ? DARK : 0) | (s.shadow ? SHADOW : 0));
                if (s.glow > 0) { lamp[i] = (byte) s.glow; queue[n++] = i; }
            }
            flood(lamp, queue, n, false);
            n = 0;
            for (int z = 0; z < d; z++) for (int x = 0; x < w; x++) for (int y = h - 1; y >= 0; y--) {
                int i = (z * h + y) * w + x;
                if ((what[i] & DARK) != 0) break;
                sky[i] = 15;
                queue[n++] = i;
            }
            flood(sky, queue, n, true);
        }

        private int index(int x, int y, int z) {
            x -= x0; y -= y0; z -= z0;
            return x < 0 || y < 0 || z < 0 || x >= w || y >= h || z >= d ? -1 : (z * h + y) * w + x;
        }

        /** Light gets one weaker with every block that it goes on. */
        private void flood(byte[] of, int[] queue, int n, boolean open) {
            int[] step = {1, -1, w, -w, w * h, -w * h};
            // Every place comes in once per level at most, and going by levels it is right the first time.
            it.unimi.dsi.fastutil.ints.IntArrayFIFOQueue q = new it.unimi.dsi.fastutil.ints.IntArrayFIFOQueue(Math.max(16, n));
            for (int i = 0; i < n; i++) if (!open || edge(queue[i])) q.enqueue(queue[i]);
            while (!q.isEmpty()) {
                int i = q.dequeueInt(), next = of[i] - 1, x = i % w;
                if (next <= 0) continue;
                for (int j = 0; j < 6; j++) {
                    int k = i + step[j];
                    if (k < 0 || k >= of.length || j == 0 && x == w - 1 || j == 1 && x == 0 || of[k] >= next || (what[k] & DARK) != 0) continue;
                    of[k] = (byte) next;
                    q.enqueue(k);
                }
            }
        }

        /** Under open sky, but next to a place that isn't. */
        private boolean edge(int i) {
            int x = i % w, y = i / w % h, z = i / w / h;
            return x > 0 && sky[i - 1] == 0 || x < w - 1 && sky[i + 1] == 0 || y > 0 && sky[i - w] == 0 || z > 0 && sky[i - w * h] == 0 || z < d - 1 && sky[i + w * h] == 0;
        }

        boolean full(int x, int y, int z) { int i = index(x, y, z); return i >= 0 && (what[i] & FULL) != 0; }

        boolean buried(BlockPos p) {
            for (Direction o : Direction.values()) if (!full(p.getX() + o.getStepX(), p.getY() + o.getStepY(), p.getZ() + o.getStepZ())) return false;
            return true;
        }

        /** Of a place that light can't enter itself (a stair, a slab) the brightest neighbour counts. */
        private int level(byte[] of, int none, int x, int y, int z) {
            int i = index(x, y, z);
            if (i < 0) return none;
            if ((what[i] & DARK) == 0) return of[i];
            int most = 0;
            for (Direction o : Direction.values()) {
                int j = index(x + o.getStepX(), y + o.getStepY(), z + o.getStepZ());
                most = Math.max(most, j < 0 ? none : of[j]);
            }
            return most;
        }

        /** Follows the light back towards the sun until something is in the way. */
        private boolean sunny(int x, int y, int z) {
            int i = index(x, y, z);
            if (i < 0) return true;
            if (lit[i] == 0) lit[i] = (byte) (blocked(x, y, z) ? 1 : 2);
            return lit[i] == 2;
        }

        private boolean blocked(int x, int y, int z) {
            int sx = sun.x < 0 ? -1 : 1, sy = sun.y < 0 ? -1 : 1, sz = sun.z < 0 ? -1 : 1;
            double dx = 1 / Math.max(1.0e-6, Math.abs(sun.x)), dy = 1 / Math.max(1.0e-6, Math.abs(sun.y)), dz = 1 / Math.max(1.0e-6, Math.abs(sun.z)), tx = dx / 2, ty = dy / 2, tz = dz / 2;
            for (int n = 0; n < 90; n++) {
                if (tx <= ty && tx <= tz) { x += sx; tx += dx; } else if (ty <= tz) { y += sy; ty += dy; } else { z += sz; tz += dz; }
                int i = index(x, y, z);
                if (i < 0) return false;
                if ((what[i] & SHADOW) != 0) return true;
            }
            return false;
        }

        /** Works out colour and light for the four corners of one side. */
        void paint(BlockPos p, Shape shape, Shape.Side s, int[] color, int[] light, int to) {
            Direction f = s.face();
            float[] v = s.v();
            float deep = 0;
            for (int i = 0; i < 4; i++) deep += (float) f.getAxis().choose(v[i * 5], v[i * 5 + 1], v[i * 5 + 2]) / 4;
            boolean outer = f.getAxisDirection() == Direction.AxisDirection.POSITIVE ? deep > 0.99F : deep < 0.01F, plant = !s.shade();
            int x = p.getX() + (outer && !plant ? f.getStepX() : 0), y = p.getY() + (outer && !plant ? f.getStepY() : 0), z = p.getZ() + (outer && !plant ? f.getStepZ() : 0);
            for (int i = 0; i < 4; i++) {
                int a = v[i * 5] > 0.5F ? 1 : -1, b = v[i * 5 + 1] > 0.5F ? 1 : -1, c = v[i * 5 + 2] > 0.5F ? 1 : -1;
                int shut = 0, n = 0;
                float day = 0, glow = 0, bright = 0;
                for (int j = 0; j < (plant ? 1 : 4); j++) {
                    int u = j & 1, t = j >> 1;
                    int cx = x, cy = y, cz = z;
                    switch (f.getAxis()) {
                        case X -> { cy += u * b; cz += t * c; }
                        case Y -> { cx += u * a; cz += t * c; }
                        default -> { cx += u * a; cy += t * b; }
                    }
                    if (full(cx, cy, cz)) { shut++; continue; }
                    // Behind two walls that meet there is nothing to see any more.
                    if (j == 3 && shut == 2) { shut++; continue; }
                    n++;
                    day += level(sky, 15, cx, cy, cz);
                    glow += level(lamp, 0, cx, cy, cz);
                    if (sun != null && sunny(cx, cy, cz)) bright++;
                }
                if (n == 0) n = 1;
                float ao = 1 - 0.2F * shut;
                boolean own = shape.glow > 7;
                color[to + i] = own ? 0xFF000000 | s.tint() : Shape.color(plant ? 0 : s.nx(), plant ? 1 : s.ny(), plant ? 0 : s.nz(), sun, bright / n, ao, s.tint());
                if (lift > 0) color[to + i] = Shape.mix(color[to + i], Shape.shine(s.tint(), lift), lift);
                // In the sun of the film it is brighter than the time of day would allow.
                if (sun != null) glow = Math.max(glow, Math.min(14, 5 + 22 * lift) * (n - bright) + 14 * bright);
                light[to + i] = own || lift >= 0.5F ? LightTexture.FULL_BRIGHT : Math.round(glow / n * 16) | Math.round((7.5F + day / n / 2) * 16) << 16;
            }
        }
    }

    /** origin: where block (0,0,0) goes. built: 0 nothing, 1 all of it stands. gone: 0 to 1, falls apart. */
    public void draw(WorldDraw w, Vec3 origin, float yaw, float scale, float built, float gone, Flight flight) {
        if (size == 0 || built <= 0 || gone >= 1 || !w.solid() && !glass) return;
        float share = flight.share(), gap = (1 - share) / size;
        // Blocks set off in the order of their index and leave in the opposite one, so what stands is always the first part of the list.
        int landed = built >= 1 ? size : Mth.clamp((int) ((built - share) / gap) + 1, 0, size), off = built >= 1 ? size : Mth.clamp((int) (built / gap) + 1, 0, size);
        int stay = gone <= 0 ? size : size - Mth.clamp((int) (gone / gap) + 1, 0, size), left = gone <= 0 ? size : size - Mth.clamp((int) ((gone - share) / gap) + 1, 0, size);
        int stands = Math.min(landed, stay), whole = stands == size ? slices.length : stands / cut;
        float fogFrom = RenderSystem.getShaderFogStart(), fogTo = RenderSystem.getShaderFogEnd();
        float[] fog = RenderSystem.getShaderFogColor().clone();
        try {
            if (!Float.isNaN(hazeFrom)) {
                float most = Minecraft.getInstance().gameRenderer.getDepthFar() * 0.95F, k = Math.min(1, most / hazeTo);
                RenderSystem.setShaderFogStart(hazeFrom * k);
                RenderSystem.setShaderFogEnd(hazeTo * k);
                float[] warm = hazeColor < 0 ? Heaven.warm(fog, 0.68F) : new float[] {(hazeColor >> 16 & 255) / 255F, (hazeColor >> 8 & 255) / 255F, (hazeColor & 255) / 255F};
                RenderSystem.setShaderFogColor(warm[0], warm[1], warm[2]);
            }
            if (whole > 0) standing(w, origin, yaw, scale, whole);
            if (whole * cut >= Math.max(stands, Math.min(off, left))) return;
            Swarm s = new Swarm(w, sun).in(origin, yaw, scale);
            for (int i = whole * cut; i < stands; i++)
                s.part(shape[i], at[i].getX() + 0.5F, at[i].getY() + 0.5F, at[i].getZ() + 0.5F, 0, 0, 1, color[i], light[i], near[i], stands, 1);
            for (int i = stands; i < Math.min(off, left); i++) {
                BlockPos p = at[i];
                boolean leaving = i >= stay;
                float k = Ease.clamp(leaving ? (gone - (size - 1 - i) * gap) / share : (built - i * gap) / share);
                float big = leaving ? flight.leaveSize(p, i, k) : flight.size(p, i, k);
                if (big < 0.01F) continue;
                Vec3 o = leaving ? flight.leave(p, i, size, k) : flight.offset(p, i, size, k);
                s.part(shape[i], (float) (p.getX() + 0.5 + o.x), (float) (p.getY() + 0.5 + o.y), (float) (p.getZ() + 0.5 + o.z), (int) (Ease.noise(i, 9) * 8),
                        leaving ? flight.leaveTurn(p, i, k) : flight.turn(p, i, k), big, color[i], light[i], near[i], stands, leaving ? 1 - Math.min(1, k * 4) - 0.001F : Math.min(0.999F, k * k * k));
            }
            s.draw();
        } finally {
            RenderSystem.setShaderFogStart(fogFrom);
            RenderSystem.setShaderFogEnd(fogTo);
            RenderSystem.setShaderFogColor(fog[0], fog[1], fog[2], fog[3]);
        }
    }

    private void standing(WorldDraw w, Vec3 origin, float yaw, float scale, int whole) {
        for (int i = 0; i < whole; i++) if (!made[i]) slices[i] = make(i);
        HELD.add(this);
        Matrix4f turn = new Matrix4f().rotateY(-yaw * Mth.DEG_TO_RAD).scale(scale);
        if (!Float.isNaN(spin)) turn.rotateZ(spin);
        // The offset goes in before turning, because the haze of the block shader is measured there.
        org.joml.Vector3f o = new Matrix4f(turn).invert().transformPosition((float) (origin.x - w.cam().x), (float) (origin.y - w.cam().y), (float) (origin.z - w.cam().z), new org.joml.Vector3f());
        if (!Float.isNaN(spin)) o.sub(0.5F, 0.5F, 0.5F);
        float from = RenderSystem.getShaderFogStart(), to = RenderSystem.getShaderFogEnd();
        for (int layer = w.solid() ? 0 : Shape.GLASS; layer <= (w.solid() ? 1 : Shape.GLASS); layer++) {
            var type = Shape.LAYERS[layer];
            type.setupRenderState();
            RenderSystem.setShaderFogStart(from / scale);
            RenderSystem.setShaderFogEnd(to / scale);
            var shader = RenderSystem.getShader();
            Matrix4f view = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(w.pose().last().pose()).mul(turn);
            if (shader.CHUNK_OFFSET == null) view.translate(o); else shader.CHUNK_OFFSET.set(o.x, o.y, o.z);
            shader.setDefaultUniforms(VertexFormat.Mode.QUADS, view, RenderSystem.getProjectionMatrix(), Minecraft.getInstance().getWindow());
            shader.apply();
            for (int i = 0; i < whole; i++) if (slices[i][layer] != null) { slices[i][layer].bind(); slices[i][layer].draw(); }
            if (shader.CHUNK_OFFSET != null) shader.CHUNK_OFFSET.set(0F, 0F, 0F);
            shader.clear();
            VertexBuffer.unbind();
            type.clearRenderState();
            RenderSystem.setShaderFogStart(from);
            RenderSystem.setShaderFogEnd(to);
        }
    }

    private VertexBuffer[] make(int slice) {
        VertexBuffer[] out = new VertexBuffer[3];
        int from = slice * cut, end = Math.min(size, from + cut);
        for (int layer = 0; layer < 3; layer++) {
            try (ByteBufferBuilder memory = new ByteBufferBuilder(1 << 18)) {
                BufferBuilder b = new BufferBuilder(memory, VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
                for (int i = from; i < end; i++) for (int q = 0; q < shape[i].sides.length; q++) {
                    Shape.Side s = shape[i].sides[q];
                    // A neighbour of a later slice may not have arrived yet, so the side towards it is there.
                    if (s.layer() != layer || near[i][q] >= 0 && near[i][q] < end) continue;
                    for (int j = 0; j < 4; j++) b.addVertex(at[i].getX() + s.v()[j * 5], at[i].getY() + s.v()[j * 5 + 1], at[i].getZ() + s.v()[j * 5 + 2],
                            color[i][q * 4 + j], s.v()[j * 5 + 3], s.v()[j * 5 + 4], 0, light[i][q * 4 + j], s.nx(), s.ny(), s.nz());
                }
                MeshData mesh = b.build();
                if (mesh == null) continue;
                out[layer] = new VertexBuffer(VertexBuffer.Usage.STATIC);
                out[layer].bind();
                out[layer].upload(mesh);
                VertexBuffer.unbind();
            }
        }
        made[slice] = true;
        return out;
    }

    /** Sends a few slices to the graphics card ahead of time, so that the picture in which they are needed isn't late. Returns how many are left of the wish. */
    public int warm(int most) {
        for (int i = 0; i < slices.length && most > 0; i++) if (!made[i]) { slices[i] = make(i); most--; }
        HELD.add(this);
        return most;
    }

    /** Gives the memory of the graphics card back. Drawing it again later is fine, it only has to be sent there once more. */
    public void close() {
        for (int i = 0; i < slices.length; i++) {
            if (slices[i] != null) for (VertexBuffer b : slices[i]) if (b != null) b.close();
            slices[i] = null;
            made[i] = false;
        }
        HELD.remove(this);
    }
}
