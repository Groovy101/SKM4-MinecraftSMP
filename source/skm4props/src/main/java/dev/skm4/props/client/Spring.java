package dev.skm4.props.client;

import net.minecraft.util.Mth;

/** A value on a spring: it overshoots and settles, which is what makes the pop look like a pop. */
final class Spring {
    private float old;
    private float now;
    private float speed;

    void tick(float target, float pull, float keep) {
        old = now;
        speed = (speed + (target - now) * pull) * keep;
        now += speed;
        if (Math.abs(target - now) < 0.004F && Math.abs(speed) < 0.004F) {
            now = target;
            speed = 0F;
        }
    }

    void kick(float amount) {
        speed += amount;
    }

    float at(float partial) {
        return Mth.lerp(partial, old, now);
    }

    /** True when it rests at zero and also did last tick. */
    boolean rests() {
        return now == 0F && old == 0F;
    }
}
