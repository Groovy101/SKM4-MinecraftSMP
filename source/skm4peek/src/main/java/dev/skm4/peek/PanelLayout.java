package dev.skm4.peek;

import io.netty.handler.codec.DecoderException;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * How a container screen looks, as a short list of what it draws instead of a picture: which textures go where, and where the slots are.
 * Everybody has the same mods, so everybody has the textures. Every count and number is capped while reading: this comes from other players' games.
 */
public final class PanelLayout {
    public static final int MAX_OPS = 192, MAX_SLOTS = 1024, MAX_TEXTURES = 48, MAX_LABELS = 4, MAX_LABEL = 80, MAX_SIZE = 640, MAX_DRAWN = 64;
    /** Positions are in quarter pixels. */
    public static final float Q = 4F;
    /** How far anything may stick out of the panel, in pixels: Curios and the like hang whole columns of slots beside it. */
    public static final int MARGIN = 90;

    /** One thing drawn in the background. */
    public record Op(byte type, int texture, short x, short y, short w, short h, float u0, float v0, float u1, float v1, int colour, int colour2) {
        public static final byte TEXTURE = 0, SPRITE = 1, SPRITE_PART = 2, BLOCK_SPRITE = 3, FILL = 4;
    }

    /** key: a word of the language file, never free text. So nobody can write over other heads, and everybody reads it in their own language. */
    public record Label(String key, short x, short y, int colour, boolean shadow) {}

    /** An item the screen draws outside any slot. */
    public record Drawn(ItemStack item, short x, short y) {}

    /** Where the little player figure stands, as in the survival inventory. */
    public record Doll(short x, short y, short w, short h, short scale) {}

    public int menu;
    public int width, height;
    public final List<ResourceLocation> textures = new ArrayList<>();
    public final List<Op> ops = new ArrayList<>();
    /** x, y of each slot of the menu, in order; a hidden slot has HIDDEN as its x. */
    public short[] slots = new short[0];
    public static final short HIDDEN = Short.MIN_VALUE;
    public final List<Label> labels = new ArrayList<>();
    public final List<Drawn> drawn = new ArrayList<>();
    public Doll doll;
    /** Only for the creative inventory, whose slots exist on the player's own computer alone. */
    public ItemStack[] own;

    // ---- only for a board, which is laid out on the reader's own computer: none of this goes over the network ----

    /** Ready to draw, in the reader's language. */
    public record Text(String text, float x, float y, float scale, int colour, boolean shadow) {}

    /** The face of a player. */
    public record Head(UUID who, short x, short y, short size) {}

    /** The front of a skin as {@link Board#look()} has it, each pixel so many large. */
    public record Look(byte[] pixels, short x, short y, short size) {}

    public final List<Text> texts = new ArrayList<>();
    public final List<Head> heads = new ArrayList<>();
    public Look look;

    public int slotCount() {
        return slots.length / 2;
    }

    public boolean shown(int slot) {
        return slot >= 0 && slot * 2 < slots.length && slots[slot * 2] != HIDDEN;
    }

    /** Whether the next layout shows a slot that this one does not. */
    public boolean hides(PanelLayout next) {
        for (int i = 0; i < next.slotCount(); i++) if (next.shown(i) && !shown(i)) return true;
        return false;
    }

    /** Whether this is the same panel with only its background changed, such as a flame or a progress arrow. */
    public boolean moves(PanelLayout before) {
        return own == null && before.own == null && menu == before.menu && width == before.width && height == before.height && drawn.size() == before.drawn.size()
                && java.util.Arrays.equals(slots, before.slots) && labels.equals(before.labels);
    }

    /** In pixels. */
    private boolean inside(float x, float y) {
        return x >= -MARGIN - 1 && y >= -MARGIN - 1 && x <= width + MARGIN + 1 && y <= height + MARGIN + 1;
    }

    private boolean inside(Op op) {
        return inside(op.x / Q, op.y / Q) && inside((op.x + op.w) / Q, (op.y + op.h) / Q);
    }

    public static boolean writable(ResourceLocation texture) {
        return shorten(texture).length() <= 200;
    }

    public void write(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(menu);
        buf.writeVarInt(width);
        buf.writeVarInt(height);
        buf.writeVarInt(textures.size());
        for (ResourceLocation texture : textures) buf.writeUtf(shorten(texture), 200);
        buf.writeVarInt(ops.size());
        for (Op op : ops) {
            buf.writeByte(op.type);
            if (op.type != Op.FILL) buf.writeByte(op.texture);
            buf.writeShort(op.x);
            buf.writeShort(op.y);
            buf.writeShort(op.w);
            buf.writeShort(op.h);
            if (op.type == Op.TEXTURE || op.type == Op.SPRITE_PART) {
                uv(buf, op.u0);
                uv(buf, op.v0);
                uv(buf, op.u1);
                uv(buf, op.v1);
            }
            if (op.type == Op.FILL) {
                buf.writeInt(op.colour);
                buf.writeInt(op.colour2);
            } else {
                buf.writeBoolean(op.colour != -1);
                if (op.colour != -1) buf.writeInt(op.colour);
            }
        }
        writeSlots(buf);
        buf.writeByte(labels.size());
        for (Label label : labels) {
            buf.writeUtf(label.key, MAX_LABEL);
            buf.writeShort(label.x);
            buf.writeShort(label.y);
            buf.writeInt(label.colour);
            buf.writeBoolean(label.shadow);
        }
        buf.writeBoolean(doll != null);
        if (doll != null) {
            buf.writeShort(doll.x);
            buf.writeShort(doll.y);
            buf.writeShort(doll.w);
            buf.writeShort(doll.h);
            buf.writeShort(doll.scale);
        }
        buf.writeByte(drawn.size());
        for (Drawn d : drawn) {
            ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, d.item);
            buf.writeShort(d.x);
            buf.writeShort(d.y);
        }
        buf.writeBoolean(own != null);
        if (own != null) for (int i = 0; i < slotCount(); i++) ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, i < own.length ? own[i] : ItemStack.EMPTY);
    }

    /** Slots mostly come in rows 18 pixels apart: a run is one number instead of one entry per slot. */
    private void writeSlots(RegistryFriendlyByteBuf buf) {
        int n = slotCount();
        buf.writeVarInt(n);
        for (int i = 0; i < n; ) {
            int x = slots[i * 2], y = slots[i * 2 + 1], run = 1;
            while (i + run < n && run < 255 && slots[(i + run) * 2 + 1] == y && (x == HIDDEN ? slots[(i + run) * 2] == HIDDEN : slots[(i + run) * 2] == x + 18 * run)) run++;
            buf.writeByte(run);
            buf.writeShort(x);
            buf.writeShort(y);
            i += run;
        }
    }

    public static PanelLayout read(RegistryFriendlyByteBuf buf) {
        PanelLayout out = new PanelLayout();
        out.menu = buf.readVarInt();
        out.width = count(buf, MAX_SIZE);
        out.height = count(buf, MAX_SIZE);
        if (out.width < 8 || out.height < 8) throw new DecoderException("panel too small");
        int n = count(buf, MAX_TEXTURES);
        for (int i = 0; i < n; i++) {
            ResourceLocation id = ResourceLocation.tryParse(lengthen(buf.readUtf(200)));
            if (id == null) throw new DecoderException("bad texture name");
            out.textures.add(id);
        }
        float area = 0;
        n = count(buf, MAX_OPS);
        for (int i = 0; i < n; i++) {
            byte type = buf.readByte();
            if (type < 0 || type > Op.FILL) throw new DecoderException("bad drawing step");
            int texture = type == Op.FILL ? 0 : buf.readUnsignedByte();
            if (type != Op.FILL && texture >= out.textures.size()) throw new DecoderException("bad texture index");
            short x = buf.readShort(), y = buf.readShort(), w = buf.readShort(), h = buf.readShort();
            float u0 = 0, v0 = 0, u1 = 1, v1 = 1;
            if (type == Op.TEXTURE || type == Op.SPRITE_PART) {
                u0 = uv(buf);
                v0 = uv(buf);
                u1 = uv(buf);
                v1 = uv(buf);
            }
            int colour, colour2 = 0;
            if (type == Op.FILL) {
                colour = buf.readInt();
                colour2 = buf.readInt();
            } else colour = buf.readBoolean() ? buf.readInt() : -1;
            Op op = new Op(type, texture, x, y, w, h, u0, v0, u1, v1, colour, colour2);
            // Nobody gets to paint a square the size of a village, or the same one hundreds of times
            area += Math.abs(op.w / Q * op.h / Q);
            if (out.inside(op) && area < 10F * (out.width + 2 * MARGIN) * (out.height + 2 * MARGIN)) out.ops.add(op);
        }
        n = count(buf, MAX_SLOTS);
        out.slots = new short[n * 2];
        for (int i = 0; i < n; ) {
            int run = buf.readUnsignedByte();
            short x = buf.readShort(), y = buf.readShort();
            if (run == 0 || i + run > n) throw new DecoderException("bad slot run");
            for (int k = 0; k < run; k++, i++) {
                boolean shown = x != HIDDEN && out.inside(x + 18 * k, y);
                out.slots[i * 2] = shown ? (short) (x + 18 * k) : HIDDEN;
                out.slots[i * 2 + 1] = shown ? y : 0;
            }
        }
        n = buf.readByte();
        if (n < 0 || n > MAX_LABELS) throw new DecoderException("too many labels");
        for (int i = 0; i < n; i++) {
            Label label = new Label(buf.readUtf(MAX_LABEL), buf.readShort(), buf.readShort(), buf.readInt(), buf.readBoolean());
            if (out.inside(label.x, label.y) && label.key.matches("[\\w.:/-]+")) out.labels.add(label);
        }
        if (buf.readBoolean()) {
            Doll doll = new Doll(buf.readShort(), buf.readShort(), buf.readShort(), buf.readShort(), buf.readShort());
            if (doll.w > 0 && doll.h > 0 && doll.scale > 0 && doll.scale <= 120 && out.inside(doll.x, doll.y) && out.inside(doll.x + doll.w, doll.y + doll.h)) out.doll = doll;
        }
        n = buf.readByte();
        if (n < 0 || n > MAX_DRAWN) throw new DecoderException("too many items");
        for (int i = 0; i < n; i++) {
            Drawn d = new Drawn(ItemStack.OPTIONAL_STREAM_CODEC.decode(buf), buf.readShort(), buf.readShort());
            if (out.inside(d.x, d.y)) out.drawn.add(d);
        }
        if (buf.readBoolean()) {
            out.own = new ItemStack[out.slotCount()];
            for (int i = 0; i < out.own.length; i++) out.own[i] = ItemStack.OPTIONAL_STREAM_CODEC.decode(buf);
        }
        return out;
    }

    private static int count(RegistryFriendlyByteBuf buf, int max) {
        int n = buf.readVarInt();
        if (n < 0 || n > max) throw new DecoderException("number out of range: " + n);
        return n;
    }

    /** 1/32768 of the texture, so that 0, 1 and every pixel of a 256 texture are exact. */
    private static void uv(RegistryFriendlyByteBuf buf, float v) {
        buf.writeShort(Math.round(Math.clamp(v, 0F, 1F) * 32768F));
    }

    private static float uv(RegistryFriendlyByteBuf buf) {
        return Math.min(1F, buf.readUnsignedShort() / 32768F);
    }

    private static String shorten(ResourceLocation id) {
        String path = id.getPath();
        String s = path.startsWith("textures/gui/") && path.endsWith(".png") ? "*" + path.substring(13, path.length() - 4) : path;
        return id.getNamespace().equals("minecraft") ? s : id.getNamespace() + ":" + s;
    }

    private static String lengthen(String s) {
        int colon = s.indexOf(':');
        String space = colon < 0 ? "minecraft" : s.substring(0, colon), path = s.substring(colon + 1);
        return space + ":" + (path.startsWith("*") ? "textures/gui/" + path.substring(1) + ".png" : path);
    }
}
