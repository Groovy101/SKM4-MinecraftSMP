package dev.skm4.core.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * A Gerak window drawn on the car's dashboard screen. Subclasses lay out in a fixed VW x VH space (width and height are
 * set to it); this maps that space onto the screen's picture once DashCam has zoomed in, and maps the mouse back.
 * Outside a car it shows centred like a normal window.
 */
public abstract class DashPanel extends Screen {
    public static final int VW = 352, VH = 206;

    private float rx, ry, rs = 1;
    private boolean shown;

    protected DashPanel(Component title) {
        super(title);
    }

    @Override
    protected final void init() {
        width = VW;
        height = VH;
        layout();
    }

    /** Add widgets, in the VW x VH space. */
    protected abstract void layout();

    private void place() {
        if (DashCam.car() != null) {
            shown = DashCam.arrived();
            float[] r = DashCam.rect();
            rx = r[0];
            ry = r[1];
            rs = r[3] / VH;
        } else {
            var win = Minecraft.getInstance().getWindow();
            float gw = win.getGuiScaledWidth(), gh = win.getGuiScaledHeight();
            shown = true;
            rs = Math.min(1.25F, Math.min(gw * 0.94F / VW, gh * 0.94F / VH));
            rx = (gw - VW * rs) / 2;
            ry = (gh - VH * rs) / 2;
        }
    }

    private double vx(double x) { return (x - rx) / rs; }
    private double vy(double y) { return (y - ry) / rs; }

    @Override
    public final void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        place();
        if (!shown) return;
        if (DashCam.car() == null) {
            var win = Minecraft.getInstance().getWindow();
            g.fill(0, 0, win.getGuiScaledWidth(), win.getGuiScaledHeight(), 0x60000000);
        }
        g.pose().pushPose();
        g.pose().translate(rx, ry, 0);
        g.pose().scale(rs, rs, 1);
        int x = (int) Math.floor(vx(mouseX)), y = (int) Math.floor(vy(mouseY));
        super.render(g, x, y, partial);
        draw(g, x, y, partial);
        g.pose().popPose();
    }

    /** Text and pictures over the widgets, in the VW x VH space. */
    protected void draw(GuiGraphics g, int mouseX, int mouseY, float partial) {}

    /** A scissor box given in the VW x VH space. */
    protected void scissor(GuiGraphics g, int x1, int y1, int x2, int y2) {
        g.enableScissor((int) Math.floor(rx + x1 * rs), (int) Math.floor(ry + y1 * rs), (int) Math.ceil(rx + x2 * rs), (int) Math.ceil(ry + y2 * rs));
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {}

    // Mouse: nothing until the window shows, then in the VW x VH space.

    @Override
    public final boolean mouseClicked(double x, double y, int button) {
        return !shown || clicked(vx(x), vy(y), button);
    }

    @Override
    public final boolean mouseReleased(double x, double y, int button) {
        return !shown || released(vx(x), vy(y), button);
    }

    @Override
    public final boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        return !shown || dragged(vx(x), vy(y), button, dx / rs, dy / rs);
    }

    @Override
    public final boolean mouseScrolled(double x, double y, double sx, double sy) {
        return !shown || scrolled(vx(x), vy(y), sx, sy);
    }

    @Override
    public final void mouseMoved(double x, double y) {
        if (shown) super.mouseMoved(vx(x), vy(y));
    }

    protected boolean clicked(double x, double y, int button) { return super.mouseClicked(x, y, button); }
    protected boolean released(double x, double y, int button) { return super.mouseReleased(x, y, button); }
    protected boolean dragged(double x, double y, int button, double dx, double dy) { return super.mouseDragged(x, y, button, dx, dy); }
    protected boolean scrolled(double x, double y, double sx, double sy) { return super.mouseScrolled(x, y, sx, sy); }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
