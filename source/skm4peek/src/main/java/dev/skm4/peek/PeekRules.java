package dev.skm4.peek;

import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.List;

/** Server rules, in config/skm4peek-common.toml. */
public final class PeekRules {
    private static final ModConfigSpec.Builder B = new ModConfigSpec.Builder();

    public static final ModConfigSpec.IntValue PANEL_RANGE = B
            .comment("How close somebody must be to see the panel itself, in blocks. Further away they only see a small icon.")
            .defineInRange("panelRange", 16, 4, 48);
    public static final ModConfigSpec.BooleanValue SHOW_ITEMS = B
            .comment("Show the items in the panel. If this is off, others see the empty panel and the hand moving over it.")
            .define("showItems", true);
    public static final ModConfigSpec.BooleanValue SHOW_MOVES = B
            .comment("Show items flying between a player and the chest or machine they are using.")
            .define("showMoves", true);
    public static final ModConfigSpec.BooleanValue HIDE_REMOTE = B
            .comment("When an operator opens a container without touching a block, creature or item (for example with /invsee), show only that they are busy.")
            .define("hideContainersOpenedByCommand", true);
    public static final ModConfigSpec.ConfigValue<List<? extends String>> HIDDEN_MENUS = B
            .comment("More menus of which others only learn that the player is busy, by id: \"somemod:safe\" or \"somemod:*\". Money, passwords, administration, gifts and",
                    "card games are hidden already; an entry with a ! in front, such as \"!supplementaries:present\", shows one of those after all.")
            .defineListAllowEmpty("hiddenMenus", List.of(), () -> "", o -> o instanceof String);
    public static final ModConfigSpec.BooleanValue HIDE_ENDER = B
            .comment("Ender chests are private: show that somebody uses one, but not what is in it.")
            .define("hideEnderChests", true);

    public static final ModConfigSpec.BooleanValue CHAT_BOXES = B
            .comment("Show what somebody writes in the chat in a box over their head as well.")
            .define("chatBoxes", true);
    public static final ModConfigSpec.IntValue BOX_RANGE = B
            .comment("How far away the box over somebody's head can be read, in blocks.")
            .defineInRange("boxRange", 32, 4, 64);

    public static final ModConfigSpec SPEC = B.build();

    /** In the code and not in the file, so that later additions reach servers which have the file already. */
    private static final List<String> ALWAYS_HIDDEN = List.of(
            "lightmanscurrency:atm*", "lightmanscurrency:wallet*", "lightmanscurrency:coin_chest", "lightmanscurrency:transaction_register",
            "lightmanscurrency:trader_storage", "lightmanscurrency:trader_interface", "lightmanscurrency:trader_recovery", "lightmanscurrency:tax_collector",
            "lightmanscurrency:team_management", "lightmanscurrency:notifications", "charta:*", "jackpot:card_table", "jackpot:blackjack_menu",
            "jackpot:card_deck_config_menu", "easy_npc:*", "easy_npc_config_ui:*", "waystones:admin_selection", "refurbished_furniture:post_box",
            "refurbished_furniture:computer", "supplementaries:safe", "supplementaries:present", "supplementaries:trapped_present");

    private PeekRules() {}

    static boolean hidden(String menu) {
        for (String rule : HIDDEN_MENUS.get()) {
            if (rule.startsWith("!") ? fits(rule.substring(1), menu) : fits(rule, menu)) return !rule.startsWith("!");
        }
        for (String rule : ALWAYS_HIDDEN) if (fits(rule, menu)) return true;
        return false;
    }

    private static boolean fits(String rule, String menu) {
        return rule.endsWith("*") ? menu.startsWith(rule.substring(0, rule.length() - 1)) : menu.equals(rule);
    }
}
