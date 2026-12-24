package dev.skm4.core.client;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.NeoForge;

/** Player settings: config/skm4core-client.toml. Also a button in the pause menu, and Mods, SKM4 Core, Config. */
public final class ClientConfig {
    private static final ModConfigSpec.BooleanValue SCHOOL_MINIMAP, JOIN_INTRO;
    static final ModConfigSpec SPEC;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        SCHOOL_MINIMAP = b.comment("Draw the minimap in the school notice board frame. Off: the minimap's own plain frame.",
                        "It replaces the Default frame in Xaero's settings. The coloured frames there always stay as they are.")
                .translation("skm4core.configuration.schoolMinimap")
                .define("schoolMinimap", true);
        JOIN_INTRO = b.comment("After joining the server, the camera drops from the sky to you first (a few seconds).")
                .translation("skm4core.configuration.joinIntro")
                .define("joinIntro", true);
        SPEC = b.build();
    }

    private ClientConfig() {}

    /** The school frame, as long as the settings are read and the player has not switched it off. */
    public static boolean schoolMinimap() {
        return SPEC.isLoaded() && SCHOOL_MINIMAP.get();
    }

    /** The entrance from the sky after joining, unless switched off. */
    public static boolean joinIntro() {
        return !SPEC.isLoaded() || JOIN_INTRO.get();
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener(ClientConfig::pauseButton);
    }

    /** Sits under the Keyboard guide button. The change shows as soon as the menu closes. */
    private static void pauseButton(ScreenEvent.Init.Post event) {
        if (!(event.getScreen() instanceof PauseScreen p) || !p.showsPauseMenu()) return;
        event.addListener(Button.builder(minimapLabel(), b -> {
            SCHOOL_MINIMAP.set(!SCHOOL_MINIMAP.get());
            SPEC.save();
            b.setMessage(minimapLabel());
        }).bounds(p.width - 96, 30, 90, 20).tooltip(Tooltip.create(Component.translatable("skm4core.configuration.schoolMinimap.tooltip"))).build());
    }

    private static Component minimapLabel() {
        return Component.translatable(schoolMinimap() ? "screen.skm4core.minimap.school" : "screen.skm4core.minimap.plain");
    }
}
