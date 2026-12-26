package dev.skm4.intro.client.scene.life;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.skm4.intro.client.*;
import dev.skm4.intro.client.scene.Air;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * A calm afternoon in a long valley, in one move of the camera. One of them sows on a terrace high above it, and all that is behind her lies in the mist. The camera glides down over
 * the fields, where others work far from each other, to a cart that gets its last bale. The cart rolls off to the village; the camera rises, the mist lifts, and there is the
 * whole valley, which by then has turned to gold from one end to the other.
 */
public final class Fields extends Part {
    private static final ItemStack HOE = new ItemStack(Items.IRON_HOE), SEEDS = new ItemStack(Items.WHEAT_SEEDS), WATER = new ItemStack(Items.WATER_BUCKET);
    /** In the afternoon the light comes from the left, and low. */
    private static final float TIME = 10700;
    /** Everything here is counted in beats of the song (s), there are 22. */
    public static final float SONG = Film.BAR / 3, ALL = 22;
    /** The last bale is thrown up to the cart, and it rolls off. */
    private static final float THROWN = 9.7F, OFF = 11.6F;

    private static final int TILL = 0, SOW = 1, POUR = 2, CUT = 3, CARRY = 4;
    /** All over the valley, one here and one there: x, z, where they face, what they do. */
    private static final int[][] JOBS = {
            {-31, 14, -90, TILL}, {31, -6, 180, SOW}, {-34, -12, 0, POUR}, {12, -19, -90, TILL}, {29, -24, 180, CUT}, {-10, -36, -90, SOW}, {9, -53, 90, POUR}, {-33, -68, -90, CUT},
            {-7, -78, 90, CUT}, {39, -84, 0, TILL}, {-31, -100, -90, SOW}, {10, -100, 90, CUT}, {-14, -24, -90, CARRY}, {21, -56, 90, CARRY}, {-12, -82, -90, CARRY},
            {-54, -14, 180, CUT}, {-52, -48, 0, TILL}, {-57, -84, 180, SOW}, {-66, -30, 180, POUR}, {-68, -66, 0, CUT}, {54, -18, 180, TILL}, {52, -54, 0, CUT}, {55, -92, 180, SOW}, {66, -36, 0, CUT}, {68, -74, 180, POUR}};
    /** The carts that are on the road already, and the rafts on the river. */
    private static final float[] AHEAD = {-31, -62, -94}, AFLOAT = {-46, -104};
    private static final String[] SKINS = {"pupil_g", "pupil_b", "pupil_e", "pupil_f", "pupil_a", "pupil_d", "pupil_c"};

    private Vale vale;
    private final Actor[] workers = new Actor[JOBS.length], drivers = new Actor[AHEAD.length], rafters = new Actor[AFLOAT.length];
    private final LivingEntity[] herd = new LivingEntity[9], horses = new LivingEntity[AHEAD.length + 1];

    @Override public float length() { return ALL * SONG; }
    @Override public float wordIn() { return 0.7F; }
    @Override public float wordOut() { return 3.9F; }

    @Override public void prepare(Set set, Stage.Spot spot) {
        super.prepare(set, spot);
        lift = 1;
        vale = Vale.fields(set.stage, Heaven.sun(TIME));
    }

    @Override public boolean aloft() { return true; }
    @Override public int warm(int most) { return vale.warm(most); }
    @Override public int[] sky(float t) { return new int[] {air(t), 0x7DB6EC, 0x2C70D2}; }
    @Override public void close() { vale.close(); }

    private Actor another(int i) { return set.cast.actor(SKINS[i % SKINS.length], i % SKINS.length % 2 == 1); }

    @Override public void enter() {
        int n = 0;
        for (int i = 0; i < workers.length; i++) workers[i] = another(n++);
        for (int i = 0; i < drivers.length; i++) drivers[i] = another(n++);
        for (int i = 0; i < rafters.length; i++) rafters[i] = another(n++);
        for (int i = 0; i < herd.length; i++) herd[i] = i % 2 == 0 ? set.cast.extra(EntityType.COW) : set.cast.extra(EntityType.SHEEP);
        for (int i = 0; i < horses.length; i++) horses[i] = set.cast.extra(EntityType.HORSE);
    }

    @Override public void away() {
        for (Actor[] some : new Actor[][] {workers, drivers, rafters}) for (Actor a : some) a.away();
        for (LivingEntity[] some : new LivingEntity[][] {herd, horses}) for (LivingEntity e : some) Warp.away(e);
    }

    // ---- the camera ----

    /** s, where it is, where it looks, its angle. It never turns back, and stands almost still at the end. */
    private static final double[][] WAY = {
            {-3, -5.9, 14.3, 59.4, -4.2, 12.0, 40, 48}, {0, -5.5, 14.3, 58.9, -3.6, 12.0, 40, 48}, {3, -4.5, 14.3, 57.7, -1.9, 11.7, 38, 48}, {5.5, -1.4, 13.9, 53, 2.5, 8.9, 32, 49}, {8, 6.5, 9.4, 40.5, 7.5, 3.0, 20, 50},
            {10.2, 12.6, 4.4, 28, 8.8, 1.5, 12, 50}, {12.2, 14.4, 3.3, 23, 8, 1.6, 9, 50}, {14.2, 12.8, 6.4, 22.5, 6.6, 2.6, 2, 52}, {17, 6.5, 17, 25.5, 2.8, 6.5, -14, 57}, {19.6, 1.6, 24.5, 29, 1.2, 13, -34, 60}, {22.5, 0.6, 26, 30.5, 1.6, 14.6, -38, 61}, {26, 0.2, 26.6, 31.5, 1.8, 15, -39, 61}};

    /** A soft curve through all of that, without a stop anywhere. */
    private static double way(float s, int what) {
        int i = 1;
        while (i < WAY.length - 3 && s > WAY[i + 1][0]) i++;
        double[] a = WAY[i - 1], b = WAY[i], c = WAY[i + 1], d = WAY[i + 2];
        double all = c[0] - b[0], k = (s - b[0]) / all, in = (c[what] - a[what]) / (c[0] - a[0]) * all, out = (d[what] - b[what]) / (d[0] - b[0]) * all;
        return b[what] + k * (in + k * (3 * (c[what] - b[what]) - 2 * in - out + k * (2 * (b[what] - c[what]) + in + out)));
    }

    @Override public View camera(float t) {
        float s = t / SONG;
        return View.at(vale.at(way(s, 1), way(s, 2), way(s, 3)), vale.at(way(s, 4), way(s, 5), way(s, 6)), (float) way(s, 7)).breathe(t + 7, 0.6F);
    }

    // ---- the work ----

    /** How far she has come who sows on the terrace, and the one who hoes on a lower one. */
    private static float sown(float s) { return -7.7F + 0.5F * s; }
    private static float hoed(float s) { return -19 + 0.62F * s; }
    /** How far the one has come who cuts next to the yard. */
    private static float cut(float s) { return -11.5F + 0.5F * s; }

    /** A step at every beat, and a rest in between. */
    private static float steps(float s) { float k = Mth.frac(s); return Mth.floor(s) + Ease.smooth(k, 0.35F, 0.95F); }

    /** Struck on every beat, without hurry. */
    private static float stroke(float s) { return 0.75F * Moves.blow((s - Math.round(s)) * SONG); }

    /** What somebody does all day. yaw: where they go on with it, way: how far they have come. */
    private void work(Actor a, int what, Vec3 at, float yaw, float s, int seed) {
        float t = s * SONG, now = s + 40 + (seed % 4) * 0.25F, swing = stroke(now);
        Vec3 dir = Vec3.directionFromRotation(0, yaw);
        switch (what) {
            // One step, one stroke. The feet stand one in front of the other while the hoe comes down.
            case TILL -> a.put(at.add(dir.scale(0.62 * (steps(now) - 40))), yaw).hold(HOE, null).gesture(Moves.both(Moves.both(Moves.tread(0.62F * steps(now), 0.62F, 0.7F), Moves.stoop(0.12F, 0)), Moves.hammer(swing))).look(yaw, 32);
            case CUT -> a.put(at.add(dir.scale(0.5 * (steps(now) - 40))), yaw).hold(HOE, null).gesture(Moves.both(Moves.both(Moves.tread(0.5F * steps(now), 0.5F, 0.7F), Moves.stoop(0.2F, 0)), Moves.slash(swing))).look(yaw, 24);
            case SOW -> {
                // The hand goes into the bag, stays there for a moment and throws.
                float cast = 0.5F - 0.5F * Moves.whip((s + seed * 0.5F) / 2 + 0.25F);
                a.put(at.add(dir.scale(0.5 * s)), yaw).hold(SEEDS, null).gesture(Moves.both(Moves.both(Moves.tread(0.5F * s, 0.5F, 0.85F), Moves.stoop(0.1F, 0.24F * (cast - 0.5F))), Moves.slash(0.42F * cast - 0.25F))).look(yaw + 10, 28);
            }
            case POUR -> {
                float pour = Moves.whip(s / 4 + seed * 0.16F);
                a.put(at.add(dir.scale(0.5 * s)), yaw).hold(WATER, null).gesture(Moves.both(Moves.both(Moves.tread(0.5F * s, 0.5F, 0.8F), Moves.fish(-0.35F + 0.1F * pour)), Moves.stoop(0.16F, 0.3F * pour))).look(yaw + 14 * pour, 30);
            }
            default -> a.put(at.add(dir.scale(0.9 * s)), yaw).gesture(Moves.both(Moves.walk(0.9F * s, 0.9F), Moves.carry())).look(yaw, 0);
        }
    }

    /** The cart in front starts with a jolt and then goes on at a good pace. */
    private static float rolled(float s) { float k = Math.max(0, s - OFF) * SONG; return 3.3F * k * k / (k + 1.5F); }
    private static double z(float s) { return 11.5 - rolled(s); }
    private Vec3 road(double z) { return vale.at(Valley.road(z), 0, z); }
    private float heading(double z) { return Mark.towards(road(z), road(z - 0.8)); }
    /** A place on a cart: right, up, forward. */
    private static Vec3 off(Vec3 cart, float yaw, double right, double up, double ahead) {
        Vec3 f = Vec3.directionFromRotation(0, yaw);
        return cart.add(f.scale(ahead)).add(-f.z * right, up, f.x * right);
    }


    /** Where the one with the last bale walks. */
    private Vec3 bearer(float s) { float k = Ease.glide(Ease.span(s, 5, THROWN - 0.9F)); return vale.on(Mth.lerp(k, 17.5, 10.6), Mth.lerp(k, 16.5, 14)); }

    private void team(LivingEntity horse, double z, float way, float goes, float t) {
        Cast.put(horse, road(z - 2.75), heading(z - 2.3), 8 * (1 - goes) + 3 * Mth.sin(t * 1.7F + (float) z), way * 1.1F, 0.55F * goes);
        Warp.of(horse).reset();
    }

    private static double ahead(int i, float t) { return AHEAD[i] - 1.5 * t; }
    private static double afloat(int i, float t) { return AFLOAT[i] + 1.1 * t; }
    private Vec3 raft(int i, float t) { double z = afloat(i, t); return vale.at(Valley.brook(z), 0.12 + 0.03 * Math.sin(t * 2 + i), z); }

    @Override public void pose(Pupils p, float t, float b) {
        float s = t / SONG;
        work(p.balqis, SOW, vale.at(sown(0), 12, 53.6), -90, s, 0);
        p.balqis.look(-90 - 34 * Ease.window(s, 2.2F, 3.2F, 5, 6), 20 - 14 * Ease.window(s, 2.2F, 3.2F, 5, 6));
        work(p.hakim, TILL, vale.at(hoed(0), 6, 42.4), -90, s, 1);
        work(p.farah, POUR, vale.on(17, 37), 90, s, 2);
        work(p.devi, CUT, vale.on(cut(0), 4), -90, s, 0);
        work(p.aiman, CUT, vale.on(-1, -13), 90, s, 3);
        for (int i = 0; i < workers.length; i++) {
            int[] j = JOBS[i];
            Vec3 at = vale.on(j[0], j[1]);
            work(workers[i], j[3], at, j[2], s, i);
        }

        // The last bale, and then goodbye.
        Vec3 at = bearer(s), first = bearer(0), last = bearer(THROWN);
        float free = Ease.smooth(s, THROWN + 0.1F, THROWN + 0.7F), bye = Ease.window(s, OFF + 0.5F, OFF + 1.1F, 21, 22), goes = Mark.towards(first, last), round = Mth.wrapDegrees(Mark.towards(last, cart(OFF)) - goes), turned = round * Ease.smooth(s, THROWN - 1.1F, THROWN - 0.35F);
        var walks = Moves.both(Moves.turn(turned, round, Moves.steps((float) at.distanceTo(first), (float) last.distanceTo(first), 0, Moves.idle(t, 3))), Moves.toss((s - THROWN) * SONG));
        p.ezra.put(at, s < OFF ? goes + turned : Mark.towards(at, cart(s)));
        p.ezra.gesture(Moves.mix(Moves.mix(walks, Moves.idle(t, 7), free), Moves.both(Moves.idle(t, 3), Moves.wave(t)), bye));
        p.ezra.lookAt(cart(s).add(0, 1.8, 0));

        // Chong catches it, sits down and drives.
        double z = z(s);
        Vec3 cart = cart(s);
        float yaw = heading(z), rolls = Ease.smooth(s, OFF, OFF + 1), sits = Ease.smooth(s, OFF - 0.8F, OFF - 0.1F), reach = Ease.window(s, THROWN - 0.3F, THROWN + 0.35F, THROWN + 0.75F, THROWN + 1.2F);
        Vec3 stands = off(cart, yaw, 0, 0.86, -0.75), seat = off(cart, yaw, 0, 1.62, 0.35);
        p.chong.put(stands.lerp(seat, sits).add(0, 0.45 * Moves.arc(sits), 0), yaw + 150 * (1 - sits));
        p.chong.gesture(Moves.mix(Moves.mix(Moves.idle(t, 8), Moves.carry(), reach), Moves.mix(Moves.sit(t, 0.5F), Moves.both(Moves.sit(t, 0.5F), Moves.wave(t)), Ease.window(s, OFF + 0.9F, OFF + 1.5F, 15.5F, 16.5F)), sits));
        if (s < OFF - 0.4F) p.chong.lookAt(at.add(0, 1.6, 0)); else p.chong.look(yaw + 70 * Ease.window(s, OFF + 0.8F, OFF + 1.4F, 15.5F, 16.5F), 2);
        team(horses[0], z, rolled(s), rolls, t);
        for (int i = 0; i < AHEAD.length; i++) {
            double far = ahead(i, t);
            team(horses[i + 1], far, 1.5F * t, 1, t);
            drivers[i].put(off(road(far), heading(far), 0, 1.62, 0.35), heading(far)).gesture(Moves.sit(t, 0.5F));
        }
        for (int i = 0; i < AFLOAT.length; i++) rafters[i].put(raft(i, t).add(0, 0.14, -1), 20 * Mth.sin(t + i)).gesture(Moves.both(Moves.idle(t, i), Moves.pole()));

        for (int i = 0; i < herd.length; i++) {
            float n = Ease.noise(i, 3), way = t * (0.12F + 0.16F * n), turn = 360 * Ease.noise(i, 5);
            Vec3 grass = vale.on(-35 + 11 * Ease.noise(i, 7), -34.5 + 8.5 * ((i * 4 % 9) / 9.0)).add(Vec3.directionFromRotation(0, turn).scale(way));
            Cast.put(herd[i], grass, turn, i % 3 == 0 ? 30 : 0, way * 2, 0.4F);
            Warp.of(herd[i]).reset();
        }
    }

    private Vec3 cart(float s) { return road(z(s)); }

    // ---- what they work on ----

    private static final BlockState TILLED = Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, 0);
    private static BlockState wheat(int age) { return Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, Mth.clamp(age, 0, 7)); }

    private void beds(Swarm w, float s) {
        // Behind her it is green already.
        for (int z = 53; z <= 55; z++) for (int x = -18; x <= 6; x++) {
            float old = sown(s) + 0.4F - x - 0.25F * (55 - z);
            if (old < 0) continue;
            Vec3 at = vale.at(x, 12, z);
            float tall = 0.3F + 0.7F * Ease.smooth(old, 0, 2.5F);
            w.block(wheat((int) (old * 0.55F)), at.x, at.y - 0.06 + tall / 2, at.z, 0, 0, 1, tall, 1, Swarm.DAY);
        }
        for (int z = 41; z <= 44; z++) for (int x = -27; x <= -3; x++) {
            float hoe = hoed(steps(s + 40.25F) - 40) + 0.9F - x;
            if (hoe < 0) continue;
            Vec3 at = vale.at(x, 6, z);
            w.block(TILLED, at.x, at.y + 0.02, at.z, 0, 0, 1, 0.04F * Ease.clamp(hoe * 3), 1, Swarm.DAY);
        }
        // What is cut sinks to the side; only stubble is left, and here and there a bale.
        for (int z = 3; z <= 5; z++) for (int x = -13; x <= 1; x++) {
            Vec3 at = vale.at(x, 0, z);
            float gone = cut(steps(s + 40) - 40) + 0.75F - x, k = Ease.smooth(gone, 0, 0.55F);
            if (k < 1) w.block(wheat(7), at.x + 0.35 * k, at.y + 0.44 - 0.42 * k, at.z, 6, -1.3F * k, 1, 1 - 0.35F * k, 1, Swarm.DAY);
            if (k > 0) w.block(wheat(1), at.x, at.y + 0.44, at.z, 0, 0, 1, 1, 1, Swarm.DAY);
            if (gone > 1.6F && Math.floorMod(x + z * 2, 5) == 0) { float grown = 0.7F * Ease.smooth(gone, 1.6F, 2.3F); w.block(Blocks.HAY_BLOCK.defaultBlockState(), at.x, at.y + grown / 2 - 0.05, at.z, 0, x * 0.9F, grown, grown, 0.7F, Swarm.DAY); }
        }
    }

    /** Two wheels, a floor with sides, shafts, and bales on it. way: how far it has rolled. */
    private static void cart(Swarm w, Vec3 at, float yaw, float way, int bales, float sway) {
        BlockState plank = Blocks.SPRUCE_PLANKS.defaultBlockState(), dark = Blocks.STRIPPED_DARK_OAK_WOOD.defaultBlockState(), hay = Blocks.HAY_BLOCK.defaultBlockState(), iron = Blocks.IRON_BLOCK.defaultBlockState();
        w.in(at.add(0, sway, 0), yaw, 1);
        w.block(plank, 0, 0.78, 0, 0, 0, 1.5F, 0.12F, 2.7F, Swarm.DAY);
        for (int i = -1; i <= 1; i += 2) {
            w.block(dark, 0.72 * i, 1.0, 0, 0, 0, 0.09F, 0.36F, 2.7F, Swarm.DAY);
            w.block(dark, 0.42 * i, 0.74, 2.1, 0, 0, 0.1F, 0.1F, 2, Swarm.DAY);
            double wheel = 0.92 * i;
            for (int j = 0; j < 10; j++) {
                float a = j * Mth.TWO_PI / 10 - way / 0.58F;
                w.block(dark, wheel, 0.6 - sway + 0.53 * Mth.cos(a), 0.53 * -Mth.sin(a) - 0.15, 1, -a, 0.13F, 0.13F, 0.37F, Swarm.DAY);
                if (j < 5) w.block(plank, wheel, 0.6 - sway, -0.15, 1, -a, 0.08F, 1.02F, 0.08F, Swarm.DAY);
            }
            w.block(iron, wheel + 0.05 * i, 0.6 - sway, -0.15, 1, -way / 0.58F, 0.1F, 0.18F, 0.18F, Swarm.DAY);
        }
        w.block(dark, 0, 1.0, 1.32, 0, 0, 1.5F, 0.36F, 0.09F, Swarm.DAY);
        w.block(dark, 0, 0.6 - sway, -0.15, 0, 0, 1.8F, 0.1F, 0.1F, Swarm.DAY);
        double[][] stack = {{-0.36, 0, 0.93}, {0.36, 0, 0.93}, {-0.36, 0, 0.23}, {0.36, 0, 0.23}, {0.02, 0.7, 0.75}, {-0.36, 0, -0.47}, {0.36, 0, -0.47}, {-0.3, 0.7, 0.05}};
        for (int i = 0; i < Math.min(bales, stack.length); i++) w.block(hay, stack[i][0], 1.19 + stack[i][1], stack[i][2], 0, 0.06F * Mth.sin(i * 5), 0.7F, 0.7F, 0.7F, Swarm.DAY);
        w.in(Vec3.ZERO, 0, 1);
    }

    private void raft(Swarm w, int i, float t) {
        w.in(raft(i, t), 0, 1);
        for (int x = -1; x <= 1; x++) w.block(Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState(), x * 0.72, 0, 0, 1, Mth.HALF_PI, 0.68F, 3.6F, 0.26F, Swarm.DAY);
        for (int j = 0; j < 5; j++) w.block(j % 2 == i % 2 ? Blocks.PUMPKIN.defaultBlockState() : Blocks.HAY_BLOCK.defaultBlockState(), (j % 2 - 0.5) * 0.9, 0.42 + (j == 4 ? 0.62 : 0), j == 4 ? 0.7 : 0.3 + (j / 2) * 0.85, 0, 0.15F * Mth.sin(j * 7 + i), 0.64F, 0.64F, 0.64F, Swarm.DAY);
        w.in(Vec3.ZERO, 0, 1);
    }

    // ---- the machines ----

    /** The belt stops when the cart is full. */
    private static final float FULL = 10, PACE = 1.6F;
    /** Every second beat a bale is pressed, and after so many blocks on the belt it falls into the cart. */
    private static final double FLAT = 4, SLOPE = Math.sqrt(18), WAY_UP = FLAT + SLOPE + 2;

    /** Radians that a mill has turned: slowly, each in its own time. Its shafts go much faster. */
    private static float mill(int i, float s) { return 0.3F + i + (0.36F + 0.05F * (i % 3)) * s * SONG; }
    private static float line(int i, float s) { return 6 * mill(i, s); }
    /** How far the belt has run, in blocks. */
    private static float belt(float s) { float k = Math.max(0, s - FULL + 0.5F); return PACE * (Math.min(s, FULL - 0.5F) + 0.5F * Ease.clamp(k) - 0.25F * Ease.clamp(k) * Ease.clamp(k)); }
    /** When bale n is ready. */
    private static float pressed(int n) { return 2 * n + 0.35F; }
    private static float gone(int n, float s) { return s < pressed(n) ? -1 : belt(s) - belt(pressed(n)); }
    private static int loaded(float s) {
        int n = 3;
        for (int i = -2; i < 6; i++) if (gone(i, s - 0.75F) > WAY_UP) n++;
        return Math.min(7, n) + (s > THROWN + 0.75F ? 1 : 0);
    }

    private static Vec3 mid(Vale v, double x, double y, double z) { return v.at(x, y + 0.5, z); }

    /** Shafts from the mills to the round fields and to the press; the belt; the wheels in the river. */
    private void machines(Swarm w, float s) {
        if (!Gears.here()) return;
        int px = Valley.PRESS_X, pz = Valley.PRESS_Z, up = Valley.LINE;
        float a = line(0, s);
        Gears.shaft(w, mid(vale, -16, up, -20), 0, 4, a);
        Gears.shaft(w, mid(vale, -11, up, -20), 0, px + 11, a);
        Gears.shaft(w, mid(vale, px, up, -19), 2, pz + 19, a);
        Gears.shaft(w, mid(vale, px, up, pz + 1), 2, 1, a);
        Gears.shaft(w, mid(vale, -12, up, Valley.ROUNDS[0][1] + 1), 2, -21 - Valley.ROUNDS[0][1], a);
        Gears.shaft(w, mid(vale, 33, up, Valley.ROUNDS[1][1] - 17), 2, 17, line(1, s));
        Gears.shaft(w, mid(vale, -20, up, Valley.ROUNDS[2][1] - 15), 2, 15, line(2, s));
        for (int z = -16; z < pz - 3; z += 8) Gears.large(w, mid(vale, px, up, z), 2, a);
        // The press goes down on every second beat, and lets go slowly.
        float beat = s / 2 - Mth.floor(s / 2 + 0.5F), down = beat < 0 ? Ease.smooth(beat, -0.14F, 0) : 1 - Ease.smooth(beat, 0.03F, 0.3F);
        Gears.press(w, mid(vale, px, up, pz), s > FULL ? 0 : down);
        // From the shaft down to the belt.
        Gears.large(w, mid(vale, px, up, pz + 1), 2, a);
        for (int i = 0; i < 3; i++) Gears.small(w, mid(vale, px + 1, up - 1 - i, pz + 1), 2, (i % 2 == 0 ? -2 : 2) * a + (i % 2 == 0 ? Mth.PI / 8 : 0));
        float way = belt(s);
        w.in(vale.at(px + 1, 0.5, pz), -90, 1);
        Gears.belt(w, 0, 0, 0, 3.6, way);
        Gears.belt(w, 0, 4.2, 3, 7.2, way);
        Gears.belt(w, 3, 7.6, 3, 9, way);
        w.in(Vec3.ZERO, 0, 1);
        BlockState hay = Blocks.HAY_BLOCK.defaultBlockState();
        for (int i = -2; i < 6; i++) {
            double g = gone(i, s);
            if (g < 0) continue;
            float grown = Ease.pop(Ease.span(s, pressed(i), pressed(i) + 0.4F)), tip = g > FLAT && g < FLAT + SLOPE ? 1 : 0;
            double x = g < FLAT ? g : g < FLAT + SLOPE ? FLAT + (g - FLAT) / Math.sqrt(2) : FLAT + 3 + g - FLAT - SLOPE, y = g < FLAT ? 0 : g < FLAT + SLOPE ? (g - FLAT) / Math.sqrt(2) : 3;
            if (g <= WAY_UP) { w.block(hay, mid(vale, px + 1 + x, y + 0.32 + 0.31 + 0.1 * tip, pz), 6, tip * Mth.PI / 4, 0.62F * grown, Swarm.DAY); continue; }
            float k = (float) ((g - WAY_UP) / PACE / 0.75);
            if (k > 1) continue;
            Vec3 tipped = mid(vale, px + 1 + 9, 3.63, pz), into = off(cart(0), heading(z(0)), i % 2 == 0 ? 0.36 : -0.36, 1.25, 0.2);
            w.block(hay, tipped.lerp(into, k).add(0, 0.5 * Moves.arc(k), 0), 6, -1.6F * k, 0.62F + 0.08F * k, Swarm.DAY);
        }
        for (int i = 0; i < Valley.ROUNDS.length; i++) round(w, i, s);
        // The river turns the wheels.
        double bx = (int) Valley.brook(Valley.WHEELS_Z);
        float flow = 1.1F * s * SONG;
        for (int i = -1; i <= 1; i++) Gears.water(w, mid(vale, bx + 2 * i, 1, Valley.WHEELS_Z), 0, flow);
        Gears.shaft(w, mid(vale, bx - 4, 1, Valley.WHEELS_Z), 0, 8, flow);
    }

    /** An arm with blades on both sides goes round over a field. Behind it the wheat comes up again until the other side gets there. */
    private void round(Swarm w, int n, float s) {
        int cx = Valley.ROUNDS[n][0], cz = Valley.ROUNDS[n][1], r = Valley.ROUNDS[n][2];
        float turn = 0.9F * n + 0.4F * s * SONG;
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
            double d = Math.hypot(x, z);
            if (d > r + 0.4 || d < 0.8) continue;
            double since = (turn - Math.atan2(z, x) + 20 * Math.PI) % Math.PI / Math.PI;
            int age = Mth.clamp((int) (since * 9.5 - 0.4 + Ease.noise(x + 40, z + 40)), 0, 7);
            Vec3 at = vale.at(cx + x, 0.44, cz + z);
            w.block(wheat(age), at.x, at.y, at.z, 0, 0, 1, 1, 1, Swarm.DAY);
        }
        w.part("shaft", mid(vale, cx, 2, cz), 1, line(n, s), 1);
        w.in(vale.at(cx, 0.5, cz), turn * Mth.RAD_TO_DEG, 1);
        w.part("bearing/top", 0, 1, 0, 1, Mth.PI, 1, 1, 1);
        for (int i = -r; i <= r; i++) {
            w.part("linear_chassis", new Vec3(i, 0, 0), 0, 0, 1);
            if (i == 0) continue;
            w.part(Math.abs(i) == r ? "red_sail" : "white_sail", i, 0.65, 0, 0, 0, 1, 1, 1);
            Gears.harvester(w, i, 0, i > 0 ? 1 : -1, i > 0, -14 * s * SONG);
        }
        w.in(Vec3.ZERO, 0, 1);
    }

    /** White water that comes down in front of the rock, faster and faster. */
    private void fall(Swarm w, float t) {
        for (int i = 0; i < 150; i++) {
            float n = Ease.noise(i, 80), k = Mth.frac(t * 0.42F + n * 7), x = Valley.FALL - 3 + 6 * Ease.noise(i, 81);
            Vec3 at = vale.at(x, Valley.TOP * (1 - k * (0.35 + 0.65 * k)), Valley.CLIFF + 1.75 + 0.5 * Ease.noise(i, 82) + 1.4 * k);
            w.block(Blocks.SNOW_BLOCK.defaultBlockState(), at.x, at.y, at.z, 0, 0, 0.35F + 0.4F * n, 1.5F + 3.5F * k, 0.2F, Swarm.DAY);
        }
    }

    // ---- the air ----

    /** The mist is thick and golden at first and has gone when the camera is up. */
    private static float clear(float s) { return Ease.smooth(s, 11.5F, 18.5F); }
    /** Its colour, and so the colour of the sky above the peaks. */
    public int air(float t) { return Fx.blend(0xF5D3A0, 0xC6DCF0, Ease.smooth(t / SONG, 6, 18)); }

    @Override public float[] haze(float t) { float open = clear(t / SONG); return new float[] {Mth.lerp(open, 34, 95), Mth.lerp(open, 165, 520), air(t)}; }

    @Override public void draw(WorldDraw w, float t, float b) {
        float s = t / SONG, open = clear(s), from = haze(t)[0], to = haze(t)[1];
        int air = air(t);
        vale.haze(from, to, air);
        // The wheat ripens in one long wave from here to the other end.
        vale.draw(w, 0.01F + 0.99F * (float) Math.pow(Ease.span(s, 1.5F, 19), 1.35));
        double z = z(s);
        if (w.solid()) {
            Swarm all = new Swarm(w, Heaven.sun(TIME));
            machines(all, s);
            fall(all, t);
            beds(all, s);
            float rolls = Ease.smooth(s, OFF, OFF + 1);
            cart(all, cart(s), heading(z), rolled(s), loaded(s), 0.012F * rolls * Mth.sin(t * 11));
            for (int i = 0; i < AHEAD.length; i++) cart(all, road(ahead(i, t)), heading(ahead(i, t)), 1.5F * t, 8, 0.012F * Mth.sin(t * 10 + i));
            for (int i = 0; i < AFLOAT.length; i++) raft(all, i, t);
            for (int i = 0; i < JOBS.length; i++) if (JOBS[i][3] == CARRY) all.block(Blocks.HAY_BLOCK.defaultBlockState(), vale.on(JOBS[i][0], JOBS[i][1]).add(Vec3.directionFromRotation(0, JOBS[i][2]).scale(0.9 * s)).add(0, 2.3, 0), 0, 0, 0.68F, Swarm.DAY);
            if (s < THROWN + 0.75F) {
                float k = Ease.span(s, THROWN, THROWN + 0.75F);
                Vec3 head = bearer(s).add(0, 2.28 + 0.03 * Mth.sin((float) bearer(s).x * 5), 0), hands = off(cart(s), heading(z), 0, 2.75, -0.7);
                all.block(Blocks.HAY_BLOCK.defaultBlockState(), head.lerp(hands, k).add(0, 0.9 * Moves.arc(k), 0), 1, -Mth.TWO_PI / 4 * Ease.smooth(k), 0.68F, Swarm.DAY);
            }
            hazy(from, to, air, all::draw);
        }
        for (int i = 0; i < Valley.MILLS.length; i++) { Vec3 h = Valley.hub(i); vale.wheel(w, 3, vale.at(h.x, h.y, h.z), mill(i, s)); }
        lit(w, vale.at(sown(s), 12, 53.6), 0);
        seeds(w, s, vale.at(sown(s), 12, 53.6));
        for (int i = 0; i < 2; i++) {
            float at = s + 0.25F, beat = Mth.floor(at) - i;
            Bits.dust(w, vale.at(hoed(beat) + 1, 6.05, 42.4), 0.7F, (at - beat) * SONG / 0.9F, 8, (int) beat * 3, 0x9C7450);
        }
        Bits.dust(w, vale.at(cut(Mth.floor(s)) + 1.1, 0.35, 4), 0.9F, Mth.frac(s) * SONG / 0.9F, 10, Mth.floor(s), 0xE8C860);
        for (int i = 0; i < 4; i++) { float at = (s - OFF) * SONG - i * 0.45F; Bits.dust(w, cart(OFF + (i * 0.45F) / SONG).add(0, 0.05, 0.6), 1.3F, at / 1.4F, 10, i, 0xC8A878); }
        lit(w, bearer(s), 0);
        lit(w, vale.on(cut(s), 4), 0);
        Fx.shadow(w, cart(s), 1.9F, 0.45F);
        Fx.shadow(w, road(z - 2.75), 1.2F, 0.45F);
        for (int i = 0; i < AHEAD.length; i++) { Fx.shadow(w, road(ahead(i, t)), 1.9F, 0.45F); Fx.shadow(w, road(ahead(i, t) - 2.75), 1.2F, 0.45F); }
        for (int[] j : JOBS) Fx.shadow(w, vale.on(j[0], j[1]).add(Vec3.directionFromRotation(0, j[2]).scale(0.55 * s)), 0.7F, 0.4F);
        // Shadows of clouds that pass over the valley, dark and light in turn as far as one sees.
        for (int i = 0; i < 9; i++) Fx.shadow(w, vale.at(-44 + 88 * Ease.noise(i, 89) + t * 2.4, 1.02, 8 - 19 * i), 17 + 9 * Ease.noise(i, 91), 0.3F);
        // Glitter on the river.
        for (int i = 0; i < 110; i++) {
            float bz = -152 + i * 1.5F, n = Ease.noise(i, 33), blink = Mth.sin(t * (2.5F + 3 * n) + n * 50);
            if (blink > 0.2F) Bits.glint(w, vale.at(Valley.brook(bz) + 5 * (Ease.noise(i, 34) - 0.5), 0.08, bz), (0.5F + 0.006F * i) * blink, 0xFFF4D0, 0.6F * blink);
        }
        // Banks of mist that thin out, and the spray under the fall.
        for (int i = 0; i < 9; i++) Fx.glow(w, vale.at(-40 + 80 * Ease.noise(i, 60) + t * 0.8, 5 + 3 * Ease.noise(i, 61), -6 - 17 * i), 24 + 10 * Ease.noise(i, 62), 0xFFD8A0, 0.09F * (1 - open));
        Fx.glow(w, vale.at(Valley.FALL, 5, Valley.CLIFF + 6), 15, 0xFFFFFF, 0.5F * open);
        Air.rays(w, t, Heaven.sun(TIME), vale.at(-12, 12, -44), 62, 0xFFE2A8, 0.075F * Ease.smooth(s, 14, 19));
        Air.birds(w, t, vale.at(-26 + 5 * t, 17 + 0.3 * t, 4 - 2.2 * t), new Vec3(5, 0.3, -2.2), 9, 1, 0x40342C, 0.85F);
        Air.birds(w, t + 5, vale.at(64 - 4 * t, 34, -66 - 1.5 * t), new Vec3(-4, 0.2, -1.5), 13, 1.3F, 0x40342C, 0.8F * open);
        Fx.drift(w, t, 46, 0xFFDC8A);
    }

    /** What isn't a part of the valley has to be in the same mist. */
    private static void hazy(float from, float to, int rgb, Runnable what) {
        float a = RenderSystem.getShaderFogStart(), z = RenderSystem.getShaderFogEnd();
        float[] c = RenderSystem.getShaderFogColor().clone();
        try {
            RenderSystem.setShaderFogStart(from);
            RenderSystem.setShaderFogEnd(to);
            RenderSystem.setShaderFogColor((rgb >> 16 & 255) / 255F, (rgb >> 8 & 255) / 255F, (rgb & 255) / 255F);
            what.run();
        } finally {
            RenderSystem.setShaderFogStart(a);
            RenderSystem.setShaderFogEnd(z);
            RenderSystem.setShaderFogColor(c[0], c[1], c[2], c[3]);
        }
    }

    /** What falls from the hand of the one who sows, golden against the light. */
    private void seeds(WorldDraw w, float s, Vec3 feet) {
        if (!w.solid()) return;
        for (int i = 0; i < 26; i++) {
            float k = Mth.frac(s * 0.75F + i / 26F), n = Ease.noise(i, 60);
            Vec3 at = feet.add(0.45 + 1.0 * k + 0.2 * n, 1.05 + 0.3 * k - 1.35 * k * k, 0.3 + (n - 0.5) * 1.7 * k);
            Bits.block(w, Blocks.BIRCH_PLANKS.defaultBlockState(), at, 0.045F, 0.045F, i * 40, 0, 0xF000F0);
        }
    }

    @Override public int side() { return 1; }
    @Override public float sun(float t) { return TIME + t * 12; }
    @Override public float shafts() { return 0; }
    @Override public Look.Grade grade(float t) {
        float s = t / SONG, near = Ease.window(s, 7, 9.5F, 13, 16);
        return Look.PLAIN.warmth(0.5F).bloom(Mth.lerp(clear(s), 0.28F, 0.4F)).focus(s < 7 ? 5.5F : s < 14.5F ? 12 : 90, s < 7 ? 0.22F * (1 - Ease.smooth(s, 5, 7)) : 0.3F * near);
    }

    @Override public void sounds(Cues c) {
        Cues at = (s, what) -> c.at(s * SONG / BEAT, what);
        for (int i = 0; i < 12; i++) {
            int n = i;
            if (i < 6) at.at(i + 0.5F, () -> Score.sound(SoundEvents.CROP_PLANTED, 1 + 0.05F * (n % 4), 0.4F));
            at.at(i + 0.77F, () -> sound(SoundEvents.HOE_TILL, vale.at(hoed(n), 6, 42), 0.9F + 0.04F * (n % 3), 0.7F));
            if (i > 6) at.at(i + 0.03F, () -> sound(SoundEvents.CROP_BREAK, vale.at(cut(n), 0, 4), 0.85F + 0.05F * (n % 3), 0.8F));
        }
        at.at(5.2F, () -> Score.sound(SoundEvents.ELYTRA_FLYING, 1.3F, 0.05F));
        at.at(6.5F, () -> Score.sound(SoundEvents.WATER_AMBIENT, 1.4F, 0.2F));
        at.at(THROWN + 0.75F, () -> sound(SoundEvents.GRASS_PLACE, cart(OFF), 0.8F, 1));
        at.at(OFF - 0.3F, () -> sound(SoundEvents.HORSE_BREATHE, cart(OFF), 1, 0.9F));
        for (int i = 0; i < 12; i++) { float s = OFF + 0.5F + i * 0.5F; at.at(s, () -> { sound(SoundEvents.HORSE_STEP, cart(s), 1, 0.5F); sound(SoundEvents.WOOD_STEP, cart(s), 0.6F, 0.4F); }); }
        at.at(2, () -> Score.sound(SoundEvents.SHEEP_AMBIENT, 1, 0.08F));
        at.at(8.5F, () -> Score.sound(SoundEvents.COW_AMBIENT, 1, 0.13F));
        at.at(17, () -> Score.sound(SoundEvents.WATER_AMBIENT, 0.8F, 0.3F));
        at.at(18.5F, () -> Score.sound(SoundEvents.BELL_BLOCK, 0.7F, 0.22F));
        at.at(20.5F, () -> Score.sound(SoundEvents.BELL_BLOCK, 0.7F, 0.14F));
    }
}
