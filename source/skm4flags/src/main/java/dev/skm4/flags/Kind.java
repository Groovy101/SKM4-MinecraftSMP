package dev.skm4.flags;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** What a piece is. The first group hangs between two or more points, the others have one. dials: what can be set, each with its least, most and first value. */
public enum Kind implements StringRepresentable {
    BUNTING(true, "bunting"), LETTERS(true, "letter_bunting"), BULBS(true, "fairy_lights"), LANTERNS(true, "lantern_line"), CHAIN(true, "paper_chain"), CORD(true, "cord"), WIDE(true, "wide_banner"),
    POLE(false, "flagpole"), WALL(false, "wall_flag"), HANGING(false, "hanging_banner"), SMALL(false, "small_flag"), STREAMER(false, "streamer");

    public static final Kind[] ALL = values();
    public static final Codec<Kind> CODEC = StringRepresentable.fromEnum(Kind::values);

    public record Range(int min, int max, int first) {}

    public final boolean line;
    public final String item;
    private final Map<Dial, Range> dials = new EnumMap<>(Dial.class);

    Kind(boolean line, String item) { this.line = line; this.item = item; }

    private Kind set(Dial d, int min, int max, int first) { dials.put(d, new Range(min, max, first)); return this; }
    private Kind cord(int size) { return set(Dial.SLACK, 0, 100, 12).set(Dial.CORD, 0, 0xFFFFFF, 0xF4EAD0).set(Dial.CORD_SIZE, 0, 4, size); }
    private Kind pole(int min, int max, int first) { return set(Dial.POLE, min, max, first).set(Dial.POLE_COLOR, 0, 0xFFFFFF, 0x5A3D22).set(Dial.KNOB, 0, 1, 1); }
    private Kind air() { return set(Dial.WIND, 0, 200, 100).set(Dial.GLOW, 0, 1, 0); }

    static {
        BUNTING.set(Dial.WIDTH, 4, 32, 7).set(Dial.HEIGHT, 4, 80, 8).set(Dial.GAP, 0, 64, 2).cord(1).air();
        LETTERS.set(Dial.WIDTH, 6, 32, 10).set(Dial.HEIGHT, 6, 40, 12).set(Dial.GAP, 0, 32, 2).set(Dial.FILL, 0, 2, 0).set(Dial.INK, -1, 0xFFFFFF, -1).set(Dial.OUTLINE, -1, 0xFFFFFF, -1).cord(1).air();
        BULBS.set(Dial.WIDTH, 2, 10, 3).set(Dial.GAP, 2, 64, 10).cord(1).set(Dial.BLINK, 0, 2, 0).set(Dial.WIND, 0, 200, 100);
        LANTERNS.set(Dial.WIDTH, 5, 24, 9).set(Dial.HEIGHT, 4, 32, 10).set(Dial.GAP, 4, 96, 22).cord(1).set(Dial.BLINK, 0, 2, 0).air();
        CHAIN.set(Dial.WIDTH, 3, 10, 4).cord(0).set(Dial.WIND, 0, 200, 60).set(Dial.GLOW, 0, 1, 0);
        CORD.cord(2).set(Dial.WIND, 0, 200, 60);
        WIDE.set(Dial.HEIGHT, 8, 96, 24).cord(1).set(Dial.SLACK, 0, 100, 3).air();
        POLE.set(Dial.WIDTH, 8, 128, 40).set(Dial.HEIGHT, 6, 96, 20).pole(24, 256, 96).set(Dial.HOIST, 30, 100, 100).air();
        WALL.set(Dial.WIDTH, 6, 48, 20).set(Dial.HEIGHT, 6, 64, 28).pole(8, 80, 28).set(Dial.ANGLE, 0, 90, 35).air();
        HANGING.set(Dial.WIDTH, 6, 96, 21).set(Dial.HEIGHT, 8, 160, 27).set(Dial.POLE_COLOR, 0, 0xFFFFFF, 0x5A3D22).set(Dial.KNOB, 0, 1, 1).air();
        SMALL.set(Dial.WIDTH, 4, 16, 9).set(Dial.HEIGHT, 3, 12, 6).pole(6, 24, 13).air();
        STREAMER.set(Dial.WIDTH, 2, 10, 4).set(Dial.HEIGHT, 8, 96, 32).set(Dial.COUNT, 1, 8, 3).air();
    }

    public Map<Dial, Range> dials() { return dials; }
    public Range range(Dial d) { return dials.get(d); }
    /** Does it have cloth that one can paint on? */
    public boolean cloth() { return this != BULBS && this != CORD && this != CHAIN && this != STREAMER; }
    /** Several designs that follow each other along the line. */
    public boolean many() { return line && this != WIDE && this != CORD || this == STREAMER; }
    /** On a pole the cloth flies away from it, else it hangs down. */
    public boolean flies() { return this == POLE || this == SMALL; }

    @Override public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); }
}
