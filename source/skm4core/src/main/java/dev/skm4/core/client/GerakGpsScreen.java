package dev.skm4.core.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.skm4.core.jail.Coins;
import dev.skm4.core.ride.GerakManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The Gerak GPS: the player's own map (see GerakGps) with the car, stops and players on it. Drag to move, scroll to zoom,
 * click to drop a pin, then "Gerak here" sets it as the destination and goes back to the ride window.
 */
public class GerakGpsScreen extends DashPanel {
    private static final float[] ZOOMS = {0.5F, 1, 2, 3, 4, 6};
    private static final int GREEN = 0xFF00A650, TEXT = 0xFFE8F2EC, DIM = 0xFF9DB3A6;

    private final GerakScreen back;
    private final JsonObject state;
    private double viewX, viewZ;
    private int zoom = 2;
    private boolean dragged;
    private double pressX, pressY;
    private Integer pinX, pinZ;
    private Button set;
    private int mapL, mapT, mapR, mapB;

    public GerakGpsScreen(GerakScreen back, JsonObject state) {
        super(Component.literal("Gerak GPS"));
        this.back = back;
        this.state = state;
        this.viewX = state.has("carX") ? state.get("carX").getAsDouble() : 0;
        this.viewZ = state.has("carZ") ? state.get("carZ").getAsDouble() : 0;
    }

    @Override
    protected void layout() {
        mapL = 8;
        mapT = 26;
        mapR = width - 8;
        mapB = height - 30;
        set = addRenderableWidget(Button.builder(Component.literal("Gerak here"), b -> {
            if (pinX == null) return;
            PacketDistributor.sendToServer(new GerakManager.Action("map", pinX + " " + pinZ));
            Minecraft.getInstance().setScreen(back);
        }).bounds(width - 8 - 168, height - 25, 100, 18).build());
        set.active = pinX != null;
        addRenderableWidget(Button.builder(Component.literal("Back"), b -> Minecraft.getInstance().setScreen(back))
                .bounds(width - 8 - 64, height - 25, 64, 18).build());
        addRenderableWidget(Button.builder(Component.literal("+"), b -> zoomBy(1)).bounds(mapR - 24, mapT + 4, 20, 20).build());
        addRenderableWidget(Button.builder(Component.literal("-"), b -> zoomBy(-1)).bounds(mapR - 24, mapT + 26, 20, 20).build());
        addRenderableWidget(Button.builder(Component.literal("◎"), b -> {
            viewX = state.get("carX").getAsDouble();
            viewZ = state.get("carZ").getAsDouble();
        }).bounds(mapR - 24, mapT + 48, 20, 20).build());
    }

    GerakScreen back() {
        return back;
    }

    private void zoomBy(int d) {
        zoom = Mth.clamp(zoom + d, 0, ZOOMS.length - 1);
    }

    private float z() {
        return ZOOMS[zoom];
    }

    private double midX() { return (mapL + mapR) / 2.0; }
    private double midY() { return (mapT + mapB) / 2.0; }

    private double sx(double blockX) { return midX() + (blockX - viewX) / GerakGps.SCALE * z(); }
    private double sy(double blockZ) { return midY() + (blockZ - viewZ) / GerakGps.SCALE * z(); }
    private double bx(double screenX) { return viewX + (screenX - midX()) / z() * GerakGps.SCALE; }
    private double bz(double screenY) { return viewZ + (screenY - midY()) / z() * GerakGps.SCALE; }

    private boolean inMap(double x, double y) {
        return x >= mapL && x < mapR && y >= mapT && y < mapB;
    }

    @Override
    protected boolean clicked(double x, double y, int button) {
        if (super.clicked(x, y, button)) return true;
        if (button == 0 && inMap(x, y)) {
            pressX = x;
            pressY = y;
            dragged = false;
            return true;
        }
        return false;
    }

    @Override
    protected boolean dragged(double x, double y, int button, double dx, double dy) {
        if (button == 0 && inMap(pressX, pressY)) {
            if (Math.abs(x - pressX) + Math.abs(y - pressY) > 3) dragged = true;
            viewX -= dx / z() * GerakGps.SCALE;
            viewZ -= dy / z() * GerakGps.SCALE;
            return true;
        }
        return super.dragged(x, y, button, dx, dy);
    }

    @Override
    protected boolean released(double x, double y, int button) {
        if (button == 0 && !dragged && inMap(x, y) && inMap(pressX, pressY)) {
            pinX = (int) Math.floor(bx(x));
            pinZ = (int) Math.floor(bz(y));
            set.active = GerakGps.pixel(pinX, pinZ) != 0;
            return true;
        }
        return super.released(x, y, button);
    }

    @Override
    protected boolean scrolled(double x, double y, double dx, double dy) {
        if (inMap(x, y)) {
            // Zoom round the cursor.
            double bx = bx(x), bz = bz(y);
            zoomBy(dy > 0 ? 1 : -1);
            viewX = bx - (x - midX()) / z() * GerakGps.SCALE;
            viewZ = bz - (y - midY()) / z() * GerakGps.SCALE;
            return true;
        }
        return super.scrolled(x, y, dx, dy);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        g.fill(0, 0, width, height, 0xFF1B2420);
        g.fill(0, 0, width, 20, 0xFF101814);
    }

    @Override
    protected void draw(GuiGraphics g, int mouseX, int mouseY, float partial) {
        g.drawString(font, "gerak", 8, 6, GREEN, false);
        g.drawString(font, "GPS  ·  drag, scroll to zoom, click for a pin", 8 + font.width("gerak") + 6, 6, DIM, false);
        drawMap(g);
        // Buttons drawn again over the map edge; the pin's line.
        for (var r : renderables) r.render(g, mouseX, mouseY, partial);
        int ly = height - 20;
        if (pinX == null) {
            g.drawString(font, "Click a spot you have explored.", 8, ly, DIM, false);
        } else if (GerakGps.pixel(pinX, pinZ) == 0) {
            g.drawString(font, "Not explored yet.", 8, ly, 0xFFFF6B6B, false);
        } else {
            double d = Math.hypot(pinX - state.get("carX").getAsDouble(), pinZ - state.get("carZ").getAsDouble());
            int riders = Math.max(1, state.getAsJsonArray("riders").size());
            long fare = (riders > 1 ? state.get("group").getAsLong() : state.get("solo").getAsLong())
                    + (long) Math.ceil(d / 100.0) * state.get("per100").getAsLong();
            String line = pinX + ", " + pinZ + "  ·  " + (d >= 1000 ? String.format("%.1f km", d / 1000) : (int) d + " m")
                    + "  ·  about " + Coins.rm(fare) + (d < 48 ? "  ·  too close" : "");
            g.drawString(font, font.plainSubstrByWidth(line, width - 8 - 172 - 8), 8, ly, TEXT, false);
        }
    }

    private void drawMap(GuiGraphics g) {
        g.fill(mapL - 1, mapT - 1, mapR + 1, mapB + 1, 0xFF00A650);
        g.fill(mapL, mapT, mapR, mapB, 0xFF0E1411);
        scissor(g, mapL, mapT, mapR, mapB);
        int tileBlocks = GerakGps.TILE * GerakGps.SCALE;
        int tx0 = Math.floorDiv((int) Math.floor(bx(mapL)), tileBlocks), tx1 = Math.floorDiv((int) Math.floor(bx(mapR)), tileBlocks);
        int tz0 = Math.floorDiv((int) Math.floor(bz(mapT)), tileBlocks), tz1 = Math.floorDiv((int) Math.floor(bz(mapB)), tileBlocks);
        for (int tx = tx0; tx <= tx1; tx++) {
            for (int tz = tz0; tz <= tz1; tz++) {
                ResourceLocation tex = GerakGps.texture(tx, tz);
                if (tex == null) continue;
                g.pose().pushPose();
                g.pose().translate(sx(tx * (double) tileBlocks), sy(tz * (double) tileBlocks), 0);
                g.pose().scale(z(), z(), 1);
                g.blit(tex, 0, 0, 0, 0, GerakGps.TILE, GerakGps.TILE, GerakGps.TILE, GerakGps.TILE);
                g.pose().popPose();
            }
        }
        // Stops, players, the car, me, the pin.
        for (JsonElement e : state.getAsJsonArray("stops")) {
            JsonObject s = e.getAsJsonObject();
            if (s.has("x")) marker(g, s.get("x").getAsDouble(), s.get("z").getAsDouble(), 0xFFE8C547, s.get("name").getAsString());
        }
        for (JsonElement e : state.getAsJsonArray("players")) {
            JsonObject p = e.getAsJsonObject();
            if (p.has("x")) marker(g, p.get("x").getAsDouble(), p.get("z").getAsDouble(), 0xFF5AA9FF, p.get("name").getAsString());
        }
        marker(g, state.get("carX").getAsDouble(), state.get("carZ").getAsDouble(), GREEN, "You");
        if (pinX != null) {
            int x = (int) sx(pinX + 0.5), y = (int) sy(pinZ + 0.5);
            g.fill(x - 1, y - 9, x + 1, y, 0xFFFFFFFF);
            g.fill(x - 3, y - 13, x + 3, y - 7, 0xFFE53935);
            g.fill(x - 2, y - 12, x + 2, y - 8, 0xFFFF6B6B);
        }
        g.disableScissor();
    }

    private void marker(GuiGraphics g, double bx, double bz, int colour, String label) {
        int x = (int) sx(bx), y = (int) sy(bz);
        g.fill(x - 3, y - 3, x + 3, y + 3, 0xFF000000);
        g.fill(x - 2, y - 2, x + 2, y + 2, colour);
        g.drawString(font, label, x + 5, y - 4, colour, true);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(back);
    }

}
