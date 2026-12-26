package dev.skm4.flags.client;

import dev.skm4.flags.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** Where players make their flags. Left: ready-made looks, the cloth with its layers, or the measures of the piece. Right: what comes out. */
public final class Designer extends Screen {
    private enum Tab { SETS, CLOTH, PIECE }
    private static final LinkedList<Integer> RECENT = new LinkedList<>();

    private Spec now;
    private final Spec first;
    private final Consumer<Spec> done;
    private Tab tab;
    /** The design of the line and the layer that are being worked on. */
    private int design, layer = -1;
    private final Deque<Spec> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();
    private String lastKey = "";
    private long lastTime;
    private boolean cancelled, adding;

    /** What the left side shows, which can be scrolled. */
    private final List<AbstractWidget> pane = new ArrayList<>();
    private int scroll, paneHigh;
    private int left, top, bottom, wide, rx, rw;
    /** The colour that is being picked, or null. */
    private IntConsumer picking;
    /** What the colour is for: these two as they were when the picker opened. */
    private int pickDesign, pickLayer;
    private boolean pickNone;
    private int picked;
    private float hue, sat, val;
    private EditBox hex;
    private String search = "", saveName = "";
    private Codes.Saved sure;
    private float spin = -12;
    private boolean dragCloth, dragSpin;
    private int dragPick;
    private int cx, cy, cw, ch;
    private Toys.Toy toy;
    private Spec toyOf;
    private String note = "";
    private long noteTill;
    private Button undoButton, redoButton, doneButton;

    public Designer(Spec s, Consumer<Spec> done, boolean fresh) {
        super(Component.translatable("item.skm4flags." + s.kind().item));
        now = first = s;
        this.done = done;
        tab = fresh ? Tab.SETS : s.kind().cloth() ? Tab.CLOTH : Tab.PIECE;
    }

    public Spec look() { return now; }
    @Override public boolean isPauseScreen() { return false; }
    private static Component tr(String k, Object... a) { return Component.translatable("gui.skm4flags." + k, a); }

    // ---- changes ----

    /** key: changes with the same key that follow each other quickly are undone together. */
    private void change(Spec s, String key) {
        s = s.limits();
        if (s.equals(now)) return;
        // Too much for one piece: it stays as it was, instead of losing everything that is painted on it.
        if (s.bytes() > Spec.BYTES) { say("too_big"); return; }
        long t = net.minecraft.Util.getMillis();
        if (!key.equals(lastKey) || t - lastTime > 900) { undo.push(now); if (undo.size() > 100) undo.removeLast(); }
        lastKey = key;
        lastTime = t;
        redo.clear();
        now = s;
        buttons();
    }
    private void step(Deque<Spec> from, Deque<Spec> to) {
        if (from.isEmpty()) return;
        to.push(now);
        now = from.pop();
        lastKey = "";
        picking = null;
        design = Math.min(design, now.designs().size() - 1);
        layer = Math.min(layer, cloth().layers().size() - 1);
        rebuild();
    }
    private Design cloth() { return now.designs().get(design); }
    private void cloth(Design d, String key) { change(now.with(design, d), key); }
    private Layer layer() { return layer >= 0 && layer < cloth().layers().size() ? cloth().layers().get(layer) : null; }
    private void layer(Layer l, String key) { if (layer() != null) cloth(cloth().with(layer, l), key + layer); }
    private void say(String k) { note = tr(k).getString(); noteTill = net.minecraft.Util.getMillis() + 2500; }

    // ---- building the window ----

    @Override protected void init() {
        left = 6; top = 26; bottom = height - 26;
        wide = Mth.clamp(width * 44 / 100, 176, 300);
        rx = left + wide + 6; rw = width - rx - 6;
        rebuild();
    }

    private void buttons() {
        if (undoButton == null) return;
        undoButton.active = !undo.isEmpty();
        redoButton.active = !redo.isEmpty();
        boolean big = now.bytes() > Spec.BYTES;
        doneButton.active = !big;
        doneButton.setTooltip(Tooltip.create(tr(big ? "too_big" : "done.tip")));
    }

    private Button button(int x, int y, int w, Component c, String tip, Runnable r) {
        Button b = Button.builder(c, z -> r.run()).bounds(x, y, w, 18).build();
        if (tip != null) b.setTooltip(Tooltip.create(tr(tip)));
        return addRenderableWidget(b);
    }

    private void rebuild() {
        // Another layer or design was chosen, so the colour would land on the wrong one.
        if (picking != null && (pickDesign != design || pickLayer != layer)) picking = null;
        // The window forgets its boxes but not which one had the keyboard: a key would still go to the old one.
        boolean typing = getFocused() instanceof MultiLineEditBox;
        setFocused(null);
        clearWidgets();
        pane.clear();
        hex = null;
        int x = left, n = now.kind().cloth() || now.kind().many() ? 3 : 2, tw = (wide - (n - 1) * 2) / n;
        for (Tab t : Tab.values()) {
            if (t == Tab.CLOTH && n == 2) continue;
            Button b = button(x, 4, tw, tr("tab." + t.name().toLowerCase(Locale.ROOT)), null, () -> { tab = t; picking = null; scroll = 0; adding = false; rebuild(); });
            b.active = t != tab || picking != null;
            x += tw + 2;
        }
        undoButton = button(width - 6 - 90, 4, 44, tr("undo"), "undo.tip", () -> step(undo, redo));
        redoButton = button(width - 6 - 44, 4, 44, tr("redo"), "redo.tip", () -> step(redo, undo));
        int y = height - 22, bw = Math.min(70, (width - 12 - 8) / 5);
        button(left, y, bw, tr("copy"), "copy.tip", () -> { minecraft.keyboardHandler.setClipboard(Codes.write(now)); Hands.copied = now; say("copied"); });
        button(left + bw + 2, y, bw, tr("paste"), "paste.tip", () -> {
            Spec s = Codes.read(minecraft.keyboardHandler.getClipboard());
            if (s == null) s = Hands.copied;
            if (s == null) { say("no_code"); return; }
            picking = null;
            change(now.painted(s), "paste");
            design = 0; layer = -1;
            rebuild();
        });
        button(width - 6 - 2 * bw - 2, y, bw, tr("cancel"), "cancel.tip", () -> { cancelled = true; onClose(); });
        doneButton = button(width - 6 - bw, y, bw, tr("done"), "done.tip", this::onClose);
        buttons();

        flow = top - scroll;
        if (picking != null) picker(); else switch (tab) { case SETS -> sets(); case CLOTH -> clothTab(); case PIECE -> pieceTab(); }
        paneHigh = flow + scroll - top + 4;
        int most = Math.max(0, paneHigh - (bottom - top));
        if (scroll > most) { scroll = most; rebuild(); return; }
        for (AbstractWidget w : pane) { addWidget(w); if (typing && w instanceof MultiLineEditBox) setFocused(w); }
        strip();
    }

    private int flow;
    private <T extends AbstractWidget> T add(T w) { pane.add(w); return w; }
    private void head(Component c) { add(new Label(left, flow, wide, c)); flow += 12; }
    private static final class Label extends AbstractWidget {
        Label(int x, int y, int w, Component c) { super(x, y, w, 10, c); active = false; }
        @Override protected void renderWidget(GuiGraphics g, int mx, int my, float t) { g.drawString(net.minecraft.client.Minecraft.getInstance().font, getMessage(), getX() + 1, getY() + 2, getX() > 20 ? Bits.CREAM : Bits.GOLD, false); }
        @Override protected void updateWidgetNarration(net.minecraft.client.gui.narration.NarrationElementOutput n) {}
    }
    private void word(int x, int w, Component c, Component tip, Runnable r, boolean chosen) { Bits.Word b = add(new Bits.Word(x, flow, w, 14, c, tip, r)); b.chosen = chosen; }

    /** Places things next to each other and goes on in the next row when it is full. */
    private final class Row {
        int x = left;
        final int w, h;
        Row(int w, int h) { this.w = w; this.h = h; }
        int next() { if (x + w > left + wide) { x = left; flow += h + 2; } int r = x; x += w + 2; return r; }
        void end() { flow += h + 4; }
    }

    // ---- ready-made and saved ----

    private void sets() {
        head(tr("ready"));
        int w = (wide - 4) / 3;
        Row r = new Row(w, 46);
        for (var e : Presets.of(now.kind())) {
            int x = r.next();
            add(new Bits.Whole(x, flow, w, 46, e.getValue(), Component.literal(e.getKey()), () -> take(e.getValue())));
        }
        r.end();
        head(tr("saved"));
        EditBox name = add(new EditBox(font, left, flow, wide - 52, 14, tr("name")));
        name.setMaxLength(40);
        name.setHint(tr("name"));
        name.setValue(saveName);
        name.setResponder(s -> saveName = s);
        word(left + wide - 50, 50, tr("save"), tr("save.tip"), () -> { Codes.save(saveName, now); saveName = ""; rebuild(); }, false);
        flow += 18;
        List<Codes.Saved> all = Codes.saved();
        if (all.isEmpty()) { head(tr("none_saved")); return; }
        r = new Row(w, 58);
        for (Codes.Saved s : all) {
            int x = r.next();
            add(new Bits.Whole(x, flow, w, 44, s.look(), Component.literal(s.name()), () -> { change(now.painted(s.look()), "take"); design = 0; layer = -1; rebuild(); }));
            int y = flow;
            Bits.Word n = add(new Bits.Word(x, y + 45, w - 14, 13, Component.literal(s.name()), Component.empty(), () -> {}));
            n.active = false;
            add(new Bits.Word(x + w - 13, y + 45, 13, 13, Component.literal(s.equals(sure) ? "?" : "x"), tr(s.equals(sure) ? "delete.sure" : "delete.tip"), () -> { if (s.equals(sure)) { Codes.delete(s); sure = null; } else sure = s; rebuild(); }));
        }
        r.end();
    }
    private void take(Spec s) { change(s, "take"); design = 0; layer = -1; rebuild(); }

    // ---- the cloth ----

    private static final List<Layer> NEW = List.of(
            Layer.of(Layer.Type.STRIPES, "", 0xFFFFFF, 0x9E2430).with(Dial.COUNT, 5).with(Dial.TURN, 90),
            Layer.of(Layer.Type.CHECKS, "", 0xFFFFFF).with(Dial.COUNT, 8),
            Layer.of(Layer.Type.GRADIENT, "", 0xF2B01E, 0x9E2430).with(Dial.TURN, 90),
            Layer.of(Layer.Type.BORDER, "", 0xF2B01E).with(Dial.SIZE, 2),
            Layer.of(Layer.Type.SHAPE, "star", 0xF2B01E),
            Layer.of(Layer.Type.PATTERN, "minecraft:creeper", 0x2B2B2B),
            Layer.of(Layer.Type.MARK, "word", 0xFFF3D6).with(Dial.SIZE, 70),
            Layer.of(Layer.Type.ITEM, "minecraft:diamond_sword", 0xFFFFFF),
            Layer.of(Layer.Type.TEXT, "Text", 0xFFF3D6).with(Dial.SIZE, 30));

    private static Component name(Layer l) {
        Component n = tr("layer." + l.type().getSerializedName());
        return l.type() == Layer.Type.TEXT ? Component.literal("\"" + l.what().replace('\n', ' ') + "\"") : l.type() == Layer.Type.SHAPE ? tr("shape." + l.what()) : l.type() == Layer.Type.MARK ? tr("mark." + l.what()) : n;
    }

    private void clothTab() {
        Design d = cloth();
        if (!now.kind().cloth()) {
            head(tr("color"));
            colors(List.of(d.color()), 1, (l) -> cloth(cloth().with(l.getFirst()), "color"));
            return;
        }
        head(tr("cloth"));
        swatch(left, 24, d.color(), tr("color"), false, c -> cloth(cloth().with(c), "color"));
        if (now.kind() != Kind.LANTERNS) {
            Row r = new Row(18, 20);
            r.x = left + 28;
            for (Design.Outline o : Design.Outline.ALL) {
                int x = r.next();
                boolean f = now.kind().flies();
                Bits.Chip c = add(new Bits.Chip(x, flow, 18, 20, new Design(o, d.color(), List.of()), f ? 16 : 12, f ? 12 : 16, f, tr("outline." + o.getSerializedName()), () -> { cloth(cloth().with(o), "outline"); rebuild(); }));
                c.chosen = o == d.outline();
            }
            r.end();
        } else flow += 24;

        head(tr("layers"));
        List<Layer> l = d.layers();
        for (int i = l.size() - 1; i >= 0; i--) {
            int k = i, x = left + wide;
            Layer t = l.get(i);
            // The buttons ask for the layer again: since they were made something may have been typed.
            word(left, 14, Component.literal(t.hidden() ? "-" : "o"), tr("hide"), () -> { List<Layer> n = new ArrayList<>(cloth().layers()); n.set(k, n.get(k).with(Dial.HIDDEN, n.get(k).hidden() ? 0 : 1)); cloth(cloth().with(n), "hide" + k); rebuild(); }, false);
            word(left + 16, wide - 16 - 64, name(t), Component.empty(), () -> { layer = layer == k ? -1 : k; adding = false; rebuild(); }, k == layer);
            word(x - 62, 14, Component.literal("^"), tr("up"), () -> swap(k, k + 1), false);
            word(x - 46, 14, Component.literal("v"), tr("down"), () -> swap(k, k - 1), false);
            word(x - 30, 14, Component.literal("+"), tr("double"), () -> { if (cloth().layers().size() >= Design.LAYERS) { say("full"); return; } List<Layer> n = new ArrayList<>(cloth().layers()); n.add(k + 1, n.get(k)); cloth(cloth().with(n), "double"); if (cloth().layers().size() == n.size()) layer = k + 1; rebuild(); }, false);
            word(x - 14, 14, Component.literal("x"), tr("remove"), () -> { List<Layer> n = new ArrayList<>(cloth().layers()); n.remove(k); cloth(cloth().with(n), "remove"); layer = -1; rebuild(); }, false);
            flow += 16;
        }
        if (l.size() < Design.LAYERS) {
            word(left, wide, tr(adding ? "add.close" : "add"), Component.empty(), () -> { adding = !adding; layer = -1; rebuild(); }, adding);
            flow += 18;
            if (adding || l.isEmpty()) {
                int w = (wide - 4) / 3;
                Row r = new Row(w, 14);
                for (Layer t : NEW) {
                    int x = r.next();
                    word(x, w, tr("layer." + t.type().getSerializedName()), tr("layer." + t.type().getSerializedName() + ".tip"), () -> { cloth(cloth().plus(t), "add"); layer = cloth().layers().size() - 1; adding = false; rebuild(); }, false);
                }
                r.end();
            }
        }
        if (layer() != null) settings(layer());
    }

    private void swap(int a, int b) {
        List<Layer> n = new ArrayList<>(cloth().layers());
        if (b < 0 || b >= n.size()) return;
        java.util.Collections.swap(n, a, b);
        cloth(cloth().with(n), "swap");
        if (layer == a) layer = b; else if (layer == b) layer = a;
        rebuild();
    }

    private void swatch(int x, int w, int color, Component name, boolean none, IntConsumer to) {
        add(new Bits.Swatch(x, flow, w, 16, color, name, () -> { picking = to; pickDesign = design; pickLayer = layer; pickNone = none; pick(color); scroll = 0; rebuild(); }));
    }

    private void colors(List<Integer> c, int most, Consumer<List<Integer>> to) {
        Row r = new Row(20, 16);
        for (int i = 0; i < c.size(); i++) {
            int k = i;
            swatch(r.next(), 20, c.get(i), tr("color_n", i + 1), false, v -> { List<Integer> n = new ArrayList<>(c); n.set(k, v); to.accept(n); });
        }
        if (c.size() < most) { int x = r.next(); word(x, 20, Component.literal("+"), tr("color.more"), () -> { List<Integer> n = new ArrayList<>(c); n.add(c.getLast() == 0xFFFFFF ? 0xF2B01E : 0xFFFFFF); to.accept(n); rebuild(); }, false); }
        if (c.size() > 1) { int x = r.next(); word(x, 20, Component.literal("-"), tr("color.less"), () -> { to.accept(new ArrayList<>(c.subList(0, c.size() - 1))); rebuild(); }, false); }
        r.end();
    }

    private void settings(Layer l) {
        head(name(l));
        switch (l.type()) {
            case TEXT -> {
                MultiLineEditBox t = add(new MultiLineEditBox(font, left, flow, wide, 40, tr("text.hint"), tr("text.hint")));
                t.setCharacterLimit(Layer.TEXT);
                t.setValue(l.what());
                t.setValueListener(s -> { if (layer() != null) layer(layer().with(s), "text"); });
                flow += 44;
            }
            case SHAPE -> {
                Row r = new Row(18, 18);
                for (String s : Layer.SHAPES) { int x = r.next(); Bits.Chip c = add(new Bits.Chip(x, flow, 18, 18, Design.of(Design.Outline.SQUARE, 0x2A1A16, Layer.of(Layer.Type.SHAPE, s, 0xF4EAD0).with(Dial.SIZE, 90)), 14, 14, false, tr("shape." + s), () -> { layer(layer().with(s), "what"); rebuild(); })); c.chosen = s.equals(l.what()); }
                r.end();
            }
            case MARK -> {
                Row r = new Row(44, 34);
                for (String s : Layer.MARKS) { int x = r.next(); Bits.Chip c = add(new Bits.Chip(x, flow, 44, 34, Design.of(Design.Outline.SQUARE, 0x7A1A24, Layer.of(Layer.Type.MARK, s, 0xFFF3D6).with(Dial.SIZE, 86)), 40, 30, false, tr("mark." + s), () -> { layer(layer().with(s), "what"); rebuild(); })); c.chosen = s.equals(l.what()); }
                r.end();
            }
            case PATTERN -> {
                Row r = new Row(16, 28);
                minecraft.level.registryAccess().registryOrThrow(Registries.BANNER_PATTERN).stream().map(p -> p.assetId().toString()).distinct().sorted().filter(s -> !s.endsWith(":base")).forEach(s -> {
                    int x = r.next();
                    Bits.Chip c = add(new Bits.Chip(x, flow, 16, 28, Design.of(Design.Outline.SQUARE, 0xE8DCC0, Layer.of(Layer.Type.PATTERN, s, 0x7A1A24)), 12, 24, false, Component.literal(s.substring(s.indexOf(':') + 1).replace('_', ' ')), () -> { layer(layer().with(s), "what"); rebuild(); }));
                    c.chosen = s.equals(l.what());
                });
                r.end();
            }
            case ITEM -> {
                EditBox e = add(new EditBox(font, left, flow, wide, 14, tr("search")));
                e.setHint(tr("search"));
                e.setMaxLength(40);
                e.setValue(search);
                e.setResponder(s -> { if (!s.equals(search)) { search = s; again = true; } });
                flow += 17;
                Row r = new Row(18, 18);
                int n = 0, most = wide / 20 * 3;
                String q = search.toLowerCase(Locale.ROOT);
                for (Item i : BuiltInRegistries.ITEM) {
                    if (i == Items.AIR || i instanceof FlagItem) continue;
                    String id = BuiltInRegistries.ITEM.getKey(i).toString();
                    ItemStack s = new ItemStack(i);
                    if (!q.isBlank() && !id.contains(q) && !s.getHoverName().getString().toLowerCase(Locale.ROOT).contains(q)) continue;
                    int x = r.next();
                    Bits.Thing c = add(new Bits.Thing(x, flow, s, () -> { if (layer() != null) layer(layer().with(id), "what"); rebuild(); }));
                    c.chosen = id.equals(l.what());
                    if (++n >= most) break;
                }
                r.end();
            }
            default -> {}
        }
        int most = switch (l.type()) { case STRIPES, CHECKS, GRADIENT -> Layer.COLORS; case MARK -> l.what().equals("peak") ? 2 : l.what().equals("crest") ? 0 : 1; case ITEM -> 0; default -> 1; };
        if (most > 0) colors(l.colors(), most, c -> { if (layer() != null) layer(layer().with(c), "colors"); });
        if (l.type() == Layer.Type.TEXT || l.type() == Layer.Type.SHAPE) {
            add(new Label(left + 24, flow + 2, wide - 24, tr("outline_color")));
            swatch(left, 20, l.get(Dial.OUTLINE), tr("outline_color"), true, c -> { if (layer() != null) layer(layer().with(Dial.OUTLINE, c), "line"); });
            flow += 20;
        }
        List<Dial> dials = switch (l.type()) {
            case STRIPES -> List.of(Dial.COUNT, Dial.TURN, Dial.THICK);
            case CHECKS -> List.of(Dial.COUNT);
            case GRADIENT -> List.of(Dial.TURN);
            case BORDER -> List.of(Dial.SIZE, Dial.INSET);
            case SHAPE -> List.of(Dial.SIZE, Dial.X, Dial.Y, Dial.TURN, Dial.ASPECT);
            case PATTERN -> l.get(Dial.STRETCH) == 1 ? List.of(Dial.TURN) : List.of(Dial.SIZE, Dial.X, Dial.Y, Dial.TURN);
            default -> List.of(Dial.SIZE, Dial.X, Dial.Y, Dial.TURN);
        };
        if (l.type() == Layer.Type.PATTERN) { word(left, wide, tr(l.get(Dial.STRETCH) == 1 ? "stretch.on" : "stretch.off"), tr("stretch.tip"), () -> { layer(layer().with(Dial.STRETCH, 1 - layer().get(Dial.STRETCH)), "stretch"); rebuild(); }, false); flow += 17; }
        for (Dial k : dials) {
            int min = k.min, max = k.max, by = 1;
            if (l.type() == Layer.Type.BORDER) { max = k == Dial.SIZE ? 8 : 16; }
            else if (k == Dial.SIZE) { min = 5; max = l.type() == Layer.Type.TEXT ? 100 : 200; }
            else if (k == Dial.TURN) { by = l.type() == Layer.Type.PATTERN && l.get(Dial.STRETCH) == 1 ? 90 : 5; max = 360 / by - 1; }
            else if (k == Dial.X || k == Dial.Y) { min = 0; max = 100; }
            int b = by;
            add(new Bits.Slide(left, flow, wide, min, max, l.get(k) / b, v -> tr("dial", tr("dial." + k.getSerializedName()), value(k, v * b, l.type() == Layer.Type.BORDER)), v -> { if (layer() != null) layer(layer().with(k, v * b), k.name()); }));
            flow += 16;
        }
        flow += 4;
    }

    private static String value(Dial k, int v, boolean border) {
        return switch (k) {
            case TURN, ANGLE -> v + "\u00B0";
            case COUNT -> Integer.toString(v);
            case WIDTH, HEIGHT, GAP, POLE -> String.format(Locale.ROOT, "%.2f", v / 16F);
            default -> border ? Integer.toString(v) : v + "%";
        };
    }

    // ---- the measures of the piece ----

    private void pieceTab() {
        Kind k = now.kind();
        if (k == Kind.LETTERS) {
            head(tr("word"));
            EditBox e = add(new EditBox(font, left, flow, wide, 16, tr("word")));
            e.setMaxLength(Spec.WORD);
            e.setValue(now.word());
            e.setResponder(s -> change(now.with(s), "word"));
            flow += 20;
        }
        head(tr("measures"));
        for (var x : k.dials().entrySet()) {
            Dial d = x.getKey();
            Kind.Range r = x.getValue();
            switch (d) {
                case CORD, POLE_COLOR, INK, OUTLINE -> {
                    add(new Label(left + 24, flow + 2, wide - 24, tr("dial." + d.getSerializedName())));
                    swatch(left, 20, now.get(d), tr("dial." + d.getSerializedName()), r.min() < 0, c -> change(now.with(d, c), d.name()));
                    flow += 18;
                }
                case GLOW, KNOB, BLINK, FILL -> {
                    word(left, wide, tr("dial", tr("dial." + d.getSerializedName()), tr("dial." + d.getSerializedName() + "." + now.get(d))), Component.empty(), () -> { change(now.with(d, now.get(d) >= r.max() ? r.min() : now.get(d) + 1), d.name()); rebuild(); }, false);
                    flow += 16;
                }
                default -> {
                    add(new Bits.Slide(left, flow, wide, r.min(), r.max(), now.get(d), v -> d == Dial.CORD_SIZE ? tr("dial", tr("dial.cord_size"), tr("dial.cord_size." + v)) : tr("dial", tr("dial." + d.getSerializedName()), value(d, v, false)), v -> change(now.with(d, v), d.name())));
                    flow += 16;
                }
            }
        }
    }

    /** Below the picture: the designs that follow each other on a line. */
    private void strip() {
        if (!now.kind().many()) return;
        int x = rx, y = bottom - 26;
        for (int i = 0; i < now.designs().size(); i++) {
            int k = i;
            Design d = now.designs().get(i);
            Bits.Tap c = now.kind().cloth() ? new Bits.Chip(x, y, 20, 24, d, now.get(Dial.WIDTH), Math.max(4, Math.min(now.get(Dial.HEIGHT), now.get(Dial.WIDTH) * 2)), false, tr("design_n", i + 1), () -> { design = k; layer = -1; if (tab == Tab.SETS) tab = Tab.CLOTH; rebuild(); })
                    : new Bits.Swatch(x, y, 20, 24, d.color(), tr("design_n", i + 1), () -> { design = k; if (tab == Tab.SETS) tab = Tab.CLOTH; rebuild(); });
            c.chosen = k == design;
            if (c instanceof Bits.Chip chip) chip.draft = true;
            addRenderableWidget(c);
            x += 22;
        }
        if (now.designs().size() < Spec.DESIGNS) { addRenderableWidget(new Bits.Word(x, y, 14, 11, Component.literal("+"), tr("design.more"), () -> { List<Design> l = new ArrayList<>(now.designs()); l.add(design + 1, cloth()); change(now.with(l), "more"); if (now.designs().size() == l.size()) design++; rebuild(); })); }
        if (now.designs().size() > 1) addRenderableWidget(new Bits.Word(x, y + 13, 14, 11, Component.literal("-"), tr("design.less"), () -> { List<Design> l = new ArrayList<>(now.designs()); l.remove(design); change(now.with(l), "less"); design = Math.max(0, design - 1); layer = -1; rebuild(); }));
        if (now.designs().size() > 1 && now.kind().line) { int w = Math.min(70, rx + rw - x - 18); if (w > 30) addRenderableWidget(new Bits.Word(rx + rw - w, y + 5, w, 14, tr("order." + now.order().getSerializedName()), tr("order.tip"), () -> { change(now.with(Spec.Order.ALL[(now.order().ordinal() + 1) % Spec.Order.ALL.length]), "order"); rebuild(); })); }
    }

    // ---- picking a colour ----

    private void pick(int c) {
        picked = c;
        if (c < 0) return;
        float[] h = java.awt.Color.RGBtoHSB(c >> 16 & 255, c >> 8 & 255, c & 255, null);
        hue = h[0]; sat = h[1]; val = h[2];
    }
    private void picked(int c, boolean keep) {
        if (!keep) pick(c);
        picked = c;
        picking.accept(c);
        if (hex != null && !hex.isFocused()) hex.setValue(c < 0 ? "" : String.format("%06X", c));
    }
    private int fieldY;
    private static final int FIELD = 64;

    private void picker() {
        word(left, wide, tr("color.back"), Component.empty(), () -> { if (picked >= 0) { RECENT.remove((Integer) picked); RECENT.addFirst(picked); if (RECENT.size() > 12) RECENT.removeLast(); } picking = null; rebuild(); }, false);
        flow += 18;
        fieldY = flow + scroll;
        flow += FIELD + 14;
        EditBox box = hex = add(new EditBox(font, left + 14, flow, 56, 14, tr("hex")));
        hex.setMaxLength(7);
        hex.setValue(picked < 0 ? "" : String.format("%06X", picked));
        hex.setResponder(s -> { String t = s.replace("#", ""); if (picking != null && box.isFocused() && t.matches("[0-9a-fA-F]{6}")) picked(Integer.parseInt(t, 16), false); });
        if (pickNone) word(left + 76, wide - 76, tr("color.none"), Component.empty(), () -> picked(-1, true), false);
        flow += 18;
        head(tr("color.school"));
        row(List.of(Presets.MAROON, 0x7A1A24, Presets.GOLD, Presets.CREAM, Presets.RED, Presets.BLUE, Presets.GREEN, Presets.STEEL, Presets.WOOD));
        head(tr("color.dyes"));
        row(java.util.Arrays.stream(DyeColor.values()).map(d -> d.getTextureDiffuseColor() & 0xFFFFFF).toList());
        if (!RECENT.isEmpty()) { head(tr("color.recent")); row(List.copyOf(RECENT)); }
    }
    private void row(List<Integer> c) { Row r = new Row(16, 16); for (int x : c) add(new Bits.Swatch(r.next(), flow, 16, 16, x, Component.literal(String.format("#%06X", x)), () -> picked(x, false))); r.end(); }

    // ---- drawing ----

    @Override public void renderBackground(GuiGraphics g, int mx, int my, float t) {
        renderBlurredBackground(t);
        g.fill(0, 0, width, height, 0x90160C0A);
        frame(g, left - 3, top - 3, wide + 6, bottom - top + 6);
        frame(g, rx - 3, top - 3, rw + 6, bottom - top + 6);
    }
    private static void frame(GuiGraphics g, int x, int y, int w, int h) { g.fill(x, y, x + w, y + h, Bits.LINE); g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xF0201310); }

    @Override public void render(GuiGraphics g, int mx, int my, float t) {
        super.render(g, mx, my, t);
        if (picking == null && tab == Tab.CLOTH && now.kind().cloth() || picking != null && now.kind().cloth()) {
            int room = bottom - top - (now.kind().many() ? 30 : 0), up = room * 60 / 100;
            Atlas.draft = true;
            try { flat(g, rx, top, rw, up); whole(g, rx, top + up + 2, rw, room - up - 2); } finally { Atlas.draft = false; }
        } else {
            cw = 0;
            Atlas.draft = true;
            try { whole(g, rx, top, rw, bottom - top - (now.kind().many() ? 30 : 0)); } finally { Atlas.draft = false; }
        }

        boolean in = my >= top && my < bottom;
        g.enableScissor(left - 2, top, left + wide + 2, bottom);
        for (AbstractWidget w : pane) if (w.getY() < bottom && w.getY() + w.getHeight() > top) w.render(g, in ? mx : -999, in ? my : -999, t);
        if (picking != null) field(g);
        g.disableScissor();
        int view = bottom - top;
        if (paneHigh > view) { int h = Math.max(12, view * view / paneHigh), y = top + (view - h) * scroll / Math.max(1, paneHigh - view); g.fill(left + wide + 1, y, left + wide + 3, y + h, Bits.GOLD); }
        g.drawCenteredString(font, title, rx + (rw - 92) / 2, 9, 0xFFF4EAD0);
        if (net.minecraft.Util.getMillis() < noteTill) notice(g, note, 0xFFF2B01E);
        else if (now.bytes() > Spec.BYTES) notice(g, tr("too_big").getString(), 0xFFFF6A5A);
    }
    /** Above the lower buttons, on a dark ground of its own. */
    private void notice(GuiGraphics g, String s, int color) {
        int w = font.width(s) / 2 + 5, y = bottom - 13;
        g.fill(width / 2 - w, y - 4, width / 2 + w, y + 12, Bits.LINE);
        g.fill(width / 2 - w + 1, y - 3, width / 2 + w - 1, y + 11, 0xFF201310);
        g.drawCenteredString(font, s, width / 2, y, color);
    }

    /** The cloth flat and large; text and marks are placed here by dragging. */
    private void flat(GuiGraphics g, int x, int y, int w, int h) {
        int a = shown().wide(), b = now.get(Dial.HEIGHT);
        float k = Math.min((w - 12F) / a, (h - 10F) / b);
        cw = Math.max(4, Math.round(a * k)); ch = Math.max(4, Math.round(b * k));
        cx = x + (w - cw) / 2; cy = y + (h - ch) / 2;
        Bits.cloth(g, cloth(), a, b, now.kind().flies(), cx, cy, cw, ch);
        Layer l = layer();
        if (l != null && movable(l)) {
            int px = cx + cw * l.get(Dial.X) / 100, py = cy + ch * l.get(Dial.Y) / 100, c = 0xC0F2B01E;
            if (dragCloth) { g.fill(cx, py, cx + cw, py + 1, c); g.fill(px, cy, px + 1, cy + ch, c); }
            g.fill(px - 3, py - 3, px + 4, py + 4, 0xFF2A1A16);
            g.fill(px - 2, py - 2, px + 3, py + 3, c);
        }
    }
    private static boolean movable(Layer l) { return l.type().readable() || l.type() == Layer.Type.SHAPE || l.type() == Layer.Type.PATTERN && l.get(Dial.STRETCH) == 0; }

    private Look shown() {
        if (!now.equals(toyOf)) {
            float w = now.blocks(Dial.WIDTH), gap = now.blocks(Dial.GAP);
            double l = switch (now.kind()) { case BUNTING, CHAIN, BULBS, LANTERNS -> Math.max(3, (w + gap) * Math.max(5, Math.min(8, now.designs().size() * 2)) + 0.12); case LETTERS -> Math.max(3, now.word().codePointCount(0, now.word().length()) * (w + gap) + 0.2); case WIDE -> Math.max(3, now.blocks(Dial.HEIGHT) * 4); case CORD -> 4; default -> 1; };
            toy = Toys.make(now, l);
            toyOf = now;
        }
        return toy.look();
    }
    private void whole(GuiGraphics g, int x, int y, int w, int h) {
        shown();
        g.enableScissor(x, y, x + w, y + h);
        Bits.piece(g, toy, x + 8, y + 6, w - 16, h - 12, now.kind().line ? spin * 0.5F : spin, 0.35F);
        g.disableScissor();
    }

    private void field(GuiGraphics g) {
        int y = fieldY - scroll, w = wide;
        for (int i = 0; i < w; i += 3) for (int j = 0; j < FIELD; j += 4) g.fill(left + i, y + j, Math.min(left + w, left + i + 3), y + j + 4, 0xFF000000 | java.awt.Color.HSBtoRGB(hue, i / (float) w, 1 - j / (float) FIELD));
        for (int i = 0; i < w; i += 2) g.fill(left + i, y + FIELD + 2, Math.min(left + w, left + i + 2), y + FIELD + 11, 0xFF000000 | java.awt.Color.HSBtoRGB(i / (float) w, 1, 1));
        int px = left + (int) (sat * (w - 1)), py = y + (int) ((1 - val) * (FIELD - 1));
        g.renderOutline(px - 3, py - 3, 7, 7, 0xFF000000);
        g.renderOutline(px - 2, py - 2, 5, 5, 0xFFFFFFFF);
        g.renderOutline(left + (int) (hue * (w - 1)) - 2, y + FIELD + 1, 5, 11, 0xFFFFFFFF);
        g.fill(left, y + FIELD + 14, left + 12, y + FIELD + 28, 0xFF000000 | Math.max(0, picked));
    }

    // ---- mouse and keys ----

    private boolean drag(double x, double y) {
        if (dragPick > 0 && picking != null) {
            float u = (float) Mth.clamp((x - left) / (wide - 1), 0, 1), v = (float) Mth.clamp((y - (fieldY - scroll)) / (FIELD - 1), 0, 1);
            if (dragPick == 1) { sat = u; val = 1 - v; } else hue = Math.min(u, 0.999F);
            picked(java.awt.Color.HSBtoRGB(hue, sat, val) & 0xFFFFFF, true);
            return true;
        }
        if (dragCloth && layer() != null && cw > 0) {
            int px = (int) Math.round((x - cx) * 100 / cw), py = (int) Math.round((y - cy) * 100 / ch);
            if (Math.abs(px - 50) < 3) px = 50;
            if (Math.abs(py - 50) < 3) py = 50;
            layer(layer().with(Dial.X, Mth.clamp(px, 0, 100)).with(Dial.Y, Mth.clamp(py, 0, 100)), "drag");
            return true;
        }
        return false;
    }

    @Override public boolean mouseClicked(double x, double y, int b) {
        boolean inPane = x >= left - 2 && x < left + wide + 3;
        if (inPane && y > 24 && (y < top || y >= bottom) && y < height - 24) return true;
        if (inPane && y >= top && y < bottom && picking != null) {
            double v = y - (fieldY - scroll);
            if (v >= 0 && v < FIELD) dragPick = 1; else if (v >= FIELD + 1 && v < FIELD + 12) dragPick = 2;
            if (dragPick > 0) { setFocused(null); return drag(x, y); }
        }
        if (super.mouseClicked(x, y, b)) return true;
        setFocused(null);
        if (cw > 0 && x >= cx && x < cx + cw && y >= cy && y < cy + ch) {
            // The topmost thing near the click.
            int best = -1;
            double at = 0.28;
            for (int i = 0; i < cloth().layers().size(); i++) {
                Layer l = cloth().layers().get(i);
                if (!movable(l) || l.hidden()) continue;
                double d = Math.hypot((x - cx) / cw - l.get(Dial.X) / 100.0, (y - cy) / ch - l.get(Dial.Y) / 100.0) - (i == layer ? 0.1 : 0);
                if (d <= at) { at = d; best = i; }
            }
            if (best >= 0) { if (best != layer) { layer = best; rebuild(); } dragCloth = true; }
            return true;
        }
        if (x >= rx && y >= top && y < bottom) { dragSpin = true; return true; }
        return false;
    }
    @Override public boolean mouseDragged(double x, double y, int b, double dx, double dy) {
        if (drag(x, y)) return true;
        if (dragSpin) { spin += (float) dx * 1.2F; return true; }
        return super.mouseDragged(x, y, b, dx, dy);
    }
    @Override public boolean mouseReleased(double x, double y, int b) {
        // The sliders show the new place.
        if (dragCloth) { dragCloth = false; rebuild(); return true; }
        dragPick = 0;
        dragSpin = false;
        return super.mouseReleased(x, y, b);
    }
    @Override public boolean mouseScrolled(double x, double y, double sx, double sy) {
        if (cw > 0 && x >= cx && x < cx + cw && y >= cy && y < cy + ch && layer() != null && movable(layer())) { layer(layer().with(Dial.SIZE, Mth.clamp(layer().get(Dial.SIZE) + (int) Math.signum(sy) * 4, 5, 200)), "wheel"); rebuild(); return true; }
        if (x < rx) {
            for (AbstractWidget w : pane) if (w.isMouseOver(x, y) && w.mouseScrolled(x, y, sx, sy)) return true;
            int to = Mth.clamp(scroll - (int) (sy * 18), 0, Math.max(0, paneHigh - (bottom - top)));
            if (to != scroll) { for (AbstractWidget w : pane) w.setY(w.getY() + scroll - to); scroll = to; }
            return true;
        }
        return super.mouseScrolled(x, y, sx, sy);
    }

    private boolean again;
    @Override public void tick() {
        if (!again) return;
        // New results for what is being typed; the box keeps the cursor.
        again = false;
        rebuild();
        for (AbstractWidget w : pane) if (w instanceof EditBox e && e.getValue().equals(search)) { setFocused(e); e.moveCursorToEnd(false); break; }
    }

    @Override public boolean keyPressed(int k, int s, int m) {
        boolean types = getFocused() instanceof EditBox || getFocused() instanceof MultiLineEditBox;
        if (hasControlDown() && !types) {
            if (k == GLFW.GLFW_KEY_Z && !hasShiftDown()) { step(undo, redo); return true; }
            if (k == GLFW.GLFW_KEY_Y || k == GLFW.GLFW_KEY_Z) { step(redo, undo); return true; }
        }
        if (k == GLFW.GLFW_KEY_ESCAPE && picking != null) { picking = null; rebuild(); return true; }
        if (k == GLFW.GLFW_KEY_DELETE && !types && layer() != null) { List<Layer> n = new ArrayList<>(cloth().layers()); n.remove(layer); cloth(cloth().with(n), "remove"); layer = -1; rebuild(); return true; }
        return super.keyPressed(k, s, m);
    }

    /** Closing keeps the work, as on a sign. Only the button Cancel throws it away. */
    @Override public void onClose() {
        if (!cancelled && !now.equals(first) && now.bytes() <= Spec.BYTES) done.accept(now);
        super.onClose();
    }
}
