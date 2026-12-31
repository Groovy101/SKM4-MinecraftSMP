package dev.skm4.flow;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.PlayerSkin;
import net.neoforged.fml.loading.FMLPaths;

/**
 * What brings somebody into the world: petals, or one of the other winds. With a {@link Reveal} and a {@link Mark} it is an {@link Outfit}. SKM4 Core says who wears
 * which, by the public methods here (it looks for them by name, so they have to stay as they are). Without it everybody has petals.
 */
public enum Style {
    PETALS(0xFF5C9E, 0xFFD76A), SANDSTORM(0xFFB45A, 0x2FB3A8), FIREFLIES(0xA8E83C, 0xFFE36A), PAPERS(0xA9C8FF, 0xE0454E), DRAGONFIRE(0xFF6A14, 0xFFD868), THUNDER(0x86A8FF, 0xFFE678),
    BUBBLES(0xE8A25A, 0xFFF1DC), KITES(0x3FA7E0, 0xFFC53A), ANGPAU(0xF0382E, 0xFFCB3D), KETUPAT(0x7CC84A, 0xFFC23A), CODEFALL(0x2BFF6E, 0xD8FFE4);

    /** The colour of the light around the figure, and the one that goes with it. The reveal and the mark wear both. */
    final int light, trim;

    Style(int light, int trim) { this.light = light; this.trim = trim; }

    // ---- for SKM4 Core ----------------------------------------------------------------------------

    private static final Map<UUID, Outfit> WORN = new ConcurrentHashMap<>();
    /** The player's own one, for the title screen. Null: not read yet. */
    private static Outfit own;

    /** Somebody wears this: "wind,reveal,mark,scene". It is kept when they leave, because they leave in it. */
    public static void wear(UUID who, String outfit) { WORN.put(who, Outfit.of(outfit)); }

    /** The player's own one. The title screen shows it too, also after the next start of the game. */
    public static void own(String outfit) {
        Outfit o = Outfit.of(outfit);
        if (o.equals(own())) return;
        own = o;
        try {
            Files.writeString(file(), o.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            Flow.LOG.warn("[SKM4 Flow] The own entrance could not be kept for the title screen: {}", e.toString());
        }
    }

    /** How long one showing takes, in ticks. */
    public static int length() { return Showing.length(Outfit.PLAIN); }

    public static int length(String outfit) { return Showing.length(Outfit.of(outfit)); }

    /** What a scene of the entrance sounds like, for the stage: once for every whole tick that has gone by. */
    public static void sound(String outfit, int tick) {
        Outfit whole = Outfit.of(outfit), o = Showing.played(whole, tick);
        int t = o == whole ? tick : tick - Showing.out(whole);
        if (o.scene() != Scene.NONE && t >= 0 && t < o.scene().before + o.scene().after) Flow.guard("The sound of an entrance", () -> o.scene().sound(t, Room.OPEN, (s, loud, pitch) -> Flow.sound(s, pitch, loud * 0.35F)));
    }

    /**
     * An entrance in a screen, on somebody with this skin: feet at x, feet; block: gui pixels for one block; yaw: 0 looks at whoever looks.
     * ticks: 0 to length(outfit). Before and after, the figure just stands there.
     */
    public static void show(GuiGraphics g, float x, float feet, float block, float yaw, PlayerSkin skin, String outfit, float ticks) {
        Flow.guard("Showing an entrance", () -> Showing.stage(g, x, feet, block, yaw, skin, Outfit.of(outfit), ticks));
    }

    /** One part as a small picture around x, y. ticks: below 0 it stands still. */
    public static void icon(GuiGraphics g, float x, float y, float size, String id, float ticks) {
        Flow.guard("The picture of an entrance", () -> Showing.icon(g, x, y, size, id, ticks));
    }

    // ---- for SKM4 Flow ----------------------------------------------------------------------------

    /** The own one is known before the server has said so. */
    static Outfit of(UUID who) {
        Outfit o = WORN.get(who);
        if (o != null) return o;
        var p = Minecraft.getInstance().player;
        return p != null && p.getUUID().equals(who) ? own() : Outfit.PLAIN;
    }

    static Outfit own() {
        if (own == null) {
            own = Outfit.PLAIN;
            try {
                if (Files.exists(file())) own = Outfit.of(Files.readString(file(), StandardCharsets.UTF_8).trim());
            } catch (IOException | RuntimeException e) {
                Flow.LOG.warn("[SKM4 Flow] The own entrance could not be read: {}", e.toString());
            }
        }
        return own;
    }

    private static Path file() { return FMLPaths.CONFIGDIR.get().resolve("skm4flow-entrance.txt"); }

    static Style find(String id) {
        for (Style s : values()) if (s.name().equalsIgnoreCase(id)) return s;
        return PETALS;
    }

    /** Admins keep their gold as long as they have the petals. */
    int light(boolean admin) { return admin && this == PETALS ? Petals.GOLD_LIGHT : light; }

    RenderType type() { return this == PETALS ? Petals.TYPE : Parts.solid(); }

    /** What the cubes of the skin do while the wind blows. */
    Skin.Motion form(float t) { return this == CODEFALL ? Skin.slices(t) : Skin.form(t); }

    Skin.Motion leave(float t) { return this == CODEFALL ? Skin.unslice(t) : Skin.leave(t); }

    /** Everything one could touch. */
    void solid(PoseStack ps, VertexConsumer vc, Petals.Act act, float t, boolean admin, int around, boolean sparse) {
        if (this == PETALS) Petals.draw(ps, vc, act, t, admin, around, sparse); else Winds.draw(this, ps, vc, act, t, around, sparse);
    }

    /** Only light. unit: blocks in the units outside of the pose. */
    void shine(PoseStack ps, VertexConsumer vc, Petals.Act act, float t, boolean admin, float unit, float strength, boolean sparse) {
        if (this == PETALS) Petals.shine(ps, vc, act, t, admin, unit, strength, sparse); else Winds.shine(this, ps, vc, act, t, unit, strength, sparse);
    }

    /** The ring that runs outwards over the ground. */
    void wave(PoseStack ps, VertexConsumer vc, float t, boolean admin, float strength) {
        Petals.wave(ps, vc, t, admin || this == DRAGONFIRE || this == THUNDER, admin && this == PETALS ? Glow.AMBER : light, strength * (this == PAPERS ? 0.7F : 1));
    }
}
