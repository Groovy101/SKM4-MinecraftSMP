package dev.skm4.flags;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

/** Every number that can be set on a piece or on a layer of its design, with its limits. Lengths are in sixteenths of a block, places and sizes on the cloth in percent. */
public enum Dial implements StringRepresentable {
    // ---- the piece ----
    WIDTH(4, 160, 7), HEIGHT(4, 160, 8), GAP(0, 64, 2),
    /** How deep a cord hangs, in percent of the distance between its points. */
    SLACK(0, 100, 12),
    CORD(0, 0xFFFFFF, 0xF4EAD0), CORD_SIZE(0, 4, 1),
    POLE(4, 256, 64), POLE_COLOR(0, 0xFFFFFF, 0x5A3D22), KNOB(0, 1, 1),
    /** 0 sticks straight out of the wall, 90 stands along it. */
    ANGLE(0, 90, 35),
    /** How far up the pole the flag is: 100 at the top, 50 at half-mast. */
    HOIST(30, 100, 100),
    WIND(0, 200, 100), GLOW(0, 1, 0), BLINK(0, 2, 0),
    /** For letters: 0 plain flags fill the rest of the line, 1 only the word hangs there, 2 the word again and again. */
    FILL(0, 2, 0),
    /** The colour of the letters on a line of letters, or -1 for one that can be read on the cloth. */
    INK(-1, 0xFFFFFF, -1),
    // ---- a layer ----
    COUNT(1, 32, 3), SIZE(1, 300, 60), THICK(1, 100, 100), X(-50, 150, 50), Y(-50, 150, 50), TURN(0, 359, 0), ASPECT(20, 500, 100),
    /** A colour, or -1 for none. */
    OUTLINE(-1, 0xFFFFFF, -1),
    INSET(0, 32, 0), STRETCH(0, 1, 1), HIDDEN(0, 1, 0);

    public static final Codec<Dial> CODEC = StringRepresentable.fromEnum(Dial::values);
    public static final Dial[] ALL = values();
    /** The first one that belongs to a layer. */
    private static final int LAYER = COUNT.ordinal();

    public final int min, max, normal;
    Dial(int min, int max, int normal) { this.min = min; this.max = max; this.normal = normal; }

    public boolean ofLayer() { return ordinal() >= LAYER; }
    public int clamp(int v) { return Math.max(min, Math.min(max, v)); }
    @Override public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); }
}
