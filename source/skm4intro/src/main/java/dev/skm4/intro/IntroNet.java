package dev.skm4.intro;

import dev.skm4.intro.client.Intro;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Small messages: "you may see the film" and "I am watching" or "I am done". */
public final class IntroNet {
    /** isNew: this server has never shown the player this edition. asked: the player typed /intro. */
    record Offer(boolean isNew, boolean asked) implements CustomPacketPayload {
        static final Type<Offer> TYPE = new Type<>(SKM4Intro.id("offer"));
        static final StreamCodec<ByteBuf, Offer> CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, Offer::isNew, ByteBufCodecs.BOOL, Offer::asked, Offer::new);

        @Override public Type<Offer> type() { return TYPE; }
    }

    /** Another film than the introduction, by its name in Films. Always one that the player asked for. */
    record Play(String film) implements CustomPacketPayload {
        static final Type<Play> TYPE = new Type<>(SKM4Intro.id("play"));
        static final StreamCodec<ByteBuf, Play> CODEC = StreamCodec.composite(ByteBufCodecs.stringUtf8(64), Play::film, Play::new);

        @Override public Type<Play> type() { return TYPE; }
    }

    record State(int state) implements CustomPacketPayload {
        static final Type<State> TYPE = new Type<>(SKM4Intro.id("state"));
        static final StreamCodec<ByteBuf, State> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, State::state, State::new);

        @Override public Type<State> type() { return TYPE; }
    }

    private IntroNet() {}

    static void register(RegisterPayloadHandlersEvent e) {
        // Optional: a player whose pack is older or newer than the server can still join.
        var r = e.registrar("1").optional();
        r.playToClient(Offer.TYPE, Offer.CODEC, (p, ctx) -> Intro.offered(p.isNew, p.asked));
        r.playToClient(Play.TYPE, Play.CODEC, (p, ctx) -> Intro.offered(p.film));
        r.playToServer(State.TYPE, State.CODEC, (p, ctx) -> { if (ctx.player() instanceof ServerPlayer sp) IntroServer.state(sp, p.state); });
    }

    /** From the client. A server without this mod is simply not told. */
    public static void report(net.neoforged.neoforge.common.extensions.ICommonPacketListener c, int state) {
        if (c.hasChannel(State.TYPE)) c.send(new State(state));
    }
}
