package dev.skm4.flags;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.StringRepresentable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** A piece of cloth: its outline, its colour and what is painted on it, from the bottom up. */
public record Design(Outline outline, int color, List<Layer> layers) {
    /** The outline is seen with the free end down; on a flagpole the free end is the one away from the pole. */
    public enum Outline implements StringRepresentable {
        SQUARE, TRIANGLE, SWALLOWTAIL, ROUND, HALF, PENNANT, POINT, NOTCH, ZIGZAG, SCALLOP, FRINGE, FEATHER;
        public static final Outline[] ALL = values();
        public static final Codec<Outline> CODEC = StringRepresentable.fromEnum(Outline::values);
        @Override public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); }

        /** Is this place cloth? a: across, 0 to 1. b: from the fixed end to the free one, 0 to 1. long_: length over width. */
        public boolean cloth(float a, float b, float long_) {
            float m = Math.abs(a - 0.5F) * 2;
            float tail = Math.min(0.5F, 0.42F / long_);
            return switch (this) {
                case SQUARE -> true;
                case TRIANGLE -> m <= 1.06F - b;
                case SWALLOWTAIL -> b <= 1 - tail * 1.1F * (1 - m);
                case ROUND -> { float r = Math.min(0.5F, 0.5F / long_), d = (b - (1 - r)) / r; yield d <= 0 || m * m + d * d <= 1.02F; }
                case HALF -> m * m + b * b <= 1.02F;
                case PENNANT -> m <= 1 - 0.72F * b;
                case POINT -> b <= 1 - tail * m;
                case NOTCH -> b <= 1 - tail * 0.6F || Math.abs(m - 0.5F) > 0.2F && m > 0.12F;
                case ZIGZAG -> b <= 1 - tail * 0.7F * Math.abs(((a * 4) % 1) * 2 - 1);
                case SCALLOP -> { float x = ((a * 3) % 1) * 2 - 1, r = Math.min(0.4F, 0.17F / long_ * 1.4F), d = (b - (1 - r)) / r; yield d <= 0 || x * x + d * d <= 1.05F; }
                case FEATHER -> b < 0.12F ? Math.pow(a, 2) + Math.pow(1 - b / 0.12F, 2) <= 1.02F : b <= 1 - tail * 0.5F * a;
                case FRINGE -> b <= 1 - Math.min(0.3F, 0.16F / long_) || ((int) Math.floor(a * 12)) % 2 == 0;
            };
        }
    }

    public static final int LAYERS = 10;

    public static final Codec<Design> CODEC = RecordCodecBuilder.create(i -> i.group(
            Outline.CODEC.optionalFieldOf("outline", Outline.SQUARE).forGetter(Design::outline),
            Codec.INT.optionalFieldOf("color", 0xFFFFFF).forGetter(Design::color),
            Layer.CODEC.listOf().optionalFieldOf("layers", List.of()).forGetter(Design::layers)).apply(i, Design::new));

    public static final StreamCodec<ByteBuf, Design> STREAM = StreamCodec.of((buf, d) -> {
        buf.writeByte(d.outline.ordinal());
        buf.writeMedium(d.color);
        buf.writeByte(d.layers.size());
        for (Layer l : d.layers) Layer.STREAM.encode(buf, l);
    }, buf -> {
        Outline o = Outline.ALL[Math.min(buf.readUnsignedByte(), Outline.ALL.length - 1)];
        int c = buf.readUnsignedMedium(), n = buf.readUnsignedByte();
        if (n > LAYERS) throw new io.netty.handler.codec.DecoderException("too many layers");
        List<Layer> l = new ArrayList<>(n);
        for (int i = 0; i < n; i++) l.add(Layer.STREAM.decode(buf));
        return new Design(o, c, List.copyOf(l));
    });

    public static Design of(Outline o, int color, Layer... layers) { return new Design(o, color, List.copyOf(Arrays.asList(layers))); }

    public Design with(Outline o) { return new Design(o, color, layers); }
    public Design with(int c) { return new Design(outline, c, layers); }
    public Design with(List<Layer> l) { return new Design(outline, color, List.copyOf(l)); }
    public Design with(int at, Layer l) { List<Layer> n = new ArrayList<>(layers); n.set(at, l); return with(n); }
    public Design plus(Layer l) { List<Layer> n = new ArrayList<>(layers); n.add(l); return with(n); }

    /** Does the back need a picture of its own? */
    public boolean readable() { for (Layer l : layers) if (l.type().readable() && !l.hidden()) return true; return false; }

    Design clean() { return new Design(outline, color & 0xFFFFFF, layers.stream().limit(LAYERS).map(Layer::clean).toList()); }

    /** The text of its layers that are seen, or of those that are hidden. */
    String text(boolean hidden) {
        StringBuilder b = new StringBuilder();
        for (Layer l : layers) if (l.type() == Layer.Type.TEXT && l.hidden() == hidden && !l.what().isBlank()) b.append(b.isEmpty() ? "" : " / ").append(l.what().replace('\n', ' '));
        return b.toString();
    }

    /** All its text the way it is read on the cloth: from top to bottom, and from left to right. */
    String read() {
        return layers.stream().filter(l -> l.type() == Layer.Type.TEXT).sorted(java.util.Comparator.comparingInt((Layer l) -> l.get(Dial.Y) / 12).thenComparingInt(l -> l.get(Dial.X))).map(Layer::what).collect(java.util.stream.Collectors.joining());
    }
}
