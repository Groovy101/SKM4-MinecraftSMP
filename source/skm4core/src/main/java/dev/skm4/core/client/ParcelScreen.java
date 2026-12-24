package dev.skm4.core.client;

import dev.skm4.core.jail.Coins;
import dev.skm4.core.parcel.HahamoveManager;
import dev.skm4.core.parcel.ParcelData;
import dev.skm4.core.parcel.ParcelMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * The Hahamove window. Left: who it goes to (send) or who it is from (receive). Right: the nine parcel slots and
 * the player's inventory. Drawn with plain fills in the Hahamove orange; no texture needed.
 */
public class ParcelScreen extends AbstractContainerScreen<ParcelMenu> {
    private static final int ORANGE = 0xFFE8701E, ORANGE_DARK = 0xFFB8530F, PAPER = 0xFFF6F1EA, INK = 0xFF2B2B2B, GREY = 0xFF7A7A7A;
    private static final int LIST_X = 8, LIST_Y = 52, LIST_W = 98, ROW = 11, ROWS = 8;

    private EditBox to;
    private Button action, refuse;
    private final List<String> shown = new ArrayList<>();
    private int scroll;
    private String status = "";
    private boolean statusOk;
    private long balance;

    public ParcelScreen(ParcelMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = ParcelMenu.WIDTH;
        imageHeight = ParcelMenu.HEIGHT;
        inventoryLabelX = ParcelMenu.INV_X;
        inventoryLabelY = ParcelMenu.INV_Y - 11;
        balance = menu.info.balance;
    }

    private boolean sending() {
        return menu.info.mode == ParcelMenu.SEND;
    }

    @Override
    protected void init() {
        super.init();
        HahamoveManager.ParcelStatusSink.sink = st -> {
            if (minecraft != null && minecraft.screen == this) {
                status = st.text();
                statusOk = st.ok();
                if (st.balance() >= 0) balance = st.balance();
            }
        };
        if (sending()) {
            to = new EditBox(font, leftPos + LIST_X, topPos + 34, LIST_W, 14, Component.translatable("gui.skm4core.hahamove.to"));
            to.setMaxLength(16);
            to.setHint(Component.translatable("gui.skm4core.hahamove.to_hint").withColor(0xFF9A9A9A));
            to.setResponder(s -> {
                scroll = 0;
                filter();
            });
            addRenderableWidget(to);
            setInitialFocus(to);
            String price = Coins.rm(menu.info.price);
            action = addRenderableWidget(Button.builder(Component.translatable("gui.skm4core.hahamove.send", price), b -> send())
                    .bounds(leftPos + LIST_X, topPos + imageHeight - 26, LIST_W, 20).build());
            filter();
            addRenderableWidget(Button.builder(Component.translatable("gui.skm4core.hahamove.cancel", Coins.rm(menu.info.fee)),
                    b -> PacketDistributor.sendToServer(new HahamoveManager.Action("cancel", "")))
                    .bounds(leftPos + ParcelMenu.GRID_X + 26 - 60, topPos + ParcelMenu.GRID_Y + 70, 120, 18).build());
        } else {
            action = addRenderableWidget(Button.builder(Component.translatable("gui.skm4core.hahamove.take_all"),
                    b -> PacketDistributor.sendToServer(new HahamoveManager.Action("takeall", "")))
                    .bounds(leftPos + LIST_X, topPos + 96, LIST_W, 20).build());
            if (menu.info.canRefuse) {
                refuse = addRenderableWidget(Button.builder(Component.translatable("gui.skm4core.hahamove.return"),
                        b -> PacketDistributor.sendToServer(new HahamoveManager.Action("return", "")))
                        .bounds(leftPos + LIST_X, topPos + 120, LIST_W, 20).build());
            }
        }
    }

    private void filter() {
        shown.clear();
        String q = to == null ? "" : to.getValue().trim().toLowerCase();
        for (String n : menu.info.names) if (n.toLowerCase().contains(q)) shown.add(n);
        shown.sort((a, b) -> {
            boolean pa = a.toLowerCase().startsWith(q), pb = b.toLowerCase().startsWith(q);
            return pa == pb ? a.compareToIgnoreCase(b) : pa ? -1 : 1;
        });
    }

    private int stacks() {
        int n = 0;
        for (int i = 0; i < ParcelData.SLOTS; i++) if (menu.slots.get(i).hasItem()) n++;
        return n;
    }

    private void send() {
        String name = to.getValue().trim();
        if (name.isEmpty() || stacks() == 0) return;
        status = "";
        PacketDistributor.sendToServer(new HahamoveManager.Action("send", name));
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (sending() && action != null) {
            String name = to.getValue().trim();
            boolean known = menu.info.names.stream().anyMatch(n -> n.equalsIgnoreCase(name));
            boolean rich = menu.info.balance < 0 || balance >= menu.info.price;
            action.active = known && stacks() > 0 && rich;
        }
    }

    // ---- drawing -----------------------------------------------------------------------------

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        int x = leftPos, y = topPos;
        g.fill(x, y, x + imageWidth, y + imageHeight, 0xFF3A2A1E);
        g.fill(x + 1, y + 1, x + imageWidth - 1, y + imageHeight - 1, PAPER);
        // Header band with the wordmark.
        g.fill(x + 1, y + 1, x + imageWidth - 1, y + 20, ORANGE);
        g.fill(x + 1, y + 20, x + imageWidth - 1, y + 22, ORANGE_DARK);
        g.pose().pushPose();
        g.pose().translate(x + 8, y + 5, 0);
        g.pose().scale(1.5F, 1.5F, 1);
        g.drawString(font, "hahamove", 0, 0, 0xFFFFFFFF, false);
        g.pose().popPose();
        g.drawString(font, Component.translatable(sending() ? "gui.skm4core.hahamove.sub_send" : "gui.skm4core.hahamove.sub_get"),
                x + 86, y + 7, 0xFFFFE6CF, false);
        // The left column.
        g.fill(x + 112, y + 26, x + 113, y + imageHeight - 6, 0xFFD9CFC2);
        for (Slot s : menu.slots) slotBox(g, x + s.x, y + s.y, s.index < ParcelData.SLOTS);
        if (sending()) {
            // Names list.
            g.fill(x + LIST_X - 1, y + LIST_Y - 1, x + LIST_X + LIST_W + 1, y + LIST_Y + ROWS * ROW + 1, 0xFFD9CFC2);
            g.fill(x + LIST_X, y + LIST_Y, x + LIST_X + LIST_W, y + LIST_Y + ROWS * ROW, 0xFFFFFFFF);
            scroll = Mth.clamp(scroll, 0, Math.max(0, shown.size() - ROWS));
            String picked = to.getValue().trim();
            for (int i = 0; i < ROWS && scroll + i < shown.size(); i++) {
                String n = shown.get(scroll + i);
                int ry = y + LIST_Y + i * ROW;
                boolean hover = mouseX >= x + LIST_X && mouseX < x + LIST_X + LIST_W && mouseY >= ry && mouseY < ry + ROW;
                if (n.equalsIgnoreCase(picked)) g.fill(x + LIST_X, ry, x + LIST_X + LIST_W, ry + ROW, 0xFFFFD8B8);
                else if (hover) g.fill(x + LIST_X, ry, x + LIST_X + LIST_W, ry + ROW, 0xFFF3E9DF);
                g.drawString(font, n, x + LIST_X + 3, ry + 2, INK, false);
            }
            if (shown.isEmpty()) {
                g.drawString(font, Component.translatable(menu.info.names.isEmpty() ? "gui.skm4core.hahamove.nobody" : "gui.skm4core.hahamove.no_match"),
                        x + LIST_X + 3, y + LIST_Y + 2, GREY, false);
            }
        }
    }

    private static void slotBox(GuiGraphics g, int x, int y, boolean parcel) {
        g.fill(x - 1, y - 1, x + 17, y + 17, parcel ? ORANGE_DARK : 0xFF8B8B8B);
        g.fill(x, y, x + 17, y + 17, 0xFFFFFFFF);
        g.fill(x, y, x + 16, y + 16, parcel ? 0xFFFBE3CF : 0xFFC6C6C6);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, GREY, false);
        int n = stacks();
        Component count = Component.translatable("gui.skm4core.hahamove.stacks", n, ParcelData.SLOTS);
        g.drawString(font, count, ParcelMenu.GRID_X + 26 - font.width(count) / 2, ParcelMenu.GRID_Y + 57, n > 0 ? INK : GREY, false);
        if (sending()) {
            g.drawString(font, Component.translatable("gui.skm4core.hahamove.to"), LIST_X, 25, INK, false);
            int by = imageHeight - 50;
            g.drawString(font, Component.translatable("gui.skm4core.hahamove.price", Coins.rm(menu.info.price)), LIST_X, by - 22, INK, false);
            if (menu.info.balance >= 0) {
                g.drawString(font, Component.translatable("gui.skm4core.hahamove.balance", Coins.rm(balance)), LIST_X, by - 11,
                        balance >= menu.info.price ? 0xFF2E7D32 : 0xFFC62828, false);
            }
            if (!status.isEmpty()) g.drawWordWrap(font, Component.literal(status), LIST_X, by, LIST_W, statusOk ? 0xFF2E7D32 : 0xFFC62828);
            else g.drawWordWrap(font, Component.translatable("gui.skm4core.hahamove.send_hint"), LIST_X, by, LIST_W, GREY);
        } else {
            Component from = menu.info.returned
                    ? Component.translatable("gui.skm4core.hahamove.came_back", menu.info.otherName)
                    : Component.translatable("gui.skm4core.hahamove.from", menu.info.otherName);
            g.drawWordWrap(font, from, LIST_X, 30, LIST_W, INK);
            if (menu.info.total > 1) {
                g.drawString(font, Component.translatable("gui.skm4core.hahamove.more", menu.info.total - 1), LIST_X, 74, GREY, false);
            }
            Component hint = status.isEmpty() ? Component.translatable(menu.info.canRefuse ? "gui.skm4core.hahamove.get_hint" : "gui.skm4core.hahamove.get_hint_back")
                    : Component.literal(status);
            g.drawWordWrap(font, hint, LIST_X, 148, LIST_W, status.isEmpty() ? GREY : 0xFFC62828);
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);
    }

    // ---- input ---------------------------------------------------------------------------------

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (sending() && button == 0) {
            int lx = leftPos + LIST_X, ly = topPos + LIST_Y;
            if (mouseX >= lx && mouseX < lx + LIST_W && mouseY >= ly && mouseY < ly + ROWS * ROW) {
                int i = scroll + (int) ((mouseY - ly) / ROW);
                if (i < shown.size()) {
                    to.setValue(shown.get(i));
                    to.moveCursorToEnd(false);
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double dx, double dy) {
        if (sending() && mouseX < leftPos + 112) {
            scroll = Mth.clamp(scroll - (int) Math.signum(dy), 0, Math.max(0, shown.size() - ROWS));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, dx, dy);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (to != null && to.isFocused()) {
            if (key == GLFW.GLFW_KEY_ESCAPE) return super.keyPressed(key, scan, mods);
            if ((key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) && action != null && action.active) {
                send();
                return true;
            }
            if (key == GLFW.GLFW_KEY_TAB && !shown.isEmpty()) {
                to.setValue(shown.getFirst());
                to.moveCursorToEnd(false);
                return true;
            }
            // Typing a name must not close the window with the inventory key.
            to.keyPressed(key, scan, mods);
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void removed() {
        super.removed();
        HahamoveManager.ParcelStatusSink.sink = st -> {};
    }
}
