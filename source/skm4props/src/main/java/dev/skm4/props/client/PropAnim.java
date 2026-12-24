package dev.skm4.props.client;

import dev.skm4.props.PropKind;
import dev.skm4.props.Props;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** The moving parts of one disguised player, advanced once per client tick. 0 is "inside the prop", 1 is "popped out". */
final class PropAnim {
    /** Movement per tick that counts as walking. Hidden, it has to be more than the slide to the middle of the block. */
    private static final double MOVING = 0.008;
    private static final double MOVING_HIDDEN = 0.045;

    final AbstractClientPlayer player;
    final PropKind kind;
    final Spring legs = new Spring();
    final Spring arms = new Spring();
    final Spring head = new Spring();
    /** Extra height of the lid over where it would rest, in pixels. */
    final Spring lid = new Spring();
    /** Added to the prop's height: negative is squashed, positive is stretched. */
    final Spring squash = new Spring();
    final Spring rattle = new Spring();
    final Spring lean = new Spring();
    float yaw;
    float yawOld;
    /** Body rotation at the last tick. If the renderer sees another one, a screen (the inventory) is posing the player. */
    float bodySeen;
    boolean settled;
    private boolean hidden;
    private int since = 100;
    private int still;
    private float restYaw;
    private double fallSpeed;
    private boolean airborne;
    private int step;

    PropAnim(AbstractClientPlayer player, PropKind kind) {
        this.player = player;
        this.kind = kind;
        this.hidden = Props.hidden(player);
        this.yaw = this.yawOld = player.yBodyRot;
        this.restYaw = snap(yaw);
    }

    private static float snap(float yaw) {
        return Math.round(yaw / 90F) * 90F;
    }

    void poke() {
        rattle.kick(player.getRandom().nextBoolean() ? 9F : -9F);
        lid.kick(1.6F);
        sound(kind == PropKind.CHEST ? SoundEvents.CHEST_LOCKED : SoundEvents.WOOD_HIT, 0.6F, 1.1F);
    }

    void tick() {
        double dx = player.getX() - player.xo;
        double dy = player.getY() - player.yo;
        double dz = player.getZ() - player.zo;
        boolean hide = Props.hidden(player);
        double least = hide ? MOVING_HIDDEN : MOVING;
        boolean moving = dx * dx + dz * dz > least * least;
        since++;
        if (hide != hidden) {
            hidden = hide;
            since = 0;
            still = 0;
            popOrDuck(hide);
        }
        still = moving || !hide ? 0 : still + 1;

        // Popping out goes feet, arms, head. Ducking goes the other way round, faster and without a bounce.
        boolean peek = hide && moving && since > 6;
        float legsTo = hide ? (peek ? 0.3F : 0F) : 1F;
        float armsTo = hide || since < 3 ? 0F : 1F;
        float headTo = hide ? (peek ? 0.55F : 0F) : since < 5 ? 0F : 1F;
        if (hide) {
            legs.tick(since < 2 ? 1F : legsTo, 0.45F, 0.5F);
            arms.tick(armsTo, 0.6F, 0.5F);
            head.tick(headTo, 0.5F, 0.5F);
        } else {
            legs.tick(legsTo, 0.40F, 0.66F);
            arms.tick(armsTo, 0.35F, 0.70F);
            head.tick(headTo, 0.34F, 0.72F);
        }

        // Jumping stretches, landing squashes and throws the lid up.
        boolean ground = player.onGround() || player.isPassenger() || PropClient.flying(player);
        if (!ground) {
            if (!airborne && dy > 0.1) {
                squash.kick(0.12F);
            }
            fallSpeed = Math.min(fallSpeed, dy);
        } else if (airborne) {
            float hit = (float) Mth.clamp(-fallSpeed, 0, 1.2);
            if (hit > 0.15F) {
                squash.kick(-0.35F * hit);
                lid.kick(hide ? 1.5F * hit : 5F * hit);
            }
            fallSpeed = 0;
        }
        airborne = !ground;
        squash.tick(0F, 0.45F, 0.70F);
        // While falling the lid floats off the head.
        lid.tick(airborne && !hide ? (float) Mth.clamp(-dy * 6, 0, 5) : 0F, 0.4F, 0.70F);
        rattle.tick(0F, 0.8F, 0.72F);
        lean.tick(!hide && player.isSprinting() ? 1F : 0F, 0.3F, 0.65F);

        yawOld = yaw;
        if (hide && still > 2) {
            if (still == 3) {
                restYaw = snap(yaw);
            }
            float left = Mth.degreesDifference(yaw, restYaw);
            yaw = Math.abs(left) < 0.5F ? restYaw : yaw + Mth.clamp(left * 0.45F, -20F, 20F);
        } else {
            yaw += Mth.degreesDifference(yaw, player.yBodyRot) * 0.6F;
        }
        // Keep both ends of the interpolation on the same turn.
        if (yaw >= 360F || yaw <= -360F) {
            float whole = (int) (yaw / 360F) * 360F;
            yaw -= whole;
            yawOld -= whole;
            restYaw -= whole;
        }
        bodySeen = player.yBodyRot;

        settled = hide && yaw == restYaw && yaw == yawOld && legs.rests() && arms.rests() && head.rests() && lid.rests() && squash.rests() && rattle.rests()
            && lean.rests();
        if (!hide) {
            wander(moving);
        }
    }

    /** Wooden footsteps, one per swing of the legs. */
    private void wander(boolean moving) {
        int now = Mth.floor(player.walkAnimation.position() * 0.6662F / Mth.PI);
        if (now != step && moving && player.onGround() && !player.isInWater() && !player.isPassenger()) {
            sound(SoundEvents.WOOD_STEP, 0.12F, 1.35F + (now & 1) * 0.2F);
        }
        step = now;
    }

    private void popOrDuck(boolean hide) {
        boolean chest = kind == PropKind.CHEST;
        squash.kick(hide ? -0.10F : 0.20F);
        if (hide) {
            sound(chest ? SoundEvents.CHEST_CLOSE : SoundEvents.BARREL_CLOSE, 0.45F, 1.1F);
            dust(6, 0.05);
        } else {
            lid.kick(3F);
            sound(chest ? SoundEvents.CHEST_OPEN : SoundEvents.BARREL_OPEN, 0.45F, 1.25F);
            sound(SoundEvents.CHICKEN_EGG, 0.35F, 0.8F);
            BlockState state = (chest ? Blocks.CHEST : Blocks.BARREL).defaultBlockState();
            var r = player.getRandom();
            for (int i = 0; i < 12; i++) {
                player.level().addParticle(new BlockParticleOption(ParticleTypes.BLOCK, state),
                    player.getX() + r.nextGaussian() * 0.25, player.getY() + kind.height / 16F, player.getZ() + r.nextGaussian() * 0.25,
                    r.nextGaussian() * 0.1, 0.2, r.nextGaussian() * 0.1);
            }
        }
    }

    /** Smoke when a disguise goes on or comes off. */
    static void smoke(AbstractClientPlayer p) {
        var r = p.getRandom();
        for (int i = 0; i < 24; i++) {
            p.level().addParticle(ParticleTypes.POOF, p.getRandomX(0.9), p.getY() + r.nextDouble() * 1.6, p.getRandomZ(0.9),
                r.nextGaussian() * 0.03, r.nextGaussian() * 0.03, r.nextGaussian() * 0.03);
        }
        p.level().playLocalSound(p.getX(), p.getY(), p.getZ(), SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.PLAYERS, 0.6F, 1.2F, false);
    }

    private void dust(int count, double speed) {
        var r = player.getRandom();
        for (int i = 0; i < count; i++) {
            double a = r.nextDouble() * Math.PI * 2;
            player.level().addParticle(ParticleTypes.POOF, player.getX() + Math.cos(a) * 0.5, player.getY() + 0.05,
                player.getZ() + Math.sin(a) * 0.5, Math.cos(a) * speed, 0.01, Math.sin(a) * speed);
        }
    }

    private void sound(SoundEvent sound, float volume, float pitch) {
        player.level().playLocalSound(player.getX(), player.getY(), player.getZ(), sound, SoundSource.PLAYERS, volume, pitch, false);
    }
}
