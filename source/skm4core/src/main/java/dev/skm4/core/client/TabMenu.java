package dev.skm4.core.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Scoreboard;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

/**
 * Hold Tab (the player list) and right-click: the mouse comes free and two buttons appear under the list, to order a
 * Hahamove courier or call a Gerak. Letting go of Tab closes it again.
 */
public final class TabMenu {
    private TabMenu() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener(TabMenu::onMouse);
        NeoForge.EVENT_BUS.addListener(TabMenu::onHud);
    }

    private static final int W = 120, H = 20, GAP = 8;
    private static final Component COURIER = Component.literal("📦 Order courier"), GERAK = Component.literal("🚗 Call Gerak");

    /** Left edge of the first button and the top of both, for a screen this wide and tall. */
    private static int left(int width) { return width / 2 - W - GAP / 2; }
    private static int top(int height) { return height - 82; }

    /** While Tab is held in game: the buttons already show (not clickable yet), with a hint to right-click. */
    private static void onHud(net.neoforged.neoforge.client.event.RenderGuiEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null || mc.player == null || mc.options.hideGui || !mc.options.keyPlayerList.isDown()) return;
        GuiGraphics g = e.getGuiGraphics();
        int w = g.guiWidth(), h = g.guiHeight(), x = left(w), y = top(h);
        float pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        Button.builder(COURIER, b -> {}).bounds(x, y, W, H).build().render(g, -1, -1, pt);
        Button.builder(GERAK, b -> {}).bounds(x + W + GAP, y, W, H).build().render(g, -1, -1, pt);
        g.drawCenteredString(mc.font, Component.literal("Right-click to choose"), w / 2, y - 11, 0xFFFFFF);
    }

    private static void onMouse(InputEvent.MouseButton.Pre e) {
        Minecraft mc = Minecraft.getInstance();
        if (e.getButton() != GLFW.GLFW_MOUSE_BUTTON_RIGHT || e.getAction() != GLFW.GLFW_PRESS) return;
        if (mc.screen != null || mc.player == null || !mc.options.keyPlayerList.isDown()) return;
        e.setCanceled(true);
        mc.setScreen(new Menu());
    }

    static final class Menu extends Screen {
        Menu() {
            super(Component.literal("Services"));
        }

        @Override
        protected void init() {
            int y = top(height);
            int x = left(width);
            addRenderableWidget(Button.builder(COURIER, b -> run("hahamove"))
                    .bounds(x, y, W, H).tooltip(Tooltip.create(Component.literal("Hahamove: send items to another player (RM20 a parcel)"))).build());
            addRenderableWidget(Button.builder(GERAK, b -> run("gerak"))
                    .bounds(x + W + GAP, y, W, H).tooltip(Tooltip.create(Component.literal("Gerak: a ride to a player, a stop or a place you have been"))).build());
        }

        private void run(String command) {
            if (minecraft != null && minecraft.player != null) minecraft.player.connection.sendCommand(command);
            onClose();
        }

        /** Held Tab repeats: swallow it, or each repeat moves the highlight to the other button. */
        @Override
        public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
            if (minecraft != null && minecraft.options.keyPlayerList.matches(keyCode, scanCode)) return true;
            return super.keyPressed(keyCode, scanCode, modifiers);
        }

        /** Tab let go: back to the game (key events reach the screen now, not the key binding). */
        @Override
        public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
            if (minecraft != null && minecraft.options.keyPlayerList.matches(keyCode, scanCode)) {
                onClose();
                return true;
            }
            return super.keyReleased(keyCode, scanCode, modifiers);
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
            Minecraft mc = Minecraft.getInstance();
            // The player list stays up: the HUD draws it while Tab counts as held; draw it here if it doesn't.
            if (!mc.options.keyPlayerList.isDown() && mc.level != null) {
                Scoreboard board = mc.level.getScoreboard();
                mc.gui.getTabList().setVisible(true);
                mc.gui.getTabList().render(g, width, board, board.getDisplayObjective(DisplaySlot.LIST));
            }
            super.render(g, mouseX, mouseY, partial);
        }

        /** No blur or dimming: the game and the player list stay as they were. */
        @Override
        public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {}

        @Override
        public boolean isPauseScreen() {
            return false;
        }

        @Override
        public void removed() {
            Minecraft.getInstance().gui.getTabList().setVisible(false);
        }
    }
}
