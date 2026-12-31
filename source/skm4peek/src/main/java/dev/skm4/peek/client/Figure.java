package dev.skm4.peek.client;

import dev.skm4.peek.Board;
import dev.skm4.peek.Kind;
import dev.skm4.peek.Net;
import dev.skm4.peek.PanelLayout;
import dev.skm4.peek.Words;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Arrays;

/** One player as seen by us: what we were told, and where the animation is. */
final class Figure {
    final AbstractClientPlayer player;
    // told by the server
    Kind kind = Kind.NONE;
    byte flags;
    ItemStack icon = ItemStack.EMPTY;
    long kindSince;
    PanelLayout layout;
    /** What the layout was made of, if it is not a container; else null. */
    Board board;
    private int firstRow;
    ItemStack[] items = new ItemStack[0];
    ItemStack carried = ItemStack.EMPTY;
    float handX, handY;
    boolean hand;
    byte clicks, keys;
    boolean told; // clicks and keys known, so the next change is a real one

    // animation, moved along once per frame
    float x, y;          // the hand, following handX/handY smoothly
    float show;          // hologram 0..1
    float arms;          // arm pose 0..1
    float typingArms;
    float bubble, sleep;
    float tap;           // the click just now, 1..0
    float keyRight, keyLeft;
    boolean leftNext;
    float beat;          // until the next key of somebody whose keys nobody counts
    float crouch;
    /** The camera is on the player's far side, so the panel is composed the other way round. */
    boolean behind;

    // drawing
    PanelTexture panel;  // the layout, or null while only an icon is shown
    boolean dirty = true;
    boolean seen;        // near enough to draw this frame
    boolean hidden;      // nothing of this player may be noticed: invisible, disguised, arrested, or ourselves in first person
    boolean card;        // the icon card is wanted, not the panel
    boolean pictured;    // the picture shows the panel; otherwise the card
    long layoutGone;     // when the last panel was taken away
    float pw = 176, ph = 166, unit = 0.0047F; // size of the last panel, which the hands remember while it folds up
    boolean sheet;       // the last panel was a board: those hang a little larger, so that one can read them
    double distance;
    long lastClickSound;

    Figure(AbstractClientPlayer player) {
        this.player = player;
    }

    boolean typing() {
        return (flags & Net.Doing.TYPING) != 0;
    }

    boolean idle() {
        return (flags & Net.Doing.IDLE) != 0;
    }

    void state(Kind kind, byte flags, ItemStack icon) {
        if (kind != this.kind) kindSince = System.currentTimeMillis();
        ItemStack shown = icon.isEmpty() || icon.is(Items.AIR) ? kind.icon() : icon;
        if (kind != this.kind || !ItemStack.isSameItem(shown, this.icon)) dirty = true;
        this.kind = kind;
        this.flags = flags;
        this.icon = shown;
    }

    void board(Board next) {
        BoardSheet s = new BoardSheet(next, Reading.IT, board != null && board.kind() == next.kind() && board.tiles().size() == next.tiles().size() ? firstRow : -1);
        layout(s.out);
        board = next;
        sheet = true;
        firstRow = s.first;
        if (s.handX < 0) {
            hand = false;
            return;
        }
        handX = s.handX;
        handY = s.handY;
        if (!hand) {
            x = handX;
            y = handY;
        }
        hand = true;
    }

    /** Something else on the same board. Returns true for a fresh click. */
    boolean touch(int at, int fill, Words value, byte clicks) {
        if (board == null) return false;
        Board now = board.touched(at, fill, value);
        if (!now.same(board)) board(now);
        boolean click = told && clicks != this.clicks;
        this.clicks = clicks;
        told = true;
        if (click) tap = 1;
        return click;
    }

    void layout(PanelLayout next) {
        board = null;
        if (next == null) {
            if (layout != null) layoutGone = System.currentTimeMillis();
            layout = null; // the texture stays while the panel folds up
            hand = false;
            carried = ItemStack.EMPTY;
            return;
        }
        if (layout == null || layout.menu != next.menu) {
            carried = ItemStack.EMPTY;
            items = new ItemStack[next.slotCount()];
            Arrays.fill(items, ItemStack.EMPTY);
            if (!hand) {
                x = handX = next.width / 2F;
                y = handY = next.height * 0.45F;
            }
        } else if (items.length != next.slotCount()) {
            int n = items.length;
            items = Arrays.copyOf(items, next.slotCount());
            for (int i = n; i < items.length; i++) items[i] = ItemStack.EMPTY;
        }
        if (next.own != null) items = next.own;
        layout = next;
        sheet = false;
        pw = next.width;
        ph = next.height;
        dirty = true;
    }

    void contents(boolean all, int[] slots, ItemStack[] now) {
        if (all) {
            Arrays.fill(items, ItemStack.EMPTY);
            carried = ItemStack.EMPTY;
        }
        for (int i = 0; i < slots.length; i++) {
            if (slots[i] == 0) {
                carried = now[i];
                dirty = true;
            }
            else if (slots[i] > 0 && slots[i] <= items.length) {
                items[slots[i] - 1] = now[i];
                dirty = true;
            }
        }
        if (all) dirty = true;
    }

    /** Returns true for a fresh click. */
    boolean hand(float hx, float hy, byte clicks, byte keys) {
        handX = hx;
        handY = hy;
        if (!hand && layout != null) {
            x = hx;
            y = hy;
        }
        hand = true;
        boolean click = told && clicks != this.clicks;
        int typed = told ? (byte) (keys - this.keys) : 0;
        this.clicks = clicks;
        this.keys = keys;
        told = true;
        if (click) tap = 1;
        if (typed > 0) {
            // One hand after the other; when several keys come in one message, both.
            if (typed > 1 || !leftNext) keyRight = 1;
            if (typed > 1 || leftNext) keyLeft = 1;
            leftNext = !leftNext;
        }
        return click;
    }

    /** What stands in front of the player: the panel itself, or a small card with an icon. */
    boolean card(long now, boolean near) {
        if (layout != null || kind == Kind.NONE || kind == Kind.CHAT || idle()) return false;
        // Close by, the panel usually follows within a moment; do not flash the icon first. And let the last panel fold up before the card comes out.
        return now - kindSince > (near ? 450 : 150) && now - layoutGone > 250;
    }

    void step(float dt, boolean wantPanel, boolean wantCard) {
        if (hidden) {
            show = arms = typingArms = bubble = sleep = tap = keyRight = keyLeft = 0;
            return;
        }
        boolean crouching = player.isCrouching();
        crouch = towards(crouch, crouching ? 1 : 0, dt * 8);
        float follow = 1 - (float) Math.exp(-dt * 16);
        x += (handX - x) * follow;
        y += (handY - y) * follow;
        show = towards(show, wantPanel || wantCard ? 1 : 0, dt * (wantPanel || wantCard ? 4.2F : 6F));
        boolean poseable = !player.isSleeping() && !player.isVisuallySwimming() && !player.isFallFlying() && !player.swinging && !player.isUsingItem();
        boolean typing = typing() && !idle();
        arms = towards(arms, poseable && !typing && wantPanel ? 1 : 0, dt * 5);
        typingArms = towards(typingArms, poseable && (typing || (kind == Kind.WRITING && !idle())) ? 1 : 0, dt * 5);
        bubble = towards(bubble, (typing || kind == Kind.CHAT) && !idle() ? 1 : 0, dt * 7);
        sleep = towards(sleep, idle() ? 1 : 0, dt * 2);
        if (typing && kind != Kind.CHAT && kind != Kind.WRITING) tapping(dt);
        tap = towards(tap, 0, dt * 7);
        keyRight = towards(keyRight, 0, dt * 9);
        keyLeft = towards(keyLeft, 0, dt * 9);
    }

    /** Somewhere else than in chat, signs and books only the typing is told, not the keys: then the hands take turns by themselves. */
    private void tapping(float dt) {
        beat -= dt;
        if (beat > 0) return;
        beat = 0.19F;
        if (leftNext) keyLeft = 1;
        else keyRight = 1;
        leftNext = !leftNext;
    }

    boolean resting() {
        return show == 0 && arms == 0 && typingArms == 0 && bubble == 0 && sleep == 0;
    }

    private static float towards(float v, float goal, float by) {
        return v < goal ? Math.min(goal, v + by) : Math.max(goal, v - by);
    }

    static float ease(float t) {
        return t * t * (3 - 2 * t);
    }

    /** A little too far, then back. */
    static float spring(float t) {
        float u = t - 1;
        return 1 + 2.2F * u * u * u + 1.2F * u * u;
    }
}
