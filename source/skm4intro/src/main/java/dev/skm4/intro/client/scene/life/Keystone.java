package dev.skm4.intro.client.scene.life;

import dev.skm4.intro.client.*;
import dev.skm4.intro.client.scene.Air;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * A bridge over a deep gorge, on a cold morning. Only its last stone is missing. Down at the river somebody puts the machine into gear: water wheels, cogs and a shaft as high as the
 * bridge drive the hoist that lifts the stone all the way up, past everybody who has built this; it closes the arch, light comes through, and from both sides somebody runs over it.
 */
public final class Keystone extends Part {
    private static final ItemStack PICK = new ItemStack(Items.IRON_PICKAXE), WATER = new ItemStack(Items.WATER_BUCKET);
    private static final float TIME = 950;
    /** Counted in beats of the song (s). */
    public static final float SONG = Film.BAR / 3, ALL = 14;
    /** The machine starts, the stone leaves the ground, it is above the road, it is let go, it closes the arch. */
    private static final float BLOW = 1, LIFT = 1.7F, TOP = 8.3F, DROP = 9.4F, SHUT = 10;
    /** From CLOSE to WIDE the camera stands on the bridge: the stone comes down right in front of it. */
    private static final float CLOSE = 9.15F, WIDE = 11;

    /** Those on the scaffolds: x, floor, z, what they do (0 hammers, 1 pours mortar, 2 waves it on, 3 looks). */
    private static final float[][] CREW = {{-23, -36, 7.4F, 0}, {24.5F, -32, 7.6F, 3}, {-25, -28, 7.6F, 2}, {23, -24, 7.4F, 1}, {-22.5F, -20, 7.4F, 0}, {25, -16, 7.6F, 2}, {-24, -12, 7.6F, 3}, {23.5F, -8, 7.4F, 0}, {9, 0, 2.6F, 2}};
    private static final String[] SKINS = {"pupil_g", "pupil_b", "pupil_e", "pupil_f", "pupil_a", "pupil_d", "pupil_c"};

    private Vale gorge;
    private final Actor[] crew = new Actor[CREW.length], far = new Actor[3];

    @Override public float length() { return ALL * SONG; }
    @Override public float wordIn() { return 0.9F; }
    @Override public float wordOut() { return 4.2F; }

    @Override public void prepare(Set set, Stage.Spot spot) {
        this.set = set;
        gorge = Vale.gorge(set.stage, Heaven.sun(TIME));
    }

    @Override public boolean aloft() { return true; }
    @Override public int warm(int most) { return gorge.warm(most); }
    @Override public void close() { gorge.close(); }

    @Override public void enter() {
        for (int i = 0; i < crew.length; i++) crew[i] = set.cast.actor(SKINS[i % 7], i % 7 % 2 == 1);
        for (int i = 0; i < far.length; i++) far[i] = set.cast.actor(SKINS[(i + 3) % 7], (i + 3) % 7 % 2 == 1);
    }

    @Override public void away() { for (Actor a : crew) a.away(); for (Actor a : far) a.away(); }

    // ---- the stone ----

    /** Height of its lower edge. */
    private static float high(float s) {
        if (s >= DROP) { float k = Ease.span(s, DROP, SHUT); return Mth.lerp(k * k, 1, -6); }
        float k = Ease.span(s, LIFT, TOP);
        return Mth.lerp(k * k * (3 - 2 * k), Gorge.STAGE, 1);
    }
    /** First it hangs in front of the bridge, then over the gap. */
    private static float south(float s) { return Gorge.SOUTH * (1 - Ease.smooth(s, 7.7F, 9.1F)); }
    private static float sway(float s) { return 0.22F * Mth.sin(s * 0.9F) * Ease.window(s, LIFT, LIFT + 1.5F, 8, 9.2F); }

    @Override public View camera(float t) {
        float s = t / SONG, y = high(s), k = Ease.span(s, LIFT, 9.8F), back = k * k * (3 - 2 * k), all = Ease.smooth(s, 6.6F, 10), on = Ease.span(s, 10, ALL);
        Vec3 eye = gorge.at(Mth.lerp(back, -6.6, -12.5) + 0.35 * Ease.span(s, 0, LIFT) + 0.8 * on, Mth.lerp(all, y + Mth.lerp(Ease.smooth(s, 1, 6), 1.3, 3.4), 1.5), Mth.lerp(back, 21.4, 52) - 1.8 * on);
        Vec3 aim = gorge.at(Mth.lerp(all, -0.9, 0), Mth.lerp(all, y + Mth.lerp(Ease.smooth(s, 2.6F, 5), Mth.lerp(Ease.smooth(s, 0.9F, 2.6F), 2.1, 4.6), 3.2), -9.5), Mth.lerp(all, south(s), 0));
        float dt = (s - SHUT) * SONG, shake = dt > 0 ? (float) Math.exp(-5 * dt) * Mth.sin(dt * 41) : 0;
        View v = View.at(eye, aim, Mth.lerp(all, 50, 58));
        if (s >= CLOSE && s < WIDE) {
            float in = Ease.span(s, CLOSE, WIDE);
            v = View.at(gorge.at(-7.6 + 0.5 * in, 1.5 + 0.2 * in, 13.2 - 0.6 * in), gorge.at(0.6, 0.9 - 1.1 * Ease.smooth(s, DROP, SHUT), 1.5), 56);
            shake *= 2.2F;
        }
        return new View(v.pos(), v.yaw(), v.pitch() + 0.9F * shake, v.roll(), v.fov()).breathe(t + 3, 0.6F);
    }

    // ---- the people ----

    @Override public void pose(Pupils p, float t, float b) {
        float s = t / SONG, y = high(s), z = south(s), sway = sway(s);
        Vec3 stone = gorge.at(sway, y + 3, z);

        // He puts it into gear with a wrench, then he sends it up.
        float dt = (s - BLOW) * SONG, step = Ease.smooth(s, 1.5F, 2.3F);
        p.aiman.put(him(s), -62 - 18 * step).hold(wrench, null);
        Vec3 before = him(0), then = him(9);
        var aside = Moves.steps((float) him(s).distanceTo(before), (float) then.distanceTo(before), Moves.toward(before, then, -71), Moves.idle(t, 1));
        p.aiman.gesture(Moves.mix(Moves.both(aside, Moves.hammer(Moves.blow(dt))), Moves.both(aside, Moves.waveLeft(t)), Ease.smooth(s, 1.8F, 2.4F)));
        p.aiman.look(-70, 14 - 60 * Ease.smooth(s, 1.5F, 3.2F));

        // One rides up on it, with a hand on the rope.
        float hit = (s - SHUT) * SONG;
        p.chong.put(gorge.at(sway - 0.9, y + 6 - 0.02, z + 2.7), -28);
        p.chong.gesture(Moves.mix(Moves.both(Moves.idle(t, 3), Moves.raise()), Moves.hips(), Ease.smooth(s, SHUT + 0.6F, SHUT + 1.2F)));
        p.chong.squash(1 - 0.22F * (hit > 0 ? Moves.wobble(hit) : 0)).look(-28 + 34 * Mth.sin(s * 0.7F), s < SHUT ? 6 : -8);

        // One brings it in from the road.
        float cheers = Ease.smooth(s, SHUT + 0.1F, SHUT + 0.5F);
        p.ezra.put(gorge.at(-9.4, 0, 2.6), -90).hold(wrench, null).gesture(Moves.mix(Moves.both(Moves.idle(t, 5), Moves.waveLeft(t)), Moves.both(Moves.idle(t, 5), Moves.cheer(t)), cheers)).lookAt(stone);

        for (int i = 0; i < CREW.length; i++) {
            float[] c = CREW[i];
            Vec3 at = gorge.at(c[0], c[1], c[2]);
            // They look up from their work when it comes by.
            float near = Ease.smooth(1 - Math.abs(y + 3 - c[1]) / 13), work = 180 + (c[0] < 0 ? 25 : -25), toward = Mark.towards(at, stone), k = c[3] == 2 || c[3] == 3 ? 1 : near;
            Actor a = crew[i].put(at, Mth.rotLerp(k * 0.8F, work, toward));
            float blow = 0.8F * Moves.blow((s + i * 0.4F - Math.round(s + i * 0.4F)) * SONG);
            switch ((int) c[3]) {
                case 0 -> a.hold(PICK, null).gesture(Moves.mix(Moves.both(Moves.idle(t, i), Moves.hammer(blow)), Moves.idle(t, i), near));
                case 1 -> a.hold(WATER, null).gesture(Moves.both(Moves.idle(t, i), Moves.fish(-0.3F + 0.15F * Mth.sin(s * 2))));
                case 2 -> a.gesture(Moves.both(Moves.idle(t, i), Moves.wave(t + i)));
                default -> a.gesture(Moves.mix(Moves.idle(t, i), Moves.hips(), 0.8F));
            }
            if (k > 0.3F) a.lookAt(stone); else a.look(a.yBodyRot, 20);
        }

        // The first two on the new bridge.
        float run = Ease.span(s, 10.9F, 13.3F), gone = 13 * dash(run), stands = 1 - Ease.window(run, 0, 0.07F, 0.88F, 1), meets = Ease.smooth(s, 13.1F, 13.5F);
        p.devi.put(gorge.at(-13.8 + gone, 0, 1.4), -90).gesture(Moves.mix(Moves.mix(Moves.run(gone), Moves.idle(t, 2), stands), Moves.both(Moves.idle(t, 2), Moves.raise()), meets));
        p.balqis.put(gorge.at(13.8 - gone, 0, 1.4), 90).gesture(Moves.mix(Moves.mix(Moves.run(gone + 1), Moves.idle(t, 6), stands), Moves.both(Moves.idle(t, 6), Moves.raise()), meets));
        // More of them come along the road on the other side, with planks.
        for (int i = 0; i < far.length; i++) far[i].put(gorge.at(40 - 1.2 * t - i * 4.5, 0, 0.8 - i % 2), 90).gesture(Moves.both(Moves.walk(1.2F * t + i, 0.8F), Moves.carry()));
        for (Actor a : new Actor[] {p.farah, p.hakim}) a.away();
    }

    // ---- the picture ----

    private static final BlockState PLANK = Blocks.SPRUCE_PLANKS.defaultBlockState();
    private final BlockState casing = Gears.block("andesite_casing", Blocks.STRIPPED_SPRUCE_WOOD.defaultBlockState()), pulley = Gears.block("rope_pulley", Blocks.IRON_BLOCK.defaultBlockState(), "axis", "x"),
            beam = Gears.block("metal_girder", Blocks.STRIPPED_DARK_OAK_WOOD.defaultBlockState(), "x", "true", "z", "false");
    private final ItemStack wrench = new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("create", "wrench")).orElse(Items.MACE));

    /** Off quickly, and slower at the end. */
    private static float dash(float k) { return k < 0.15F ? k * k / 0.255F : k < 0.75F ? 0.0882F + (k - 0.15F) * 1.1765F : 0.7941F + 0.2059F * (1 - (1 - k) * (1 - k) * 16); }

    private Vec3 him(float s) { float step = Ease.smooth(s, 1.5F, 2.3F); return gorge.at(-5.7 - 0.5 * step, Gorge.STAGE, 14.7 - 0.2 * step); }
    /** The middle of a block. */
    private Vec3 mid(double x, double y, double z) { return gorge.at(x, y + 0.5, z); }
    /** Radians that the river has turned its wheels, and all the rest that is only put into gear with the blow. */
    private static float river(float s) { return 0.95F * s * SONG; }
    private static float turn(float s) { float k = Math.max(0, s - BLOW) * SONG; return 4.2F * (k < 0.8F ? k * k / 1.6F : k - 0.4F); }

    /** From the river to the hoist. */
    private void machine(Swarm w, float s) {
        float y = high(s), z = south(s), sway = sway(s), a = turn(s), wheel = river(s);
        int line = Gorge.LINE, row = Gorge.ROW, mast = Gorge.MAST, back = Gorge.MAST_Z, rail = Gorge.RAIL;
        for (int i = 0; i < 2; i++) {
            Gears.water(w, mid(Gorge.WHEELS[i], line, 0), 2, i == 0 ? wheel : -wheel);
            Gears.shaft(w, mid(Gorge.WHEELS[i], line, 1), 2, 3, i == 0 ? wheel : -wheel);
        }
        // Along the stage, with the clutch in front, and on to the scaffolds.
        Gears.shaft(w, mid(-4, line, row + 1), 2, 10, a);
        Gears.large(w, mid(-4, line, 16), 2, a);
        Gears.small(w, mid(-5, line + 1, 16), 2, -2 * a);
        Gears.small(w, mid(-3, line + 1, 16), 2, -2 * a);
        Gears.large(w, mid(-4, line + 2, 16), 2, a + Mth.PI / 8);
        for (int x = -Gorge.SIDE + 1; x < Gorge.SIDE; x++) if (x != Gorge.WHEELS[0] && x != Gorge.WHEELS[1] && x != mast) { if (x == -1 || x == 9) Gears.large(w, mid(x, line, row), 0, a); else Gears.shaft(w, mid(x, line, row), 0, 1, a); }
        Gears.shaft(w, mid(mast, line, row + 1), 2, back - row - 1, a);
        // Up, up, up.
        for (int h = line + 1; h < rail; h++) if (Math.floorMod(h, 8) == 4) Gears.large(w, mid(mast, h, back), 1, a); else Gears.shaft(w, mid(mast, h, back), 1, 1, a);
        for (int x = -mast + 1; x < mast; x++) if (Math.abs(x) == 3) Gears.large(w, mid(x, rail, back), 0, a); else Gears.shaft(w, mid(x, rail, back), 0, 1, a);
        for (int side = -1; side <= 1; side += 2) {
            for (int i = -8; i <= 15; i++) w.part("gantry_shaft/block_middle", mid(mast * side, rail, i), 2, a * side, 1);
            int x = Gorge.SIDE * side;
            int[] floors = Gorge.TOWERS[side < 0 ? 0 : 1];
            Gears.shaft(w, mid(x, line, row + 1), 2, 10 - row - 1, a);
            for (int h = line + 1; h <= floors[floors.length - 1] + 2; h++) {
                boolean mixes = false;
                for (int f = 1; f < floors.length; f++) mixes |= h == floors[f] + 2;
                if (mixes) { Gears.large(w, mid(x, h, 10), 1, a * side); Gears.mixer(w, mid(x + side, h, 9), -2 * a * side); } else Gears.shaft(w, mid(x, h, 10), 1, 1, a * side);
            }
        }
        // The hoist runs on the rails with small cogs. Four ropes hold the stone.
        for (int side = -1; side <= 1; side += 2) {
            Vec3 at = mid(0, rail + 1, z + 2.5 * side);
            for (int x = -mast; x <= mast; x++) w.block(Math.abs(x) == mast ? casing : beam, at.x + x, at.y, at.z, 0, 0, 1, 1, 1, Swarm.DAY);
            for (int x = -1; x <= 1; x += 2) {
                Gears.small(w, at.add((mast - 0.9) * x, -0.35, 0), 0, z * 1.8F);
                w.block(pulley, at.x + 1.6 * x, at.y - 1, at.z, 0, 0, 1, 1, 1, Swarm.DAY);
                rope(w, sway + 1.6 * x, y + 6.3, 1.6 * x, rail - 0.05, z + 2.5 * side);
                w.part("rope_pulley/pulley_magnet", gorge.at(sway + 1.6 * x, y + 6.45, z + 2.5 * side), 1, 0, 1);
            }
        }
        // They carry planks.
        for (int i = 0; i < far.length; i++) { Vec3 at = gorge.at(40 - 1.2 * s * SONG - i * 4.5, 2.15, 0.8 - i % 2); w.block(PLANK, at.x, at.y, at.z, 0, 0, 2.6F, 0.16F, 0.6F, Swarm.DAY); }
    }

    /** From one place up to the other in a plane of the same z. */
    private void rope(Swarm w, double x0, double y0, double x1, double y1, double z) {
        double all = Math.hypot(x1 - x0, y1 - y0);
        int n = Math.max(1, (int) Math.ceil(all));
        for (int i = 0; i < n; i++) {
            double k = (i + 0.5) / n;
            Vec3 at = gorge.at(Mth.lerp(k, x0, x1), Mth.lerp(k, y0, y1), z);
            if (Gears.here()) w.part("rope_pulley/rope", at.x, at.y, at.z, 6, (float) -Math.atan2(x1 - x0, y1 - y0), 1, (float) (all / n), 1);
            else w.block(Blocks.BROWN_WOOL.defaultBlockState(), at.x, at.y, at.z, 6, (float) -Math.atan2(x1 - x0, y1 - y0), 0.12F, (float) (all / n), 0.12F, Swarm.DAY);
        }
    }

    /** The water that drives the wheels. */
    private void race(Swarm w, float t) {
        for (int i = 0; i < 60; i++) {
            float n = Ease.noise(i, 80), k = Mth.frac(t * 0.8F + n * 7);
            Vec3 at = gorge.at(-7 + 0.9 * (Ease.noise(i, 81) - 0.5), Gorge.STAGE + 4.6 - 12 * k * (0.3 + 0.7 * k), -0.6 + 0.9 * k + 0.3 * Ease.noise(i, 82));
            w.block((i % 3 == 0 ? Blocks.BLUE_ICE : Blocks.SNOW_BLOCK).defaultBlockState(), at.x, at.y, at.z, 0, 0, 0.16F + 0.2F * n, 0.5F + 1.3F * k, 0.14F, Swarm.DAY);
        }
    }

    private static float open(float s) { return Ease.smooth(s, SHUT, SHUT + 2.2F); }
    private static int air(float s) { return Fx.blend(0xAEC4D8, 0xD9E6EE, Ease.smooth(s, 5, 12)); }
    @Override public int[] sky(float t) { return new int[] {air(t / SONG), 0x9DC3E8, 0x3F7CC6}; }

    @Override public void draw(WorldDraw w, float t, float b) {
        float s = t / SONG, open = open(s), from = Mth.lerp(open, 24, 80), to = Mth.lerp(open, 175, 420), dt = (s - SHUT) * SONG;
        gorge.haze(from, to, air(s));
        gorge.land(w);
        gorge.piece(w, 2, sway(s), high(s), south(s));
        if (w.solid()) {
            Swarm all = new Swarm(w, Heaven.sun(TIME));
            machine(all, s);
            race(all, t);
            Haze.during(from, to, air(s), all::draw);
        }
        // Sparks when the cogs bite.
        float blow = (s - BLOW) * SONG;
        Vec3 edge = gorge.at(-4.6, Gorge.STAGE + 1.75, 16.2);
        if (blow > 0) { Fx.burst(w, edge, 1.5F, blow / 0.7F, 26, 0xFFD890); Fx.glow(w, edge, 1.4F, 0xFFE0A0, 0.8F * (1 - Ease.span(blow, 0, 0.25F))); }
        // It leaves the floor.
        Bits.dust(w, gorge.at(0, Gorge.STAGE + 0.05, 14), 2.4F, (s - LIFT - 0.3F) * SONG / 1.6F, 22, 8, 0xC9C4B8);
        Fx.shadow(w, gorge.at(0, Gorge.STAGE, Gorge.SOUTH), 4.5F, 0.55F * (1 - Ease.span(high(s), Gorge.STAGE, Gorge.STAGE + 14)));
        lit(w, him(s), 0);
        // It closes the arch: dust out of every joint, and grit that falls down to the river.
        if (dt > 0) {
            for (int side = -1; side <= 1; side += 2) { Bits.dust(w, gorge.at(2.6 * side, 0.1, 3), 3.2F, dt / 1.5F, 26, 20 + side, 0xE2DED4); Bits.dust(w, gorge.at(2.4 * side, -4, 4.7), 2.4F, dt / 1.3F, 18, 30 + side, 0xE2DED4); }
            Fx.ring(w, gorge.at(0, 0.15, 0), 9, Ease.out(dt / 1.0F), 0xFFF3D8);
            if (w.solid() && dt < 3) for (int i = 0; i < 26; i++) { float n = Ease.noise(i, 41), m = Ease.noise(i, 42); Vec3 at = gorge.at((i % 2 * 2 - 1) * (2.4 + 1.2 * n), -5.5 - 1.5 * m - 8 * dt * dt - 2 * n * dt, 4.6 * (2 * m - 1)); Bits.block(w, (i % 3 == 0 ? Blocks.CALCITE : Blocks.STONE).defaultBlockState(), at, 0.14F + 0.22F * n, 0.14F + 0.22F * n, dt * 300 * n, dt * 200, Bits.light(w, gorge.at(0, 2, 0))); }
        }
        // Mist over the river; behind the bridge it begins to shine.
        for (int i = 0; i < 10; i++) Fx.glow(w, gorge.at(-22 + 44 * Ease.noise(i, 60) + t * 0.6, -48 + 9 * Ease.noise(i, 61), 2 - 13 * i), 16 + 8 * Ease.noise(i, 62), 0xDCE9F4, 0.12F);
        float burst = Ease.window(s, SHUT - 0.1F, SHUT + 0.9F, 12.5F, 15.5F);
        Fx.glow(w, gorge.at(2, -19, -74), 58, 0xFFF1D2, 0.62F * burst);
        Fx.glow(w, gorge.at(2, -17, -60), 24, 0xFFFBEE, 0.5F * burst);
        Air.rays(w, t, Heaven.sun(TIME), gorge.at(6, -8, -14), 46, 0xFFF0D4, 0.03F + 0.07F * open);
        // Birds that were startled fly out under the arch.
        if (dt > 0) Air.birds(w, t, gorge.at(9 - 2.4 * dt, -27 + 4.5 * dt, -34 + 15 * dt), new Vec3(-2.4, 4.5, 15), 17, 0.9F, 0x2C3440, 0.9F * Ease.smooth(dt, 0, 0.3F));
        Fx.drift(w, t, 40, 0xE8F0FF);
    }

    @Override public float sun(float t) { return TIME + t * 8; }
    @Override public float shafts() { return 0; }
    @Override public Look.Grade grade(float t) {
        float s = t / SONG, away = Ease.smooth(s, 2, 6);
        return Look.PLAIN.warmth(0.12F).bloom(0.3F + 0.14F * Ease.window(s, SHUT, SHUT + 1, 12, 14)).focus(Mth.lerp(away, 8.5F, 60), 0.4F * (1 - away));
    }

    @Override public int side() { return 1; }

    @Override public void sounds(Cues c) {
        Cues at = (s, what) -> c.at(s * SONG / BEAT, what);
        at.at(BLOW, () -> { sound(SoundEvents.ANVIL_LAND, gorge.at(-5, Gorge.STAGE + 1, 15), 1.3F, 0.45F); sound(SoundEvents.PISTON_EXTEND, gorge.at(-5, Gorge.STAGE + 1, 15), 0.6F, 1); });
        at.at(LIFT, () -> { Score.sound(SoundEvents.CHAIN_PLACE, 0.6F, 0.8F); Score.sound(SoundEvents.GRINDSTONE_USE, 0.5F, 0.3F); });
        for (int i = 0; i < 13; i++) { int n = i; at.at(LIFT + 0.3F + i * 0.5F, () -> Score.sound(n % 2 == 0 ? SoundEvents.CHAIN_STEP : SoundEvents.WOOD_STEP, 0.6F + 0.02F * n, 0.35F)); }
        for (int i = 0; i < 6; i++) { int n = i; at.at(2.6F + i, () -> Score.sound(SoundEvents.STONE_HIT, 0.8F + 0.05F * n, 0.3F)); }
        at.at(DROP, () -> Score.sound(SoundEvents.CHAIN_BREAK, 0.6F, 0.8F));
        at.at(SHUT, () -> { Score.sound(SoundEvents.MACE_SMASH_GROUND_HEAVY, 0.6F, 1); Score.sound(SoundEvents.DEEPSLATE_PLACE, 0.5F, 1); Score.sound(SoundEvents.BELL_BLOCK, 0.5F, 0.6F); });
        at.at(SHUT + 0.4F, () -> Score.sound(SoundEvents.PARROT_FLY, 0.8F, 0.9F));
        for (int i = 0; i < 9; i++) at.at(11 + i * 0.27F, () -> Score.sound(SoundEvents.STONE_STEP, 1, 0.35F));
    }
}
