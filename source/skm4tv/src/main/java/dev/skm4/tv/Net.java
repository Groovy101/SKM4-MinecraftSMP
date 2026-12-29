package dev.skm4.tv;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** What the game and the server tell each other. The state of a TV itself travels with its block. */
public final class Net {
    private Net() {}
    public static final int POWER = 0, CHANNEL = 1, VOLUME = 2, LOCK = 3, CAMERAS = 4;

    /** To the game: this player may use the TV now. */
    public record Open(BlockPos at, boolean watch, boolean manage, String owner) implements CustomPacketPayload {
        public static final Type<Open> TYPE = new Type<>(SKM4Tv.id("open"));
        static final StreamCodec<FriendlyByteBuf, Open> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Open::at, ByteBufCodecs.BOOL, Open::watch, ByteBufCodecs.BOOL, Open::manage, ByteBufCodecs.stringUtf8(64), Open::owner, Open::new);
        @Override public Type<Open> type() { return TYPE; }
    }
    /** To the game: the clock of the server's computer. */
    public record Now(long millis) implements CustomPacketPayload {
        public static final Type<Now> TYPE = new Type<>(SKM4Tv.id("now"));
        static final StreamCodec<FriendlyByteBuf, Now> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_LONG, Now::millis, Now::new);
        @Override public Type<Now> type() { return TYPE; }
    }
    /** To the server: a button of the remote. */
    public record Press(BlockPos at, int what, int value) implements CustomPacketPayload {
        public static final Type<Press> TYPE = new Type<>(SKM4Tv.id("press"));
        static final StreamCodec<FriendlyByteBuf, Press> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Press::at, ByteBufCodecs.VAR_INT, Press::what, ByteBufCodecs.VAR_INT, Press::value, Press::new);
        @Override public Type<Press> type() { return TYPE; }
    }
    /** To the server: the text out of the link field. */
    public record Paste(BlockPos at, String text) implements CustomPacketPayload {
        public static final Type<Paste> TYPE = new Type<>(SKM4Tv.id("paste"));
        static final StreamCodec<FriendlyByteBuf, Paste> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Paste::at, ByteBufCodecs.stringUtf8(Links.LONGEST), Paste::text, Paste::new);
        @Override public Type<Paste> type() { return TYPE; }
    }

    /** To the server: an empty hand has pointed at this block of a Big TV from further away than it reaches. */
    public record Point(BlockPos at) implements CustomPacketPayload {
        public static final Type<Point> TYPE = new Type<>(SKM4Tv.id("point"));
        static final StreamCodec<FriendlyByteBuf, Point> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Point::at, Point::new);
        @Override public Type<Point> type() { return TYPE; }
    }

    static void register(RegisterPayloadHandlersEvent e) {
        var r = e.registrar("1");
        r.playToClient(Open.TYPE, Open.CODEC, (m, c) -> Watch.Hook.now.open(m.at, m.watch, m.manage, m.owner));
        r.playToClient(Now.TYPE, Now.CODEC, (m, c) -> Clock.told(m.millis));
        r.playToServer(Press.TYPE, Press.CODEC, (m, c) -> { if (c.player() instanceof ServerPlayer p) Remote.press(p, m); });
        r.playToServer(Paste.TYPE, Paste.CODEC, (m, c) -> { if (c.player() instanceof ServerPlayer p) Remote.paste(p, m); });
        // Came later: a game or a server without it still fits.
        e.registrar("1").optional().playToServer(Point.TYPE, Point.CODEC, (m, c) -> { if (c.player() instanceof ServerPlayer p) Remote.point(p, m.at); });
    }

    public static MutableComponent msg(String key, Object... args) { return Component.translatable("msg.skm4tv." + key, args); }
}
