package dev.skm4.peek.client;

import dev.skm4.peek.Kind;
import dev.skm4.peek.Net;
import dev.skm4.peek.PanelLayout;
import dev.skm4.peek.SKM4Peek;
import io.netty.buffer.Unpooled;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.connection.ConnectionType;

import java.util.Arrays;

/** Tells the server what this player is doing. Text is never read or sent, only that a key was pressed. */
final class Reporter {
    private static final int IDLE_AFTER = 5 * 60 * 1000;
    static boolean watched;
    static byte clicks, keys;
    private static long lastKey, lastInput = System.currentTimeMillis(), lastPanel;
    private static Screen typedIn;
    /** The last layout without its background: if only that changed, it is a flame or an arrow moving, and twice a second is enough. */
    private static PanelLayout lastSent;
    private static double lastMouseX, lastMouseY;
    private static Net.Doing sent;
    private static Net.Wishes wishes;
    private static byte[] sentLayout;
    private static Screen layoutScreen;
    private static Net.MyHand sentHand;
    private static int tick;

    private Reporter() {}

    static void reset() {
        watched = false;
        sent = null;
        wishes = null;
        sentLayout = null;
        layoutScreen = null;
        typedIn = null;
        lastSent = null;
        sentHand = null;
        lastInput = System.currentTimeMillis();
        Recorder.take();
    }

    static void input() {
        lastInput = System.currentTimeMillis();
    }

    static void click() {
        clicks++;
        input();
    }

    /** A key in a screen counts as typing when it goes into a text box, a sign or a book. Commands do not count: they are nobody's business. */
    static void key(Screen screen) {
        input();
        if (command(screen)) return;
        Kind kind = Screens.of(screen).kind();
        // Nobody needs to know how long a password is
        if (kind == Kind.BLOCKED || (kind == Kind.NONE && !(screen instanceof ChatScreen))) return;
        if (screen instanceof ChatScreen || kind == Kind.WRITING || screen.getFocused() instanceof EditBox) {
            keys++;
            typedIn = screen;
            lastKey = System.currentTimeMillis();
        }
    }

    private static boolean command(Screen screen) {
        return screen instanceof ChatScreen chat && chat.input != null && chat.input.getValue().startsWith("/");
    }

    private static boolean outside() {
        Minecraft mc = Minecraft.getInstance();
        return PeekSettings.MYSELF.get() && !mc.options.getCameraType().isFirstPerson();
    }

    /** Whether this screen should be written down right now. */
    static boolean wanted(AbstractContainerScreen<?> screen) {
        if (!Screens.of(screen).panel()) return false;
        return outside() || (watched && PeekSettings.SHARE.get() == PeekSettings.Share.EVERYTHING);
    }

    static void send(CustomPacketPayload payload) {
        var connection = Minecraft.getInstance().getConnection();
        if (connection != null && connection.hasChannel(payload.type())) connection.send(payload);
    }

    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || mc.getConnection() == null) return;
        tick++;
        long now = System.currentTimeMillis();
        Net.Wishes w = new Net.Wishes((byte) PeekSettings.SHARE.get().ordinal(), PeekSettings.PANELS.get(), PeekSettings.BOXES.get());
        if (!w.equals(wishes)) send(wishes = w);

        double mx = mc.mouseHandler.xpos(), my = mc.mouseHandler.ypos();
        if (Math.abs(mx - lastMouseX) + Math.abs(my - lastMouseY) > 1.5 || player.input.getMoveVector().lengthSquared() > 0) input();
        lastMouseX = mx;
        lastMouseY = my;

        Screens.What what = Screens.of(mc.screen);
        byte flags = 0;
        if (mc.screen != null && mc.screen == typedIn && now - lastKey < 2500 && !command(mc.screen)) flags |= Net.Doing.TYPING;
        else typedIn = null;
        if (now - lastInput > IDLE_AFTER || Compat.afk()) flags |= Net.Doing.IDLE;
        // The game opens a chat by itself for everybody in bed; that counts only when they write something.
        Kind kind = command(mc.screen) ? Kind.OTHER : what.kind() == Kind.NONE && typedIn != null ? Kind.CHAT : what.kind();
        Net.Doing doing = new Net.Doing((byte) kind.ordinal(), flags);
        if (!doing.equals(sent)) send(sent = doing);

        boolean mine = outside();
        AbstractContainerScreen<?> box = mc.screen instanceof AbstractContainerScreen<?> s && what.panel() ? s : null;
        if (box == null || !(watched || mine)) {
            if (sentLayout != null) {
                sentLayout = null;
                send(new Net.MyPanel(null));
            }
            Recorder.take();
        } else panel(player, box);
        boolean typing = (flags & Net.Doing.TYPING) != 0;
        if (watched && PeekSettings.SHARE.get() != PeekSettings.Share.NOTHING && (sentLayout != null || typing) && tick % 2 == 0) {
            Net.MyHand hand = hand(mc, box);
            if (!hand.equals(sentHand)) send(sentHand = hand);
        }
        if (mine) Peers.myself(player, doing, box, hand(mc, box));
        else Peers.notMyself(player);
    }

    private static Net.MyHand hand(Minecraft mc, AbstractContainerScreen<?> box) {
        if (box == null) return new Net.MyHand((short) 0, (short) 0, clicks, keys);
        double k = mc.getWindow().getGuiScaledWidth() / (double) Math.max(1, mc.getWindow().getScreenWidth());
        double x = mc.mouseHandler.xpos() * k - box.getGuiLeft(), y = mc.mouseHandler.ypos() * k - box.getGuiTop();
        return new Net.MyHand((short) Math.clamp(Math.round(x), -60, box.getXSize() + 60), (short) Math.clamp(Math.round(y), -60, box.getYSize() + 60), clicks, keys);
    }

    private static void panel(LocalPlayer player, AbstractContainerScreen<?> screen) {
        PanelLayout layout = Recorder.take();
        if (layout == null) return;
        if (outside()) Peers.myPanel(player, layout);
        if (!watched || PeekSettings.SHARE.get() != PeekSettings.Share.EVERYTHING) return;
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(1024), player.registryAccess(), ConnectionType.NEOFORGE);
        try {
            layout.write(buf);
            byte[] bytes = Arrays.copyOf(buf.array(), buf.writerIndex());
            // Only when something looks different: a chest is sent once, a furnace a few times while it burns.
            if (screen == layoutScreen && Arrays.equals(bytes, sentLayout)) return;
            if (bytes.length > 24000) return;
            long now = System.currentTimeMillis();
            if (screen == layoutScreen && lastSent != null && now - lastPanel < 500 && layout.moves(lastSent)) return;
            layoutScreen = screen;
            lastSent = layout;
            lastPanel = now;
            sentLayout = bytes;
            send(new Net.MyPanel(layout));
        } catch (RuntimeException e) {
            // An item of another mod that cannot be written: no panel this time
            SKM4Peek.LOG.debug("Could not write down {}", screen, e);
        } finally {
            buf.release();
        }
    }

    static void watched(boolean now) {
        watched = now;
        if (now) {
            sentLayout = null;
            sentHand = null;
            lastSent = null;
            Recorder.again();
        }
    }
}
