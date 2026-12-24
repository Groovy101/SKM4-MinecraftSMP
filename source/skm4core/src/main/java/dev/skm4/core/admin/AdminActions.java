package dev.skm4.core.admin;

import java.util.HashMap;
import java.util.Map;

/**
 * Every button of the /admin window: the operator level it needs and the mod it drives. The server checks both before it acts;
 * the window only uses this to grey out buttons. Levels are the same as the commands behind them.
 */
public final class AdminActions {
    private AdminActions() {}

    public record Spec(int level, String mod) {}

    public static final Map<String, Spec> ALL = new HashMap<>();

    private static void add(int level, String mod, String... names) {
        for (String n : names) ALL.put(n, new Spec(level, mod));
    }

    static {
        add(2, "", "goto", "spawn", "guard_place", "guard_remove", "guard_reload",
                "news_send", "news_reset", "news_resetall", "news_status", "news_reload", "news_edit", "news_save", "news_publish", "news_deliver", "event_start", "event_stop", "legend_give", "winners",
                "jail", "release", "jail_set", "jail_list");
        add(3, "", "kick", "ban", "unban");
        add(2, "ftbessentials", "invsee", "near", "mute", "unmute", "heal", "feed", "extinguish", "fly");
        add(2, "ftbranks", "rank_add", "rank_remove");
        add(3, "mixauth", "whitelist");
        add(2, "inventorybackups", "ender", "ib_open");
        add(2, "gravestone", "death_restore", "death_copy", "death_goto");
        add(2, "grieflogger", "gl_inspect");
        add(3, "griefloggerrollbackaddon", "gl_rollback", "gl_undo");
        add(3, "ftbbackups2", "backup_now");
    }

    public static final String[] MODS = {"ftbessentials", "ftbranks", "mixauth", "inventorybackups", "gravestone", "grieflogger",
            "griefloggerrollbackaddon", "ftbbackups2"};
}
