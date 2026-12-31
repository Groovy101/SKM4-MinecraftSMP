package dev.skm4.peek.client;

import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.List;

/** Each player's own settings: Mods list, SKM4 Peek, Config; or config/skm4peek-client.toml. */
public final class PeekSettings {
    public enum Share { NOTHING, ACTIVITY, EVERYTHING }

    private static final ModConfigSpec.Builder B = new ModConfigSpec.Builder();

    public static final ModConfigSpec.EnumValue<Share> SHARE = B
            .comment("What others may see of you. NOTHING: not even that you are busy. ACTIVITY: an icon such as a chest or a map. EVERYTHING: also the open chest or crafting table with its items, and menus such as the settings, the wardrobe and the shops with what you point at.")
            .translation("skm4peek.configuration.share").defineEnum("share", Share.EVERYTHING);
    public static final ModConfigSpec.BooleanValue PANELS = B
            .comment("Show the holograms of what others have open.")
            .translation("skm4peek.configuration.panels").define("panels", true);
    public static final ModConfigSpec.BooleanValue MYSELF = B
            .comment("Also show your own hologram when you look at yourself from outside (F5).")
            .translation("skm4peek.configuration.myself").define("myself", true);
    public static final ModConfigSpec.BooleanValue POSES = B
            .comment("Move the arms and head of busy players.")
            .translation("skm4peek.configuration.poses").define("poses", true);
    public static final ModConfigSpec.BooleanValue FLIGHTS = B
            .comment("Show items flying between a player and the chest they are using.")
            .translation("skm4peek.configuration.flights").define("flights", true);
    public static final ModConfigSpec.BooleanValue BUBBLES = B
            .comment("Show a speech bubble over players who are typing and Zzz over players who are away.")
            .translation("skm4peek.configuration.bubbles").define("bubbles", true);
    public static final ModConfigSpec.BooleanValue TAB = B
            .comment("Show what everybody is doing in the player list (Tab).")
            .translation("skm4peek.configuration.tab").define("tab", true);
    public static final ModConfigSpec.BooleanValue CHAT = B
            .comment("Show who is typing above the chat box.")
            .translation("skm4peek.configuration.chat").define("chat", true);
    public static final ModConfigSpec.BooleanValue BOXES = B
            .comment("Show what others say in a box over their heads.")
            .translation("skm4peek.configuration.boxes").define("boxes", true);
    public static final ModConfigSpec.DoubleValue BOX_SIZE = B
            .comment("Size of the words over people's heads.")
            .translation("skm4peek.configuration.boxSize").defineInRange("boxSize", 1.0, 0.5, 2.0);
    public static final ModConfigSpec.IntValue MOST = B
            .comment("How many holograms are drawn at once; the nearest come first. Lower this on a slow computer.")
            .translation("skm4peek.configuration.most").defineInRange("most", 8, 1, 16);
    public static final ModConfigSpec.IntValue ICON_RANGE = B
            .comment("How far away the small icons are shown, in blocks.")
            .translation("skm4peek.configuration.iconRange").defineInRange("iconRange", 32, 0, 64);
    public static final ModConfigSpec.DoubleValue SIZE = B
            .comment("Size of the holograms.")
            .translation("skm4peek.configuration.size").defineInRange("size", 1.0, 0.5, 2.0);
    public static final ModConfigSpec.DoubleValue SOUNDS = B
            .comment("Volume of the quiet taps and rustles of busy players. 0 turns them off.")
            .translation("skm4peek.configuration.sounds").defineInRange("sounds", 0.5, 0.0, 1.0);
    public static final ModConfigSpec.ConfigValue<List<? extends String>> PRIVATE_SCREENS = B
            .comment("Screens of which others only see that you are busy: class names, or the start of one.")
            .translation("skm4peek.configuration.privateScreens")
            .defineListAllowEmpty("privateScreens", List.of(), () -> "", o -> o instanceof String);

    public static final ModConfigSpec SPEC = B.build();

    private PeekSettings() {}
}
