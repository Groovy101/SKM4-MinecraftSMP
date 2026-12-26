package dev.skm4.flags;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;

import java.util.ArrayList;
import java.util.List;

/** One thing painted on the cloth. what: the text, the name of the shape or mark, or the id of the pattern or item. */
public record Layer(Type type, String what, List<Integer> colors, Dials dials) {
    public enum Type implements StringRepresentable {
        STRIPES, CHECKS, GRADIENT, BORDER, SHAPE, PATTERN, MARK, ITEM, TEXT;
        public static final Type[] ALL = values();
        public static final Codec<Type> CODEC = StringRepresentable.fromEnum(Type::values);
        @Override public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); }
        /** Text and pictures are never mirrored on the back of the cloth. */
        public boolean readable() { return this == TEXT || this == MARK || this == ITEM; }
    }

    public static final List<String> SHAPES = List.of("circle", "ring", "square", "diamond", "triangle", "star", "crescent", "heart", "sun", "plus", "cross", "chevron", "hexagon", "drop");
    public static final List<String> MARKS = List.of("word", "peak", "crest");
    public static final int COLORS = 8, TEXT = 96, LINES = 5;

    public static final Codec<Layer> CODEC = RecordCodecBuilder.create(i -> i.group(
            Type.CODEC.fieldOf("type").forGetter(Layer::type),
            Codec.STRING.optionalFieldOf("what", "").forGetter(Layer::what),
            Codec.INT.listOf().optionalFieldOf("colors", List.of(0xFFFFFF)).forGetter(Layer::colors),
            Dials.CODEC.optionalFieldOf("set", Dials.NORMAL).forGetter(Layer::dials)).apply(i, Layer::new));

    public static final StreamCodec<ByteBuf, Layer> STREAM = StreamCodec.of((buf, l) -> {
        buf.writeByte(l.type.ordinal());
        ByteBufCodecs.stringUtf8(TEXT).encode(buf, l.what);
        buf.writeByte(l.colors.size());
        for (int c : l.colors) buf.writeMedium(c);
        Dials.STREAM.encode(buf, l.dials);
    }, buf -> {
        Type t = Type.ALL[Math.min(buf.readUnsignedByte(), Type.ALL.length - 1)];
        String what = ByteBufCodecs.stringUtf8(TEXT).decode(buf);
        int n = buf.readUnsignedByte();
        if (n > COLORS) throw new io.netty.handler.codec.DecoderException("too many colours");
        List<Integer> c = new ArrayList<>(n);
        for (int i = 0; i < n; i++) c.add(buf.readUnsignedMedium());
        return new Layer(t, what, List.copyOf(c), Dials.STREAM.decode(buf));
    });

    public static Layer of(Type type, String what, int... colors) {
        return new Layer(type, what, java.util.Arrays.stream(colors).boxed().toList(), Dials.NORMAL);
    }

    public int get(Dial d) { return dials.get(d); }
    public int color(int i) { return colors.get(Math.floorMod(i, colors.size())); }
    public boolean hidden() { return get(Dial.HIDDEN) == 1; }
    public Layer with(Dial d, int v) { return new Layer(type, what, colors, dials.with(d, v)); }
    public Layer with(String w) { return new Layer(type, w, colors, dials); }
    public Layer with(List<Integer> c) { return new Layer(type, what, List.copyOf(c), dials); }
    public Layer color(int i, int c) { List<Integer> l = new ArrayList<>(colors); l.set(i, c); return with(l); }

    /** The same layer with nothing in it that could do harm. */
    Layer clean() {
        String w = switch (type) {
            case TEXT -> text(what, TEXT, LINES);
            case SHAPE -> SHAPES.contains(what) ? what : SHAPES.getFirst();
            case MARK -> MARKS.contains(what) ? what : MARKS.getFirst();
            case PATTERN, ITEM -> { ResourceLocation id = ResourceLocation.tryParse(what); yield id == null ? "" : id.toString(); }
            default -> "";
        };
        List<Integer> c = colors.isEmpty() ? List.of(0xFFFFFF) : colors.stream().limit(COLORS).map(x -> x & 0xFFFFFF).toList();
        return new Layer(type, w.length() > TEXT ? "" : w, c, dials);
    }

    /** Text without control characters and colour codes. */
    public static String text(String s, int length, int lines) {
        StringBuilder b = new StringBuilder();
        int line = 1;
        for (int i = 0; i < s.length() && b.length() < length; ) {
            int c = s.codePointAt(i);
            i += Character.charCount(c);
            if (c == '\n') { if (line++ < lines) b.append('\n'); else break; continue; }
            int type = Character.getType(c);
            if (c == '\u00A7' || type == Character.CONTROL || type == Character.FORMAT || type == Character.SURROGATE || type == Character.PRIVATE_USE || type == Character.UNASSIGNED || type == Character.LINE_SEPARATOR || type == Character.PARAGRAPH_SEPARATOR) continue;
            if (b.length() + Character.charCount(c) <= length) b.appendCodePoint(c);
        }
        return b.toString();
    }
}
