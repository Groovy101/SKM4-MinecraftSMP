package dev.skm4.menu.stage;

/** How one block state looks: its faces and what it does to light. */
public final class Kind {
    /** One face. p: four corners, uv: their places in the block texture. cull: side that a neighbour can hide (0-5 = west east down up north south), or 6. */
    public record Face(float[] p, float[] uv, float nx, float ny, float nz, int cull, int tint, boolean glow, boolean clear) {}

    public interface Source { Kind of(String state); }

    public static final Kind AIR = new Kind("minecraft:air", new Face[0], false, 0, 0, new float[] {.6f, .6f, .6f});

    public final String state;
    public final Face[] faces;
    /** Hides the faces of its neighbours. */
    public final boolean solid;
    /** Share of light that the block stops. */
    public final float stops;
    public final int light;
    public final float[] colour;
    /** 1 = leaves, 2 = small plants. Both move in the wind. */
    public final int plant;

    public Kind(String state, Face[] faces, boolean solid, float stops, int light, float[] colour) {
        this.state = state;
        this.faces = faces;
        this.solid = solid;
        this.stops = stops;
        this.light = light;
        this.colour = colour;
        String id = id(state);
        plant = id.contains("leaves") ? 1 : id.matches(".*(short_grass|dandelion|poppy|cornflower|daisy|dead_bush).*") ? 2 : 0;
    }

    public static String id(String state) { int i = state.indexOf('['); return i < 0 ? state : state.substring(0, i); }

    /** Colours of grass and leaves at the school. Fixed, because the game picks them by biome and a menu has none. */
    public static int tint(String state) {
        String id = id(state);
        return id.contains("palm_leaves") ? 0x9ccc4c : id.contains("leaves") || id.contains("vine") ? 0x8cbf4a : id.contains("grass") || id.contains("fern") ? 0x9cc45a : 0xffffff;
    }

    public static float stops(String state, boolean solid) {
        String id = id(state);
        return solid ? 1 : id.contains("stairs") || id.contains("slab") || id.contains("roof") ? .7f : id.contains("leaves") ? .45f : id.contains("glass") ? .1f : 0;
    }
}
