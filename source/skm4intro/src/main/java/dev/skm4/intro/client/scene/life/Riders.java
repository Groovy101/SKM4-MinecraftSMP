package dev.skm4.intro.client.scene.life;

import dev.skm4.intro.client.*;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.animal.horse.Variant;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Two riders at full gallop, the camera flies along beside them. They jump over bales of straw and a hen that does not move for anybody. */
public final class Riders extends Part {
    private static final float SPEED = 7.6F;
    private static final int RUN = 44;
    /** Seconds in the air, and the moment (in beats) when the first one is highest. */
    private static final float AIR = 1.12F, TOP = 4.5F, HIGH = 1.75F;

    private Horse brown, white;
    private Chicken hen;
    /** The way: starts at from, goes along this unit vector. side: where the camera is. */
    private Vec3 from, along, side;
    /** Height of the ground under the way for each block of it, softened. */
    private final float[] height = new float[RUN + 1];
    private final float[] eyes = new float[RUN + 1], calm = new float[RUN + 1];
    /** No land that horses can gallop over: they get a road of planks. */
    private boolean road;
    private float roadY, closer;
    private Stage.Spot spot;

    @Override public void prepare(Set set, Stage.Spot spot) {
        this.set = set;
        this.spot = spot;
        Stage st = set.stage;
        float least = Float.MAX_VALUE;
        float far = Math.min(st.reach * 0.7F, 56);
        for (float x = -far; x <= far; x += 7) for (float z = -far; z <= far; z += 7) for (int d = 0; d < 16; d++) {
            Vec3 dir = Rail.around(Vec3.ZERO, d * 22.5F, 1, 0), middle = st.heart.add(x, 0, z), a = middle.subtract(dir.scale(RUN / 2.0));
            if (middle.add(dir.scale(RUN / 2.0)).subtract(st.heart).horizontalDistance() > st.reach || a.subtract(st.heart).horizontalDistance() > st.reach) continue;
            for (int s = -1; s <= 1; s += 2) {
                Vec3 out = new Vec3(-dir.z * s, 0, dir.x * s);
                float cost = trouble(st, a, dir, out, least) + (float) middle.subtract(st.heart).horizontalDistance() * 0.01F;
                if (cost < least) { least = cost; from = a; along = dir; side = out; }
            }
        }
        road = from == null || least > 14;
        if (road) {
            // Straight along the grid, so that the planks lie well.
            least = Float.MAX_VALUE;
            for (int d = 0; d < 4; d++) for (int off = -24; off <= 24; off += 8) for (int s = -1; s <= 1; s += 2) {
                Vec3 dir = Rail.around(Vec3.ZERO, d * 90, 1, 0), out = new Vec3(-dir.z * s, 0, dir.x * s);
                Vec3 a = new Vec3(Math.floor(st.heart.x) + 0.5, 0, Math.floor(st.heart.z) + 0.5).subtract(dir.scale(RUN / 2.0)).add(out.scale(off));
                float high = -1000, low = 1000;
                for (int i = 0; i <= RUN; i += 2) for (int j = -1; j <= 8; j += 3) { Vec3 p = a.add(dir.scale(i)).add(out.scale(j)); high = Math.max(high, j < 2 ? st.top(p.x, p.z) : st.top(p.x, p.z) - 1.5F); low = Math.min(low, st.ground(p.x, p.z)); }
                float cost = high - low + Math.abs(off) * 0.05F;
                if (cost < least) { least = cost; from = a; along = dir; side = out; roadY = Mth.ceil(high) + 1; }
            }
        }
        along = new Vec3(Math.round(along.x * 1e6) / 1e6, 0, Math.round(along.z * 1e6) / 1e6);
        float[] raw = new float[RUN + 1], lens = new float[RUN + 1];
        for (int i = 0; i <= RUN; i++) {
            Vec3 p = from.add(along.scale(i)), q = p.add(side.scale(6));
            raw[i] = road ? roadY : Math.max(st.ground(p.x, p.z), Math.max(st.ground(p.x + side.x * 0.8, p.z + side.z * 0.8), st.ground(p.x - side.x * 1.6, p.z - side.z * 1.6)));
            lens[i] = Math.max(raw[i], st.ground(q.x, q.z) + 0.2F);
            // High enough to see the hooves over a ledge in between.
            if (!road) for (int r = 2; r <= 5; r++) { Vec3 g = p.add(side.scale(r)); lens[i] = Math.max(lens[i], raw[i] - 0.6F + Math.min(2.6F, (st.ground(g.x, g.z) - raw[i] - 0.2F) * 6 / (r - 0.8F))); }
            // Over tall grass, not through it.
            float grass = 0;
            for (float r = 3; r <= 7; r += 1) for (int up = 0; up < 2; up++) {
                Vec3 g = p.add(side.scale(r));
                double y = st.ground(g.x, g.z) + up + 0.5;
                if (y > raw[i] - 1 && !st.level.getBlockState(BlockPos.containing(g.x, y, g.z)).isAir()) grass = Math.max(grass, 0.35F + 0.75F * up);
            }
            if (!road) lens[i] += grass;
        }
        soften(raw, height, road ? 0 : 3);
        soften(lens, eyes, 9);
        soften(raw, calm, 9);
        // Closer when something stands between the camera and them.
        closer = 1;
        for (float c = 1; c > 0.55F; c -= 0.14F) {
            int blocked = 0;
            for (float t = 0; t <= LENGTH; t += 0.4F) {
                Vec3 e = eye(t, c), h = path(t).add(0, 1.8, 0);
                if (!st.sees(e, h) || !st.sees(h, e) || !st.level.getBlockState(BlockPos.containing(e)).isAir()) blocked++;
            }
            closer = c;
            if (blocked == 0) break;
        }
    }

    private static void soften(float[] in, float[] out, int r) {
        for (int i = 0; i < in.length; i++) {
            float sum = 0, all = 0;
            for (int d = -r; d <= r; d++) { float w = r + 1 - Math.abs(d); sum += w * in[Mth.clamp(i + d, 0, in.length - 1)]; all += w; }
            out[i] = sum / all;
        }
    }

    /** How bad this line is: steps, water, trees on the way and between the way and the camera. */
    private static float trouble(Stage st, Vec3 a, Vec3 dir, Vec3 out, float enough) {
        float sum = 0, before = Float.NaN, first = 0;
        for (int i = 2; i <= RUN - 4 && sum < enough; i += 2) {
            Vec3 p = a.add(dir.scale(i));
            float y = st.ground(p.x, p.z);
            if (Float.isNaN(before)) first = y; else sum += Math.max(0, Math.abs(y - before) - 0.6F) * 1.6F;
            sum += Math.max(0, Math.abs(y - first) - 5) * 0.3F;
            before = y;
            if (st.water(p.x, p.z)) sum += 1.6F;
            for (int s = -1; s <= 1; s += 2) if (st.top(p.x + out.x * s, p.z + out.z * s) > y + 1.2F) sum += 1.3F;
            for (float r = 3; r <= 7; r += 2) { Vec3 q = p.add(out.scale(r)); if (st.top(q.x, q.z) > y + 1.6F) sum += 0.8F; else if (st.ground(q.x, q.z) > y + 0.6F) sum += 0.35F; else if (!st.level.getBlockState(BlockPos.containing(q.x, y + 1.5, q.z)).isAir()) sum += 0.3F; }
        }
        return sum;
    }

    private static float at(float[] y, float s) {
        s = Mth.clamp(s, 0, RUN - 0.001F);
        int i = (int) s;
        float k = s - i;
        return Mth.lerp(k * k * (3 - 2 * k), y[i], y[i + 1]);
    }

    private static float way(float t) { return 3 + SPEED * t; }
    private Vec3 path(float t) { Vec3 p = from.add(along.scale(way(t))); return new Vec3(p.x, at(height, way(t)), p.z); }

    private Vec3 eye(float t, float c) {
        float k = Ease.glide(t / LENGTH), s = way(t) + 1.2F + 3.4F * k, y = at(eyes, s) + 1.0F + 0.35F * k;
        Vec3 p = from.add(along.scale(s)).add(side.scale((6.4 - 1.1 * k) * c));
        return new Vec3(p.x, Math.max(y, set.stage.ground(p.x, p.z) + 0.4), p.z);
    }

    @Override public View camera(float t) {
        float k = Ease.glide(t / LENGTH), s = way(t) + 0.3F - 0.35F * k;
        Vec3 aim = from.add(along.scale(s));
        // Follows the jump only halfway, so that they really rise in the picture.
        float up = 0.4F * jump(t);
        return View.at(eye(t, closer), new Vec3(aim.x, at(calm, s) + 1.65 + up, aim.z), Math.min(80, 46 / (0.35F + 0.65F * closer))).breathe(t * 1.6F, 1.3F);
    }

    /** Height above the ground of the first rider; the second comes a little later. */
    private static float jump(float t) { return HIGH * Moves.arc((t - TOP * BEAT) / AIR + 0.5F); }

    @Override public void enter() {
        brown = horse(Variant.CHESTNUT);
        white = horse(Variant.WHITE);
        hen = set.cast.extra(EntityType.CHICKEN);
    }

    private Horse horse(Variant v) {
        Horse h = set.cast.extra(EntityType.HORSE);
        h.setVariant(v);
        // The game only lets the server saddle a horse. The number under which it notes that is the one that changes when it is tamed.
        h.setTamed(true);
        List<SynchedEntityData.DataValue<?>> now = h.getEntityData().getNonDefaultValues();
        if (now != null) for (var d : now) if (d.serializer() == EntityDataSerializers.BYTE && d.value() instanceof Byte f && f == 2)
            h.getEntityData().assignValues(List.of(new SynchedEntityData.DataValue<>(d.id(), EntityDataSerializers.BYTE, (byte) 6)));
        return h;
    }

    @Override public void away() { Warp.away(brown); Warp.away(white); Warp.away(hen); }

    @Override public void pose(Pupils p, float t, float b) {
        ride(brown, p.aiman, t, 0.75F, 0, true);
        ride(white, p.balqis, t, -1.2F, 2.7F, false);
        float s = way(TOP * BEAT), dt = t - TOP * BEAT;
        Vec3 nest = from.add(along.scale(s)).add(side.scale(0.35));
        float yaw = yaw(side);
        // It only ducks its head and looks after them.
        Cast.put(hen, new Vec3(nest.x, at(height, s) + 1.0, nest.z), yaw, 0, 0, 0);
        hen.yHeadRot = hen.yHeadRotO = yaw - (yawOf(1) - yaw) * Ease.smooth(dt, -1, -0.3F) * 0.6F * (1 - 2 * Ease.smooth(dt, -0.1F, 0.5F));
        Warp.of(hen).reset().squash(1 - 0.3F * Ease.window(dt, -0.3F, -0.05F, 0.35F, 0.6F));
    }

    private static float yaw(Vec3 d) { return (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90; }
    private float yawOf(int forward) { float a = yaw(side), f = yaw(along.scale(forward)); return a + Mth.wrapDegrees(f - a); }

    /** out: how far towards the camera, behind: blocks behind the first. */
    private void ride(Horse h, Actor who, float t, float out, float behind, boolean first) {
        float s = way(t) - behind, when = t - TOP * BEAT - behind / SPEED, k = when / AIR + 0.5F;
        boolean flying = k > 0 && k < 1;
        // One leap of the gallop is 3.8 blocks, and it lands on its feet after the jump.
        float leap = s / 3.8F * Mth.TWO_PI, up = flying ? HIGH * Moves.arc(k) : 0, bound = flying ? 0 : 0.13F * (0.5F + 0.5F * Mth.sin(leap));
        float ready = Ease.window(when, -AIR / 2 - 0.3F, -AIR / 2 - 0.08F, -AIR / 2 - 0.05F, -AIR / 2 + 0.05F);
        float pitch = flying ? Mth.lerp(Ease.smooth(k), -27, 24) : 4.5F * Mth.cos(leap) - 5 * ready + 9 * Moves.wobble(when - AIR / 2) * (when > AIR / 2 ? 1 : 0);
        Vec3 p = from.add(along.scale(s)).add(side.scale(out));
        Vec3 ground = new Vec3(p.x, at(height, s), p.z), feet = ground.add(0, up + bound, 0);
        float yaw = yaw(along);
        // In the air the legs stay stretched.
        float gait = (s / 3.8F) * Mth.TWO_PI / 0.6662F, stretched = (float) (Math.round((way(TOP * BEAT)) / 3.8F) * Mth.TWO_PI / 0.6662F);
        Cast.put(h, feet, yaw, flying ? -10 : 6 * Mth.sin(leap + 1), flying ? stretched : gait, flying ? 0.75F : 1);
        Warp.of(h).reset().scale(1, flying ? 1 + 0.05F * Moves.arc(k) : 1 - 0.09F * ready - 0.12F * Moves.wobble(when - AIR / 2) * (when > AIR / 2 ? 1 : 0)).turn(pitch, 0, 0, 0.9F);

        // The rider sits on the turning horse and lifts out of the saddle at the top.
        float a = pitch * Mth.DEG_TO_RAD, light = flying ? 0.32F * Moves.arc((k - 0.15F) / 0.95F) : 0.05F * Mth.sin(leap - 0.7F);
        double seat = 0.80 - 0.9 + light, x = -0.12;
        Vec3 fwd = along.scale(x * Mth.cos(a) + seat * Mth.sin(a));
        Vec3 on = feet.add(fwd).add(0, 0.9 + seat * Mth.cos(a) - x * Mth.sin(a), 0);
        who.put(on, yaw).hold(null, null);
        float joy = first ? Ease.window(when, -AIR / 2, -0.15F, AIR * 0.55F, AIR * 0.8F) : Ease.window(when, -AIR / 2, 0, AIR * 0.6F, AIR * 0.9F);
        var seated = Moves.ride(flying ? 0.4F : Mth.sin(leap - 0.7F));
        who.gesture(Moves.mix(seated, Moves.both(seated, first ? Moves.cheer(t) : Moves.wave(t)), joy));
        who.turn(pitch * 0.8F, 0, 0, 0);
        who.squash(1 + (flying ? 0.05F : -0.1F * Moves.wobble(when - AIR / 2) * (when > AIR / 2 ? 1 : 0)));
        float toward = yaw(side), off = Mth.wrapDegrees(toward - yaw);
        who.look(yaw + off * (first ? 0.25F + 0.4F * joy : 0.35F + 0.25F * Ease.smooth(t, 2.6F, 3.4F)), -4);
    }

    @Override public void draw(WorldDraw w, float t, float b) {
        float now = way(t), s = way(TOP * BEAT);
        if (w.solid()) {
            Vec3 bale = from.add(along.scale(s));
            int light = Bits.light(w, new Vec3(bale.x, at(height, s) + 1, bale.z));
            float turn = -yaw(along);
            BlockState hay = Blocks.HAY_BLOCK.defaultBlockState().setValue(RotatedPillarBlock.AXIS, net.minecraft.core.Direction.Axis.X);
            for (int i = -2; i <= 2; i++) {
                Vec3 p = bale.add(side.scale(i * 1.0));
                Bits.block(w, hay, new Vec3(p.x, at(height, s) - 0.02, p.z), 1, 1, turn, 0, light);
            }
            if (road) for (int i = Math.max(-4, (int) now - 16); i <= (int) now + 20; i++) {
                for (int j = -2; j <= 2; j++) {
                    Vec3 p = from.add(along.scale(i)).add(side.scale(j));
                    Bits.block(w, (Math.abs(j) == 2 ? Blocks.STRIPPED_DARK_OAK_WOOD : Blocks.SPRUCE_PLANKS).defaultBlockState(), new Vec3(p.x, roadY - 1, p.z), 1, 1, 0, 0, light);
                }
                if (Math.floorMod(i, 6) == 0) for (int j = -2; j <= 2; j += 4) for (int y = 0; y < 4; y++) {
                    Vec3 p = from.add(along.scale(i)).add(side.scale(j));
                    if (roadY - 2 - y > set.stage.ground(p.x, p.z) - 2) Bits.block(w, Blocks.DARK_OAK_FENCE.defaultBlockState(), new Vec3(p.x, roadY - 2 - y, p.z), 1, 1, 0, 0, light);
                }
            }
        }
        // Every hoofbeat throws up a little dust that stays behind.
        int rgb = road ? 0xD8C8A8 : 0xD6CDB0;
        for (int i = 0; i < 9; i++) {
            float hoof = (Mth.floor(now / 1.9F) - i) * 1.9F, dt = (now - hoof) / SPEED;
            boolean over = Math.abs(hoof - s) < SPEED * AIR / 2;
            if (hoof < 0 || over) continue;
            Vec3 p = from.add(along.scale(hoof - 0.5)).add(side.scale((i & 1) == 0 ? 0.75 : -1.1));
            Bits.dust(w, new Vec3(p.x, at(height, hoof), p.z), 1.0F, dt / 1.3F, 6, Mth.floor(now / 1.9F) - i, rgb);
        }
        float land = t - TOP * BEAT - AIR / 2;
        Vec3 p = from.add(along.scale(way(TOP * BEAT + AIR / 2))).add(side.scale(0.75));
        Bits.dust(w, new Vec3(p.x, at(height, way(TOP * BEAT + AIR / 2)), p.z), 2.2F, land / 1.1F, 20, 77, rgb);
        // Straw that they have brushed off.
        Vec3 straw = from.add(along.scale(s));
        Bits.dust(w, new Vec3(straw.x, at(height, s) + 1.1, straw.z), 1.1F, (t - TOP * BEAT + 0.1F) / 0.9F, 14, 5, 0xE8C85A);
    }

    @Override public float sun(float t) { return 24000 + 500 + t * 20; }
    @Override public Look.Grade grade(float t) { return Look.PLAIN.warmth(0.4F).focus(6, 0.3F); }

    @Override public void sounds(Cues c) {
        for (int i = 0; i < 16; i++) { float at = i * 0.5F + (i & 1) * 0.12F, t = at * BEAT; if (Math.abs(t - TOP * BEAT) > AIR / 2) c.at(at, () -> sound(SoundEvents.HORSE_GALLOP, path(t), 1, 0.45F)); }
        c.at(TOP - AIR / 2 / BEAT, () -> sound(SoundEvents.HORSE_JUMP, path(TOP * BEAT), 1, 0.7F));
        c.at(TOP + 0.3F, () -> sound(SoundEvents.CHICKEN_AMBIENT, path(TOP * BEAT), 1, 1));
        c.at(TOP + AIR / 2 / BEAT, () -> sound(SoundEvents.HORSE_LAND, path(TOP * BEAT + 0.6F), 1, 0.7F));
    }
}
