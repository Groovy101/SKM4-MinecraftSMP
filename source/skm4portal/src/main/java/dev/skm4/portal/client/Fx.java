package dev.skm4.portal.client;

import dev.skm4.portal.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Sounds, dust and sparks, and the knocks against the camera. All of it comes from the game itself. */
final class Fx {
    private static final RandomSource R = RandomSource.create();

    private Fx() {}

    private static ClientLevel level() { return Minecraft.getInstance().level; }

    private static void sound(Vec3 at, SoundEvent s, float loud, float pitch) { level().playLocalSound(at.x, at.y, at.z, s, SoundSource.PLAYERS, loud, pitch + (R.nextFloat() - 0.5F) * 0.06F, false); }

    private static void sound(Vec3 at, Holder<SoundEvent> s, float loud, float pitch) { sound(at, s.value(), loud, pitch); }

    private static float r() { return R.nextFloat() * 2 - 1; }

    private static void puff(ParticleOptions what, Vec3 at, int n, double wide, Vec3 way, double wild) {
        // The player's own choice of fewer particles counts here too.
        for (int i = 0; i < n; i++) level().addParticle(what, at.x + r() * wide, at.y + r() * wide, at.z + r() * wide, way.x + r() * wild, way.y + r() * wild, way.z + r() * wild);
    }

    /** What is really under the feet flies up, in a ring along the ground. */
    private static void dust(Vec3 feet, int n, double fast) {
        BlockPos below = BlockPos.containing(feet.x, feet.y - 0.1, feet.z);
        BlockState s = level().getBlockState(below);
        if (s.getRenderShape() == RenderShape.INVISIBLE) return;
        var bits = new BlockParticleOption(ParticleTypes.BLOCK, s);
        for (int i = 0; i < n; i++) {
            double a = i * 2 * Math.PI / n + r() * 0.2, x = Math.cos(a), z = Math.sin(a);
            level().addParticle(bits, feet.x + x * 0.35, feet.y + 0.08, feet.z + z * 0.35, x * fast, 0.12 + R.nextFloat() * 0.1, z * fast);
            if (i % 3 == 0) level().addParticle(ParticleTypes.POOF, feet.x + x * 0.4, feet.y + 0.1, feet.z + z * 0.4, x * fast * 0.45, 0.01, z * fast * 0.45);
        }
        sound(feet, s.getSoundType(level(), below, null).getStepSound(), 0.7F, 0.9F);
    }

    /** The sparks that belong to a portal. */
    private static ParticleOptions sparks(Theme t) {
        return switch (t) {
            case NETHER, OTHER -> ParticleTypes.PORTAL;
            case END, DROP -> ParticleTypes.REVERSE_PORTAL;
            case ELYTHIA -> ParticleTypes.GLOW;
            case THORAXIS -> ParticleTypes.WITCH;
            case CAVARYN -> ParticleTypes.SMALL_FLAME;
            case DEEP -> ParticleTypes.BUBBLE;
        };
    }

    static void play(Show s, String what) {
        if (level() == null) return;
        Pose p = s.pose();
        Vec3 feet = s.feet(p), body = s.spot(p, 1, 0, 6, 0), gate = s.site.gate().add(0, 1.1, 0);
        boolean wet = s.site.wet();
        switch (what) {
            case "whoosh" -> { sound(gate, SoundEvents.SLIME_SQUISH_SMALL, 0.7F, 1.3F); sound(gate, SoundEvents.PLAYER_ATTACK_SWEEP, 0.45F, 1.1F); puff(sparks(s.theme), gate, 14, 0.4, s.out.scale(s.theme == Theme.NETHER || s.theme == Theme.OTHER ? 0.5 : 0.08), 0.1); }
            case "press" -> { sound(gate, SoundEvents.SLIME_BLOCK_STEP, 1, 0.6F); puff(sparks(s.theme), gate, 10, 0.4, s.out.scale(0.2), 0.3); }
            case "press2" -> { sound(gate, SoundEvents.SLIME_BLOCK_PLACE, 1, 0.55F); sound(gate, SoundEvents.SLIME_BLOCK_STEP, 0.8F, 0.8F); puff(sparks(s.theme), gate, 16, 0.5, s.out.scale(0.2), 0.4); Scenes.knock(s, 0.02F); }
            case "snap" -> {
                sound(gate, SoundEvents.SLIME_SQUISH, 1, 1.5F); sound(gate, SoundEvents.FIRECHARGE_USE, 0.7F, 1.1F); sound(gate, SoundEvents.PLAYER_ATTACK_SWEEP, 0.7F, 0.8F);
                puff(sparks(s.theme), gate, 40, 0.5, s.out.scale(0.6), 0.9); puff(ParticleTypes.FLAME, gate, 14, 0.3, s.out.scale(0.16), 0.06); puff(ParticleTypes.LARGE_SMOKE, gate, 8, 0.3, s.out.scale(0.08), 0.03);
                Scenes.knock(s, 0.07F);
            }
            case "land" -> { dust(feet, 22, 0.2); sound(feet, SoundEvents.PLAYER_SMALL_FALL, 1, 0.9F); Scenes.knock(s, 0.06F); }
            case "splat" -> { dust(feet, 30, 0.26); sound(feet, SoundEvents.PLAYER_BIG_FALL, 1, 0.8F); sound(feet, SoundEvents.SLIME_BLOCK_FALL, 1, 0.7F); Scenes.knock(s, 0.08F); }
            case "bump" -> { dust(feet, 16, 0.16); sound(feet, SoundEvents.PLAYER_SMALL_FALL, 1, 1.1F); Scenes.knock(s, 0.05F); }
            case "boing" -> sound(feet, SoundEvents.SLIME_JUMP_SMALL, 0.9F, 1.4F);
            case "step", "tap" -> { if (what.equals("tap")) feet = s.site.gate().add(s.out.scale(0.4)); dust(feet, 7, 0.08); }
            case "soft" -> { var ground = level().getBlockState(BlockPos.containing(feet.x, s.floor(p) - 0.1, feet.z)); sound(feet, ground.getSoundType().getStepSound(), 0.5F, 1.1F); }
            case "skid" -> { dust(feet, 14, 0.12); sound(feet, SoundEvents.SAND_FALL, 0.8F, 1.2F); Scenes.knock(s, 0.03F); }
            case "hiss" -> { sound(body, SoundEvents.FIRE_EXTINGUISH, 0.45F, 1.6F); puff(ParticleTypes.SMOKE, tail(s, p), 6, 0.08, new Vec3(0, 0.05, 0), 0.02); }
            case "notice" -> sound(body, SoundEvents.NOTE_BLOCK_BIT, 0.35F, 1.7F);
            case "pat" -> { sound(body, SoundEvents.PLAYER_ATTACK_WEAK, 0.8F, 1.2F); puff(ParticleTypes.LARGE_SMOKE, tail(s, p), 5, 0.1, new Vec3(0, 0.06, 0), 0.04); }
            case "out" -> { sound(body, SoundEvents.FIRE_EXTINGUISH, 0.7F, 1.2F); puff(ParticleTypes.CLOUD, tail(s, p), 8, 0.1, new Vec3(0, 0.05, 0), 0.05); }
            case "tear" -> { sound(gate, SoundEvents.ENDER_EYE_DEATH, 1, 0.7F); sound(gate, SoundEvents.CHORUS_FLOWER_GROW, 0.7F, 0.6F); puff(sparks(s.theme), top(s), 36, 0.5, Vec3.ZERO, 0.08); }
            case "kick" -> sound(body, SoundEvents.PLAYER_ATTACK_NODAMAGE, 0.6F, 1.5F);
            case "slip" -> { sound(body, SoundEvents.ITEM_FRAME_REMOVE_ITEM, 0.8F, 0.7F); puff(sparks(s.theme), top(s), 14, 0.35, new Vec3(0, -0.06, 0), 0.05); }
            case "shut" -> { sound(top(s), SoundEvents.ENDER_CHEST_CLOSE, 0.8F, 1.7F); sound(top(s), SoundEvents.PLAYER_ATTACK_SWEEP, 0.4F, 1.8F); puff(ParticleTypes.END_ROD, top(s), 14, 0.12, Vec3.ZERO, 0.07); Scenes.knock(s, 0.03F); }
            case "snore" -> { sound(body, SoundEvents.FOX_SLEEP, 0.9F, 0.8F); puff(ParticleTypes.CLOUD, s.spot(p, 0, 0, -3, -5), 2, 0.03, new Vec3(0, 0.05, 0), 0.01); }
            case "wake" -> sound(body, SoundEvents.PLAYER_BREATH, 0.8F, 1.3F);
            case "blink" -> sound(body, SoundEvents.NOTE_BLOCK_HAT, 0.5F, 0.9F);
            case "run" -> { sound(feet, SoundEvents.PLAYER_ATTACK_NODAMAGE, 0.6F, 1.7F); puff(ParticleTypes.CLOUD, feet, 4, 0.2, new Vec3(0, -0.03, 0), 0.05); }
            case "turn" -> sound(body, SoundEvents.PLAYER_ATTACK_SWEEP, 0.7F, 1.3F);
            case "plop" -> { sound(gate, SoundEvents.SLIME_SQUISH_SMALL, 1, 1.0F); puff(sparks(s.theme), body, 5, 0.3, s.out.scale(0.03), 0.02); }
            case "pull" -> { sound(gate, SoundEvents.LEASH_KNOT_PLACE, 1, 0.6F); sound(gate, SoundEvents.SLIME_BLOCK_PLACE, 0.8F, 0.5F); }
            case "cork" -> { sound(gate, SoundEvents.CHICKEN_EGG, 1, 0.7F); sound(gate, SoundEvents.SLIME_SQUISH, 1, 1.3F); puff(sparks(s.theme), gate, 24, 0.3, s.out.scale(0.12), 0.08); puff(ParticleTypes.POOF, gate, 10, 0.3, s.out.scale(0.12), 0.05); Scenes.knock(s, 0.06F); }
            case "rattle" -> { sound(gate, SoundEvents.COPPER_DOOR_CLOSE, 0.9F, 0.7F); sound(gate, SoundEvents.ZOMBIE_ATTACK_IRON_DOOR, 0.25F, 1.4F); puff(wet ? ParticleTypes.BUBBLE : ParticleTypes.POOF, gate, 10, 0.4, s.out.scale(0.1), 0.05); Scenes.knock(s, 0.03F); }
            case "burst" -> {
                sound(gate, SoundEvents.COPPER_DOOR_OPEN, 1, 0.8F); sound(gate, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 0.8F, 0.9F); sound(gate, SoundEvents.BUBBLE_COLUMN_UPWARDS_INSIDE, 1, 0.8F);
                puff(wet ? ParticleTypes.BUBBLE : ParticleTypes.SPLASH, gate, 70, 0.45, s.out.scale(0.5), 0.25); Scenes.knock(s, 0.07F); door(s, true);
            }
            case "open" -> { sound(gate, SoundEvents.COPPER_DOOR_OPEN, 1, 1); puff(wet ? ParticleTypes.BUBBLE : ParticleTypes.SPLASH, gate, 24, 0.4, s.out.scale(0.35), 0.15); door(s, true); }
            case "bubbles" -> { sound(body, SoundEvents.BUBBLE_COLUMN_WHIRLPOOL_AMBIENT, 0.6F, 1.2F); puff(wet ? ParticleTypes.BUBBLE : ParticleTypes.SPLASH, body, 14, 0.4, new Vec3(0, 0.1, 0), 0.1); }
            case "wetstep" -> { dust(feet, 8, 0.08); sound(feet, SoundEvents.WET_GRASS_STEP, 0.8F, 0.9F); }
            case "shake" -> sound(body, SoundEvents.WOLF_SHAKE, 0.8F, 1.2F);
            default -> {}
        }
    }

    private static Vec3 top(Show s) { return s.site.land().add(0, s.site.tall(), 0); }

    /** The seat of the trousers. */
    private static Vec3 tail(Show s, Pose p) { return s.spot(p, 1, 0, 11, 3); }

    private static float left;

    /** What goes on all the time. */
    static void stream(Show s, float dt) {
        if (level() == null || s.brief && s.theme != Theme.DEEP) return;
        left += dt * 30;
        int n = (int) left;
        left -= n;
        if (n == 0) return;
        Pose p = s.pose();
        Vec3 gate = s.site.gate().add(0, 1.1, 0);
        float t = s.t;
        switch (s.theme) {
            case NETHER -> {
                if (t > 1 && t < 1.35F) puff(ParticleTypes.SMOKE, s.spot(p, 1, 0, 8, 0), n * 2, 0.15, Vec3.ZERO, 0.01);
                if (t > 1.7F && t < 2.6F) { puff(ParticleTypes.SMOKE, tail(s, p), n, 0.05, new Vec3(0, 0.05, 0), 0.01); if (R.nextInt(3) == 0) puff(ParticleTypes.SMALL_FLAME, tail(s, p), n, 0.07, new Vec3(0, 0.02, 0), 0.005); }
            }
            case END, DROP -> { if (t < 2.7F && R.nextInt(2) == 0) puff(ParticleTypes.REVERSE_PORTAL, top(s).add(r() * 0.7, 0, r() * 0.7), n, 0.05, new Vec3(0, -0.04, 0), 0.01); }
            case ELYTHIA -> { if (t < 2.4F && R.nextInt(4) == 0) puff(ParticleTypes.GLOW, s.spot(p, 1, 0, 6, 0), n, 0.6, Vec3.ZERO, 0.01); }
            case CAVARYN -> { if (t > 1.0F && t < 1.95F && R.nextInt(3) == 0) puff(ParticleTypes.SMALL_FLAME, gate.add(0, -0.3, 0), n, 0.35, s.out.scale(0.02), 0.01); }
            case DEEP -> {
                var drop = s.site.wet() ? ParticleTypes.BUBBLE : ParticleTypes.SPLASH;
                if (!s.brief && t > 0.95F && t < 1.8F) puff(drop, gate, n * 3, 0.35, s.out.scale(0.35), 0.1);
                if (t > (s.brief ? 0.1F : 0.95F) && t < 3.3F) puff(drop, s.spot(p, 1, 0, 6, 0), t > 2.55F ? n * 3 : n, 0.35, new Vec3(0, 0.1, 0), t > 2.55F ? 0.3 : 0.08);
            }
            default -> {}
        }
    }

    /** Only in this player's picture. The door itself stays as it is, and the picture is put right when the scene ends. */
    static void door(Show s, boolean open) {
        if (s.theme != Theme.DEEP || level() == null || !(s.site.block().getBlock() instanceof DoorBlock)) return;
        BlockPos low = BlockPos.containing(s.site.gate().add(0, 0.1, 0));
        if (open && s.was == null) {
            BlockState a = level().getBlockState(low), b = level().getBlockState(low.above());
            if (!(a.getBlock() instanceof DoorBlock) || !(b.getBlock() instanceof DoorBlock) || a.getValue(DoorBlock.OPEN)) return;
            s.was = new BlockState[] {a, b};
            level().setBlock(low, a.setValue(DoorBlock.OPEN, true), 18);
            level().setBlock(low.above(), b.setValue(DoorBlock.OPEN, true), 18);
        } else if (!open && s.was != null) {
            for (int i = 0; i < 2; i++) if (level().getBlockState(low.above(i)) == s.was[i].setValue(DoorBlock.OPEN, true)) level().setBlock(low.above(i), s.was[i], 18);
            s.was = null;
        }
    }
}
