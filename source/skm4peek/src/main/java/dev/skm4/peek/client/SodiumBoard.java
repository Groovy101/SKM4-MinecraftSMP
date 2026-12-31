package dev.skm4.peek.client;

import dev.skm4.peek.Board;
import dev.skm4.peek.Board.Tile;
import dev.skm4.peek.Kind;
import dev.skm4.peek.Words;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * Sodium's video settings, where most people move their render distance. Its rows are no buttons of the game, but each knows its option, and all of that is
 * public. Asked by name, because Sodium comes packed inside another jar; see {@link Compat} for what happens when it changes.
 */
final class SodiumBoard {
    static final String SCREEN = "net.caffeinemc.mods.sodium.client.gui.VideoSettingsScreen";
    private static final String GUI = "net.caffeinemc.mods.sodium.client.gui.", OPTION = "net.caffeinemc.mods.sodium.client.config.structure.";
    private static final Words TITLE = new Words("options.videoTitle", List.of());

    private final Class<?> list, whole, number, choice;
    private final Method rows, hovered, option, name, value, range, words, least, most, called;

    SodiumBoard() throws ReflectiveOperationException {
        list = Class.forName(GUI + "options.control.AbstractOptionList");
        rows = list.getMethod("getControls");
        hovered = Class.forName(GUI + "widgets.AbstractWidget").getMethod("isHovered");
        option = Class.forName(GUI + "options.control.ControlElement").getMethod("getOption");
        name = Class.forName(OPTION + "Option").getMethod("getName");
        whole = Class.forName(OPTION + "StatefulOption");
        value = whole.getMethod("getValidatedValue");
        number = Class.forName(OPTION + "IntegerOption");
        range = number.getMethod("getSteppedValidator");
        words = number.getMethod("formatValue", int.class);
        Class<?> steps = Class.forName("net.caffeinemc.mods.sodium.api.config.option.SteppedValidator");
        least = steps.getMethod("min");
        most = steps.getMethod("max");
        choice = Class.forName(OPTION + "EnumOption");
        called = choice.getMethod("getElementName", Enum.class);
    }

    Board read(Screen screen, Kind kind) throws ReflectiveOperationException {
        List<WidgetBoard.Seen> all = new ArrayList<>();
        for (GuiEventListener child : screen.children()) {
            if (!list.isInstance(child)) continue;
            ScreenRectangle view = child.getRectangle();
            for (Object row : (List<?>) rows.invoke(child)) {
                ScreenRectangle place = ((GuiEventListener) row).getRectangle();
                int middle = place.top() + place.height() / 2;
                if (middle > view.top() && middle < view.bottom()) all.add(new WidgetBoard.Seen(tile(option.invoke(row)), place, (boolean) hovered.invoke(row) || ((GuiEventListener) row).isFocused()));
            }
        }
        return WidgetBoard.board(kind, TITLE, all);
    }

    @SuppressWarnings("unchecked")
    private Tile tile(Object o) throws ReflectiveOperationException {
        Words label = Words.of((Component) name.invoke(o), I18n::exists);
        Object now = whole.isInstance(o) ? value.invoke(o) : null;
        if (now instanceof Boolean on) return Tile.toggle(label, on);
        if (number.isInstance(o)) {
            Object r = range.invoke(o);
            int from = (int) least.invoke(r), to = (int) most.invoke(r);
            return Tile.slider(label, Words.of((Component) words.invoke(o, now), I18n::exists), ((int) now - from) / (double) Math.max(1, to - from));
        }
        return Tile.button(label, choice.isInstance(o) ? Words.of((Component) called.invoke(o, now), I18n::exists) : null);
    }
}
