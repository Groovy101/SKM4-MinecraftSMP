package dev.skm4.flags;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.VarInt;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;

/** A fixed set of numbers, always within their limits. Only what differs from the normal value is saved or sent. */
public final class Dials {
    public static final Dials NORMAL = new Dials(normal());
    public static final Codec<Dials> CODEC = Codec.unboundedMap(Dial.CODEC, Codec.INT).xmap(Dials::of, Dials::changed);
    public static final StreamCodec<ByteBuf, Dials> STREAM = StreamCodec.of((buf, d) -> {
        Map<Dial, Integer> m = d.changed();
        buf.writeByte(m.size());
        m.forEach((k, v) -> { buf.writeByte(k.ordinal()); VarInt.write(buf, v); });
    }, buf -> {
        int n = buf.readUnsignedByte();
        int[] v = normal();
        for (int i = 0; i < n; i++) {
            int k = buf.readUnsignedByte(), x = VarInt.read(buf);
            if (k < Dial.ALL.length) v[k] = Dial.ALL[k].clamp(x);
        }
        return new Dials(v);
    });

    private final int[] v;
    private Dials(int[] v) { this.v = v; }

    private static int[] normal() {
        int[] v = new int[Dial.ALL.length];
        for (Dial d : Dial.ALL) v[d.ordinal()] = d.normal;
        return v;
    }

    private static Dials of(Map<Dial, Integer> m) {
        int[] v = normal();
        m.forEach((k, x) -> v[k.ordinal()] = k.clamp(x));
        return new Dials(v);
    }

    /** Pairs of a dial and its value. */
    public static Dials of(Object... pairs) {
        int[] v = normal();
        for (int i = 0; i < pairs.length; i += 2) { Dial d = (Dial) pairs[i]; v[d.ordinal()] = d.clamp((Integer) pairs[i + 1]); }
        return new Dials(v);
    }

    private Map<Dial, Integer> changed() {
        Map<Dial, Integer> m = new EnumMap<>(Dial.class);
        for (Dial d : Dial.ALL) if (v[d.ordinal()] != d.normal) m.put(d, v[d.ordinal()]);
        return m;
    }

    public int get(Dial d) { return v[d.ordinal()]; }
    public Dials with(Dial d, int x) {
        int[] c = v.clone();
        c[d.ordinal()] = d.clamp(x);
        return new Dials(c);
    }

    @Override public boolean equals(Object o) { return o instanceof Dials d && Arrays.equals(v, d.v); }
    @Override public int hashCode() { return Arrays.hashCode(v); }
}
