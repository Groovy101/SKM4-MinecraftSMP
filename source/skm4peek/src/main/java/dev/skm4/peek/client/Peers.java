package dev.skm4.peek.client;

import dev.skm4.peek.Board;
import dev.skm4.peek.Kind;
import dev.skm4.peek.Net;
import dev.skm4.peek.PanelLayout;
import dev.skm4.peek.SKM4Peek;
import dev.skm4.peek.ShownItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Everything we know about what the others are doing. */
final class Peers implements Net.ClientSide {
    /** Everybody on the server, near or not: for the player list and the chat line. */
    static final Map<UUID, Net.State> STATES = new HashMap<>();
    private static final Map<UUID, Figure> FIGURES = new HashMap<>();
    /** Players who looked like themselves the last time they were drawn. The others may be in a disguise, which a hologram would give away. */
    private static final Set<UUID> PLAIN = new HashSet<>();
    /** Those to draw in this frame, nearest first. */
    static final List<Figure> SEEN = new ArrayList<>();
    private static ClientLevel level;
    private static long last = System.nanoTime();

    static void reset() {
        STATES.clear();
        Boxes.clear();
        forgetWorld();
    }

    static void forgetWorld() {
        for (Figure f : FIGURES.values()) PanelTexture.free(f);
        FIGURES.clear();
        PLAIN.clear();
        SEEN.clear();
        Flights.clear();
    }

    /** Messages about a new world may come before its first frame, so whoever comes first clears out the old one. */
    private static ClientLevel world() {
        ClientLevel now = Minecraft.getInstance().level;
        if (now != level) {
            level = now;
            forgetWorld();
        }
        return now;
    }

    /** Told each time a player is drawn in the world, or was about to be. */
    static void drawn(Player player, boolean replaced) {
        if (!replaced) PLAIN.add(player.getUUID());
        else if (PLAIN.remove(player.getUUID())) {
            Figure f = of(player);
            if (f != null) f.hidden = true;
        }
    }

    static Figure of(Player player) {
        Figure f = FIGURES.get(player.getUUID());
        return f != null && f.player == player ? f : null;
    }

    private static Figure make(AbstractClientPlayer player) {
        Figure f = FIGURES.get(player.getUUID());
        if (f == null || f.player != player) {
            if (f != null) PanelTexture.free(f);
            f = new Figure(player);
            Net.State s = STATES.get(player.getUUID());
            if (s != null) f.state(Kind.of(s.kind()), s.flags(), new ItemStack(s.icon()));
            FIGURES.put(player.getUUID(), f);
        }
        return f;
    }

    private static Figure at(int entity) {
        ClientLevel level = world();
        return level != null && level.getEntity(entity) instanceof AbstractClientPlayer p && p != Minecraft.getInstance().player ? make(p) : null;
    }

    // ---- from the server ----

    @Override
    public void watched(Net.Watched p) {
        Reporter.watched(p.watched());
    }

    @Override
    public void states(Net.States p) {
        ClientLevel level = world();
        LocalPlayer me = Minecraft.getInstance().player;
        for (Net.State s : p.states()) {
            if (s.kind() == 0 && s.flags() == 0) STATES.remove(s.player());
            else STATES.put(s.player(), s);
            if (level != null && level.getPlayerByUUID(s.player()) instanceof AbstractClientPlayer player && player != me)
                make(player).state(Kind.of(s.kind()), s.flags(), new ItemStack(s.icon()));
        }
    }

    @Override
    public void panel(Net.Panel p) {
        Figure f = at(p.entity());
        if (f == null) return;
        boolean fresh = f.layout == null && p.layout() != null;
        f.layout(p.layout());
        if (fresh) sound(f, SoundEvents.BOOK_PAGE_TURN, 0.35F, 1.35F);
    }

    @Override
    public void contents(Net.Contents p) {
        Figure f = at(p.entity());
        if (f != null && f.layout != null) f.contents(p.all(), p.slots(), p.items());
    }

    @Override
    public void hand(Net.Hand p) {
        Figure f = at(p.entity());
        // On a board the hand is where the board points
        if (f != null && f.board == null && f.hand(p.x(), p.y(), p.clicks(), p.keys()) && f.layout != null) click(f);
    }

    @Override
    public void board(Net.BoardOf p) {
        Figure f = at(p.entity());
        if (f == null) return;
        if (p.board() == null) {
            if (f.board != null) f.layout(null);
            return;
        }
        boolean fresh = f.layout == null;
        show(f, p.board());
        if (fresh && f.layout != null) sound(f, SoundEvents.BOOK_PAGE_TURN, 0.35F, 1.35F);
    }

    @Override
    public void touch(Net.Touch p) {
        Figure f = at(p.entity());
        if (f == null) return;
        try {
            if (f.touch(p.at(), p.fill() & 255, p.value(), p.clicks())) click(f);
        } catch (RuntimeException e) {
            broken(f, e);
        }
    }

    /** An item or a word of another mod that cannot be read must not cost us the connection: then there is just the icon. */
    private static void show(Figure f, Board board) {
        try {
            f.board(board);
        } catch (RuntimeException e) {
            broken(f, e);
        }
    }

    private static void broken(Figure f, RuntimeException e) {
        f.layout(null);
        SKM4Peek.LOG.debug("Could not lay out a board", e);
    }

    /** After a change of language or resource packs the words on the boards are old ones. */
    static void readAgain() {
        for (Figure f : FIGURES.values()) if (f.board != null) show(f, f.board);
    }

    @Override
    public void moved(Net.Moved p) {
        Figure f = at(p.entity());
        if (f != null) Flights.add(f, p);
    }

    @Override
    public void said(Net.Said p) {
        Boxes.add(p);
    }

    static void click(Figure f) {
        long now = System.currentTimeMillis();
        if (now - f.lastClickSound < 110) return;
        f.lastClickSound = now;
        sound(f, SoundEvents.UI_BUTTON_CLICK.value(), 0.12F, 1.7F);
    }

    static void sound(Figure f, net.minecraft.sounds.SoundEvent sound, float volume, float pitch) {
        double v = PeekSettings.SOUNDS.get() * volume;
        if (v <= 0 || f.player == Minecraft.getInstance().player || hidden(f.player)) return;
        Minecraft.getInstance().level.playLocalSound(f.player.getX(), f.player.getY() + 1.1, f.player.getZ(), sound, SoundSource.PLAYERS, (float) v, pitch, false);
    }

    // ---- ourselves, from outside ----

    static void myself(LocalPlayer me, Net.Doing doing, AbstractContainerScreen<?> screen, Net.MyHand hand) {
        Figure f = make(me);
        Kind kind = Kind.of(doing.kind());
        ItemStack icon = ItemStack.EMPTY;
        f.state(kind == Kind.BLOCKED ? Kind.OTHER : kind, doing.flags(), icon);
        if (screen == null) {
            if (f.layout != null && f.board == null) f.layout(null);
        } else if (f.layout != null) {
            var slots = screen.getMenu().slots;
            for (int i = 0; i < f.items.length && i < slots.size(); i++) {
                ItemStack now = slots.get(i).getItem();
                if (f.items[i] != now && !ItemStack.matches(now, f.items[i])) {
                    f.items[i] = now.copy();
                    f.dirty = true;
                }
            }
            ItemStack held = screen.getMenu().getCarried();
            if (!ItemStack.matches(held, f.carried)) {
                f.carried = held.copy();
                f.dirty = true;
            }
        }
        if (f.board == null) f.hand(hand.x(), hand.y(), hand.clicks(), hand.keys());
    }

    static void myBoard(LocalPlayer me, Board board, byte clicks) {
        if (board == null) {
            Figure f = of(me);
            if (f != null && f.board != null) f.layout(null);
            return;
        }
        Figure f = make(me);
        if (!board.same(f.board)) show(f, board);
        if (f.board != null) f.touch(board.at(), board.pointed() == null ? 0 : board.pointed().fill(), board.pointed() == null ? null : board.pointed().value(), clicks);
    }

    static void myPanel(LocalPlayer me, PanelLayout layout) {
        Figure f = make(me);
        if (layout.own != null) for (int i = 0; i < layout.own.length; i++) layout.own[i] = ShownItem.of(layout.own[i], me.registryAccess());
        if (f.layout != null && layout.own == null && f.layout.menu == layout.menu && f.layout.textures.equals(layout.textures) && f.layout.ops.equals(layout.ops)
                && java.util.Arrays.equals(f.layout.slots, layout.slots) && same(f.layout.drawn, layout.drawn)) return;
        f.layout(layout);
    }

    private static boolean same(List<PanelLayout.Drawn> a, List<PanelLayout.Drawn> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) {
            var p = a.get(i);
            var q = b.get(i);
            if (p.x() != q.x() || p.y() != q.y() || !ItemStack.matches(p.item(), q.item())) return false;
        }
        return true;
    }

    static void notMyself(LocalPlayer me) {
        Figure f = FIGURES.get(me.getUUID());
        if (f != null && (f.layout != null || f.kind != Kind.NONE || f.flags != 0)) {
            f.layout(null);
            f.state(Kind.NONE, (byte) 0, ItemStack.EMPTY);
        }
    }

    static boolean hidden(AbstractClientPlayer p) {
        Minecraft mc = Minecraft.getInstance();
        // Also when a spectator looks out of somebody else's eyes
        if ((p == mc.player || p == mc.getCameraEntity()) && mc.options.getCameraType().isFirstPerson()) return true;
        if (p != mc.player && !PLAIN.contains(p.getUUID())) return true;
        return p.isInvisible() || p.isSpectator() || Compat.arrested(p);
    }

    // ---- once per frame, before the world is drawn ----

    static void frame() {
        Minecraft mc = Minecraft.getInstance();
        long nano = System.nanoTime();
        float dt = (float) (Math.min(0.1, (nano - last) / 1e9) * PeekClient.CLOCK);
        last = nano;
        SEEN.clear();
        if (world() == null || mc.player == null) return;
        // Whoever comes into view may have been away or typing for a long time already
        if (!STATES.isEmpty()) for (AbstractClientPlayer p : level.players()) if (p != mc.player && STATES.containsKey(p.getUUID()) && of(p) == null) make(p);
        if (FIGURES.isEmpty()) return;
        long now = System.currentTimeMillis();
        var eye = mc.gameRenderer.getMainCamera().getPosition();
        int icons = PeekSettings.ICON_RANGE.get();
        boolean panels = PeekSettings.PANELS.get();
        for (var it = FIGURES.values().iterator(); it.hasNext(); ) {
            Figure f = it.next();
            AbstractClientPlayer p = f.player;
            if (p.isRemoved() || p.level() != level) {
                PanelTexture.free(f);
                it.remove();
                continue;
            }
            f.distance = Math.sqrt(p.distanceToSqr(eye));
            f.hidden = hidden(p);
            boolean panel = panels && !f.hidden && f.layout != null;
            f.card = panels && !f.hidden && f.distance < icons && f.card(now, f.distance < 20);
            f.step(dt, panel, f.card);
            f.seen = !f.resting();
            if (f.show == 0) PanelTexture.free(f);
            if (f.seen) SEEN.add(f);
        }
        SEEN.sort(Comparator.comparingDouble(f -> f.distance));
        PanelPainter.compose(SEEN);
        Flights.step(dt);
    }
}
