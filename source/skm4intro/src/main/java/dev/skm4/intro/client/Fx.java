package dev.skm4.intro.client;

import net.minecraft.world.phys.Vec3;

/** Petals and light, in the same style as SKM4 Flow. All of it follows from t, nothing is simulated. */
public final class Fx {
    private Fx() {}

    /** A whirl of petals that closes around somebody and lets go again. k: 0 to 1; at 0.5 it is closed and the one inside may appear. */
    public static void whirl(WorldDraw w, Vec3 feet, float height, float k, int rgb) {}

    /** Petals blown outwards from a point. k: 0 to 1. */
    public static void burst(WorldDraw w, Vec3 at, float radius, float k, int count, int rgb) {}

    /** Petals drifting through the picture around the camera, everywhere in the scene. */
    public static void drift(WorldDraw w, float t, int count, int rgb) {}

    /** A soft round light that always faces the camera. */
    public static void glow(WorldDraw w, Vec3 at, float size, int rgb, float alpha) {}

    /** A ring of light on the ground that grows from 0 to radius with k. */
    public static void ring(WorldDraw w, Vec3 at, float radius, float k, int rgb) {}

    /** A beam from the sky. */
    public static void beam(WorldDraw w, Vec3 foot, float width, float height, int rgb, float alpha) {}
}
