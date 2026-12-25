package dev.skm4.intro.client;

import dev.skm4.intro.SKM4Intro;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;

/**
 * Machines of the Create mod, drawn with that mod's own models, so that they look exactly like what one builds in the game. What moves is drawn here for every picture;
 * what stands still goes into a Build with block(). Without the mod nothing of the first is drawn, and other blocks take the place of the second.
 * Places are the middle of a block. Axes: 0 east, 1 up, 2 south.
 */
@EventBusSubscriber(modid = SKM4Intro.ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class Gears {
    /** The models that belong to no block state, or of which the mod's own state shows only a part. */
    private static final String[] PARTS = {"shaft", "cogwheel", "large_cogwheel", "cogwheel_shaftless", "large_water_wheel/block", "bearing/top", "mechanical_harvester/block", "mechanical_harvester/blade",
            "belt/start", "belt/middle", "belt/end", "belt/start_bottom", "belt/middle_bottom", "belt/end_bottom", "belt_pulley", "mechanical_press/head", "mechanical_mixer/head", "mechanical_mixer/pole",
            "rope_pulley/rope", "rope_pulley/pulley_magnet", "gantry_shaft/block_middle", "white_sail", "red_sail", "linear_chassis"};
    /** So many steps does the pattern of a belt move before it looks the same again. */
    private static final int STEPS = 16;

    private Gears() {}

    public static boolean here() { return ModList.get().isLoaded("create"); }

    @SubscribeEvent
    static void register(ModelEvent.RegisterAdditional e) { if (here()) for (String s : PARTS) e.register(name(s)); }

    static ModelResourceLocation name(String part) { return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath("create", "block/" + part)); }

    /** A block of the mod, or the other one when there is no such mod. with: names and values of its properties in turn. */
    public static BlockState block(String name, BlockState otherwise, String... with) {
        var id = ResourceLocation.fromNamespaceAndPath("create", name);
        if (!BuiltInRegistries.BLOCK.containsKey(id)) return otherwise;
        BlockState s = BuiltInRegistries.BLOCK.get(id).defaultBlockState();
        for (int i = 0; i < with.length; i += 2) { Property<?> p = s.getBlock().getStateDefinition().getProperty(with[i]); if (p != null) s = set(s, p, with[i + 1]); }
        return s;
    }

    private static <T extends Comparable<T>> BlockState set(BlockState s, Property<T> p, String value) { return p.getValue(value).map(v -> s.setValue(p, v)).orElse(s); }

    // ---- what turns ----

    /** A shaft that is this many blocks long, from here towards the greater numbers. */
    public static void shaft(Swarm w, Vec3 from, int axis, int blocks, float turn) { for (int i = 0; i < blocks; i++) w.part("shaft", along(from, axis, i), axis, turn, 1); }
    /** Cogs as wide as one block, or as three. A small one next to another turns the other way; a large one next to it (one step in both directions) at half the speed. */
    public static void small(Swarm w, Vec3 at, int axis, float turn) { w.part("cogwheel", at, axis, turn, 1); }
    public static void large(Swarm w, Vec3 at, int axis, float turn) { w.part("large_cogwheel", at, axis, turn + Mth.PI / 16, 1); }
    /** Five blocks high. */
    public static void water(Swarm w, Vec3 at, int axis, float turn) { w.part("large_water_wheel/block", at, axis, turn, 1); }

    public static Vec3 along(Vec3 from, int axis, double n) { return from.add(axis == 0 ? n : 0, axis == 1 ? n : 0, axis == 2 ? n : 0); }

    // ---- what works ----

    /** The part of a press that comes down. down: 0 up, 1 in the basin two blocks below it. */
    public static void press(Swarm w, Vec3 at, float down) { w.part("mechanical_press/head", at.add(0, -(0.05 + 1.05 * down), 0), 1, 0, 1); }
    /** The whisk of a mixer, and the cogs around it. */
    public static void mixer(Swarm w, Vec3 at, float turn) {
        w.part("cogwheel_shaftless", at, 1, turn, 1);
        w.part("mechanical_mixer/pole", at.add(0, -1.2, 0), 1, 0, 1);
        w.part("mechanical_mixer/head", at.add(0, -1.2, 0), 1, turn * 2, 1);
    }

    /** One block of a harvester in the axes of the thing. It cuts towards -z, or towards +z if back. */
    public static void harvester(Swarm w, double x, double y, double z, boolean back, float turn) {
        int d = back ? -1 : 1;
        w.part("mechanical_harvester/block", x, y, z, 0, back ? Mth.PI : 0, 1, 1, 1);
        // The blades turn around a line that isn't in the middle of the block.
        float c = Mth.cos(turn), s = Mth.sin(turn), py = -0.125F, pz = 0.0625F;
        double oy = py + c * -py - s * -pz, oz = pz + s * -py + c * -pz;
        w.part("mechanical_harvester/blade", x, y + oy, z + d * oz, 1, turn, back);
    }

    /** A straight belt in the axes of the thing, towards +z. from, to: the middles of its first and last block, y and z. way: how far it has run. */
    public static void belt(Swarm w, double y0, double z0, double y1, double z1, float way) {
        double all = Math.hypot(y1 - y0, z1 - z0);
        int n = Math.max(1, (int) Math.round(all)), step = Math.floorMod((int) Math.floor(way * STEPS), STEPS);
        float up = (float) -Math.atan2(y1 - y0, z1 - z0), length = (float) (all / n);
        for (int i = 0; i <= n; i++) {
            double k = i / (double) n;
            String s = i == 0 ? "start" : i == n ? "end" : "middle";
            for (int j = 0; j < 2; j++) w.belt("belt/" + s + (j == 0 ? "" : "_bottom"), j == 0 ? step : STEPS - 1 - step, 0, Mth.lerp(k, y0, y1), Mth.lerp(k, z0, z1), up, i == 0 || i == n ? 1 : length + 0.002F);
            if (i == 0 || i == n) w.part("belt_pulley", 0, Mth.lerp(k, y0, y1), Mth.lerp(k, z0, z1), 0, way / 0.28F, false);
        }
    }

    static int steps() { return STEPS; }
}
