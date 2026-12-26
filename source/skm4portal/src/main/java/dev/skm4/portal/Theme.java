package dev.skm4.portal;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** The kinds of scene. Which one plays follows from where the player arrives. */
public enum Theme {
    /** Spat out of the portal, looks fine, is on fire. */
    NETHER("minecraft:nether_portal"),
    /** Falls out of a tear in the sky, because there is no portal at the arrival place in the End. */
    END(null),
    /** Floats out asleep. */
    ELYTHIA("antarchy:elythia_portal"),
    /** Walks out upside down. */
    THORAXIS("antarchy:thoraxis_portal"),
    /** Gets stuck like a cork. */
    CAVARYN("antarchy:cavaryn_portal"),
    /** Washed out of a copper door by a current. */
    DEEP(null),
    /** Any portal nobody has heard of: tries the ground with one foot first. */
    OTHER("minecraft:nether_portal"),
    /** The same without a portal block at the arrival place. */
    DROP(null);

    static final ResourceKey<Level> DEEP_BLUE = ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath("kattersstructures", "deep_blue"));

    /** The block whose picture is stretched when a test plays the scene where there is no portal. */
    private final String block;

    Theme(String block) { this.block = block; }

    /** Falls from above and needs height, but no portal. */
    public boolean falls() { return this == END || this == DROP; }

    Block block() {
        if (block == null) return Blocks.AIR;
        return BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(block)).orElse(Blocks.NETHER_PORTAL);
    }

    /** portal: the block they came out of, or null if there is none at the arrival place. */
    static Theme of(ResourceKey<Level> to, Block portal) {
        if (to == Level.END) return END;
        if (portal == null) return DROP;
        return switch (BuiltInRegistries.BLOCK.getKey(portal).toString()) {
            case "antarchy:elythia_portal" -> ELYTHIA;
            case "antarchy:thoraxis_portal" -> THORAXIS;
            case "antarchy:cavaryn_portal" -> CAVARYN;
            default -> to == Level.NETHER ? NETHER : OTHER;
        };
    }
}
