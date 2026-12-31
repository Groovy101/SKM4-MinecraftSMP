package dev.skm4.peek.client;

import dev.skm4.peek.Board;
import dev.skm4.peek.Board.Tile;
import dev.skm4.peek.Kind;
import dev.skm4.peek.Words;
import dev.skm4.peek.mixin.ListRows;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Tells a screen of the game itself, made of buttons and sliders, as a {@link Board}. Fields to type in are left out, as if they were not there. */
final class WidgetBoard {
    private WidgetBoard() {}

    /** One thing on the screen, before it is known which of them will fit. */
    record Seen(Tile tile, ScreenRectangle place, boolean pointed) {}

    static Board read(Screen screen, Kind kind) {
        List<Seen> all = new ArrayList<>();
        collect(screen, all);
        return board(kind, Words.of(screen.getTitle(), I18n::exists), all);
    }

    private static void collect(ContainerEventHandler in, List<Seen> out) {
        if (in instanceof AbstractSelectionList<?> list) {
            // A row that was scrolled away still believes to be where it was last drawn
            for (int i = 0; i < list.children().size(); i++) {
                int top = ((ListRows) list).skm4peek$top(i);
                if (top + 8 > list.getY() && top + 8 < list.getBottom() && list.children().get(i) instanceof ContainerEventHandler row) collect(row, out);
            }
            return;
        }
        for (GuiEventListener child : in.children()) {
            if (child instanceof AbstractWidget w && !w.visible) continue;
            if (child instanceof AbstractButton || child instanceof AbstractSliderButton) out.add(seen((AbstractWidget) child));
            else if (child instanceof ContainerEventHandler more) collect(more, out);
        }
    }

    private static Seen seen(AbstractWidget w) {
        Minecraft mc = Minecraft.getInstance();
        // Somebody pulling at a slider often leaves it with the mouse
        boolean pulled = w instanceof AbstractSliderButton && w.isFocused() && mc.mouseHandler.isLeftPressed();
        return new Seen(tile(w), w.getRectangle(), pulled || w.isHovered() || (w.isFocused() && mc.getLastInputType().isKeyboard()));
    }

    private static Tile tile(AbstractWidget w) {
        Component text = Compat.label(w);
        Words label = Words.of(text, I18n::exists), value = null;
        if (text.getContents() instanceof TranslatableContents t && t.getArgs().length > 0) {
            Object[] args = t.getArgs();
            boolean named = true;
            switch (t.getKey()) {
                case "options.generic_value" -> value = args.length > 1 && args[1] instanceof Component c ? Words.of(c, I18n::exists) : null;
                case "options.percent_value", "options.percent_add_value" -> value = args.length > 1 ? Words.number(args[1] + "%") : null;
                case "options.pixel_value" -> value = args.length > 1 ? Words.number(args[1]) : null;
                case "options.on.composed", "options.off.composed" -> {
                    return Tile.toggle(name(args[0]), t.getKey().equals("options.on.composed"));
                }
                default -> named = false;
            }
            if (named) label = name(args[0]);
        }
        if (w instanceof AbstractSliderButton slider) return Tile.slider(label, value, slider.value);
        if (w instanceof Checkbox box) return Tile.toggle(label, box.selected());
        // Some of these say "Hold" and "Toggle" instead of on and off, which tells more
        if (w instanceof CycleButton<?> c && c.getValue() instanceof Boolean on && (value == null || value.key().equals("options.on") || value.key().equals("options.off"))) return Tile.toggle(label, on);
        return Tile.button(label, value);
    }

    private static Words name(Object arg) {
        return arg instanceof Component c ? Words.of(c, I18n::exists) : null;
    }

    /** Null if there is nothing on it. In reading order, and if they are too many, those around the one pointed at. */
    static Board board(Kind kind, Words title, List<Seen> all) {
        if (all.isEmpty()) return null;
        all.sort(Comparator.comparingInt((Seen s) -> s.place.top()).thenComparingInt(s -> s.place.left()));
        int columns = 1;
        for (int i = 0; i < all.size(); ) {
            Seen first = all.get(i);
            int n = i + 1;
            while (n < all.size() && all.get(n).place.top() < first.place.top() + first.place.height() / 2) n++;
            all.subList(i, n).sort(Comparator.comparingInt(s -> s.place.left()));
            if (n - i > 1) columns = 2;
            i = n;
        }
        int at = -1;
        for (int i = 0; i < all.size(); i++) if (all.get(i).pointed) at = i;
        // In steps, so that moving the mouse by one does not make a new board of it
        int from = all.size() <= Board.MOST ? 0 : Math.clamp(Math.max(0, at) / 8 * 8 - 8, 0, (all.size() - Board.MOST + 1) / 2 * 2);
        List<Tile> tiles = new ArrayList<>();
        for (Seen s : all.subList(from, Math.min(all.size(), from + Board.MOST))) tiles.add(s.tile);
        return new Board(kind, title, columns, tiles, at < 0 ? -1 : at - from, null);
    }
}
