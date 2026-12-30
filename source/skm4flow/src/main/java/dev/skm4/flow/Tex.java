package dev.skm4.flow;

/** The surfaces of the special entrances: the block and particle pictures of the game itself, in whatever resource pack is on. One pixel is always a sixteenth of a block. */
enum Tex {
    /** Nearly white with a little grain: takes any colour. What a box wears that asks for nothing else. */
    PLAIN(""),
    /** The block that lies under the scene. */
    HERE(""),
    DIRT("dirt"), COARSE_DIRT("coarse_dirt"), GRASS_SIDE("grass_block_side"), SAND("sand"), RED_SAND("red_sand"), GRAVEL("gravel"), CLAY("clay"), MUD("packed_mud"),
    STONE("stone"), COBBLE("cobblestone"), ANDESITE("polished_andesite"), SMOOTH_STONE("smooth_stone"), DEEPSLATE("deepslate"), SANDSTONE("sandstone_top"),
    NETHERRACK("netherrack"), NETHER_BRICKS("nether_bricks"), MAGMA("magma", 3, 0.12F), BLACKSTONE("blackstone"), OBSIDIAN("obsidian"), BASALT("basalt_side"),
    OAK("oak_planks"), SPRUCE("spruce_planks"), DARK_OAK("dark_oak_planks"), BIRCH("birch_planks"), STRIPPED("stripped_oak_log"), JUNGLE_LOG("jungle_log"), BAMBOO("bamboo_block"),
    BARREL("barrel_side"), BARREL_TOP("barrel_top"), BOOKSHELF("bookshelf"), HAY("hay_block_side"),
    IRON("iron_block"), GOLD("gold_block"), RAW_GOLD("raw_gold_block"), COPPER("copper_block"), NETHERITE("netherite_block"), ANVIL("anvil"), EMERALD("emerald_block"), QUARTZ("quartz_block_side"),
    /** These four are white or grey and made to be coloured. LEAVES has holes. */
    WOOL("white_wool"), CONCRETE("white_concrete"), POWDER("white_concrete_powder"), LEAVES("jungle_leaves"),
    TERRACOTTA("terracotta"), SNOW("snow"), ICE("ice"), GLASS("glass"), CHAIN("chain"), BARS("iron_bars"),
    GLOWSTONE("glowstone"), SEA_LANTERN("sea_lantern", 5, 0.2F), SHROOMLIGHT("shroomlight"), LAMP("redstone_lamp_on"),
    /** They move by themselves. WATER and PORTAL are grey and have to be coloured, FIRE has holes. */
    LAVA("lava_still", 8, 0.2F), WATER("water_still", 8, 0.25F), FIRE("fire_0", 8, 0.5F), PORTAL("nether_portal", 8, 0.4F),

    // Single pictures, for Parts.sprite and Parts.card. The number is how many there are of it, one after the other from the first to the last moment.
    /** Thick smoke that rises; white, to be coloured. */
    SMOKE("big_smoke_", 12),
    /** A small cloud that gets less: the game counts them backwards, here 0 is the full one. White. */
    PUFF("generic_", 8),
    BOOM("explosion_", 16), SPARK("spark_", 8), SPLASH("splash_", 4), SWEEP("sweep_", 8), GUST("gust_", 12), GLITTER("glitter_", 8), POP("bubble_pop_", 5),
    BUBBLE("bubble", 0), FLAME("flame", 0), EMBER("lava", 0), GLINT("glint", 0), CRIT("critical_hit", 0), HEART("heart", 0), NOTE("note", 0),
    MILK_BUCKET("item/milk_bucket", 0), BUCKET("item/bucket", 0), GUNPOWDER("item/gunpowder", 0), SUGAR("item/sugar", 0), PAPER("item/paper", 0), INGOT("item/gold_ingot", 0), GEM("item/emerald", 0);

    final String name;
    final int frames;
    /** Frames in a tick. */
    final float speed;
    /** One whole picture, not a surface that goes on and on. */
    final boolean card;
    /** Its first place on the sheet. */
    final int cell;

    private static final class Count { static int next = Sheet.FIRST; }

    Tex(String name) { this(name, 1, 0); }

    Tex(String name, int frames, float speed) {
        this.name = name.isEmpty() ? "" : "block/" + name;
        this.frames = frames;
        this.speed = speed;
        card = false;
        cell = Count.next;
        Count.next += frames;
    }

    /** many: 0 for a picture without a number. */
    Tex(String name, int many) {
        this.name = (name.indexOf('/') < 0 ? "particle/" : "") + name;
        frames = Math.max(1, many);
        speed = 0;
        card = true;
        cell = Count.next;
        Count.next += frames;
    }

    /** Its place on the sheet in this moment. */
    int now(float t) { return this == HERE ? Sheet.here : speed == 0 ? cell : cell + Math.floorMod((int) (t * speed), frames); }

    /** The one of a series for a life from 0 to 1. */
    int at(float life) { return cell + Math.min(frames - 1, (int) (Flow.clamp(life) * frames)); }

    /** The file of a frame. */
    String file(int frame) { return card && (name.endsWith("_")) ? name + (this == PUFF ? frames - 1 - frame : frame) : name; }
}
