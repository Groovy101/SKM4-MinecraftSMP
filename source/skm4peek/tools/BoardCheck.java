package dev.skm4.peek;

import dev.skm4.peek.Board.Tile;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.connection.ConnectionType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.zip.Deflater;

/**
 * What may be told on a board and what may not, the packets and their size, and how often they go out, without starting the game: bash tools/check.sh
 */
public class BoardCheck {
    static int bad;
    static RegistryAccess registries;
    static final Predicate<String> KNOWN = Set.of("options.generic_value", "options.percent_value", "options.renderDistance", "options.chunks", "options.on", "options.off", "options.videoTitle", "options.audioDevice",
            "menu.game", "gui.done", "skm4core.peek.rm", "skm4core.peek.stop", "chat.type.text", "a.b")::contains;

    static void is(String what, Object got, Object want) {
        boolean ok = String.valueOf(got).equals(String.valueOf(want));
        if (!ok) bad++;
        System.out.println((ok ? "ok     " : "WRONG  ") + what + (ok ? "" : ": " + got + " instead of " + want));
    }

    static RegistryFriendlyByteBuf buf() {
        return new RegistryFriendlyByteBuf(Unpooled.buffer(256), registries, ConnectionType.NEOFORGE);
    }

    static <T> int bytes(StreamCodec<RegistryFriendlyByteBuf, T> codec, T packet) {
        RegistryFriendlyByteBuf b = buf();
        codec.encode(b, packet);
        return b.readableBytes();
    }

    static Board again(Board board) {
        RegistryFriendlyByteBuf b = buf();
        board.write(b);
        Board out = Board.read(b);
        is("  nothing left over", b.readableBytes(), 0);
        return out;
    }

    static Words w(String key, String... args) {
        return new Words(key, List.of(args));
    }

    static Words of(Component c) {
        return Words.of(c, KNOWN);
    }

    static String refused(Runnable r) {
        try {
            r.run();
            return "taken";
        } catch (DecoderException | IndexOutOfBoundsException e) {
            return "refused";
        }
    }

    public static void main(String[] args) {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);

        // ---- the word rule
        is("a word of the game", of(Component.translatable("menu.game")), w("menu.game"));
        is("a word with a number", of(Component.translatable("options.chunks", 14)), w("options.chunks", "14"));
        is("a word with a number as text", of(Component.translatable("options.chunks", Component.literal("14"))), w("options.chunks", "14"));
        is("a word in a word", of(Component.translatable("options.generic_value", Component.translatable("options.renderDistance"), Component.translatable("options.on"))), w("options.generic_value", "options.renderDistance", "options.on"));
        is("a word with words in a word is one too many", of(Component.translatable("options.generic_value", Component.translatable("options.renderDistance"), Component.translatable("options.chunks", 5))), w("options.generic_value", "options.renderDistance", ""));
        is("plain text", of(Component.literal("Ali's secret house")), null);
        is("a number by itself", of(Component.literal("0.55")), w(Words.NUMBER, "0.55"));
        is("a name as an argument", of(Component.translatable("chat.type.text", "Ali", Component.literal("hello"))), w("chat.type.text", "", ""));
        is("the name of a device", of(Component.translatable("options.generic_value", Component.translatable("options.audioDevice"), Component.literal("Headset of Ali"))), w("options.generic_value", "options.audioDevice", ""));
        is("what hangs on behind", of(Component.translatable("gui.done").append(Component.literal(" Ali"))), w("gui.done"));
        for (String s : List.of("127.0.0.1", "23.109.1.2:25565", "play.example.com:25565", "http://example.com/x", "§cRed", "a b", "", ".", "a..b", "key\nkey", "x".repeat(81))) is("no key: " + s.replace('\n', '_').substring(0, Math.min(20, s.length())), Words.isKey(s), false);
        is("an address as a key the game does not know", of(Component.translatable("play.example.com")), null);
        is("an address as text", of(Component.literal("127.0.0.1")), null);
        for (String s : List.of("127.0.0.1", "1234567", "1.234", "12a", "§c5", "1 2", "+5", "5%%", "")) is("no number: " + s, Words.isNumber(s), false);
        for (String s : List.of("0", "-5", "100%", "12.50", "0,5", "999999.99")) is("a number: " + s, Words.isNumber(s), true);
        is("four arguments", of(Component.translatable("a.b", 1, 2, 3, 4)), null);

        // ---- from a changed game
        RegistryFriendlyByteBuf b = buf();
        b.writeUtf("Free text here");
        b.writeByte(0);
        is("text instead of a key", Words.read(b), null);
        b = buf();
        b.writeUtf("a.b");
        b.writeByte(2);
        b.writeUtf("§lHello");
        b.writeUtf("127.0.0.1");
        is("text and an address as arguments", Words.read(b), w("a.b", "", ""));
        is("a key that is too long", refused(() -> { RegistryFriendlyByteBuf c = buf(); c.writeUtf("x".repeat(200)); c.writeByte(0); Words.read(c); }), "refused");
        is("too many arguments", refused(() -> { RegistryFriendlyByteBuf c = buf(); c.writeUtf("a.b"); c.writeByte(9); Words.read(c); }), "refused");

        // ---- the board and its packets
        UUID ali = UUID.nameUUIDFromBytes("Ali".getBytes());
        byte[] look = new byte[Board.LOOK_BYTES];
        for (int i = 0; i < look.length; i++) look[i] = (byte) (i * 37);
        Board all = new Board(Kind.WARDROBE, w("menu.game"), 2, List.of(Tile.button(w("gui.done"), null), Tile.button(w("a.b"), w("options.chunks", "3")), Tile.slider(w("options.renderDistance"), w("options.chunks", "14"), 0.4),
                Tile.toggle(w("options.on"), true), Tile.toggle(w("options.off"), false), new Tile(Tile.ITEM, null, w("skm4core.peek.rm", "12.50"), Items.BREAD, 3, null, 0), new Tile(Tile.HEAD, null, null, null, 1, ali, 0), Tile.NOTHING), 2, look);
        is("there and back again", again(all).same(all), true);
        is("no title, no look, nothing pointed at", again(new Board(Kind.SETTINGS, null, 1, List.of(), -1, null)), new Board(Kind.SETTINGS, null, 1, List.of(), -1, null));
        is("a button without a word says nothing", Tile.button(null, w("a.b")), Tile.NOTHING);
        is("a look of the wrong length", new Board(Kind.WARDROBE, null, 1, List.of(), -1, new byte[1000]).look(), null);
        is("a look that ends too early", refused(() -> { RegistryFriendlyByteBuf c = buf(); all.write(c); Board.read(new RegistryFriendlyByteBuf(c.slice(0, c.readableBytes() - 5), registries, ConnectionType.NEOFORGE)); }), "refused");
        is("more than fit are left out", new Board(Kind.TRADER, null, 9, Collections.nCopies(40, Tile.NOTHING), 30, null).tiles().size() + " " + new Board(Kind.TRADER, null, 9, Collections.nCopies(40, Tile.NOTHING), 30, null).at(), "24 -1");
        is("too many things in a packet", refused(() -> { RegistryFriendlyByteBuf c = buf(); c.writeByte(1); c.writeUtf(""); c.writeByte(1); c.writeByte(-1); c.writeByte(100); Board.read(c); }), "refused");
        RegistryFriendlyByteBuf item = buf();
        item.writeByte(Kind.TRADER.ordinal());
        item.writeUtf("");
        item.writeByte(6);
        item.writeByte(0);
        item.writeByte(1);
        item.writeByte(Tile.ITEM);
        item.writeVarInt(9_999_999);
        item.writeByte(200);
        item.writeBoolean(false);
        is("an item there is none of", Board.read(item).tiles(), List.of(Tile.NOTHING));
        is("counts and columns stay in their limits", new Tile(Tile.ITEM, null, null, Items.BREAD, 5000, null, 0).count() + " " + new Board(Kind.TRADER, null, 50, List.of(), 0, null).columns(), "99 6");
        is("an unknown kind of thing", new Tile((byte) 77, w("a.b"), null, null, 1, null, 0), Tile.NOTHING);

        // ---- from one to the next
        Board moved = all.touched(2, 200, w("options.chunks", "25"));
        is("pulling at a slider is a touch", moved.touches(all) + " " + moved.tiles().get(2).fill() + " " + moved.tiles().get(2).value(), "true 200 " + w("options.chunks", "25"));
        is("pointing at something else is a touch", all.touched(0, 0, null).touches(all), true);
        is("two changes at once are a new board", moved.touched(0, 0, null).touches(all), false);
        is("a touch for something that is gone", all.touched(20, 5, null) == all, true);
        is("pointing at nothing", all.touched(-1, 0, null).at(), -1);
        is("a touch cannot make a word of a blank", all.touched(7, 5, w("a.b")).tiles().get(7), Tile.NOTHING);

        // ---- from SKM4 Core
        CompoundTag tag = new CompoundTag(), tile = new CompoundTag(), price = new CompoundTag(), name = new CompoundTag();
        price.putString("key", "skm4core.peek.rm");
        ListTag n = new ListTag();
        n.add(StringTag.valueOf("12.50"));
        price.put("args", n);
        name.putString("key", "Ali's house");
        tile.putString("type", "item");
        tile.putString("item", "minecraft:bread");
        tile.put("value", price);
        tile.put("label", name);
        ListTag tiles = new ListTag();
        tiles.add(tile);
        tag.put("tiles", tiles);
        tag.putInt("columns", 6);
        Board core = Board.of(tag, Kind.CANTEEN, KNOWN);
        is("told by SKM4 Core", core.tiles(), List.of(new Tile(Tile.ITEM, null, w("skm4core.peek.rm", "12.50"), Items.BREAD, 1, null, 0)));
        is("nothing pointed at if it does not say so", core.at(), -1);
        is("an empty answer", Board.of(new CompoundTag(), Kind.CANTEEN, KNOWN).tiles().size(), 0);

        sizes(look);
        System.out.println(bad == 0 ? "\nAll fine." : "\n" + bad + " WRONG");
        if (bad > 0) System.exit(1);
    }

    static void size(String what, Board board) {
        RegistryFriendlyByteBuf b = buf();
        Net.BoardOf.CODEC.encode(b, new Net.BoardOf(12345, board));
        Deflater d = new Deflater();
        d.setInput(b.array(), 0, b.readableBytes());
        d.finish();
        int packed = d.deflate(new byte[100_000]);
        System.out.printf("%-34s %5d bytes%s%n", what, b.readableBytes(), b.readableBytes() >= 256 ? ", " + packed + " as the game packs it" : "");
    }

    static void sizes(byte[] look) {
        System.out.println();
        List<Tile> video = new ArrayList<>();
        for (int i = 0; i < 24; i++) video.add(i % 3 == 0 ? Tile.slider(w("options.renderDistance"), w("options.chunks", "14"), 0.4) : i % 3 == 1 ? Tile.toggle(w("options.entityShadows"), true) : Tile.button(w("options.prioritizeChunkUpdates"), w("options.prioritizeChunkUpdates.byPlayer")));
        size("24 settings", new Board(Kind.SETTINGS, w("options.videoTitle"), 2, video, 0, null));
        size("pause menu", new Board(Kind.PAUSE, w("menu.game"), 2, List.of(Tile.button(w("menu.returnToGame"), null), Tile.button(w("gui.advancements"), null), Tile.button(w("gui.stats"), null), Tile.button(w("menu.options"), null), Tile.button(w("fml.menu.mods"), null), Tile.button(w("menu.disconnect"), null)), 0, null));
        List<Tile> shop = new ArrayList<>();
        for (int i = 0; i < 24; i++) shop.add(new Tile(Tile.ITEM, null, w("skm4core.peek.rm", i + "2.50"), BuiltInRegistries.ITEM.byId(700 + i), 1, null, 0));
        size("24 foods with prices", new Board(Kind.CANTEEN, w("skm4core.peek.canteen"), 6, shop, 3, null));
        List<Tile> tabs = new ArrayList<>();
        for (String s : List.of("skin", "cape", "wind", "reveal", "mark", "special")) tabs.add(Tile.button(w("skm4core.peek.wardrobe." + s), null));
        size("wardrobe", new Board(Kind.WARDROBE, w("skm4core.peek.wardrobe"), 1, tabs, 0, null));
        size("wardrobe with a skin tried on", new Board(Kind.WARDROBE, w("skm4core.peek.wardrobe"), 1, tabs, 0, look));
        int mine = bytes(Net.MyTouch.CODEC, new Net.MyTouch((byte) 3, (byte) 90, w("options.chunks", "14"), (byte) 5)), touch = bytes(Net.Touch.CODEC, new Net.Touch(12345, (byte) 3, (byte) 90, w("options.chunks", "14"), (byte) 5));
        System.out.printf("a slider being pulled: %d bytes to the server, %d to each onlooker; the mouse on another button: %d%n%n", mine, touch, bytes(Net.Touch.CODEC, new Net.Touch(12345, (byte) 3, (byte) 0, null, (byte) 5)));
        // One player pulls at a slider for a minute. A touch every four ticks comes in; what goes out is what PeekServer.tick lets through.
        for (int onlookers : new int[]{8, 16, 29}) {
            int out = 0, last = -1, shown = -1;
            boolean dirty = false;
            for (int tick = 0; tick < 1200 + 8; tick++) {
                if (tick % 4 == 1 && tick < 1200) {
                    last = tick;
                    dirty = true;
                }
                if (dirty && tick % PeekServer.pace(onlookers) == 0) {
                    dirty = false;
                    shown = last;
                    out++;
                }
            }
            is(onlookers + " onlookers have the last of it", shown, last);
            System.out.printf("       %.1f a second to each, %.0f a second in all, %.1f kB a second from the server%n", out / 60.0, out / 60.0 * onlookers, out / 60.0 * onlookers * (touch + 3) / 1000);
        }
    }
}
