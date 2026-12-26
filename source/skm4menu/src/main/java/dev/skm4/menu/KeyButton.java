package dev.skm4.menu;

import dev.skm4.menu.stage.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.navigation.CommonInputs;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;

/** A button of the school menu. It works when it is let go, like a real key: pressed by mistake, the mouse can still be moved away. */
final class KeyButton extends AbstractButton {
    final String id;
    String label, icon;
    Ui.Paint paint;
    final int letter;
    private final Runnable action;
    private boolean held;
    /** Keyboard: the action waits until the key can be seen going down. */
    private long doAt;

    KeyButton(String id, String label, String icon, Ui.Paint paint, int letter, Runnable action) {
        super(0, 0, 10, 10, Component.literal(label));
        this.id = id;
        this.label = label;
        this.icon = icon;
        this.paint = paint;
        this.letter = letter;
        this.action = action;
    }

    void name(String s) { if (!label.equals(s)) { label = s; setMessage(Component.literal(s)); } }
    boolean held() { return held && isHovered; }
    void hovered(boolean on) { isHovered = on; }

    @Override public void onPress() { if (doAt == 0) doAt = System.nanoTime() + 90_000_000L; }
    @Override public void onClick(double x, double y) { held = true; }
    @Override public void onRelease(double x, double y) {
        if (held && active && visible && x >= getX() && y >= getY() && x < getRight() && y < getBottom()) { Sounds.up(id); action.run(); }
        held = false;
    }
    /** Called for every picture. */
    boolean due() { return doAt != 0; }
    void run() { if (doAt != 0 && System.nanoTime() > doAt) { doAt = 0; Sounds.up(id); net.minecraft.client.Minecraft.getInstance().tell(action); } }

    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (!active || !visible || !CommonInputs.selected(key)) return false;
        Sounds.down();
        onPress();
        return true;
    }

    @Override public void playDownSound(SoundManager m) { Sounds.down(); }
    @Override protected void renderWidget(GuiGraphics g, int x, int y, float t) {}
    @Override protected void updateWidgetNarration(NarrationElementOutput o) { defaultButtonNarrationText(o); }
}
