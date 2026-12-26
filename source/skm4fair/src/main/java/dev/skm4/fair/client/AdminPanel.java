package dev.skm4.fair.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.PlayerSkin;

/** What the fair play page needs from the core's /admin screen. AdminScreenMixin puts it on that class. */
public interface AdminPanel {
    int fair$button(GuiGraphics g, int x, int y, String label, int face, boolean enabled, Runnable run);

    void fair$scrollbar(GuiGraphics g, int x, int y, int h, int pos, int shown, int total);

    /** The dark panel that every part of the window stands on. */
    void fair$panel(GuiGraphics g, int x, int y, int w, int h);

    void fair$playerList(GuiGraphics g, int x, int y, int w, int h);

    void fair$hit(int x, int y, int w, int h, Runnable run);

    boolean fair$in(int x, int y, int w, int h);

    String fair$clip(String s, int w);

    PlayerSkin fair$skin(String uuid);

    void fair$confirm(String title, String text, String button, Runnable then);

    String fair$selected();

    void fair$select(String name);

    /** Back to nobody. */
    void fair$clear();

    boolean fair$onPage();

    void fair$openPage();

    void fair$say(String text, boolean ok);
}
