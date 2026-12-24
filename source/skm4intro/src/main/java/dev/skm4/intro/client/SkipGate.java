package dev.skm4.intro.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

/** Hold the left button for ten seconds: a ring fills up. Then a question in the middle: really skip? */
final class SkipGate {
    static final float HOLD = 10;

    private final FilmScreen screen;
    private boolean down, asking;

    SkipGate(FilmScreen screen) { this.screen = screen; }

    boolean asking() { return asking; }

    void press(double x, double y, int button) {}

    void release(int button) {}

    void key(int key) {}

    void draw(GuiGraphics g, int mx, int my, int width, int height) {}
}
