package dev.skm4.peek.client;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Vector3f;

/**
 * Where a hologram hangs, measured from the player: x to their left, y up from the feet, z forward, in blocks for a player of normal size.
 * The arms aim at the same places, so the finger really is on the slot.
 */
final class Place {
    static final float FORWARD = 0.64F, TILT = 0.48F, SIN = Mth.sin(TILT), COS = Mth.cos(TILT);
    /** One pixel of the player model, which is drawn a little smaller than life. */
    static final float PIXEL = 0.9375F / 16F;

    private Place() {}

    /** Size of one interface pixel in the world. */
    static float unit(float w, float h, boolean board) {
        return (float) (Math.min(board ? 0.006F : 0.0047F, Math.min(1.25F / w, 0.96F / h)) * PeekSettings.SIZE.get());
    }

    static float middle(Figure f) {
        return 1.11F - 0.3F * f.crouch;
    }

    /** A point on the panel, given in pixels from its middle, right and down as its user sees it; lift is towards them. */
    static Vector3f point(Figure f, float dx, float dy, float unit, float lift, Vector3f out) {
        float up = -dy * unit;
        return out.set(-dx * unit, middle(f) + up * COS + lift * SIN, FORWARD + up * SIN - lift * COS);
    }

    static float bodyYaw(AbstractClientPlayer p, float partial) {
        float body = Mth.rotLerp(partial, p.yBodyRotO, p.yBodyRot);
        // As the game does it for riders of animals
        if (p.isPassenger() && p.getVehicle() instanceof LivingEntity mount && mount.shouldRiderSit()) {
            float head = Mth.rotLerp(partial, p.yHeadRotO, p.yHeadRot);
            float d = Math.clamp(Mth.wrapDegrees(head - Mth.rotLerp(partial, mount.yBodyRotO, mount.yBodyRot)), -85F, 85F);
            body = head - d;
            if (d * d > 2500) body += d * 0.2F;
        }
        return body;
    }

    /** Works for the scale attribute and for Pehkui, which both change the height of the eyes. */
    static float size(AbstractClientPlayer p) {
        float usual = switch (p.getPose()) {
            case CROUCHING -> 1.27F;
            case SWIMMING, FALL_FLYING, SPIN_ATTACK -> 0.4F;
            case SLEEPING -> 0.2F;
            default -> 1.62F;
        };
        return Math.clamp(p.getEyeHeight() / usual, 0.1F, 10F);
    }
}
