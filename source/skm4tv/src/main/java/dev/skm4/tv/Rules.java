package dev.skm4.tv;

import net.neoforged.neoforge.common.ModConfigSpec;

/** What the server allows. Only the file of the server counts: config/skm4tv-common.toml. */
final class Rules {
    private Rules() {}
    static final ModConfigSpec SPEC;
    static final ModConfigSpec.BooleanValue LINKS;

    static {
        var b = new ModConfigSpec.Builder();
        LINKS = b.comment("false: only operators may put a YouTube or Twitch link on a TV. Links that are already there stay.").define("linksForEverybody", true);
        SPEC = b.build();
    }
}
