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

    /** wanted: 0 nothing (any more), 1 the password, 2 a new password. min: how long a new one has to be. */
    record Door(int wanted, int min) implements CustomPacketPayload {
        static final Type<Door> TYPE = new Type<>(SKM4Intro.id("door"));
        static final StreamCodec<ByteBuf, Door> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Door::wanted, ByteBufCodecs.VAR_INT, Door::min, Door::new);

        @Override public Type<Door> type() { return TYPE; }
    }

    /** The password that was typed on the card. Not as a command: GriefLogger writes every command into its database, passwords and all. */
    record Word(String password) implements CustomPacketPayload {
        static final Type<Word> TYPE = new Type<>(SKM4Intro.id("word"));
        static final StreamCodec<ByteBuf, Word> CODEC = StreamCodec.composite(ByteBufCodecs.stringUtf8(72), Word::password, Word::new);

        @Override public Type<Word> type() { return TYPE; }

        /** Records print what they hold, and packets are sometimes printed when something goes wrong. */
        @Override public String toString() { return "Word"; }
    }

    record State(int state) implements CustomPacketPayload {
        static final Type<State> TYPE = new Type<>(SKM4Intro.id("state"));
        static final StreamCodec<ByteBuf, State> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, State::state, State::new);

        @Override public Type<State> type() { return TYPE; }
    }

    /** Whatever came at this login is over: the player stands there and can act. A message of its own, so that each side can see whether the other one knows it. */
    record Landed() implements CustomPacketPayload {
        static final Type<Landed> TYPE = new Type<>(SKM4Intro.id("landed"));
        static final StreamCodec<ByteBuf, Landed> CODEC = StreamCodec.unit(new Landed());

        @Override public Type<Landed> type() { return TYPE; }
    }

    private IntroNet() {}

    static void register(RegisterPayloadHandlersEvent e) {
        // Optional: a player whose pack is older or newer than the server can still join.
        var r = e.registrar("1").optional();
        r.playToClient(Offer.TYPE, Offer.CODEC, (p, ctx) -> Intro.offered(p.isNew, p.asked));
        r.playToClient(Play.TYPE, Play.CODEC, (p, ctx) -> Intro.offered(p.film));
        r.playToClient(Door.TYPE, Door.CODEC, (p, ctx) -> Intro.door(p.wanted, p.min));
        r.playToServer(Word.TYPE, Word.CODEC, (p, ctx) -> { if (ctx.player() instanceof ServerPlayer sp) Doorway.word(sp, p.password); });
        r.playToServer(State.TYPE, State.CODEC, (p, ctx) -> { if (ctx.player() instanceof ServerPlayer sp) IntroServer.state(sp, p.state); });
        r.playToServer(Landed.TYPE, Landed.CODEC, (p, ctx) -> { if (ctx.player() instanceof ServerPlayer sp) IntroServer.landed(sp); });
    }

    public static void landed(net.neoforged.neoforge.common.extensions.ICommonPacketListener c) { if (c.hasChannel(Landed.TYPE)) c.send(new Landed()); }

    /** Whether this server will say if the player is new. */
    public static boolean speaks(net.neoforged.neoforge.common.extensions.ICommonPacketListener c) { return c.hasChannel(Offer.TYPE); }

    /** Whether this server knows the card for the password. */
    public static boolean asksHere(net.neoforged.neoforge.common.extensions.ICommonPacketListener c) { return c.hasChannel(Door.TYPE); }

    public static void answer(net.neoforged.neoforge.common.extensions.ICommonPacketListener c, String password) { if (c.hasChannel(Word.TYPE)) c.send(new Word(password)); }

    /** From the client. A server without this mod is simply not told. */
    public static void report(net.neoforged.neoforge.common.extensions.ICommonPacketListener c, int state) {
        if (c.hasChannel(State.TYPE)) c.send(new State(state));
    }
}
