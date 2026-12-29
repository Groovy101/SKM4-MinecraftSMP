package dev.skm4.tv.client;

import net.neoforged.neoforge.common.ModConfigSpec;

/** What a player can turn down on a slow computer: config/skm4tv-client.toml. */
final class Settings {
    private Settings() {}
    static final ModConfigSpec SPEC;
    static final ModConfigSpec.IntValue FPS;
    static final ModConfigSpec.BooleanValue SOUND, PICTURES, VIDEO;

    static {
        var b = new ModConfigSpec.Builder();
        FPS = b.comment("Most pictures per second of the trailer. 0: only a still card instead of the film.").defineInRange("trailerPicturesPerSecond", 15, 0, 15);
        SOUND = b.comment("The sound of the trailer. Its loudness follows the slider \"Jukebox/Note Blocks\".").define("trailerSound", true);
        PICTURES = b.comment("Load the preview pictures of YouTube and Twitch. false: the TV shows a plain card and nothing is loaded from the internet.").define("previewPictures", true);
        VIDEO = b.comment("YouTube and Twitch play on the TV itself. Needs the mod MCEF, which loads its browser (about 124 MB) once, when you press PLAY ON THE TV. false: still pictures only, no browser.").define("videoPlayer", true);
        SPEC = b.build();
    }
}
