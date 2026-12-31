package dev.skm4.peek;

import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * A window that is not a container, told in a few words instead of drawn: its title, up to 24 things on it, and which one is pointed at. Only what somebody
 * describes on purpose gets in here, so a new window stays private until then. Whoever looks on draws it themselves, see BoardSheet.
 *
 * @param at   the thing pointed at, -1 for none
 * @param look somebody trying on a skin: its front, 16 x 32 pixels in RGB565, 0 for nothing there; else null
 */
public record Board(Kind kind, Words title, int columns, List<Tile> tiles, int at, byte[] look) {
    public static final int MOST = 24, COLUMNS = 6, LOOK_W = 16, LOOK_H = 32, LOOK_BYTES = LOOK_W * LOOK_H * 2;

    public Board {
        columns = Math.clamp(columns, 1, COLUMNS);
        tiles = List.copyOf(tiles.size() > MOST ? tiles.subList(0, MOST) : tiles);
        if (at < 0 || at >= tiles.size()) at = -1;
        if (look != null && look.length != LOOK_BYTES) look = null;
    }

    /**
     * One thing on it. SLIDER: fill is how far, SWITCH: fill is 0 or 255, HEAD: who is a player on the server, BLANK: something is there, and that is all
     * others learn.
     */
    public record Tile(byte type, Words label, Words value, Item item, int count, UUID who, int fill) {
        public static final byte BUTTON = 0, SLIDER = 1, SWITCH = 2, ITEM = 3, HEAD = 4, BLANK = 5;
        public static final Tile NOTHING = new Tile(BLANK, null, null, Items.AIR, 1, null, 0);

        public Tile {
            if (type < 0 || type > BLANK || (type == ITEM && (item == null || item == Items.AIR)) || (type == HEAD && who == null)) type = BLANK;
            if (type == BLANK) label = value = null;
            if (type != ITEM) item = Items.AIR;
            if (type != HEAD) who = null;
            count = type == ITEM ? Math.clamp(count, 1, 99) : 1;
            fill = type == SLIDER ? Math.clamp(fill, 0, 255) : type == SWITCH && fill > 0 ? 255 : 0;
        }

        public static Tile button(Words label, Words value) {
            return new Tile(label == null ? BLANK : BUTTON, label, value, null, 1, null, 0);
        }

        public static Tile slider(Words label, Words value, double at) {
            return new Tile(label == null ? BLANK : SLIDER, label, value, null, 1, null, (int) Math.round(at * 255));
        }

        public static Tile toggle(Words label, boolean on) {
            return new Tile(label == null ? BLANK : SWITCH, label, null, null, 1, null, on ? 255 : 0);
        }

        /** The same thing with something else set. */
        Tile with(int fill, Words value) {
            return new Tile(type, label, value, item, count, who, fill);
        }

        private void write(RegistryFriendlyByteBuf buf) {
            buf.writeByte(type | (label != null ? 8 : 0) | (value != null ? 16 : 0));
            if (label != null) Words.write(buf, label);
            if (value != null) Words.write(buf, value);
            if (type == ITEM) {
                buf.writeVarInt(BuiltInRegistries.ITEM.getId(item));
                buf.writeByte(count);
            } else if (type == HEAD) UUIDUtil.STREAM_CODEC.encode(buf, who);
            else if (type == SLIDER || type == SWITCH) buf.writeByte(fill);
        }

        private static Tile read(RegistryFriendlyByteBuf buf) {
            int b = buf.readByte(), type = b & 7;
            Words label = (b & 8) != 0 ? Words.read(buf) : null, value = (b & 16) != 0 ? Words.read(buf) : null;
            Item item = type == ITEM ? BuiltInRegistries.ITEM.byId(buf.readVarInt()) : Items.AIR;
            int count = type == ITEM ? buf.readByte() : 1;
            UUID who = type == HEAD ? UUIDUtil.STREAM_CODEC.decode(buf) : null;
            return new Tile((byte) type, label, value, item, count, who, type == SLIDER || type == SWITCH ? buf.readUnsignedByte() : 0);
        }
    }

    public Tile pointed() {
        return at < 0 ? null : tiles.get(at);
    }

    /** The mouse has moved to another thing, or changes the one it is on. Nothing happens if there is no such thing any more. */
    public Board touched(int at, int fill, Words value) {
        if (at < 0) return this.at < 0 ? this : new Board(kind, title, columns, tiles, -1, look);
        if (at >= tiles.size()) return this;
        Tile was = tiles.get(at), now = was.with(fill, value);
        if (now.equals(was)) return at == this.at ? this : new Board(kind, title, columns, tiles, at, look);
        List<Tile> all = new ArrayList<>(tiles);
        all.set(at, now);
        return new Board(kind, title, columns, all, at, look);
    }

    /** Whether {@link #touched} makes this one of the board before: then a few bytes tell the difference. */
    public boolean touches(Board before) {
        if (kind != before.kind || columns != before.columns || tiles.size() != before.tiles.size() || !Objects.equals(title, before.title) || !java.util.Arrays.equals(look, before.look)) return false;
        for (int i = 0; i < tiles.size(); i++) {
            Tile now = tiles.get(i), was = before.tiles.get(i);
            if (i == at ? !was.with(now.fill, now.value).equals(now) : !was.equals(now)) return false;
        }
        return true;
    }

    /** The same board as far as anybody can see. */
    public boolean same(Board other) {
        return other != null && at == other.at && touches(other) && tiles.equals(other.tiles);
    }

    void write(RegistryFriendlyByteBuf buf) {
        buf.writeByte(kind.ordinal());
        Words.write(buf, title);
        buf.writeByte(columns);
        buf.writeByte(at);
        buf.writeByte(tiles.size());
        for (Tile tile : tiles) tile.write(buf);
        buf.writeBoolean(look != null);
        if (look != null) buf.writeBytes(look);
    }

    static Board read(RegistryFriendlyByteBuf buf) {
        Kind kind = Kind.of(buf.readByte());
        Words title = Words.read(buf);
        int columns = buf.readByte(), at = buf.readByte(), n = Net.limit(buf.readByte(), MOST);
        List<Tile> tiles = new ArrayList<>(n);
        for (int i = 0; i < n; i++) tiles.add(Tile.read(buf));
        byte[] look = null;
        if (buf.readBoolean()) buf.readBytes(look = new byte[LOOK_BYTES]);
        return new Board(kind, title, columns, tiles, at, look);
    }

    // ---- the look ----

    /** One pixel of a look as the screen wants it, 0 for nothing there. */
    public static int pixel(byte[] look, int i) {
        int c = (look[i * 2] & 255) << 8 | look[i * 2 + 1] & 255;
        if (c == 0) return 0;
        int r = c >> 11 & 31, g = c >> 5 & 63, b = c & 31;
        return 0xFF000000 | (r << 3 | r >> 2) << 16 | (g << 2 | g >> 4) << 8 | (b << 3 | b >> 2);
    }

    // ---- as another mod tells it ----

    private static final List<String> TYPES = List.of("button", "slider", "switch", "item", "head", "blank");

    /**
     * From SKM4 Core: title, columns, at, look, and tiles with type, label, value, item, count, who, fill. A word is {key, args}. Checked like everything else, so
     * that a slip over there cannot let a name out.
     */
    public static Board of(CompoundTag tag, Kind kind, Predicate<String> known) {
        List<Tile> tiles = new ArrayList<>();
        ListTag list = tag.getList("tiles", Tag.TAG_COMPOUND);
        for (int i = 0; i < Math.min(MOST, list.size()); i++) {
            CompoundTag t = list.getCompound(i);
            ResourceLocation item = ResourceLocation.tryParse(t.getString("item"));
            tiles.add(new Tile((byte) TYPES.indexOf(t.getString("type")), words(t, "label", known), words(t, "value", known), item == null ? Items.AIR : BuiltInRegistries.ITEM.get(item),
                    t.contains("count") ? t.getInt("count") : 1, t.hasUUID("who") ? t.getUUID("who") : null, t.getInt("fill")));
        }
        return new Board(kind, words(tag, "title", known), tag.getInt("columns"), tiles, tag.contains("at") ? tag.getInt("at") : -1, tag.contains("look") ? tag.getByteArray("look") : null);
    }

    private static Words words(CompoundTag in, String name, Predicate<String> known) {
        if (!in.contains(name, Tag.TAG_COMPOUND)) return null;
        CompoundTag tag = in.getCompound(name);
        String key = tag.getString("key");
        if (!Words.isKey(key) || !known.test(key)) return null;
        List<String> args = new ArrayList<>();
        ListTag list = tag.getList("args", Tag.TAG_STRING);
        for (int i = 0; i < Math.min(Words.MAX_ARGS, list.size()); i++) {
            String arg = list.getString(i);
            args.add(Words.isNumber(arg) || (Words.isKey(arg) && known.test(arg)) ? arg : "");
        }
        return new Words(key, args);
    }
}
