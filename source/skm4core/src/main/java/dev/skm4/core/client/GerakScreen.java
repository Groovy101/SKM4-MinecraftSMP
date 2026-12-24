package dev.skm4.core.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.skm4.core.jail.Coins;
import dev.skm4.core.ride.GerakManager;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

/**
 * The Gerak ride window, on the car's dashboard screen while the caller sits in their waiting car: where to (a stop, a
 * player or a map spot) on the left; riders, the trip, Go and Cancel on the right. Everything is decided on the server;
 * this only shows its state and sends clicks.
 */
public class GerakScreen extends DashPanel {
    private static final int GREEN = 0xFF00A650, DARK = 0xFF101814, PANEL = 0xFF1B2420, TEXT = 0xFFE8F2EC, DIM = 0xFF9DB3A6;
    private static final int ROWS = 6;
    /** Left column (destinations) and right column (riders, trip, buttons). */
    private static final int LX = 8, LW = 228, RX = 246, RW = 98;

    private enum Tab { STOPS, PLAYERS, MAP }

    private JsonObject state;
    private Tab tab = Tab.STOPS;
    private int scroll;
    private EditBox mapX, mapZ;
    private String xText = "", zText = "";

    public GerakScreen(JsonObject state) {
        super(Component.literal("Gerak"));
        this.state = state;
    }

    void update(JsonObject state) {
        this.state = state;
        rebuild();
    }

    private void rebuild() {
        if (mapX != null) {
            xText = mapX.getValue();
            zText = mapZ.getValue();
        }
        clearWidgets();
        init();
    }

    private void send(String action, String arg) {
        PacketDistributor.sendToServer(new GerakManager.Action(action, arg));
    }

    @Override
    protected void layout() {
        // Riders: the caller can ask friends to get out.
        JsonArray riders = state.getAsJsonArray("riders");
        String caller = state.get("caller").getAsString();
        int ry = 40;
        for (JsonElement r : riders) {
            String name = r.getAsString();
            if (!name.equals(caller))
                addRenderableWidget(Button.builder(Component.literal("✕"), b -> send("kick", name)).bounds(RX + RW - 11, ry - 1, 11, 11).build());
            ry += 13;
        }
        // Tabs.
        int tx = LX;
        for (Tab t : Tab.values()) {
            String label = switch (t) { case STOPS -> "Stops"; case PLAYERS -> "Players"; case MAP -> "Map"; };
            addRenderableWidget(Button.builder(Component.literal(t == tab ? "§a" + label : label), x -> {
                tab = t;
                scroll = 0;
                rebuild();
            }).bounds(tx, 28, 74, 16).build());
            tx += 77;
        }
        int listTop = 51;
        if (tab == Tab.MAP) {
            addRenderableWidget(Button.builder(Component.literal("Open GPS"), b -> minecraft.setScreen(new GerakGpsScreen(this, state)))
                    .bounds(LX, listTop, LW, 18).build());
            mapX = new EditBox(font, LX + 14, listTop + 56, 70, 16, Component.literal("X"));
            mapZ = new EditBox(font, LX + 102, listTop + 56, 70, 16, Component.literal("Z"));
            mapX.setValue(xText);
            mapZ.setValue(zText);
            mapX.setFilter(s -> s.matches("-?\\d{0,8}"));
            mapZ.setFilter(s -> s.matches("-?\\d{0,8}"));
            addRenderableWidget(mapX);
            addRenderableWidget(mapZ);
            addRenderableWidget(Button.builder(Component.literal("Set"), b -> send("map", mapX.getValue() + " " + mapZ.getValue()))
                    .bounds(LX + 180, listTop + 56, LW - 180, 16).build());
        } else {
            mapX = mapZ = null;
            List<JsonObject> rows = rows();
            scroll = Math.max(0, Math.min(scroll, rows.size() - ROWS));
            for (int i = 0; i < Math.min(ROWS, rows.size()); i++) {
                JsonObject row = rows.get(i + scroll);
                String name = row.get("name").getAsString();
                String text = name + "  ·  " + km(row.get("dist").getAsInt()) + "  ·  " + Coins.rm(row.get("fare").getAsLong());
                String action = tab == Tab.STOPS ? "stop" : "player";
                addRenderableWidget(Button.builder(Component.literal(text), b -> send(action, name))
                        .bounds(LX, listTop + i * 18, LW, 16).build());
            }
        }
        // Go, cancel, close.
        JsonObject dest = state.has("dest") ? state.getAsJsonObject("dest") : null;
        Button go = Button.builder(Component.literal(dest == null ? "Go" : "Go  ·  " + Coins.rm(dest.get("fare").getAsLong())), b -> send("go", ""))
                .bounds(RX, VH - 48, RW, 20).build();
        go.active = dest != null && dest.get("ready").getAsBoolean();
        addRenderableWidget(go);
        addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> send("cancel", "")).bounds(RX, VH - 25, 54, 18).build());
        addRenderableWidget(Button.builder(Component.literal("Close"), b -> {
            onClose();
            if (minecraft != null && minecraft.player != null)
                minecraft.player.displayClientMessage(Component.literal("Right-click to open the Gerak window again.").withStyle(net.minecraft.ChatFormatting.GREEN), true);
        }).bounds(RX + 57, VH - 25, RW - 57, 18).build());
    }

    private List<JsonObject> rows() {
        List<JsonObject> out = new ArrayList<>();
        for (JsonElement e : state.getAsJsonArray(tab == Tab.STOPS ? "stops" : "players")) out.add(e.getAsJsonObject());
        return out;
    }

    private static String km(int blocks) {
        return blocks >= 1000 ? String.format("%.1f km", blocks / 1000.0) : blocks + " m";
    }

    @Override
    protected boolean scrolled(double x, double y, double dx, double dy) {
        if (tab != Tab.MAP && rows().size() > ROWS) {
            scroll = Math.max(0, Math.min(rows().size() - ROWS, scroll - (int) Math.signum(dy)));
            rebuild();
            return true;
        }
        return super.scrolled(x, y, dx, dy);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        g.fill(0, 0, VW, VH, PANEL);
        g.fill(0, 0, VW, 22, DARK);
        g.fill(0, 22, VW, 23, GREEN);
        g.fill(LX, 47, LX + LW, 48, 0x30FFFFFF);
        g.fill(RX - 6, 28, RX - 5, VH - 6, 0x30FFFFFF);
    }

    @Override
    protected void draw(GuiGraphics g, int mouseX, int mouseY, float partial) {
        // Header: our mark, the wordmark, the wallet.
        g.fill(8, 5, 20, 17, GREEN);
        g.drawString(font, "›", 12, 7, 0xFFFFFFFF, false);
        g.drawString(font, "gerak", 24, 7, GREEN, false);
        long bal = state.get("balance").getAsLong();
        String wallet = bal < 0 ? "" : "Wallet " + Coins.rm(bal);
        g.drawString(font, wallet, VW - 8 - font.width(wallet), 7, DIM, false);
        // Riders.
        JsonArray riders = state.getAsJsonArray("riders");
        g.drawString(font, "Riders " + riders.size() + "/3", RX, 28, DIM, false);
        String caller = state.get("caller").getAsString();
        int ry = 40;
        for (JsonElement r : riders) {
            String name = r.getAsString();
            g.drawString(font, font.plainSubstrByWidth(name, RW - 14), RX, ry, name.equals(caller) ? GREEN : TEXT, false);
            ry += 13;
        }
        // The list side.
        int listTop = 51;
        if (tab == Tab.MAP) {
            g.drawString(font, "Pick a spot on the GPS, or type it here.", LX, listTop + 26, TEXT, false);
            g.drawString(font, "Only places you have explored.", LX, listTop + 38, DIM, false);
            g.drawString(font, "X", LX + 4, listTop + 60, TEXT, false);
            g.drawString(font, "Z", LX + 92, listTop + 60, TEXT, false);
        } else if (rows().isEmpty()) {
            g.drawString(font, tab == Tab.STOPS ? "No stops yet. Admins add them." : "Nobody else in the overworld.", LX, listTop + 4, DIM, false);
        } else if (rows().size() > ROWS) {
            g.drawString(font, (scroll + 1) + "-" + Math.min(rows().size(), scroll + ROWS) + " of " + rows().size() + " (scroll)", LX, listTop + ROWS * 18 + 2, DIM, false);
        }
        // The trip.
        JsonObject dest = state.has("dest") ? state.getAsJsonObject("dest") : null;
        int y = 86;
        if (dest == null) {
            y = wrap(g, "Pick where to go, then press Go.", y, DIM);
        } else {
            g.drawString(font, "To", RX, y, DIM, false);
            y = wrap(g, dest.get("label").getAsString(), y + 11, TEXT);
            g.drawString(font, km(dest.get("dist").getAsInt()) + "  ·  " + Coins.rm(dest.get("fare").getAsLong()), RX, y, TEXT, false);
            y += 11;
            if (!dest.get("ready").getAsBoolean()) y = wrap(g, "Waiting for them to accept...", y, 0xFFE8C547);
        }
        String status = state.get("status").getAsString();
        if (!status.isEmpty()) y = wrap(g, status, y + 2, 0xFFFF6B6B);
        if (y <= VH - 62) g.drawString(font, "Cancel fee " + Coins.rm(state.get("fee").getAsLong()), RX, VH - 60, DIM, false);
    }

    /** Wrapped text in the right column; returns the next free line. */
    private int wrap(GuiGraphics g, String text, int y, int colour) {
        for (FormattedCharSequence line : font.split(Component.literal(text), RW)) {
            if (y > VH - 60) break;
            g.drawString(font, line, RX, y, colour, false);
            y += 10;
        }
        return y;
    }
}
