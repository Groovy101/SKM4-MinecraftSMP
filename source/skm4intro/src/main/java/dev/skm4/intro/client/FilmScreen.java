package dev.skm4.intro.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ProgressScreen;
import org.lwjgl.glfw.GLFW;

/** In front of the film, so that no key or click reaches the game. One of the game's own waiting screens, so other mods do not take it for something the player is busy with. */
final class FilmScreen extends ProgressScreen {
    private final SkipGate gate = new SkipGate(this);
    private final VolumeNote note = new VolumeNote();

    FilmScreen() { super(false); }

    /** The skip question is open: picture and music stand still. */
    boolean frozen() { return gate.asking(); }

    @Override protected void init() { cursor(gate.asking()); }

    @Override public boolean isPauseScreen() { return false; }
    @Override public boolean shouldCloseOnEsc() { return false; }
    @Override public void renderBackground(GuiGraphics g, int x, int y, float p) {}

    @Override public void render(GuiGraphics g, int x, int y, float p) {
        Intro.overlay(g, width, height);
        if (Intro.playing() && !Intro.card()) gate.draw(g, x, y, width, height);
        if (Intro.playing()) note.draw(g, width, height);
    }

    /** The mouse pointer is only there while there is something to click. */
    void cursor(boolean shown) {
        GLFW.glfwSetInputMode(Minecraft.getInstance().getWindow().getWindow(), GLFW.GLFW_CURSOR, shown ? GLFW.GLFW_CURSOR_NORMAL : GLFW.GLFW_CURSOR_HIDDEN);
    }

    @Override public void removed() { cursor(true); note.close(); }

    @Override public boolean mouseClicked(double x, double y, int button) {
        // The click that begins the film doesn't count for skipping it, also when the button stays down.
        if (!Intro.card()) gate.press(x, y, button); else if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) Intro.begin();
        return true;
    }
    @Override public boolean mouseReleased(double x, double y, int button) { gate.release(button); return true; }
    @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) { return true; }
    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) { if (Intro.card()) note.scroll(dy); return true; }
    @Override public boolean keyPressed(int key, int scan, int mods) { gate.key(key); return true; }
    @Override public boolean charTyped(char c, int mods) { return true; }
}
