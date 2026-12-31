package dev.skm4.peek.client;

import dev.skm4.peek.Board;
import dev.skm4.peek.Board.Tile;
import dev.skm4.peek.Kind;
import dev.skm4.peek.PanelLayout;
import dev.skm4.peek.Words;
import net.minecraft.SharedConstants;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/** How the buttons and sliders of the game are told in words, whether Sodium still has what is asked of it, and thousands of odd boards that must all be laid out: bash tools/check.sh */
public class WindowCheck {
    static int bad;

    static void is(String what, Object got, Object want) {
        boolean ok = String.valueOf(got).equals(String.valueOf(want));
        if (!ok) bad++;
        System.out.println((ok ? "ok     " : "WRONG  ") + what + (ok ? "" : ": " + got + " instead of " + want));
    }

    static Tile tile(AbstractWidget w) throws Exception {
        var m = WidgetBoard.class.getDeclaredMethod("tile", AbstractWidget.class);
        m.setAccessible(true);
        return (Tile) m.invoke(null, w);
    }

    static AbstractSliderButton slider(Component text, double at) {
        return new AbstractSliderButton(0, 0, 150, 20, text, at) {
            @Override protected void updateMessage() {}
            @Override protected void applyValue() {}
        };
    }

    static Component option(String name, Component value) {
        return Component.translatable("options.generic_value", Component.translatable(name), value);
    }

    static Words w(String key, String... args) {
        return new Words(key, List.of(args));
    }

    static final BoardSheet.Reader READER = new BoardSheet.Reader() {
        @Override public String read(Words words) { return words.key().equals("empty") ? "" : words.key() + words.args(); }
        @Override public int width(String text) { return text.length() * 6; }
        @Override public String name(UUID player) { return "Somebody"; }
        @Override public String item(Item item) { return item.getDescriptionId(); }
        @Override public String kind(Kind kind) { return kind.name(); }
        @Override public ItemStack icon(Kind kind) { return kind.icon(); }
    };

    public static void main(String[] args) throws Exception {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        is("the words of the game are here", I18n.exists("options.renderDistance"), true);

        is("a slider with a word", tile(slider(option("options.renderDistance", Component.translatable("options.chunks", 14)), 0.4)), Tile.slider(w("options.renderDistance"), w("options.chunks", "14"), 0.4));
        is("a slider with a number", tile(slider(option("options.fov", Component.literal("90")), 0.5)), Tile.slider(w("options.fov"), w(Words.NUMBER, "90"), 0.5));
        is("a slider in percent", tile(slider(Component.translatable("options.percent_value", Component.translatable("soundCategory.master"), 70), 0.7)), Tile.slider(w("soundCategory.master"), w(Words.NUMBER, "70%"), 0.7));
        is("on and off", tile(CycleButton.onOffBuilder(true).create(Component.translatable("options.vsync"), (b, v) -> {})), Tile.toggle(w("options.vsync"), true));
        is("hold or toggle", tile(CycleButton.booleanBuilder(Component.translatable("options.key.toggle"), Component.translatable("options.key.hold")).withInitialValue(false).create(Component.translatable("key.sneak"), (b, v) -> {})), Tile.button(w("key.sneak"), w("options.key.hold")));
        is("the name of the sound device stays here", tile(CycleButton.<String>builder(Component::literal).withValues("Headset of Ali").create(Component.translatable("options.audioDevice"), (b, v) -> {})), Tile.button(w("options.audioDevice"), null));
        is("a button", tile(Button.builder(Component.translatable("gui.done"), b -> {}).build()), Tile.button(w("gui.done"), null));
        is("a button with plain letters", tile(Button.builder(Component.literal("play.example.com"), b -> {}).build()), Tile.NOTHING);

        // ---- many things: the window of 24 always has the one pointed at, and moves in steps
        int boards = 0;
        Board before = null;
        for (int at = 0; at < 61; at++) {
            List<WidgetBoard.Seen> all = new ArrayList<>();
            for (int i = 0; i < 61; i++) all.add(new WidgetBoard.Seen(Tile.button(w("a.b", "" + i), null), new ScreenRectangle(i % 2 * 160, i / 2 * 25, 150, 20), i == at));
            Board b = WidgetBoard.board(Kind.SETTINGS, null, all);
            if (b.at() < 0 || !b.pointed().label().equals(w("a.b", "" + at)) || b.columns() != 2) is("61 buttons, " + at, b, "the one pointed at");
            if (before == null || !b.touches(before)) boards++;
            before = b;
        }
        is("going down 61 buttons makes few new boards", boards < 8, true);
        is("nothing on it is nothing to tell", WidgetBoard.board(Kind.SETTINGS, null, new ArrayList<>()), null);

        try {
            new SodiumBoard();
            is("Sodium has all that is asked of it", true, true);
        } catch (ReflectiveOperationException e) {
            is("Sodium has all that is asked of it", e, true);
        }

        // ---- odd boards
        Random r = new Random(4);
        Kind[] kinds = {Kind.SETTINGS, Kind.PAUSE, Kind.WARDROBE, Kind.CANTEEN, Kind.NURSE, Kind.TRADER, Kind.RIDE, Kind.PLAYERS};
        int n = 0, first = -1;
        for (int i = 0; i < 20000; i++) {
            List<Tile> tiles = new ArrayList<>();
            for (int k = r.nextInt(25); k > 0; k--) tiles.add(new Tile((byte) r.nextInt(6), r.nextInt(5) == 0 ? null : w(r.nextInt(9) == 0 ? "empty" : "x".repeat(1 + r.nextInt(60))), r.nextInt(2) == 0 ? null : w("y".repeat(1 + r.nextInt(40)), "5"), Items.BREAD, r.nextInt(200), new UUID(1, 2), r.nextInt(300)));
            Board b = new Board(kinds[r.nextInt(kinds.length)], r.nextInt(3) == 0 ? null : w("title"), r.nextInt(8), tiles, r.nextInt(26) - 1, r.nextInt(4) == 0 ? new byte[Board.LOOK_BYTES] : null);
            BoardSheet s = new BoardSheet(b, READER, first);
            first = r.nextInt(3) == 0 ? r.nextInt(30) - 2 : s.first;
            PanelLayout l = s.out;
            boolean in = l.width == BoardSheet.WIDTH && l.height > 40 && l.height < 190 && (b.at() < 0) == (s.handX < 0) && s.handX < l.width && s.handY < l.height;
            for (PanelLayout.Op op : l.ops) in &= op.x() >= 0 && op.y() >= 0 && op.x() + op.w() <= l.width * 4 && op.y() + op.h() <= l.height * 4;
            for (PanelLayout.Text t : l.texts) in &= t.x() >= -0.01 && t.x() + READER.width(t.text()) * t.scale() <= l.width + 0.01 && t.y() >= 0 && t.y() + 8 * t.scale() <= l.height;
            if (!in && n++ < 3) System.out.println("odd: " + b + " height " + l.height + " hand " + s.handX + " " + s.handY);
        }
        is("20000 odd boards stay on their sheet", n, 0);
        if (bad > 0) System.exit(1);
    }
}
