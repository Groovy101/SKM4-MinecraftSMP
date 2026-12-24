package dev.skm4.fair;

import java.util.ArrayList;
import java.util.List;

/** What a player's game says about itself. Only names and fingerprints of game files, never a folder path or anything else on the computer. */
public final class Findings {
    /** A mod jar, resource pack, shader pack or Java agent. */
    public static final class Item {
        /** "mod", "pack", "shader" or "agent". */
        public String kind = "";
        public String name = "";
        /** Mod ids, or the title of a pack. */
        public String info = "";
        /** {@link Hashes}; empty when the file could not be read. */
        public List<String> hashes = new ArrayList<>();
        /** Loaded from somewhere other than the usual folder. */
        public boolean outside;
        /** Changed on disk while the game was running. */
        public boolean changed;
        /** Has mixins in the classes that decide which block faces are drawn. */
        public boolean drawsBlocks;
        /** Has mixins in the class that lets the game skip caves behind solid rock. Cheat clients switch that off. */
        public boolean showsCaves;
        /** Names a row of ores and draws in the world, see OreScan. */
        public boolean findsOres;
    }

    /** Mods, packs and so on that are in use. */
    public List<Item> items = new ArrayList<>();
    /** What the game really draws, see LookProbe. */
    public Look look = new Look();
    /** Settings of approved mods that turn them into x-ray, in words. */
    public List<String> settings = new ArrayList<>();

    public static final class Look {
        /** Parts of the check that could not run. No finding then means nothing. */
        public List<String> failed = new ArrayList<>();
        /** Ground blocks that can be seen through, or that no longer hide what is behind them, by id. */
        public List<String> open = new ArrayList<>();
        /** Ores that are drawn although rock is all around them, or rock that is not drawn next to air: what x-ray mods do. */
        public List<String> drawn = new ArrayList<>();
        /** The game no longer skips what lies behind solid rock. */
        public boolean hollow;
        /** Pieces of solid, walled in ground in which something was drawn, see MeshProbe. */
        public int sealed;
        /** Ores that a pack made visible from inside rock, for a free camera or spectator mode, and nothing else. */
        public List<String> bare = new ArrayList<>();
        /** The same, but the ores are real 3D models; mostly packs that just look nice. */
        public List<String> thick = new ArrayList<>();
        /** Particles, sounds or lights that a pack ties to ores. */
        public List<String> marks = new ArrayList<>();
        /** Names of the packs these come from. */
        public List<String> openFrom = new ArrayList<>();
        public List<String> drawnFrom = new ArrayList<>();
        public List<String> oresFrom = new ArrayList<>();
        public List<String> marksFrom = new ArrayList<>();
        /** What a quick look can see change. Not sent. */
        public transient String mark = "";
    }
}
