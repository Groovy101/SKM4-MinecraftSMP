package dev.skm4.peek.client;

import dev.skm4.peek.Board;
import dev.skm4.peek.Board.Tile;
import dev.skm4.peek.Kind;
import dev.skm4.peek.PanelLayout;
import dev.skm4.peek.PanelLayout.Op;
import dev.skm4.peek.Words;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Lays a {@link Board} out as a panel, the same for everybody whatever their own window looks like: a head with the title, the things on it, and below them in
 * large letters the one pointed at, because that is what one wants to read from a few steps away.
 */
final class BoardSheet {
    /** What this needs of the game: so tools/BoardPreview.java can paint it without one. */
    interface Reader {
        String read(Words words);

        int width(String text);

        /** Of somebody who has just left: any word for a stranger. */
        String name(UUID player);

        String item(Item item);

        String kind(Kind kind);

        ItemStack icon(Kind kind);
    }

    static final int WIDTH = 176;
    /** The menu number of every sheet; containers count from 0. */
    static final int MENU = -1;
    private static final int SIDE = 6, INNER = WIDTH - 2 * SIDE, TOP = 22, GAP = 2, CELL = 26, STEP = 27, ROWS = 5, ITEM_ROWS = 4, LOOK = 3, NICHE_W = 56, NICHE_H = 104, FOOT = 32;
    private static final float LEAST = 0.8F;
    private static final int DARK = 0xE8181C24, EDGE = 0xFF3B4350, HOLE = 0xFF0F1218, WHITE = 0xFFFFFFFF, LIGHT = 0xFFFFFFA0, GREY = 0xFFB4BECA, FAINT = 0xFFA0A0A0;
    private static final ResourceLocation BUTTON = sprite("button"), LIT = sprite("button_highlighted"), OFF = sprite("button_disabled"), SLIDER = sprite("slider"),
            HANDLE = sprite("slider_handle"), HANDLE_LIT = sprite("slider_handle_highlighted");

    final PanelLayout out = new PanelLayout();
    /** Where the hand goes; -1 if nothing is pointed at. */
    float handX = -1, handY = -1;
    /** The first row of buttons on show, for the next sheet of the same window. */
    int first;

    private final Board board;
    private final Reader reader;
    private final int colour;

    private static ResourceLocation sprite(String name) {
        return ResourceLocation.withDefaultNamespace("widget/" + name);
    }

    /** first: the first row on show until now, -1 for a new window. */
    BoardSheet(Board board, Reader reader, int first) {
        this.board = board;
        this.reader = reader;
        this.first = first;
        colour = 0xFF000000 | board.kind().colour;
        out.menu = MENU;
        out.width = WIDTH;
        List<Integer> items = new ArrayList<>(), others = new ArrayList<>();
        for (int i = 0; i < board.tiles().size(); i++) (board.tiles().get(i).type() == Tile.ITEM ? items : others).add(i);
        boolean dressing = board.kind() == Kind.WARDROBE;
        int left = SIDE, high = 20, y = TOP, bottom = TOP;
        if (dressing) {
            left += NICHE_W + 4;
            high = 16; // six slots beside the figure
            bottom = TOP + NICHE_H;
        }
        // The sheet lies under everything, but how high it is shows only at the end
        out.ops.add(null);
        y = items(items, y, others.isEmpty() ? ITEM_ROWS : ITEM_ROWS - 1);
        y = buttons(others, left, y, WIDTH - SIDE - left, high, items.isEmpty() ? dressing ? ROWS + 1 : ROWS : 1);
        bottom = Math.max(bottom, y);
        if (dressing) niche();
        out.height = bottom + 2 + FOOT;
        foot(bottom + 2);
        head();
        frame();
    }

    // ---- the parts -----------------------------------------------------------------------------------------------

    private void head() {
        out.drawn.add(new PanelLayout.Drawn(reader.icon(board.kind()), (short) 3, (short) 1));
        String title = board.title() == null ? "" : reader.read(board.title());
        if (title.isBlank()) title = reader.kind(board.kind());
        text(title, 23, 5, WIDTH - 23 - SIDE, 1.25F, WHITE, 0);
        fill(1, 18, WIDTH - 2, 1, colour);
    }

    private void frame() {
        out.ops.set(0, fillOp(0, 0, WIDTH, out.height, DARK));
        fill(0, 0, WIDTH, 1, EDGE);
        fill(0, out.height - 1, WIDTH, 1, EDGE);
        fill(0, 1, 1, out.height - 2, EDGE);
        fill(WIDTH - 1, 1, 1, out.height - 2, EDGE);
    }

    /** The first of so many rows, moved only as far as it must be to have the one pointed at on show, and if there is one its neighbour. */
    private static int window(int first, int at, int rows, int most) {
        if (rows <= most) return 0;
        if (at >= 0) {
            int room = most > 2 ? 1 : 0;
            if (first < 0) first = at - most / 2;
            first = Math.clamp(first, at - most + 1 + room, Math.max(at - most + 1 + room, at - room));
        }
        return Math.clamp(first, 0, rows - most);
    }

    private int items(List<Integer> tiles, int y, int most) {
        if (tiles.isEmpty()) return y;
        int columns = Board.COLUMNS, rows = (tiles.size() + columns - 1) / columns, at = tiles.indexOf(board.at());
        int from = window(-1, at < 0 ? -1 : at / columns, rows, most), shown = Math.min(rows, most), x0 = (WIDTH - columns * STEP + STEP - CELL) / 2;
        for (int n = from * columns; n < Math.min(tiles.size(), (from + shown) * columns); n++) {
            int i = tiles.get(n), x = x0 + n % columns * STEP, cy = y + (n / columns - from) * STEP;
            boolean on = i == board.at();
            fill(x, cy, CELL, CELL, on ? colour : EDGE);
            fill(x + 1, cy + 1, CELL - 2, CELL - 2, on ? mix(HOLE, colour) : HOLE);
            Tile t = board.tiles().get(i);
            out.drawn.add(new PanelLayout.Drawn(new ItemStack(t.item(), t.count()), (short) (x + 5), (short) (cy + 5)));
            if (on) hand(x + CELL - 9, cy + CELL - 10); // in the corner, where it hides little
        }
        return y + shown * STEP + 1;
    }

    private int buttons(List<Integer> tiles, int left, int y, int width, int high, int most) {
        if (tiles.isEmpty()) return y;
        // A head takes a whole row
        List<int[]> rows = new ArrayList<>();
        int columns = out.drawn.isEmpty() ? Math.min(2, board.columns()) : 1, atRow = -1;
        for (int i : tiles) {
            boolean alone = columns == 1 || board.tiles().get(i).type() == Tile.HEAD;
            int[] row = rows.isEmpty() ? null : rows.getLast();
            if (alone || row == null || row[1] >= 0 || row[2] == 1) rows.add(row = new int[]{i, -1, alone ? 1 : 0});
            else row[1] = i;
            if (i == board.at()) atRow = rows.size() - 1;
        }
        first = window(first, atRow, rows.size(), most);
        int shown = Math.min(rows.size(), most);
        for (int n = first; n < first + shown; n++) {
            int[] row = rows.get(n);
            int w = row[2] == 1 ? width : (width - GAP) / 2;
            button(row[0], left, y, w, high);
            if (row[1] >= 0) button(row[1], left + w + GAP, y, w, high);
            y += high + GAP;
        }
        // Where the rest of the list is
        if (rows.size() > most) {
            int whole = shown * (high + GAP) - GAP, bar = Math.max(8, whole * most / rows.size()), at = y - GAP - whole + (whole - bar) * first / (rows.size() - most);
            fill(WIDTH - 4, y - GAP - whole, 2, whole, HOLE);
            fill(WIDTH - 4, at, 2, bar, GREY);
        }
        return y;
    }

    private void button(int i, int x, int y, int w, int h) {
        Tile t = board.tiles().get(i);
        boolean on = i == board.at();
        float aim = x + w - 10; // beside the word, not on it
        sprite(t.type() == Tile.SLIDER ? SLIDER : t.type() == Tile.BLANK ? OFF : on ? LIT : BUTTON, x, y, w, h);
        if (t.type() == Tile.SLIDER) {
            float at = x + (w - 8) * t.fill() / 255F;
            sprite(on ? HANDLE_LIT : HANDLE, at, y, 8, h);
            aim = at + 4;
        }
        if (on) {
            fill(x - 1, y - 1, w + 2, 1, colour);
            fill(x - 1, y + h, w + 2, 1, colour);
            fill(x - 1, y, 1, h, colour);
            fill(x + w, y, 1, h, colour);
            hand(aim, y + h * 0.6F);
        }
        int ty = y + (h - 8) / 2;
        if (t.type() == Tile.HEAD) {
            out.heads.add(new PanelLayout.Head(t.who(), (short) (x + 2), (short) (y + (h - 16) / 2), (short) 16));
            text(says(t), x + 24, ty, w - 28, 1, on ? LIGHT : WHITE, -1);
        } else if (t.type() == Tile.BLANK) for (int k = 0; k < 3; k++) fill(x + w / 2 - 5 + k * 4, y + h / 2 - 1, 2, 2, FAINT);
        else text(says(t), x + 4, ty, w - 8, 1, on ? LIGHT : WHITE, 0);
    }

    /** The figure of the wardrobe: the skin that is being tried on, or else the player as they are. */
    private void niche() {
        fill(SIDE, TOP, NICHE_W, NICHE_H, EDGE);
        out.ops.add(new Op(Op.FILL, 0, q(SIDE + 1), q(TOP + 1), q(NICHE_W - 2), q(NICHE_H - 2), 0, 0, 1, 1, HOLE, mix(HOLE, colour)));
        int x = SIDE + (NICHE_W - Board.LOOK_W * LOOK) / 2, y = TOP + (NICHE_H - Board.LOOK_H * LOOK) / 2;
        if (board.look() != null) out.look = new PanelLayout.Look(board.look(), (short) x, (short) y, (short) LOOK);
        else out.doll = new PanelLayout.Doll((short) SIDE, (short) TOP, (short) NICHE_W, (short) NICHE_H, (short) 46);
    }

    /** What is pointed at, as large as it fits: goods with their price on the right, everything else in the middle, and long things in two lines. */
    private void foot(int y) {
        Tile t = board.pointed();
        fill(1, y, WIDTH - 2, FOOT - 1, HOLE);
        fill(1, y, WIDTH - 2, 1, EDGE);
        if (t == null || t.type() == Tile.BLANK) return;
        String name = name(t), value = value(t), both = t.type() == Tile.ITEM ? name + "  " + value : says(t);
        if (value.isEmpty() || reader.width(both) * 1.5F > INNER) {
            text(name, SIDE, value.isEmpty() ? y + 8 : y + 3, INNER, value.isEmpty() ? 2 : 1.5F, WHITE, 0);
            text(value, SIDE, y + 17, INNER, 1.5F, colour, 0);
        } else if (t.type() == Tile.ITEM) {
            float scale = Math.min(2, INNER / (float) reader.width(both));
            text(name, SIDE, y + 16 - 4 * scale, INNER, scale, WHITE, -1);
            text(value, SIDE, y + 16 - 4 * scale, INNER, scale, colour, 1);
        } else text(both, SIDE, y + 8, INNER, 2, WHITE, 0);
    }

    // ---- small things ----------------------------------------------------------------------------------------------

    /** As the game writes it on its own buttons: "Render Distance: 14". */
    private String says(Tile t) {
        String value = value(t);
        return value.isEmpty() || t.type() == Tile.ITEM ? name(t) : name(t) + ": " + value;
    }

    private String name(Tile t) {
        String label = switch (t.type()) {
            case Tile.HEAD -> reader.name(t.who());
            case Tile.ITEM -> t.label() == null ? reader.item(t.item()) : reader.read(t.label());
            default -> t.label() == null ? "" : reader.read(t.label());
        };
        return label.isEmpty() ? "..." : label;
    }

    private String value(Tile t) {
        if (t.type() == Tile.SWITCH) return reader.read(new Words(t.fill() > 0 ? "options.on" : "options.off", List.of()));
        return t.value() == null || t.type() == Tile.HEAD ? "" : reader.read(t.value());
    }

    /** At most this large and this wide, a little smaller if it has to be; what still does not fit ends in dots. side: -1 from the left, 0 in the middle, 1 from the right. */
    private void text(String s, float x, float y, int room, float most, int colour, int side) {
        if (s.isEmpty()) return;
        // The game ends some of its words in dots already
        if (s.endsWith("...") && reader.width(s) * LEAST > room) s = s.substring(0, s.length() - 3);
        float scale = Math.clamp(room / (float) Math.max(1, reader.width(s)), LEAST, most);
        if (reader.width(s) * scale > room + 0.01F) {
            while (!s.isEmpty() && reader.width(s + "...") * scale > room) s = s.substring(0, s.length() - 1);
            s = s.stripTrailing() + "...";
        }
        float w = reader.width(s) * scale;
        // Larger letters grow from the line of the small ones
        out.texts.add(new PanelLayout.Text(s, side < 0 ? x : side == 0 ? x + (room - w) / 2 : x + room - w, y + 4 * most - 4 * scale, scale, colour, true));
    }

    private void hand(float x, float y) {
        handX = x;
        handY = y;
    }

    private void sprite(ResourceLocation id, float x, float y, float w, float h) {
        int n = out.textures.indexOf(id);
        if (n < 0) {
            n = out.textures.size();
            out.textures.add(id);
        }
        out.ops.add(new Op(Op.SPRITE, n, q(x), q(y), q(w), q(h), 0, 0, 1, 1, -1, 0));
    }

    private void fill(float x, float y, float w, float h, int argb) {
        out.ops.add(fillOp(x, y, w, h, argb));
    }

    private static Op fillOp(float x, float y, float w, float h, int argb) {
        return new Op(Op.FILL, 0, q(x), q(y), q(w), q(h), 0, 0, 1, 1, argb, argb);
    }

    private static short q(float v) {
        return (short) Math.round(v * PanelLayout.Q);
    }

    /** A dark colour with a third of a bright one. */
    private static int mix(int dark, int bright) {
        int c = 0xFF000000;
        for (int s = 0; s < 24; s += 8) c |= ((dark >> s & 255) * 2 + (bright >> s & 255)) / 3 << s;
        return c;
    }
}
