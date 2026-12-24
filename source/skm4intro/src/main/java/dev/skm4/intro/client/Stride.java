package dev.skm4.intro.client;

import net.minecraft.world.entity.WalkAnimationState;

/** Legs that follow from the way walked, not from the ticks that have passed. */
final class Stride {
    private Stride() {}

    static void set(WalkAnimationState w, float position, float speed) {
        // speed(partial) mixes the last two values and position(partial) steps back by speed * (1 - partial): with both the same it stays exact enough,
        // and with the access transformer both are simply set.
        w.speedOld = speed;
        w.speed = speed;
        w.position = position;
    }
}
