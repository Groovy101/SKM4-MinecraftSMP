package dev.skm4.menu.stage;

import org.joml.Matrix4f;

/** Blocks that move: the two leaves of the school door and the wheels of the clock. */
public final class Props {
    private static final String DOOR = "chipped:windowed_oak_door[facing=north,half=%s,hinge=%s,open=false,powered=false]";
    public static final String BIG = "create:large_cogwheel[axis=z,waterlogged=false]", SMALL = "create:cogwheel[axis=z,waterlogged=false]";
    private final Kind[][] door = new Kind[2][2];
    private final Kind big, small;

    public Props(Kind.Source k) {
        for (int i = 0; i < 2; i++) for (int j = 0; j < 2; j++) door[i][j] = k.of(DOOR.formatted(j == 0 ? "lower" : "upper", i == 0 ? "left" : "right"));
        big = k.of(BIG);
        small = k.of(SMALL);
    }

    /** All states that tools/set-export.js has to add for the test bench. */
    public static java.util.List<String> states() {
        java.util.List<String> l = new java.util.ArrayList<>(java.util.List.of(BIG, SMALL));
        for (String a : new String[] {"lower", "upper"}) for (String b : new String[] {"left", "right"}) l.add(DOOR.formatted(a, b));
        return l;
    }

    private static final Matrix4f T = new Matrix4f();

    /** A leaf is three blocks high: the door of the game with its window part twice. m: hinge corner at the floor, x along the closed leaf. */
    void door(Stream s, Matrix4f m, int leaf) {
        for (int y = 0; y < 3; y++) {
            m.translate(0, y, 0, T);
            draw(s, T, door[leaf][y == 0 ? 0 : 1], y);
        }
    }

    private void draw(Stream s, Matrix4f at, Kind k, int y) { for (Kind.Face f : k.faces) s.face(at, f, 0); }

    void wheel(Stream s, Matrix4f m, boolean large) {
        m.translate(-.5f, -.5f, -.5f);
        for (Kind.Face f : (large ? big : small).faces) s.face(m, f, 0);
    }
}
