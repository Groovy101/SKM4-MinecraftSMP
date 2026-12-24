package dev.skm4.core.legendary;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Stamped on every legendary: its serial number, who first owned it, how it was obtained and when.
 */
public record LegendInfo(int serial, String owner, String origin, long time) {
    public static final Codec<LegendInfo> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("serial").forGetter(LegendInfo::serial),
            Codec.STRING.fieldOf("owner").forGetter(LegendInfo::owner),
            Codec.STRING.fieldOf("origin").forGetter(LegendInfo::origin),
            Codec.LONG.fieldOf("time").forGetter(LegendInfo::time)
    ).apply(i, LegendInfo::new));

    public static final StreamCodec<ByteBuf, LegendInfo> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, LegendInfo::serial,
            ByteBufCodecs.STRING_UTF8, LegendInfo::owner,
            ByteBufCodecs.STRING_UTF8, LegendInfo::origin,
            ByteBufCodecs.VAR_LONG, LegendInfo::time,
            LegendInfo::new);
}
