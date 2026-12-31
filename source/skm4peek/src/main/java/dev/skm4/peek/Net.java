package dev.skm4.peek;

import io.netty.handler.codec.DecoderException;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Everything that goes over the network. The format number is part of the channel names: two different versions of the mod then simply
 * do not see each other's channels, instead of refusing the connection.
 */
public final class Net {
    private static final String P = "p1/";

    private Net() {}

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(SKM4Peek.ID, P + name));
    }

    // ---- from the busy player ----

    /**
     * How much I want to share: 0 nothing, 1 only what I am doing, 2 the panel as well. Whether I want to see other people's panels and their words.
     */
    public record Wishes(byte share, boolean panels, boolean boxes) implements CustomPacketPayload {
        public static final Type<Wishes> TYPE = Net.type("wishes");
        static final StreamCodec<RegistryFriendlyByteBuf, Wishes> CODEC = StreamCodec.of((b, p) -> { b.writeByte(p.share); b.writeByte((p.panels ? 1 : 0) | (p.boxes ? 2 : 0)); },
                b -> { byte share = b.readByte(), f = b.readByte(); return new Wishes(share, (f & 1) != 0, (f & 2) != 0); });
        public Type<Wishes> type() { return TYPE; }
    }

    public record Doing(byte kind, byte flags) implements CustomPacketPayload {
        public static final byte TYPING = 1, IDLE = 2;
        public static final Type<Doing> TYPE = Net.type("doing");
        static final StreamCodec<RegistryFriendlyByteBuf, Doing> CODEC = StreamCodec.of((b, p) -> { b.writeByte(p.kind); b.writeByte(p.flags); },
                b -> new Doing(b.readByte(), b.readByte()));
        public Type<Doing> type() { return TYPE; }
    }

    /** Null layout: the panel is gone. */
    public record MyPanel(PanelLayout layout) implements CustomPacketPayload {
        public static final Type<MyPanel> TYPE = Net.type("my_panel");
        static final StreamCodec<RegistryFriendlyByteBuf, MyPanel> CODEC = StreamCodec.of((b, p) -> { b.writeBoolean(p.layout != null); if (p.layout != null) p.layout.write(b); },
                b -> new MyPanel(b.readBoolean() ? PanelLayout.read(b) : null));
        public Type<MyPanel> type() { return TYPE; }
    }

    /** The mouse over my panel, in panel pixels, and how often I clicked and typed so far (both just count up and wrap around). */
    public record MyHand(short x, short y, byte clicks, byte keys) implements CustomPacketPayload {
        public static final Type<MyHand> TYPE = Net.type("my_hand");
        static final StreamCodec<RegistryFriendlyByteBuf, MyHand> CODEC = StreamCodec.of((b, p) -> { b.writeShort(p.x); b.writeShort(p.y); b.writeByte(p.clicks); b.writeByte(p.keys); },
                b -> new MyHand(b.readShort(), b.readShort(), b.readByte(), b.readByte()));
        public Type<MyHand> type() { return TYPE; }
    }

    /** A window told in words. Null: it is closed, or nobody is to see it. */
    public record MyBoard(Board board) implements CustomPacketPayload {
        public static final Type<MyBoard> TYPE = Net.type("my_board");
        static final StreamCodec<RegistryFriendlyByteBuf, MyBoard> CODEC = StreamCodec.of((b, p) -> { b.writeBoolean(p.board != null); if (p.board != null) p.board.write(b); },
                b -> new MyBoard(b.readBoolean() ? Board.read(b) : null));
        public Type<MyBoard> type() { return TYPE; }
    }

    /** On the same board something else is pointed at, or the thing pointed at is set to something else. clicks as in {@link MyHand}. */
    public record MyTouch(byte at, byte fill, Words value, byte clicks) implements CustomPacketPayload {
        public static final Type<MyTouch> TYPE = Net.type("my_touch");
        static final StreamCodec<RegistryFriendlyByteBuf, MyTouch> CODEC = StreamCodec.of((b, p) -> { b.writeByte(p.at); b.writeByte(p.fill); Words.write(b, p.value); b.writeByte(p.clicks); },
                b -> new MyTouch(b.readByte(), b.readByte(), Words.read(b), b.readByte()));
        public Type<MyTouch> type() { return TYPE; }
    }

    // ---- to everybody else ----

    /** Somebody is close enough to look at my panel. Until then my game records and sends nothing about it. */
    public record Watched(boolean watched) implements CustomPacketPayload {
        public static final Type<Watched> TYPE = Net.type("watched");
        static final StreamCodec<RegistryFriendlyByteBuf, Watched> CODEC = StreamCodec.of((b, p) -> b.writeBoolean(p.watched), b -> new Watched(b.readBoolean()));
        public Type<Watched> type() { return TYPE; }
    }

    public record State(UUID player, byte kind, byte flags, Item icon) {
        static void write(RegistryFriendlyByteBuf b, State s) {
            UUIDUtil.STREAM_CODEC.encode(b, s.player);
            b.writeByte(s.kind);
            b.writeByte(s.flags);
            b.writeVarInt(BuiltInRegistries.ITEM.getId(s.icon));
        }

        static State read(RegistryFriendlyByteBuf b) {
            return new State(UUIDUtil.STREAM_CODEC.decode(b), b.readByte(), b.readByte(), BuiltInRegistries.ITEM.byId(b.readVarInt()));
        }
    }

    public record States(List<State> states) implements CustomPacketPayload {
        public static final Type<States> TYPE = Net.type("states");
        static final StreamCodec<RegistryFriendlyByteBuf, States> CODEC = StreamCodec.of((b, p) -> { b.writeVarInt(p.states.size()); for (State s : p.states) State.write(b, s); },
                b -> { int n = limit(b.readVarInt(), 2000); List<State> l = new ArrayList<>(Math.min(n, 64)); for (int i = 0; i < n; i++) l.add(State.read(b)); return new States(l); });
        public Type<States> type() { return TYPE; }
    }

    public record Panel(int entity, PanelLayout layout) implements CustomPacketPayload {
        public static final Type<Panel> TYPE = Net.type("panel");
        static final StreamCodec<RegistryFriendlyByteBuf, Panel> CODEC = StreamCodec.of((b, p) -> { b.writeVarInt(p.entity); b.writeBoolean(p.layout != null); if (p.layout != null) p.layout.write(b); },
                b -> new Panel(b.readVarInt(), b.readBoolean() ? PanelLayout.read(b) : null));
        public Type<Panel> type() { return TYPE; }
    }

    /** Slot number + 1 and what is in it now; 0 is the item on the mouse. */
    public record Contents(int entity, boolean all, int[] slots, ItemStack[] items) implements CustomPacketPayload {
        public static final Type<Contents> TYPE = Net.type("contents");
        static final StreamCodec<RegistryFriendlyByteBuf, Contents> CODEC = StreamCodec.of((b, p) -> {
            b.writeVarInt(p.entity);
            b.writeBoolean(p.all);
            b.writeVarInt(p.slots.length);
            for (int i = 0; i < p.slots.length; i++) {
                b.writeVarInt(p.slots[i]);
                ItemStack.OPTIONAL_STREAM_CODEC.encode(b, p.items[i]);
            }
        }, b -> {
            int entity = b.readVarInt();
            boolean all = b.readBoolean();
            int n = limit(b.readVarInt(), PanelLayout.MAX_SLOTS + 1);
            int[] slots = new int[n];
            ItemStack[] items = new ItemStack[n];
            for (int i = 0; i < n; i++) {
                slots[i] = b.readVarInt();
                items[i] = ItemStack.OPTIONAL_STREAM_CODEC.decode(b);
            }
            return new Contents(entity, all, slots, items);
        });
        public Type<Contents> type() { return TYPE; }
    }

    public record Hand(int entity, short x, short y, byte clicks, byte keys) implements CustomPacketPayload {
        public static final Type<Hand> TYPE = Net.type("hand");
        static final StreamCodec<RegistryFriendlyByteBuf, Hand> CODEC = StreamCodec.of(
                (b, p) -> { b.writeVarInt(p.entity); b.writeShort(p.x); b.writeShort(p.y); b.writeByte(p.clicks); b.writeByte(p.keys); },
                b -> new Hand(b.readVarInt(), b.readShort(), b.readShort(), b.readByte(), b.readByte()));
        public Type<Hand> type() { return TYPE; }
    }

    public record BoardOf(int entity, Board board) implements CustomPacketPayload {
        public static final Type<BoardOf> TYPE = Net.type("board");
        static final StreamCodec<RegistryFriendlyByteBuf, BoardOf> CODEC = StreamCodec.of((b, p) -> { b.writeVarInt(p.entity); b.writeBoolean(p.board != null); if (p.board != null) p.board.write(b); },
                b -> new BoardOf(b.readVarInt(), b.readBoolean() ? Board.read(b) : null));
        public Type<BoardOf> type() { return TYPE; }
    }

    public record Touch(int entity, byte at, byte fill, Words value, byte clicks) implements CustomPacketPayload {
        public static final Type<Touch> TYPE = Net.type("touch");
        static final StreamCodec<RegistryFriendlyByteBuf, Touch> CODEC = StreamCodec.of(
                (b, p) -> { b.writeVarInt(p.entity); b.writeByte(p.at); b.writeByte(p.fill); Words.write(b, p.value); b.writeByte(p.clicks); },
                b -> new Touch(b.readVarInt(), b.readByte(), b.readByte(), Words.read(b), b.readByte()));
        public Type<Touch> type() { return TYPE; }
    }

    /** Items on their way between the player and the block or creature whose container is open, or freshly crafted. */
    public record Moved(int entity, byte way, ItemStack item, BlockPos block, int other) implements CustomPacketPayload {
        public static final byte TO_PLAYER = 0, FROM_PLAYER = 1, MADE = 2;
        public static final Type<Moved> TYPE = Net.type("moved");
        static final StreamCodec<RegistryFriendlyByteBuf, Moved> CODEC = StreamCodec.of((b, p) -> {
            b.writeVarInt(p.entity);
            b.writeByte(p.way);
            ItemStack.OPTIONAL_STREAM_CODEC.encode(b, p.item);
            b.writeByte(p.block != null ? 1 : p.other != 0 ? 2 : 0);
            if (p.block != null) b.writeBlockPos(p.block);
            else if (p.other != 0) b.writeVarInt(p.other);
        }, b -> {
            int entity = b.readVarInt();
            byte way = b.readByte();
            ItemStack item = ItemStack.OPTIONAL_STREAM_CODEC.decode(b);
            int from = b.readByte();
            return new Moved(entity, way, item, from == 1 ? b.readBlockPos() : null, from == 2 ? b.readVarInt() : 0);
        });
        public Type<Moved> type() { return TYPE; }
    }

    /** Words for the box over somebody's head. */
    public record Said(UUID player, String text) implements CustomPacketPayload {
        public static final int MOST = 400;
        public static final Type<Said> TYPE = Net.type("said");
        static final StreamCodec<RegistryFriendlyByteBuf, Said> CODEC = StreamCodec.of(
                (b, p) -> { UUIDUtil.STREAM_CODEC.encode(b, p.player); b.writeUtf(p.text, MOST); },
                b -> new Said(UUIDUtil.STREAM_CODEC.decode(b), b.readUtf(MOST)));
        public Type<Said> type() { return TYPE; }
    }

    static int limit(int n, int max) {
        if (n < 0 || n > max) throw new DecoderException("too many: " + n);
        return n;
    }

    /** Set by the client half; stays empty on a dedicated server. */
    public interface ClientSide {
        void watched(Watched p);
        void states(States p);
        void panel(Panel p);
        void contents(Contents p);
        void hand(Hand p);
        void board(BoardOf p);
        void touch(Touch p);
        void moved(Moved p);
        void said(Said p);
    }

    public static ClientSide client;

    static void register(RegisterPayloadHandlersEvent event) {
        var r = event.registrar("1").optional();
        r.playToServer(Wishes.TYPE, Wishes.CODEC, (p, c) -> PeekServer.wishes(player(c), p));
        r.playToServer(Doing.TYPE, Doing.CODEC, (p, c) -> PeekServer.doing(player(c), p));
        r.playToServer(MyPanel.TYPE, MyPanel.CODEC, (p, c) -> PeekServer.panel(player(c), p));
        r.playToServer(MyHand.TYPE, MyHand.CODEC, (p, c) -> PeekServer.hand(player(c), p));
        r.playToServer(MyBoard.TYPE, MyBoard.CODEC, (p, c) -> PeekServer.board(player(c), p));
        r.playToServer(MyTouch.TYPE, MyTouch.CODEC, (p, c) -> PeekServer.touch(player(c), p));
        r.playToClient(Watched.TYPE, Watched.CODEC, (p, c) -> client.watched(p));
        r.playToClient(States.TYPE, States.CODEC, (p, c) -> client.states(p));
        r.playToClient(Panel.TYPE, Panel.CODEC, (p, c) -> client.panel(p));
        r.playToClient(Contents.TYPE, Contents.CODEC, (p, c) -> client.contents(p));
        r.playToClient(Hand.TYPE, Hand.CODEC, (p, c) -> client.hand(p));
        r.playToClient(BoardOf.TYPE, BoardOf.CODEC, (p, c) -> client.board(p));
        r.playToClient(Touch.TYPE, Touch.CODEC, (p, c) -> client.touch(p));
        r.playToClient(Moved.TYPE, Moved.CODEC, (p, c) -> client.moved(p));
        r.playToClient(Said.TYPE, Said.CODEC, (p, c) -> client.said(p));
    }

    private static ServerPlayer player(IPayloadContext context) {
        return (ServerPlayer) context.player();
    }
}
