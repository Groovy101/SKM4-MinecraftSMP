package dev.skm4.menu;

import dev.skm4.menu.stage.Show;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.neoforged.neoforge.client.gui.ModListScreen;

import java.util.HashMap;
import java.util.Map;

/** Where the lists and buttons of the four boards go, on the grid of 480 x 270. */
enum Boards {
    SINGLE(Show.Place.SINGLE, "SINGLEPLAYER", new int[] {28, 66, 424, 114}, new int[] {296, 45, 156, 15}, row(196, 20, 138, 9, "selectWorld.select", "selectWorld.create", "selectWorld.recreate"), row(224, 20, 138, 9, "selectWorld.edit", "selectWorld.delete", "gui.back")),
    MULTI(Show.Place.MULTI, "MULTIPLAYER", new int[] {28, 66, 424, 114}, null, row(196, 20, 138, 9, "selectServer.select", "selectServer.direct", "selectServer.add"), row(224, 20, 102, 8, "selectServer.edit", "selectServer.delete", "selectServer.refresh", "gui.back")),
    MODS(Show.Place.MODS, "MODS", new int[] {28, 66, 424, 114}, new int[] {296, 45, 156, 15}, row(200, 20, 138, 9, "fml.menu.mods.config", "fml.menu.mods.openmodsfolder", "gui.done")),
    OPTIONS(Show.Place.OPTIONS, "OPTIONS", null, null, slots());

    final Show.Place place;
    final String title;
    final int[] list, search;
    final Map<String, int[]> buttons = new HashMap<>();

    @SafeVarargs
    Boards(Show.Place place, String title, int[] list, int[] search, Map<String, int[]>... rows) {
        this.place = place; this.title = title; this.list = list; this.search = search;
        for (Map<String, int[]> r : rows) buttons.putAll(r);
    }

    private static Map<String, int[]> row(int y, int h, int w, int gap, String... keys) {
        Map<String, int[]> m = new HashMap<>();
        int x = 240 - (keys.length * w + (keys.length - 1) * gap) / 2;
        for (int i = 0; i < keys.length; i++) m.put(keys[i], new int[] {x + i * (w + gap), y, w, h});
        return m;
    }

    private static Map<String, int[]> slots() {
        String[] order = {"slider", "options.online", "options.skinCustomisation", "options.sounds", "options.video", "options.controls", "options.language",
                "options.chat", "options.resourcepack", "options.accessibility", "options.telemetry", "options.credits_and_attribution"};
        Map<String, int[]> m = new HashMap<>();
        for (int i = 0; i < order.length; i++) m.put(order[i], new int[] {52 + i % 2 * 191, 63 + i / 2 * 26, 185, 18});
        m.put("gui.done", new int[] {171, 226, 138, 20});
        return m;
    }

    /** Exact classes: screens of other mods keep their own look. */
    static Boards of(Screen s) {
        Class<?> c = s.getClass();
        return c == SelectWorldScreen.class ? SINGLE : c == JoinMultiplayerScreen.class ? MULTI : c == ModListScreen.class ? MODS : c == OptionsScreen.class ? OPTIONS : null;
    }

    int[] box(AbstractWidget w) {
        return w instanceof AbstractSelectionList<?> ? list : w instanceof EditBox ? search : w instanceof AbstractSliderButton ? buttons.get("slider") : this == OPTIONS && w instanceof LockIconButton ? new int[] {410, 63, 18, 18} : this == OPTIONS && Menu.key(w).equals("options.generic_value") ? new int[] {243, 63, 163, 18} : buttons.get(Menu.key(w));
    }
}
