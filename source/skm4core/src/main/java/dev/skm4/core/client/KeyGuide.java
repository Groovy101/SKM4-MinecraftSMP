package dev.skm4.core.client;

import com.google.gson.Gson;
import com.mojang.blaze3d.platform.InputConstants;
import dev.skm4.core.SKM4Core;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.controls.ControlsScreen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Names, groups and tips for {@link KeyGuideScreen}, and the ways to open it: its own key, and a button on the pause,
 * Controls and Key Binds screens. Texts live in assets/skm4core/keyguide.json; an action that is missing there still shows
 * up with the name and category its mod gives it.
 */
public final class KeyGuide {
    static final KeyMapping OPEN = new KeyMapping("key.skm4core.key_guide", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, "key.categories.skm4core");

    static final class Group {
        String name = "Other", color = "9AA59F";
        /** Parts of a mod's category that put its actions in this group. */
        List<String> categories = List.of();

        int rgb() {
            return 0xFF000000 | Integer.parseInt(color, 16);
        }
    }

    static final class Action {
        String group, name, tip;
        /** Works only inside a menu, although its mod does not say so. */
        boolean menu;
    }

    static final class Data {
        Map<String, Group> groups = new LinkedHashMap<>();
        Map<String, Action> actions = new LinkedHashMap<>();
        /** Sets of actions that share a key on purpose: only one of them can be in use at a time. */
        List<List<String>> shared = List.of();
        /** Keys that are not key bindings (Esc, F3, the recipe viewer). Shown, not changeable here. */
        Map<String, List<String>> fixed = Map.of();
        /** Shown next to the board. {action name} is replaced by the player's key. */
        List<String> tips = List.of();
        /** The keys to learn first. */
        List<String> first = List.of();
    }

    private static final Group NO_GROUP = new Group();
    static Data data = new Data();

    private KeyGuide() {}

    static void register(IEventBus modBus) {
        modBus.addListener((RegisterKeyMappingsEvent e) -> e.register(OPEN));
        NeoForge.EVENT_BUS.addListener(KeyGuide::onTick);
        NeoForge.EVENT_BUS.addListener(KeyGuide::afterInit);
        try (InputStream in = KeyGuide.class.getResourceAsStream("/assets/skm4core/keyguide.json")) {
            if (in == null) throw new IOException("keyguide.json missing");
            data = new Gson().fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), Data.class);
        } catch (IOException | RuntimeException e) {
            SKM4Core.LOG.warn("[SKM4] Key guide texts not loaded", e);
        }
    }

    private static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        while (OPEN.consumeClick()) if (mc.screen == null) mc.setScreen(new KeyGuideScreen(null));
    }

    private static void afterInit(ScreenEvent.Init.Post event) {
        Screen s = event.getScreen();
        boolean pause = s instanceof PauseScreen p && p.showsPauseMenu();
        if (!pause && !(s instanceof ControlsScreen) && !(s instanceof KeyBindsScreen)) return;
        event.addListener(Button.builder(Component.translatable("screen.skm4core.keys.open"),
                b -> Minecraft.getInstance().setScreen(new KeyGuideScreen(s))).bounds(s.width - 96, 6, 90, 20).build());
    }

    // ---- lookups ------------------------------------------------------------------------------------

    static KeyMapping byName(String name) {
        for (KeyMapping k : Minecraft.getInstance().options.keyMappings) if (k.getName().equals(name)) return k;
        return null;
    }

    static String name(KeyMapping key) {
        Action a = data.actions.get(key.getName());
        return a != null && a.name != null ? a.name : I18n.get(key.getName());
    }

    static String tip(KeyMapping key) {
        Action a = data.actions.get(key.getName());
        return a != null && a.tip != null ? a.tip : "";
    }

    static String mod(KeyMapping key) {
        return I18n.get(key.getCategory());
    }

    /** The group from the texts file, else the first group that names the mod's category, else the last group. */
    static String groupId(KeyMapping key) {
        Action a = data.actions.get(key.getName());
        if (a != null && a.group != null && data.groups.containsKey(a.group)) return a.group;
        String category = (key.getCategory() + " " + mod(key)).toLowerCase(Locale.ROOT), last = "";
        for (Map.Entry<String, Group> g : data.groups.entrySet()) {
            for (String part : g.getValue().categories) if (category.contains(part)) return g.getKey();
            last = g.getKey();
        }
        return last;
    }

    static Group group(KeyMapping key) {
        return data.groups.getOrDefault(groupId(key), NO_GROUP);
    }

    /** True when the action only works inside a menu (a quest book shortcut, for example). */
    static boolean menuOnly(KeyMapping key) {
        Action a = data.actions.get(key.getName());
        return key.getKeyConflictContext() == KeyConflictContext.GUI || a != null && a.menu;
    }

    /** True when both actions fire from one key press and are not meant to. */
    public static boolean clash(KeyMapping a, KeyMapping b) {
        return a.getKey().equals(b.getKey()) && a.getKeyModifier() == b.getKeyModifier() && menuOnly(a) == menuOnly(b) && !shared(a.getName(), b.getName());
    }

    static List<KeyMapping> clashes(KeyMapping key) {
        List<KeyMapping> out = new ArrayList<>();
        if (key.isUnbound()) return out;
        for (KeyMapping other : Minecraft.getInstance().options.keyMappings) if (other != key && clash(key, other)) out.add(other);
        return out;
    }

    private static boolean shared(String a, String b) {
        for (List<String> set : data.shared) if (set.contains(a) && set.contains(b)) return true;
        return false;
    }
}
