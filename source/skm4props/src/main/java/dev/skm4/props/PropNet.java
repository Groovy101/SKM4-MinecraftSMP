package dev.skm4.props;

import dev.skm4.props.client.PropClient;
import io.netty.buffer.ByteBuf;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Both packets go from the server to clients only. Nothing a client sends can disguise anyone. */
public final class PropNet {
    private PropNet() {
    }

    static void register(RegisterPayloadHandlersEvent event) {
        var r = event.registrar("1");
        r.playToClient(State.TYPE, State.CODEC, (p, ctx) -> PropClient.state(p));
        r.playToClient(Poke.TYPE, Poke.CODEC, (p, ctx) -> PropClient.poke(p));
    }

    /** What a player is disguised as; {@code fresh} is true when it just changed, so clients play the puff of smoke. */
    public record State(UUID player, int kind, boolean flying, boolean fresh) implements CustomPacketPayload {
        public static final Type<State> TYPE = new Type<>(SKM4Props.id("state"));
        public static final StreamCodec<ByteBuf, State> CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, State::player, ByteBufCodecs.VAR_INT, State::kind,
            ByteBufCodecs.BOOL, State::flying, ByteBufCodecs.BOOL, State::fresh, State::new);

        @Override
        public Type<State> type() {
            return TYPE;
        }
    }

    /** Somebody knocked on a prop. */
    public record Poke(UUID player) implements CustomPacketPayload {
        public static final Type<Poke> TYPE = new Type<>(SKM4Props.id("poke"));
        public static final StreamCodec<ByteBuf, Poke> CODEC = UUIDUtil.STREAM_CODEC.map(Poke::new, Poke::player);

        @Override
        public Type<Poke> type() {
            return TYPE;
        }
    }
}
