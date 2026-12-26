package dev.skm4.intro.client.scene.life;

import com.mojang.math.Axis;
import dev.skm4.intro.client.*;
import dev.skm4.intro.client.scene.Air;
import java.util.List;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.animal.horse.Variant;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * Twenty-five riders gallop over a dry plain in the evening sun and leap over a ravine, for a moment as slowly as in a dream. Five shots: hooves, in the middle of them,
 * all of them from the side, the leap from below, and the one who comes last, on a pig.
 */
public final class Stampede extends Part {
    private static final float TIME = 11760;
    /** Counted in beats of the song (s). */
    public static final float SONG = Film.BAR / 3, ALL = 12;
    /** When each shot begins. */
    private static final float[] CUT = {0, 1, 3.8F, 6.6F, 9.3F};
    private static final float SPEED = 11.5F;
    /** Where they leave the ground and how high they get. */
    private static final float REACH = Steppe.HALF + 2.1F, HIGH = 2.3F;
    /** Top of the saddle above the hooves. */
    private static final float SADDLE = 1.47F, PIG = 0.94F;
    /** Each one's lane, and how many blocks behind the first. The camera needs the lane at 1.9 for itself. */
    private static final float[][] HERD = {{-3, 0}, {-6.2F, 2.6F}, {4.8F, 4.5F}, {-9.4F, 5}, {0.1F, 7.5F}, {-4.8F, 8}, {7.6F, 9.5F}, {-12, 9}, {-1.8F, 12}, {3.8F, 12.8F}, {-7.4F, 13}, {9.8F, 15.5F}, {-10.4F, 16},
            {-0.1F, 17.5F}, {-4.2F, 17}, {6, 19.5F}, {-13, 20.5F}, {-2, 22}, {-8, 22.5F}, {3.7F, 24}, {-11, 26}, {8.4F, 25}, {-5.4F, 27.5F}, {0, 29}, {-9, 32}};
    /** Who carries a banner. */
    private static final int[] FLAGS = {3, 8, 11, 18};
    private static final Variant[] COATS = {Variant.WHITE, Variant.CHESTNUT, Variant.BROWN, Variant.BLACK, Variant.CREAMY, Variant.DARK_BROWN, Variant.CHESTNUT, Variant.GRAY};
    private static final String[] SKINS = {"pupil_a", "pupil_d", "pupil_c", "pupil_b", "pupil_e", "pupil_f", "pupil_g"};

    private Vale land;
    private final Horse[] horses = new Horse[HERD.length];
    private final Actor[] riders = new Actor[HERD.length];
    private Pig pig;

    @Override public float length() { return ALL * SONG; }
    @Override public float wordIn() { return CUT[1] * SONG + 0.1F; }
    @Override public float wordOut() { return CUT[2] * SONG + 0.9F; }

    @Override public void prepare(Set set, Stage.Spot spot) {
        this.set = set;
        land = Vale.steppe(set.stage, Heaven.sun(TIME));
    }

    @Override public boolean aloft() { return true; }
    @Override public int warm(int most) { return land.warm(most); }
    @Override public void close() { land.close(); }

    @Override public void enter() {
        for (int i = 0; i < HERD.length; i++) {
            horses[i] = horse(COATS[i * 5 % COATS.length]);
            riders[i] = set.cast.actor(SKINS[i % 7], i % 7 % 2 == 1);
        }
        // Quark and resource packs choose the colour by this number. This one is pink with all of them.
        pig = set.cast.extra(EntityType.PIG, new java.util.UUID(2, 0));
        pig.equipSaddle(new ItemStack(Items.SADDLE), null);
    }

    @Override public void away() { for (Horse h : horses) Warp.away(h); for (Actor a : riders) a.away(); Warp.away(pig); }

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

    private static int shot(float s) { int n = CUT.length - 1; while (n > 0 && s < CUT[n]) n--; return n; }
    /** Seconds since the last cut. */
    private static float since(float s) { return (s - CUT[shot(s)]) * SONG; }

    /** Where the first one is: they ride towards smaller numbers. */
    private static float lead(float s) {
        float u = since(s);
        return switch (shot(s)) {
            case 0 -> 34 - SPEED * u;
            case 1 -> 34 - SPEED * (u + CUT[1] * SONG);
            case 2 -> -13 - SPEED * u;
            case 3 -> { float k = (s - CUT[3]) / (CUT[4] - CUT[3]); yield Steppe.CLEFT + 9 - 18.5F * (k + 0.62F * Mth.sin(k * Mth.TWO_PI) / Mth.TWO_PI); }
            default -> Steppe.CLEFT - 32 - SPEED * u;
        };
    }

    private static float lane(int i, float s) { return HERD[i][0] + (i == 0 ? 0 : 0.28F * Mth.sin(s * 0.8F + i * 2)); }
    private static float place(int i, float s) { return lead(s) + HERD[i][1] + (i == 0 ? 0 : 0.5F * Mth.sin(s * 0.6F + i * 1.3F)); }

    @Override public View camera(float t) {
        float s = t / SONG, z = lead(s), k = Ease.span(s, CUT[shot(s)], shot(s) == 4 ? ALL : CUT[Math.min(4, shot(s) + 1)]);
        View v = switch (shot(s)) {
            // Beside the hooves of the first.
            case 0 -> View.at(land.at(1.3 - 0.3 * k, 0.4 + 0.12 * k, z - 1.9 + 1.2 * k), land.at(-3, 1.75, z - 0.2), 62);
            // In front of them, and they are faster; then it looks after them.
            case 1 -> {
                float turn = Ease.smooth(k, 0.5F, 0.98F);
                double eye = z - 5.5 + 21 * k;
                yield View.at(land.at(1.9, 0.8 + 0.5 * k, eye), land.at(Mth.lerp(turn, 0.4, -9), Mth.lerp(turn, 1.7, 1.9), eye + Mth.lerp(turn, 11, -6)), 66);
            }
            // All of them, with the land behind.
            case 2 -> View.at(land.at(19.5 - 1.5 * k, 2.8 + 1.0 * k, z + 11 - 5 * k), land.at(-10, 4.2, z + 8.5 - 7 * k), 57);
            // From the ravine.
            case 3 -> View.at(land.at(13.6 - 1.3 * k, -2.4 + 0.3 * k, Steppe.CLEFT + 0.6 - 0.5 * k), land.at(-3, 2.3, Steppe.CLEFT - 0.5), 58);
            default -> View.at(land.at(1.9, 0.9, Steppe.CLEFT - 15.2 + 0.3 * k), land.at(-0.9, 1.45, Steppe.CLEFT - 8), 48);
        };
        float shake = shot(s) == 3 ? 0.15F : shot(s) == 4 ? 0.3F * (1 - k) : shot(s) == 2 ? 0.25F : 0.6F, beat = Mth.sin(t * 34) * 0.6F + Mth.sin(t * 53 + 1) * 0.4F;
        return new View(v.pos().add(0, 0.05 * shake * beat, 0), v.yaw(), v.pitch() + 0.5F * shake * beat, v.roll() + (shot(s) == 1 ? 2.5F * Moves.arc(k) : 0), v.fov()).breathe(t * 1.6F, 1.2F);
    }

    @Override public void pose(Pupils p, float t, float b) {
        float s = t / SONG;
        int n = shot(s);
        for (int i = 0; i < HERD.length; i++) {
            boolean flag = flag(i), cheers = !flag && (i % 5 == 1 || i == 0 && n == 3);
            ride(horses[i], riders[i], lane(i, s), place(i, s), SADDLE, i, t, cheers);
            if (flag) riders[i].gesture(Moves.both(Moves.ride(Mth.sin(phase(place(i, s), i) - 0.7F), Mth.cos(phase(place(i, s), i) - 0.4F)), Moves.staff(0.95F, 0.62F)));
        }
        if (n == 4) last(p.hakim, t, since(s)); else p.hakim.away();
        for (Actor a : new Actor[] {p.aiman, p.balqis, p.chong, p.devi, p.ezra, p.farah}) a.away();
    }

    private static boolean flag(int i) { for (int f : FLAGS) if (f == i) return true; return false; }
    /** One leap of the gallop is 3.8 blocks. */
    private static float phase(float z, int i) { return -z / 3.8F * Mth.TWO_PI + i * 1.7F; }
    /** How far over the ravine: 0 where they leave the ground, 1 where they land. */
    private static float over(float z) { return (Steppe.CLEFT + REACH - z) / (2 * REACH); }

    private void ride(LivingEntity h, Actor who, float x, float z, float saddle, int i, float t, boolean cheers) {
        float k = over(z), leap = phase(z, i), landed = (Steppe.CLEFT - REACH - z) / SPEED, before = (z - Steppe.CLEFT - REACH) / SPEED;
        boolean flying = k > 0 && k < 1;
        float hit = landed > 0 ? Moves.wobble(landed) : 0, ready = Ease.window(before, 0, 0.05F, 0.1F, 0.32F);
        float up = flying ? HIGH * (0.9F + 0.2F * Ease.noise(i, 3)) * Moves.arc(k) : 0.13F * (0.5F + 0.5F * Mth.sin(leap));
        float pitch = flying ? Mth.lerp(Ease.smooth(k), -25, 22) : 4.5F * Mth.cos(leap) - 5 * ready + 9 * hit;
        Vec3 feet = land.at(x, up, z);
        float gait = leap / 0.6662F, stretched = (float) Math.round(leap / Mth.TWO_PI) * Mth.TWO_PI / 0.6662F;
        Cast.put(h, feet, 180, flying ? -10 : 6 * Mth.sin(leap + 1), flying ? stretched : gait, flying ? 0.75F : 1);
        float tall = flying ? 1 + 0.05F * Moves.arc(k) : 1 - 0.09F * ready - 0.12F * hit;
        Warp.of(h).reset().scale(1, tall).turn(pitch, 0, 0, 0.9F);
        // The rider sits on the turning horse and lifts out of the saddle at the top.
        float a = pitch * Mth.DEG_TO_RAD, light = flying ? 0.3F * Moves.arc((k - 0.15F) / 0.95F) : 0.04F + 0.04F * Mth.sin(leap - 0.7F);
        double seat = saddle * tall - 0.9 + light, back = -0.12;
        who.put(feet.add(0, 0.9 + seat * Mth.cos(a) - back * Mth.sin(a), -(back * Mth.cos(a) + seat * Mth.sin(a))), 180).hold(null, null);
        // Pressed into the saddle as the horse goes up, nearly thrown out of it as it comes down; at the landing everything goes down at once.
        var seated = Moves.ride(flying ? 0.2F + 1.3F * Moves.arc(k) : Mth.sin(leap - 0.7F) - 1.2F * Math.max(0, hit), flying ? 1.1F - 1.9F * Ease.smooth(k) : Mth.cos(leap - 0.4F) + 1.4F * hit);
        who.gesture(cheers ? Moves.mix(seated, Moves.both(seated, i == 0 ? Moves.raise() : Moves.cheer(t + i)), i == 0 ? Ease.window(k, 0.05F, 0.3F, 0.8F, 1.1F) : 0.9F) : seated);
        // Bent forward over the neck.
        who.turn(pitch * 0.8F + (flying ? 4 : 11), 0, 0, 0).squash(1 + (flying ? 0.05F : -0.1F * hit));
        who.look(180 + 24 * Mth.sin(i * 2.3F + t * 0.8F), i == 0 ? -4 : 2);
    }

    /** The last one. */
    private static final float DOWN = 0.36F, STOP = 0.95F;
    private void last(Actor who, float t, float u) {
        float k = Ease.span(u, -0.5F, DOWN), slide = Ease.out(Ease.span(u, DOWN, STOP)), hit = Moves.wobble(u - DOWN) * (u > DOWN ? 1 : 0), turn = Ease.pop(Ease.span(u, STOP + 0.05F, STOP + 0.4F));
        float z = u < DOWN ? Mth.lerp(k, Steppe.CLEFT + REACH, Steppe.CLEFT - REACH + 1) : Steppe.CLEFT - REACH + 1 - 4.4F * slide, up = u < DOWN ? 2.9F * Moves.arc(k) : 0, yaw = 180 + 24 * turn;
        float pitch = u < DOWN ? Mth.lerp(k, -30, 34) : -9 * (1 - slide) + 14 * hit;
        Vec3 feet = land.at(-0.9, up, z);
        // Its legs run on in the air.
        Cast.put(pig, feet, yaw, -8 * turn, u < STOP ? 40 + u * 34 : 60, u < DOWN ? 1 : 0.6F * (1 - slide));
        float tall = 1 - 0.28F * hit;
        Warp.of(pig).reset().scale(1 / Mth.sqrt(tall), tall).turn(pitch, 0, 0, 0.45F);
        float a = pitch * Mth.DEG_TO_RAD, light = u < DOWN ? 0.42F * k : 0.42F * Math.max(0, 1 - (u - DOWN) * 9);
        double seat = PIG * tall - 0.45 + light;
        who.put(feet.add(Mth.sin(yaw * Mth.DEG_TO_RAD) * -0.02, 0.45 + seat * Mth.cos(a), -seat * Mth.sin(a)), yaw).hold(new ItemStack(Items.CARROT_ON_A_STICK), null);
        var seated = Moves.ride(u < DOWN ? 1.2F * k : -0.8F * hit, u < DOWN ? -0.8F * k : 1.6F * hit);
        who.gesture(Moves.mix(Moves.both(seated, Moves.cheer(t * 2)), Moves.both(seated, Moves.waveLeft(t)), Ease.smooth(u, DOWN, STOP + 0.3F))).turn(pitch * 0.8F, 0, 0, 0).squash(1 - 0.2F * hit);
        who.look(yaw + 4 * turn, u < DOWN ? 20 : -2);
    }

    // ---- the picture ----

    private static final int DUST = 0xD9A66B;

    @Override public int[] sky(float t) { return new int[] {0xF0B068, 0xCF8A78, 0x4A62A6}; }

    @Override public void draw(WorldDraw w, float t, float b) {
        float s = t / SONG;
        int n = shot(s);
        Vec3 sun = Heaven.sun(TIME);
        land.haze(34, 330, 0xE9A968);
        land.land(w);
        if (!w.solid()) {
            Vec3 at = w.cam().add(sun.scale(150));
            Fx.glow(w, at, 46, 0xFFB050, 0.34F);
            Fx.glow(w, at, 17, 0xFFE6B0, 0.55F);
            Air.rays(w, t, sun, w.cam().add(new Vec3(w.camera().getLookVector()).scale(20)).add(0, 2, 0), 24, 0xFFC27A, n == 3 ? 0.07F : 0.045F);
        }
        float lead = lead(s);
        for (int i = 0; i < HERD.length; i++) {
            float z = place(i, s), x = lane(i, s), k = over(z);
            boolean flying = k > 0 && k < 1;
            Vec3 feet = land.at(x, 0, z);
            if (feet.distanceToSqr(w.cam()) > 75 * 75) continue;
            if (!flying) Bits.shadow(w, feet, sun, 2.1F, 0.9F, 0.55F);
            Bits.rim(w, feet.add(0, flying ? HIGH * Moves.arc(k) + 0.6 : 0.6, 0), 0xFFC070, 0.16F);
            // Every hoofbeat throws up dust that stays behind.
            int beat = Mth.floor(-z / 1.9F);
            for (int j = 0; j < 6; j++) {
                float hoof = (beat - j) * 1.9F, dt = (-z - hoof) / SPEED;
                if (over(-hoof) > 0 && over(-hoof) < 1) continue;
                Bits.dust(w, land.at(x + (j % 2 - 0.5) * 0.5, 0, -hoof + 0.6), 1.15F, dt / 1.1F, 5, i * 31 + beat - j, DUST);
            }
            if (landed(z) > 0) Bits.dust(w, land.at(x, 0, Steppe.CLEFT - REACH), 2.1F, landed(z) / 1.0F, 16, 77 + i, DUST);
            if (flag(i)) banner(w, i, t);
        }
        // The cloud that they leave behind, with the sun in it.
        if (n < 3) for (int i = 0; i < 34; i++) {
            float a = Ease.noise(i, 61), c = Ease.noise(i, 62), old = Mth.frac(t * 0.32F + Ease.noise(i, 63));
            Fx.glow(w, land.at(-15 + 26 * a, 0.7 + 2.6 * old, lead + 9 + 38 * c + SPEED * 1.4 * old), 2.6F + 4 * old, 0xF2A95E, 0.12F * Moves.arc(old));
        }
        if (n == 3) {
            // Sand and stones that fall down from the edge.
            float u = since(s) * 0.6F;
            if (w.solid()) for (int i = 0; i < 40; i++) {
                float a = Ease.noise(i, 71), c = Ease.noise(i, 72), dt = u - 0.15F - 0.7F * Ease.noise(i, 73);
                if (dt < 0) continue;
                Vec3 at = land.at(-12 + 17 * a, 0.2 + 0.8 * c * dt - 4.5 * dt * dt, Steppe.CLEFT + (i % 2 == 0 ? 1 : -1) * (Steppe.HALF + 0.3 - 1.5 * c * dt));
                Bits.block(w, (i % 3 == 0 ? Blocks.TERRACOTTA : Blocks.ORANGE_TERRACOTTA).defaultBlockState(), at, 0.08F + 0.16F * c, 0.08F + 0.16F * c, dt * 200 * a, dt * 160, Bits.light(w, land.at(0, 3, Steppe.CLEFT)));
            }
            for (int i = 0; i < 14; i++) Fx.glow(w, land.at(-14 + 18 * Ease.noise(i, 81), 0.4 + 1.4 * Ease.noise(i, 82), Steppe.CLEFT + (i % 2 == 0 ? 6 : -6) + 2 * Ease.noise(i, 83)), 3.4F, 0xF2A95E, 0.13F);
        }
        if (n == 4) {
            float u = since(s);
            Vec3 at = land.at(-0.9, 0, Steppe.CLEFT - REACH + 1);
            Bits.shadow(w, land.at(-0.9, 0, Steppe.CLEFT - REACH + 1 - 4.4F * Ease.out(Ease.span(u, DOWN, STOP))), sun, 1.4F, 0.7F, u < DOWN ? 0 : 0.5F);
            Bits.dust(w, at, 1.7F, (u - DOWN) / 0.9F, 18, 5, DUST);
            for (int i = 0; i < 8; i++) Bits.dust(w, at.add(0, 0, -0.55 * i), 0.9F, (u - DOWN - 0.05F * i) / 0.8F, 5, 90 + i, DUST);
            for (int i = 0; i < 16; i++) Fx.glow(w, land.at(-14 + 24 * Ease.noise(i, 81), 0.8 + 2 * Ease.noise(i, 82), Steppe.CLEFT - 7 - 9 * Ease.noise(i, 83)), 3.6F + u, 0xF2A95E, 0.10F * (1 - 0.4F * u));
        }
        if (n > 1) Fx.drift(w, t, 60, 0xFFD9A0);
    }

    private static float landed(float z) { return (Steppe.CLEFT - REACH - z) / SPEED; }

    private void banner(WorldDraw w, int i, float t) {
        Vec3 hand = riders[i].hand(true), foot = hand.add(0, -0.5, 0.05), top = hand.add(0, 2.5, 0.35);
        int light = Bits.light(w, land.at(0, 3, 0));
        Bits.rod(w, foot, top, 0.08F, Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState(), light);
        Bits.rod(w, top.add(-0.72, -0.12, 0), top.add(0.72, -0.12, 0), 0.07F, Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState(), light);
        Bits.rod(w, top, top.add(0, 0.14, 0), 0.14F, Blocks.GOLD_BLOCK.defaultBlockState(), light);
        if (!w.solid()) return;
        Vec3 c = top.add(0, -0.12, 0.06).subtract(w.cam());
        var p = w.pose();
        p.pushPose();
        p.translate(c.x, c.y, c.z);
        p.mulPose(Axis.XP.rotationDegrees(-38));
        // One sees it from behind, and there the letters should be the right way round as well.
        p.scale(-1, 1, 1);
        Bits.cloth(p, w.buffers(), false, 1.3F, 1.9F, t * 1.6F + i, 0.75F + 0.1F * Mth.sin(t * 5 + i), light);
        p.popPose();
    }

    @Override public float sun(float t) { return TIME; }
    @Override public float shafts() { return 0; }
    @Override public Look.Grade grade(float t) {
        float s = t / SONG;
        Look.Grade g = Look.PLAIN.warmth(0.5F).bloom(0.42F);
        return switch (shot(s)) {
            case 0 -> g.focus(3.2F, 0.5F).fade(1 - Ease.smooth(t, 0, 0.18F), 0x100804);
            case 1 -> g.focus(7, 0.25F);
            case 3 -> g.focus(17, 0.35F);
            case 4 -> g.focus(8, 0.4F);
            default -> g;
        };
    }

    @Override public void sounds(Cues c) {
        Cues at = (s, what) -> c.at(s * SONG / BEAT, what);
        for (float s = 0; s < CUT[3]; s += 0.17F) { float q = s; at.at(s, () -> Score.sound(SoundEvents.HORSE_GALLOP, 0.8F + 0.35F * Ease.noise((int) (q * 100), 7), q < CUT[1] ? 0.6F : 0.4F)); }
        at.at(CUT[1] + 0.6F, () -> Score.sound(SoundEvents.HORSE_ANGRY, 1, 0.5F));
        at.at(CUT[2] + 0.2F, () -> Score.sound(SoundEvents.GOAT_HORN_SOUND_VARIANTS.get(2).value(), 1, 0.35F));
        at.at(CUT[3] + 0.1F, () -> { Score.sound(SoundEvents.HORSE_JUMP, 0.7F, 0.9F); Score.sound(SoundEvents.ELYTRA_FLYING, 0.7F, 0.16F); });
        at.at(CUT[3] + 1, () -> Score.sound(SoundEvents.WARDEN_HEARTBEAT, 0.8F, 0.8F));
        at.at(CUT[3] + 1.8F, () -> Score.sound(SoundEvents.WARDEN_HEARTBEAT, 0.8F, 0.8F));
        for (int i = 0; i < 5; i++) { int n = i; at.at(CUT[4] - 0.55F + i * 0.13F, () -> Score.sound(SoundEvents.HORSE_LAND, 0.8F + 0.08F * n, 0.6F)); }
        at.at(CUT[4] + 0.05F, () -> Score.sound(SoundEvents.PIG_HURT, 1.5F, 0.6F));
        at.at(CUT[4] + DOWN / SONG, () -> { Score.sound(SoundEvents.PLAYER_SMALL_FALL, 0.8F, 0.9F); Score.sound(SoundEvents.SLIME_SQUISH, 0.8F, 0.5F); });
        at.at(CUT[4] + (STOP + 0.2F) / SONG, () -> Score.sound(SoundEvents.PIG_AMBIENT, 1, 1));
    }
}
