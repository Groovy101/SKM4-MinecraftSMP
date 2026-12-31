package dev.skm4.sound;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.ArrayList;
import java.util.List;

/** What the game and the server tell each other. The voices themselves go through the voice chat ({@link Voice}). */
public final class Net {
    private Net() {}

    public record ZoneInfo(int id, String name, int mic, int music, int range) {
        static final StreamCodec<FriendlyByteBuf, ZoneInfo> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, ZoneInfo::id, ByteBufCodecs.stringUtf8(64), ZoneInfo::name, ByteBufCodecs.VAR_INT, ZoneInfo::mic, ByteBufCodecs.VAR_INT, ZoneInfo::music, ByteBufCodecs.VAR_INT, ZoneInfo::range, ZoneInfo::new);
    }
    public record Speaker(ResourceLocation dimension, BlockPos at, int zone, int volume) {
        static final StreamCodec<FriendlyByteBuf, Speaker> CODEC = StreamCodec.composite(ResourceLocation.STREAM_CODEC, Speaker::dimension, BlockPos.STREAM_CODEC, Speaker::at, ByteBufCodecs.VAR_INT, Speaker::zone, ByteBufCodecs.VAR_INT, Speaker::volume, Speaker::new);
    }
    public record Track(String id, String title, int seconds, boolean own) {
        static final StreamCodec<FriendlyByteBuf, Track> CODEC = StreamCodec.composite(ByteBufCodecs.stringUtf8(200), Track::id, ByteBufCodecs.stringUtf8(200), Track::title, ByteBufCodecs.VAR_INT, Track::seconds, ByteBufCodecs.BOOL, Track::own, Track::new);
    }

    /** To the game: all zones and speakers. */
    public record Plan(List<ZoneInfo> zones, List<Speaker> speakers) implements CustomPacketPayload {
        public static final Type<Plan> TYPE = new Type<>(SKM4Sound.id("plan"));
        static final StreamCodec<FriendlyByteBuf, Plan> CODEC = StreamCodec.composite(ZoneInfo.CODEC.apply(ByteBufCodecs.list(64)), Plan::zones, Speaker.CODEC.apply(ByteBufCodecs.list(4096)), Plan::speakers, Plan::new);
        @Override public Type<Plan> type() { return TYPE; }
    }
    /** To the game: may this player use the devices? */
    public record Staff(boolean yes) implements CustomPacketPayload {
        public static final Type<Staff> TYPE = new Type<>(SKM4Sound.id("staff"));
        static final StreamCodec<FriendlyByteBuf, Staff> CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, Staff::yes, Staff::new);
        @Override public Type<Staff> type() { return TYPE; }
    }
    /** To the game: this player's own microphone. how: 0 none, 1 wireless, 2 stand, 3 PA; open = false while the chime still plays. */
    public record OnAir(int how, String zone, boolean open) implements CustomPacketPayload {
        public static final Type<OnAir> TYPE = new Type<>(SKM4Sound.id("on_air"));
        static final StreamCodec<FriendlyByteBuf, OnAir> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, OnAir::how, ByteBufCodecs.stringUtf8(64), OnAir::zone, ByteBufCodecs.BOOL, OnAir::open, OnAir::new);
        @Override public Type<OnAir> type() { return TYPE; }
    }
    /** To the game: somebody holds a microphone to the mouth, or lowers it. */
    public record Holding(int entity, boolean on) implements CustomPacketPayload {
        public static final Type<Holding> TYPE = new Type<>(SKM4Sound.id("holding"));
        static final StreamCodec<FriendlyByteBuf, Holding> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Holding::entity, ByteBufCodecs.BOOL, Holding::on, Holding::new);
        @Override public Type<Holding> type() { return TYPE; }
    }
    /** To the game: the chime of the PA device out of all speakers. */
    public record Chime(boolean open) implements CustomPacketPayload {
        public static final Type<Chime> TYPE = new Type<>(SKM4Sound.id("chime"));
        static final StreamCodec<FriendlyByteBuf, Chime> CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, Chime::open, Chime::new);
        @Override public Type<Chime> type() { return TYPE; }
    }
    /** To the game: what plays in a zone. song: 0 = nothing. sound: a sound of the game, empty when the server sends the song in {@link Part}s. */
    public record Playing(int zone, int song, String sound, String title, int at, int length, boolean paused, boolean repeat) implements CustomPacketPayload {
        public static final Type<Playing> TYPE = new Type<>(SKM4Sound.id("playing"));
        static final StreamCodec<FriendlyByteBuf, Playing> CODEC = StreamCodec.of((b, m) -> { b.writeVarInt(m.zone); b.writeVarInt(m.song); b.writeUtf(m.sound); b.writeUtf(m.title); b.writeVarInt(m.at); b.writeVarInt(m.length); b.writeBoolean(m.paused); b.writeBoolean(m.repeat); },
            b -> new Playing(b.readVarInt(), b.readVarInt(), b.readUtf(), b.readUtf(), b.readVarInt(), b.readVarInt(), b.readBoolean(), b.readBoolean()));
        @Override public Type<Playing> type() { return TYPE; }
    }
    /** To the game: one second of a song from the server's folder, some seconds ahead of its time, so that a bad line is not heard. */
    public record Part(int zone, int song, int first, List<byte[]> frames) implements CustomPacketPayload {
        public static final Type<Part> TYPE = new Type<>(SKM4Sound.id("part"));
        static final StreamCodec<FriendlyByteBuf, Part> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Part::zone, ByteBufCodecs.VAR_INT, Part::song, ByteBufCodecs.VAR_INT, Part::first, ByteBufCodecs.byteArray(4000).<FriendlyByteBuf>cast().apply(ByteBufCodecs.list(Library.SECOND)), Part::frames, Part::new);
        @Override public Type<Part> type() { return TYPE; }
    }
    /** To the game: opens the window of a device. tracks: only for the console. */
    public record Open(BlockPos at, int kind, String zone, int volume, boolean on, List<Track> tracks) implements CustomPacketPayload {
        public static final Type<Open> TYPE = new Type<>(SKM4Sound.id("open"));
        static final StreamCodec<FriendlyByteBuf, Open> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Open::at, ByteBufCodecs.VAR_INT, Open::kind, ByteBufCodecs.stringUtf8(64), Open::zone, ByteBufCodecs.VAR_INT, Open::volume, ByteBufCodecs.BOOL, Open::on, Track.CODEC.apply(ByteBufCodecs.list(500)), Open::tracks, Open::new);
        @Override public Type<Open> type() { return TYPE; }
    }

    /** To the server: the use key with the wireless microphone in the hand, pressed or let go. */
    public record Talk(boolean on) implements CustomPacketPayload {
        public static final Type<Talk> TYPE = new Type<>(SKM4Sound.id("talk"));
        static final StreamCodec<FriendlyByteBuf, Talk> CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, Talk::on, Talk::new);
        @Override public Type<Talk> type() { return TYPE; }
    }
    /** To the game: the songs of the console have changed. */
    public record Songs(List<Track> tracks) implements CustomPacketPayload {
        public static final Type<Songs> TYPE = new Type<>(SKM4Sound.id("songs"));
        static final StreamCodec<FriendlyByteBuf, Songs> CODEC = StreamCodec.composite(Track.CODEC.apply(ByteBufCodecs.list(500)), Songs::tracks, Songs::new);
        @Override public Type<Songs> type() { return TYPE; }
    }
    /** Pieces in one {@link Add}: also with the largest pieces it stays under the 32 KB that a game may send at once. */
    public static final int ADD = 20;
    /** To the server: the next pieces of a song that is added at the console. */
    public record Add(int job, String name, int total, int first, List<byte[]> frames) implements CustomPacketPayload {
        public static final Type<Add> TYPE = new Type<>(SKM4Sound.id("add"));
        static final StreamCodec<FriendlyByteBuf, Add> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Add::job, ByteBufCodecs.stringUtf8(100), Add::name, ByteBufCodecs.VAR_INT, Add::total, ByteBufCodecs.VAR_INT, Add::first, ByteBufCodecs.byteArray(Pieces.LARGEST).<FriendlyByteBuf>cast().apply(ByteBufCodecs.list(ADD)), Add::frames, Add::new);
        @Override public Type<Add> type() { return TYPE; }
    }
    /** To the game: so many pieces of the song are there. job: which song of that game. problem: empty, or why it can't be added. */
    public record Added(int job, int got, int total, String problem) implements CustomPacketPayload {
        public static final Type<Added> TYPE = new Type<>(SKM4Sound.id("added"));
        static final StreamCodec<FriendlyByteBuf, Added> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Added::job, ByteBufCodecs.VAR_INT, Added::got, ByteBufCodecs.VAR_INT, Added::total, ByteBufCodecs.stringUtf8(200), Added::problem, Added::new);
        @Override public Type<Added> type() { return TYPE; }
    }
    public static final int ZONE = 0, VOLUME = 1, SWITCH = 2, MUSIC_VOLUME = 3, MIC_VOLUME = 4, PLAY = 5, PAUSE = 6, STOP = 7, NEXT = 8, BACK = 9, REPEAT = 10, DELETE = 11;
    /** To the server: a button in the window of a device. */
    public record Press(BlockPos at, int what, int value, String text) implements CustomPacketPayload {
        public static final Type<Press> TYPE = new Type<>(SKM4Sound.id("press"));
        static final StreamCodec<FriendlyByteBuf, Press> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Press::at, ByteBufCodecs.VAR_INT, Press::what, ByteBufCodecs.VAR_INT, Press::value, ByteBufCodecs.stringUtf8(200), Press::text, Press::new);
        @Override public Type<Press> type() { return TYPE; }
    }

    /** What the game does with the messages, set by the client package. */
    public interface Game { void plan(Plan m); void staff(Staff m); void onAir(OnAir m); void holding(Holding m); void chime(Chime m); void playing(Playing m); void part(Part m); void open(Open m); void songs(Songs m); void added(Added m); }
    public static Game game;

    static void register(RegisterPayloadHandlersEvent e) {
        var r = e.registrar("1");
        r.playToClient(Plan.TYPE, Plan.CODEC, (m, c) -> game.plan(m));
        r.playToClient(Staff.TYPE, Staff.CODEC, (m, c) -> game.staff(m));
        r.playToClient(OnAir.TYPE, OnAir.CODEC, (m, c) -> game.onAir(m));
        r.playToClient(Holding.TYPE, Holding.CODEC, (m, c) -> game.holding(m));
        r.playToClient(Chime.TYPE, Chime.CODEC, (m, c) -> game.chime(m));
        r.playToClient(Playing.TYPE, Playing.CODEC, (m, c) -> game.playing(m));
        r.playToClient(Part.TYPE, Part.CODEC, (m, c) -> game.part(m));
        r.playToClient(Open.TYPE, Open.CODEC, (m, c) -> game.open(m));
        r.playToClient(Songs.TYPE, Songs.CODEC, (m, c) -> game.songs(m));
        r.playToClient(Added.TYPE, Added.CODEC, (m, c) -> game.added(m));
        r.playToServer(Add.TYPE, Add.CODEC, (m, c) -> { if (c.player() instanceof ServerPlayer p && Rules.may(p)) Library.add(p, m); });
        r.playToServer(Talk.TYPE, Talk.CODEC, (m, c) -> { if (c.player() instanceof ServerPlayer p) Live.hold(p, m.on && p.getMainHandItem().getItem() instanceof MicItem); });
        r.playToServer(Press.TYPE, Press.CODEC, (m, c) -> { if (c.player() instanceof ServerPlayer p) press(p, m); });
    }

    static void open(ServerPlayer p, DeviceEntity d) {
        PacketDistributor.sendToPlayer(p, new Open(d.getBlockPos(), d.kind().ordinal(), d.zone(), d.volume(), d.on(), d.kind() == Kind.CONSOLE ? Library.tracks(p.server) : List.of()));
    }

    private static void press(ServerPlayer p, Press m) {
        if (!Rules.may(p) || !m.at.closerToCenterThan(p.position(), 10) || !p.level().isLoaded(m.at) || !(p.level().getBlockEntity(m.at) instanceof DeviceEntity d)) return;
        Zones z = Zones.of(p.server);
        Zones.Zone q = z.or(d.zone());
        boolean console = d.kind() == Kind.CONSOLE;
        switch (m.what) {
            case ZONE -> { if (d.kind() != Kind.PA && z.find(m.text) != null) d.zone(m.text); }
            case VOLUME -> { if (d.kind() == Kind.SPEAKER) d.volume(m.value); }
            case SWITCH -> { if (d.kind() == Kind.STAND || console) DeviceBlock.turn(d, m.value != 0, p); }
            case MUSIC_VOLUME -> { if (console) { q.music = Mth.clamp(m.value, 0, 100); z.touch(); } }
            case MIC_VOLUME -> { if (console || d.kind() == Kind.STAND) { q.mic = Mth.clamp(m.value, 0, 150); z.touch(); } }
            case PLAY -> { if (console && !Music.play(p.server, q, m.text)) p.displayClientMessage(msg(z.off ? "off" : "no_track"), true); }
            case PAUSE -> { if (console) Music.pause(p.server, q); }
            case STOP -> { if (console) Music.stop(p.server, q); }
            case NEXT, BACK -> { if (console) Music.skip(p.server, q, m.what == NEXT ? 1 : -1); }
            case REPEAT -> { if (console) Music.repeat(p.server, q); }
            case DELETE -> { if (console) Library.delete(p, m.text); }
            default -> {}
        }
    }

    public static MutableComponent msg(String key, Object... args) { return Component.translatable("msg.skm4sound." + key, args); }
}
