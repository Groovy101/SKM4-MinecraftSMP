package dev.skm4.flags;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.StringRepresentable;

import java.util.ArrayList;
import java.util.List;

/** Everything about the look of a piece. The same record is on the item, on what hangs in the world, in saved designs and in the share code. */
public record Spec(Kind kind, List<Design> designs, Order order, String word, Dials dials) {
    /** How the designs follow each other on a line. */
    public enum Order implements StringRepresentable {
        TURN, PAIRS, MIRROR;
        public static final Order[] ALL = values();
        public static final Codec<Order> CODEC = StringRepresentable.fromEnum(Order::values);
        @Override public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); }
        public int pick(int i, int n) {
            if (n < 2) return 0;
            return switch (this) {
                case TURN -> i % n;
                case PAIRS -> i / 2 % n;
                case MIRROR -> { int k = i % (2 * n - 2); yield k < n ? k : 2 * n - 2 - k; }
            };
        }
    }

    public static final int DESIGNS = 8, WORD = 48;
    /** What one of these may take up when it is sent. Many of them can lie in one chest, so it has to stay small. */
    public static final int BYTES = 4096;

    public static final Codec<Spec> CODEC = RecordCodecBuilder.<Spec>create(i -> i.group(
            Kind.CODEC.fieldOf("kind").forGetter(Spec::kind),
            Design.CODEC.listOf().fieldOf("designs").forGetter(Spec::designs),
            Order.CODEC.optionalFieldOf("order", Order.TURN).forGetter(Spec::order),
            Codec.STRING.optionalFieldOf("word", "").forGetter(Spec::word),
            Dials.CODEC.optionalFieldOf("set", Dials.NORMAL).forGetter(Spec::dials)).apply(i, Spec::new)).xmap(Spec::clean, s -> s);

    public static final StreamCodec<ByteBuf, Spec> STREAM = StreamCodec.of((buf, s) -> {
        buf.writeByte(s.kind.ordinal());
        buf.writeByte(s.order.ordinal());
        ByteBufCodecs.stringUtf8(WORD).encode(buf, s.word);
        Dials.STREAM.encode(buf, s.dials);
        buf.writeByte(s.designs.size());
        for (Design d : s.designs) Design.STREAM.encode(buf, d);
    }, buf -> {
        Kind k = Kind.ALL[Math.min(buf.readUnsignedByte(), Kind.ALL.length - 1)];
        Order o = Order.ALL[Math.min(buf.readUnsignedByte(), Order.ALL.length - 1)];
        String w = ByteBufCodecs.stringUtf8(WORD).decode(buf);
        Dials d = Dials.STREAM.decode(buf);
        int n = buf.readUnsignedByte();
        if (n > DESIGNS) throw new io.netty.handler.codec.DecoderException("too many designs");
        List<Design> l = new ArrayList<>(n);
        for (int i = 0; i < n; i++) l.add(Design.STREAM.decode(buf));
        return new Spec(k, List.copyOf(l), o, w, d).clean();
    });

    /** A plain one of its kind. */
    public static Spec of(Kind kind, Design... designs) {
        Dials d = Dials.NORMAL;
        for (var e : kind.dials().entrySet()) d = d.with(e.getKey(), e.getValue().first());
        return new Spec(kind, List.of(designs), Order.TURN, "", d).clean();
    }

    public int get(Dial d) { return dials.get(d); }
    /** A length, from sixteenths to blocks. */
    public float blocks(Dial d) { return dials.get(d) / 16F; }
    public Spec with(Dial d, int v) {
        Kind.Range r = kind.range(d);
        return r == null ? this : new Spec(kind, designs, order, word, dials.with(d, Math.max(r.min(), Math.min(r.max(), v))));
    }
    public Spec with(Order o) { return new Spec(kind, designs, o, word, dials); }
    public Spec with(String w) { return new Spec(kind, designs, order, w, dials); }
    public Spec with(List<Design> d) { return new Spec(kind, List.copyOf(d), order, word, dials); }
    public Spec with(int at, Design d) { List<Design> l = new ArrayList<>(designs); l.set(at, d); return with(l); }

    public Design design(int i) { return designs.get(order.pick(i, designs.size())); }

    /** The same with every number, list and text within its limits. The server runs it on everything that comes from a game. */
    public Spec clean() {
        Spec s = limits();
        // The designer never lets it get this far; from anywhere else only the plain cloth is kept.
        return s.bytes() <= BYTES ? s : s.with(s.designs.stream().map(x -> x.with(List.of())).toList());
    }

    /** Everything within its limits, but it may still be too large to be sent. */
    public Spec limits() {
        Dials d = Dials.NORMAL;
        for (var e : kind.dials().entrySet()) {
            Kind.Range r = e.getValue();
            d = d.with(e.getKey(), Math.max(r.min(), Math.min(r.max(), dials.get(e.getKey()))));
        }
        List<Design> l = designs.stream().limit(kind.many() ? DESIGNS : 1).map(Design::clean).toList();
        if (l.isEmpty()) l = List.of(new Design(Design.Outline.SQUARE, 0x9E2430, List.of()));
        return new Spec(kind, l, order, kind == Kind.LETTERS ? Layer.text(word, WORD, 1) : "", d);
    }

    /** The look of another piece on this one: its designs, and if it is the same kind also its settings. Never the kind. */
    public Spec painted(Spec from) {
        if (from.kind == kind) return new Spec(kind, from.designs, from.order, from.word, from.dials).clean();
        return new Spec(kind, from.designs, from.order, word, dials).clean();
    }

    public int bytes() {
        ByteBuf b = Unpooled.buffer();
        try { STREAM.encode(b, this); return b.readableBytes(); } finally { b.release(); }
    }

    /** Everything written on it, for the list of the operators. What can be seen comes first, because the list keeps only the beginning. */
    public String text() {
        StringBuilder b = new StringBuilder(word);
        for (int hidden = 0; hidden < 2; hidden++) for (Design d : designs) { String t = d.text(hidden == 1); if (!t.isEmpty()) b.append(b.isEmpty() ? "" : " | ").append(t); }
        return b.toString();
    }
}
