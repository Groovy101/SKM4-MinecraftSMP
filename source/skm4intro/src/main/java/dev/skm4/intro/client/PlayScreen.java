package dev.skm4.intro.client;

import net.minecraft.client.GameNarrator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import org.lwjgl.glfw.GLFW;

/** In front of the game until the player clicks. Not a ProgressScreen like FilmScreen: SKM4 Menu takes those for the loading screen until five seconds after it closed, and draws its school over them. */
final class PlayScreen extends Screen {
    PlayScreen() { super(GameNarrator.NO_TITLE); }

    /** One of the keys that start the game is down, perhaps still from sending the password. */
    static boolean held() {
        long w = Minecraft.getInstance().getWindow().getWindow();
        return GLFW.glfwGetKey(w, GLFW.GLFW_KEY_SPACE) == GLFW.GLFW_PRESS || GLFW.glfwGetKey(w, GLFW.GLFW_KEY_ENTER) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(w, GLFW.GLFW_KEY_KP_ENTER) == GLFW.GLFW_PRESS || GLFW.glfwGetMouseButton(w, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public boolean shouldCloseOnEsc() { return false; }
    @Override public void renderBackground(GuiGraphics g, int x, int y, float p) {}

    /** It never outlives its reason, so nobody can get stuck behind it. */
    @Override public void tick() { if (!PlayCard.pending() && Minecraft.getInstance().screen == this) Minecraft.getInstance().setScreen(null); }

    @Override public void render(GuiGraphics g, int x, int y, float p) {
        if (PlayCard.pending()) Intro.guard("Click to play", () -> PlayCard.draw(g, x, y, width, height));
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return true;
        if (Password.needed()) Password.click(x, y); else PlayCard.go();
        return true;
    }
    @Override public boolean mouseReleased(double x, double y, int button) { return true; }
    @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) { return true; }
    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) { return true; }
    @Override public boolean charTyped(char c, int mods) { if (Password.needed()) Password.type(c); return true; }

    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ESCAPE) PlayCard.pause();
        else if (Password.needed()) Password.key(key, mods);
        else if (key == GLFW.GLFW_KEY_SPACE || key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) PlayCard.go();
        return true;
    }
}
