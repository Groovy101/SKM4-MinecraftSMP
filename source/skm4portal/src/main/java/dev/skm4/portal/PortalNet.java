package dev.skm4.portal;

import dev.skm4.portal.client.Scenes;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** What server and players tell each other. All of it is optional: whoever plays without this mod simply sees no scene. */
public final class PortalNet {
    /** The player's own game: hide the view for a moment, a scene is about to come. */
    public record Hold(Theme theme) implements CustomPacketPayload {
        static final Type<Hold> TYPE = new Type<>(SKM4Portal.id("hold"));
        static final StreamCodec<ByteBuf, Hold> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, h -> h.theme.ordinal(), i -> new Hold(kind(i)));

        @Override public Type<Hold> type() { return TYPE; }
    }

    /** Get ready. The same message goes to the traveller and to everybody near; for them the figure stays out of sight until Go. */
    public record Begin(int who, Theme theme, boolean brief, Site site) implements CustomPacketPayload {
        static final Type<Begin> TYPE = new Type<>(SKM4Portal.id("begin"));
        static final StreamCodec<FriendlyByteBuf, Begin> CODEC = StreamCodec.of(
                (b, m) -> { b.writeVarInt(m.who); b.writeVarInt(m.theme.ordinal()); b.writeBoolean(m.brief); m.site.write(b); },
                b -> new Begin(b.readVarInt(), kind(b.readVarInt()), b.readBoolean(), Site.read(b)));

        @Override public Type<Begin> type() { return TYPE; }
    }

    /** For the others: this traveller's scene starts now, or is over early. */
    public record Cue(int who, boolean go) implements CustomPacketPayload {
        static final Type<Cue> TYPE = new Type<>(SKM4Portal.id("cue"));
        static final StreamCodec<ByteBuf, Cue> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Cue::who, ByteBufCodecs.BOOL, Cue::go, Cue::new);

        @Override public Type<Cue> type() { return TYPE; }
    }

    /** From the traveller's game. */
    public record State(int state) implements CustomPacketPayload {
        public static final int STARTED = 0, DONE = 1, NO_ROOM = 2;
        static final Type<State> TYPE = new Type<>(SKM4Portal.id("state"));
        static final StreamCodec<ByteBuf, State> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, State::state, State::new);

        @Override public Type<State> type() { return TYPE; }
    }

    private PortalNet() {}

    private static Theme kind(int i) { return i >= 0 && i < Theme.values().length ? Theme.values()[i] : Theme.OTHER; }

    static void register(RegisterPayloadHandlersEvent e) {
        var r = e.registrar("1").optional();
        r.playToClient(Hold.TYPE, Hold.CODEC, (p, c) -> Scenes.hold(p));
        r.playToClient(Begin.TYPE, Begin.CODEC, (p, c) -> Scenes.begin(p));
        r.playToClient(Cue.TYPE, Cue.CODEC, (p, c) -> Scenes.cue(p));
        r.playToServer(State.TYPE, State.CODEC, (p, c) -> { if (c.player() instanceof ServerPlayer sp) Arrivals.state(sp, p.state); });
    }

    static boolean reaches(ServerPlayer p) { return p.connection.hasChannel(Begin.TYPE); }

    /** From the client. */
    public static void report(net.neoforged.neoforge.common.extensions.ICommonPacketListener c, int state) { if (c.hasChannel(State.TYPE)) c.send(new State(state)); }
}
