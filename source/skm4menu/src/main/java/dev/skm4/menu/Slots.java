package dev.skm4.menu;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.inventory.Slot;

/** Movement in the hotbar and in inventories: the frame glides, the chosen thing comes up a little. */
public final class Slots {
    private static final int SLOTS = 9;
    private static double at, speed, lastBar, lastSlot;
    private static final double[] lift = new double[SLOTS], liftSpeed = new double[SLOTS];
    private static int chosen = -1;
    /** Weak, so that the last chest and its world are not kept after closing. */
    private static java.lang.ref.WeakReference<Slot> over = new java.lang.ref.WeakReference<>(null);
    private static double pop, popSpeed;

    private Slots() {}

    private static double now() { return System.nanoTime() / 1e9; }

    /** Once per picture, before the hotbar is drawn. */
    public static void bar(int selected) {
        double t = now(), dt = Math.min(.05, t - lastBar);
        boolean rested = t - lastBar > 1;
        lastBar = t;
        if (chosen < 0 || rested) { at = selected; speed = 0; }
        chosen = selected;
        for (int i = 0; i < 4; i++) {
            double h = dt / 4;
            speed += ((selected - at) * 900 - speed * 46) * h;
            at += speed * h;
            for (int k = 0; k < SLOTS; k++) { liftSpeed[k] += (((k == selected ? 1 : 0) - lift[k]) * 620 - liftSpeed[k] * 26) * h; lift[k] += liftSpeed[k] * h; }
        }
        if (Math.abs(selected - at) < .002 && Math.abs(speed) < .02) { at = selected; speed = 0; }
    }

    /** How far the frame is away from the chosen place, in pixels of the interface. */
    public static float away() { return Settings.inventory && chosen >= 0 ? (float) ((Math.max(-.12, Math.min(8.12, at)) - chosen) * 20) : 0; }
    public static float lift(int slot) { return Settings.inventory && slot >= 0 && slot < SLOTS ? (float) (lift[slot] * 2) : 0; }

    /** Size of the thing in this slot. The one under the mouse jumps up a little when the mouse comes onto it. */
    public static float size(Slot s, Slot hovered) {
        if (!Settings.inventory || s != hovered || s == null) return 1;
        double t = now(), gone = t - lastSlot, dt = Math.min(.05, gone);
        lastSlot = t;
        if (gone > .1 || over.get() != s) { over = new java.lang.ref.WeakReference<>(s); pop = 0; popSpeed = 0; }
        for (int i = 0; i < 4; i++) { double h = dt / 4; popSpeed += ((1 - pop) * 900 - popSpeed * 30) * h; pop += popSpeed * h; }
        return 1 + .12f * (float) pop;
    }

    /** Instead of the white veil: a gold frame around the slot. */
    public static boolean highlight(GuiGraphics g, int x, int y, int z) {
        if (!Settings.inventory) return false;
        var type = net.minecraft.client.renderer.RenderType.guiOverlay();
        g.fillGradient(type, x, y, x + 16, y + 16, 0x38fff0b0, 0x20f2b01e, z);
        g.fillGradient(type, x - 1, y - 1, x + 17, y, 0xffffe27a, 0xffffe27a, z);
        g.fillGradient(type, x - 1, y + 16, x + 17, y + 17, 0xffc8860f, 0xffc8860f, z);
        g.fillGradient(type, x - 1, y, x, y + 16, 0xffffe27a, 0xffc8860f, z);
        g.fillGradient(type, x + 16, y, x + 17, y + 16, 0xffffe27a, 0xffc8860f, z);
        return true;
    }
}
