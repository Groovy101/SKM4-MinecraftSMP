package dev.skm4.peek.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.skm4.peek.Kind;
import dev.skm4.peek.SKM4Peek;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Which screen means which activity. The list is screens.json in this mod; a class there also stands for everything that extends it. */
public final class Screens {
    /** panel: others may see the screen itself. board: it is no container, but somebody can tell what is on it. */
    public record What(Kind kind, boolean panel, boolean board) {
        static final What NOTHING = new What(Kind.NONE, false), PRIVATE = new What(Kind.BLOCKED, false);

        What(Kind kind, boolean panel) {
            this(kind, panel, false);
        }
    }

    private static final Map<String, What> EXACT = new HashMap<>(), PACKAGES = new HashMap<>();
    private static final Map<Class<?>, What> CACHE = new HashMap<>();

    private Screens() {}

    static void load() {
        try (var in = Screens.class.getResourceAsStream("/skm4peek_screens.json")) {
            JsonObject all = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (String key : all.keySet()) {
                if (key.startsWith("_")) continue;
                What what;
                if (key.equals("NOTHING")) what = What.NOTHING;
                else if (key.equals("PRIVATE")) what = What.PRIVATE;
                else {
                    boolean icon = key.endsWith(" icon only"), board = key.endsWith(" board");
                    what = new What(Kind.valueOf(key.split(" ")[0]), !icon && !board, board);
                }
                for (var name : all.getAsJsonArray(key)) {
                    String s = name.getAsString();
                    if (s.endsWith("*")) PACKAGES.put(s.substring(0, s.length() - 1), what);
                    else EXACT.put(s, what);
                }
            }
        } catch (Exception e) {
            SKM4Peek.LOG.error("Could not read the screen list", e);
        }
    }

    static void forget() {
        CACHE.clear();
    }

    static What of(Screen screen) {
        if (screen == null) return What.NOTHING;
        // FTB's screens are all the same wrapper class; the real one is inside.
        Object real = Compat.unwrap(screen);
        What what = CACHE.get(real.getClass());
        if (what == null) CACHE.put(real.getClass(), what = find(screen, real));
        return what;
    }

    private static What find(Screen screen, Object real) {
        String own = real.getClass().getName();
        for (String hidden : PeekSettings.PRIVATE_SCREENS.get()) if (!hidden.isBlank() && own.startsWith(hidden)) return What.PRIVATE;
        // Private or not is decided first, over all parents and prefixes; then the rule that fits most closely.
        What best = null;
        int length = 0;
        for (var rule : PACKAGES.entrySet()) {
            if (!own.startsWith(rule.getKey())) continue;
            if (rule.getValue() == What.PRIVATE) return What.PRIVATE;
            if (rule.getKey().length() > length) {
                best = rule.getValue();
                length = rule.getKey().length();
            }
        }
        What named = null;
        for (Class<?> c = real.getClass(); c != null && c != Screen.class && c != AbstractContainerScreen.class && c != Object.class; c = c.getSuperclass()) {
            What rule = EXACT.get(c.getName());
            if (rule == What.PRIVATE) return What.PRIVATE;
            // A rule for the class itself beats its package, and its package beats what it was derived from.
            if (rule != null && named == null && (c == real.getClass() || best == null)) named = rule;
        }
        if (named != null) return named;
        if (best != null) return best;
        Module module = real.getClass().getModule();
        What all = module.isNamed() ? EXACT.get("@" + module.getName()) : null;
        if (all != null) return all;
        boolean box = screen instanceof AbstractContainerScreen;
        if (screen instanceof DeathScreen) return What.NOTHING;
        if (screen instanceof ChatScreen) return new What(Kind.CHAT, false);
        String s = own.substring(own.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        if (any(s, "wallet", "atmscreen", "bank", "password", "login", "admin", "mail", "invsee")) return What.PRIVATE;
        if (box) {
            if (any(s, "chest", "barrel", "backpack", "crate", "storage", "drawer", "cabinet", "fridge", "bag", "shelf", "basket", "cooler")) return new What(Kind.STORAGE, true);
            if (any(s, "craft", "workbench")) return new What(Kind.CRAFTING, true);
            if (any(s, "furnace", "oven", "stove", "cook", "smoker", "grill", "pot", "pan", "keg", "ferment")) return new What(Kind.COOKING, true);
            if (any(s, "trade", "trader", "shop", "merchant", "market")) return new What(Kind.TRADING, true);
            return new What(Kind.MACHINE, true);
        }
        if (any(s, "map")) return new What(Kind.MAP, false);
        if (any(s, "quest")) return new What(Kind.QUESTS, false);
        if (any(s, "book", "guide", "manual")) return new What(Kind.READING, false);
        if (any(s, "config", "option", "setting")) return new What(Kind.MENU, false);
        return new What(Kind.OTHER, false);
    }

    private static boolean any(String s, String... parts) {
        for (String part : parts) if (s.contains(part)) return true;
        return false;
    }
}
