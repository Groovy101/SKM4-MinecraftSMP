package dev.skm4.intro.client;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class IntroConfig {
    public static final ModConfigSpec SPEC;
    private static final ModConfigSpec.BooleanValue PLAY, CLICK, LOGIN, LOOK, BLUR;

    static {
        var b = new ModConfigSpec.Builder();
        PLAY = b.comment("Play the introduction the first time you join a server or make a world. /intro plays it at any time.")
                .translation("skm4intro.configuration.play").define("play", true);
        CLICK = b.comment("Show \"Click to play\" when you come back to the server. Off: you are in the game as soon as the world is there.")
                .translation("skm4intro.configuration.clickToPlay").define("clickToPlay", true);
        LOGIN = b.comment("Type your password on the card with the flower. Off: with /login and /register in the chat, as the server says there.")
                .translation("skm4intro.configuration.loginScreen").define("loginScreen", true);
        LOOK = b.comment("Film colours and glow. Turned off by itself while a shader pack is on, because those bring their own.")
                .translation("skm4intro.configuration.look").define("look", true);
        BLUR = b.comment("Soft background in close pictures. Part of the film colours; switch it off on a slow computer.")
                .translation("skm4intro.configuration.blur").define("blur", true);
        SPEC = b.build();
    }

    private IntroConfig() {}

    private static boolean on(ModConfigSpec.BooleanValue v) { return !SPEC.isLoaded() || v.get(); }

    static boolean play() { return on(PLAY); }
    static boolean click() { return on(CLICK); }
    static boolean login() { return on(LOGIN); }
    static boolean look() { return on(LOOK); }
    static boolean blur() { return on(BLUR); }
}
