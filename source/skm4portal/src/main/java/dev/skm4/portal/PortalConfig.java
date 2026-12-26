package dev.skm4.portal;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.ModConfigSpec;

/** config/skm4portal-common.toml. Only the server's file counts. It is read again as soon as it is saved. */
final class PortalConfig {
    private static final ModConfigSpec.Builder B = new ModConfigSpec.Builder();

    private static final ModConfigSpec.BooleanValue ENABLED = B
            .comment("Show players the scene the first time they come into a dimension through a portal. Who travels while this is off sees it the next time.")
            .define("enabled", true);

    private static final ModConfigSpec.BooleanValue AGAIN = B
            .comment("After the first time in a dimension: a short scene (about a second and a half) on every further journey through a portal.")
            .define("shortScenes", true);

    private static final ModConfigSpec.BooleanValue HOME = B
            .comment("The short scene also when somebody comes back to the overworld through a portal.")
            .define("shortScenesInOverworld", true);

    private static final ModConfigSpec.ConfigValue<List<? extends String>> LEAVE_OUT = B
            .comment("Dimensions without a scene, for example [\"minecraft:the_end\", \"antarchy:elythia\"]. The overworld only ever has the short one.")
            .defineListAllowEmpty("leaveOut", List.of(), () -> "minecraft:the_nether", o -> o instanceof String s && ResourceLocation.tryParse(s) != null);

    static final ModConfigSpec SPEC = B.build();

    private PortalConfig() {}

    static boolean enabled() { return ENABLED.get(); }

    static boolean again() { return AGAIN.get(); }

    static boolean home() { return HOME.get(); }

    static void again(boolean on) { AGAIN.set(on); SPEC.save(); }

    static void enabled(boolean on) { ENABLED.set(on); SPEC.save(); }

    static List<String> leftOut() { return List.copyOf(LEAVE_OUT.get()); }

    static boolean leftOut(ResourceLocation dimension) { return LEAVE_OUT.get().contains(dimension.toString()); }

    static void leaveOut(ResourceLocation dimension, boolean out) {
        List<String> l = new ArrayList<>(LEAVE_OUT.get());
        l.remove(dimension.toString());
        if (out) l.add(dimension.toString());
        LEAVE_OUT.set(l);
        SPEC.save();
    }
}
