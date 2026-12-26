package dev.skm4.menu.stage;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/** Puts the school together: the block lists of the mod, the looks of the blocks from the game, and the lettering on the walls. */
public final class School {
    public interface Files { InputStream open(String name) throws IOException; }

    private School() {}

    /** Slow (about a second). Call it on a background thread. */
    public static Stage.Baked bake(Kind.Source kinds, Files files) throws IOException {
        Stage.Baked out = new Stage.Baked();
        Kind white = kinds.of("minecraft:white_concrete");
        float[] uv = {0, 0};
        if (white.faces.length > 0) for (int i = 0; i < 4; i++) { uv[0] += white.faces[0].uv()[i * 2] / 4; uv[1] += white.faces[0].uv()[i * 2 + 1] / 4; }
        out.yardLight = new Baker(Blocks.read(files.open("yard")), kinds, Stage.SUN, Stage.SUN_COLOUR);
        // piece 2 is the land behind the school, also seen from the windows of the hall;
        // piece 0 disappears while the camera is in the tower: the main building, whose rooms are where the hall is
        out.yard = out.yardLight.bake(3, (x, y, z) -> z < -22 ? 2 : x < 9 ? 0 : 1, white.faces.length == 0 ? null : yardSigns(uv));
        out.hallLight = new Baker(Blocks.read(files.open("hall")), kinds, Stage.HALL_SUN, Stage.SUN_COLOUR);
        out.hallLight.ring = true;
        out.hall = out.hallLight.bake(1, (x, y, z) -> 0, white.faces.length == 0 ? null : hallSigns(uv));
        out.props = new Props(kinds);
        return out;
    }

    private static final int GOLD = 0xf2b01e, DARK_GOLD = 0xa9680f, RED = 0x9e2430, DARK_RED = 0x5d1119, CREAM = 0xfff3d6, SHADE = 0xb59f74, TEAL = 0x15777f, DARK = 0x2a1a12;

    /** Text in raised pixel letters. x is the middle, y the top edge. */
    private static Baker.Decal text(int piece, String s, double x, double y, double z, double px, int colour, int edge, float[] uv) { return new Baker.Decal(piece, x - Letters.width(s) * px / 2, y, z, px, Letters.boxes(s, 0, 0, 1, colour, edge), uv); }

    /** A board with a frame and text on it. */
    private static void board(List<Baker.Decal> l, int piece, String s, double x, double y, double z, double px, int back, int frame, int ink, float[] uv) {
        int w = Letters.width(s) + 8, h = 15;
        l.add(new Baker.Decal(piece, x - w * px / 2, y, z, px, new float[] {0, 0, w, h, .8f, frame, dark(frame), 1, 1, w - 2, h - 2, 1.1f, back, dark(back)}, uv));
        l.add(new Baker.Decal(piece, x - Letters.width(s) * px / 2, y - 4 * px, z, px, Letters.boxes(s, 0, 0, 1.6f, ink, dark(ink)), uv));
    }

    private static int dark(int c) { return (c >> 16 & 255) * 6 / 10 << 16 | (c >> 8 & 255) * 6 / 10 << 8 | (c & 255) * 6 / 10; }

    private static List<Baker.Decal> yardSigns(float[] uv) {
        List<Baker.Decal> l = new ArrayList<>();
        l.add(text(1, "SK MONAZ", 13, 8.35, 0, .118, RED, DARK_RED, uv));
        l.add(text(1, "SEASON 4", 13, 6.95, 0, .07, TEAL, dark(TEAL), uv));
        board(l, 0, "KANTIN", 5, 4.86, 1, .06, RED, CREAM, CREAM, uv);
        board(l, 1, "WORKSHOP", 26, 5.6, 0, .07, 0x3a2a1c, GOLD, CREAM, uv);
        return l;
    }

    private static List<Baker.Decal> hallSigns(float[] uv) {
        List<Baker.Decal> l = new ArrayList<>();
        board(l, 0, "TAHUN 4", -12.8, 8.75, -14, .042, TEAL, CREAM, CREAM, uv);
        board(l, 0, "DILARANG BERLARI", -9.45, 8.2, -14, .034, RED, CREAM, CREAM, uv);
        board(l, 0, "PERPUSTAKAAN", 5.4, 8.9, -14, .045, 0x3a2a1c, GOLD, CREAM, uv);
        return l;
    }
}
