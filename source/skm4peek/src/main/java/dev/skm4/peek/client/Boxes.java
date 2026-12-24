package dev.skm4.peek.client;

import dev.skm4.peek.Net;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.ChatVisiblity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What players write in the chat, in a box over their heads. The boxes belong to the screen and not to the world: a cave ceiling cannot cut them, they
 * are always whole and never lie on top of each other. Of somebody out of sight there is only the chat itself.
 */
final class Boxes {
    private static final int WIDTH = 150, ROWS = 3, PAD_X = 6, PAD_Y = 4, ROW = 10, TAIL = 4;
    private static final int PAPER = 0xF4F6F8FC, EDGE = 0xFF2C303A, INK = 0xFF1E222B, FAINT = 0xFF8A93A3;
    private static final Map<UUID, Speaker> SPEAKERS = new HashMap<>();
    private static final Matrix4f VIEW = new Matrix4f();
    private static Vec3 eye = Vec3.ZERO;
    private static boolean ready;
    private static long lastFrame;

    /** One thing said. Long ones are cut into pages of a few rows, like the subtitles of a film. */
    private static final class Line {
        final long since, until;
        final List<List<FormattedCharSequence>> pages;

        Line(String text, long now) {
            pages = cut(Minecraft.getInstance().font.split(Component.literal(text), WIDTH), ROWS);
            // About as long as it takes to read it, and a moment to look over
            since = now;
            until = now + Math.max(1800 + 65L * text.length(), 1600L * pages.size());
        }

        private static List<List<FormattedCharSequence>> cut(List<FormattedCharSequence> rows, int most) {
            List<List<FormattedCharSequence>> out = new ArrayList<>();
            for (int i = 0; i < rows.size(); i += most) out.add(rows.subList(i, Math.min(rows.size(), i + most)));
            return out;
        }

        List<FormattedCharSequence> now(long now) {
            return pages.get((int) Math.clamp((now - since) * pages.size() / Math.max(1, until - since), 0, pages.size() - 1));
        }

        /** Comes quickly, goes softly. */
        float strength(long now) {
            return Math.clamp(Math.min((now - since) / 120F, (until - now) / 350F), 0F, 1F);
        }
    }

    private static final class Speaker {
        final UUID id;
        final List<Line> lines = new ArrayList<>();
        boolean clear; // nothing stands between the camera and this player
        long looked;
        // where the box is, and where it has to move to make room
        float x, y, w, h, scale, shiftX, shiftY, head;
        double distance;
        boolean boxed;

        Speaker(UUID id) {
            this.id = id;
        }
    }

    private Boxes() {}

    static void clear() {
        SPEAKERS.clear();
    }

    static void add(Net.Said p) {
        Minecraft mc = Minecraft.getInstance();
        if (!PeekSettings.BOXES.get() || mc.font.width(p.text()) < 2 || mc.isBlocked(p.player()) || mc.options.chatVisibility().get() != ChatVisiblity.FULL) return;
        Speaker s = SPEAKERS.computeIfAbsent(p.player(), Speaker::new);
        // The last two things somebody said are enough
        while (s.lines.size() >= 2) s.lines.removeFirst();
        s.lines.add(new Line(p.text(), System.currentTimeMillis()));
    }

    /** The dots of the typing bubble make room for real words. */
    static boolean over(UUID player) {
        Speaker s = SPEAKERS.get(player);
        return s != null && s.boxed && !s.lines.isEmpty();
    }

    /** While the world is drawn: remember how it is seen, so that the boxes sit exactly over the heads of this very frame. */
    static void seen(Matrix4f view, Matrix4f projection, Vec3 camera) {
        if (SPEAKERS.isEmpty()) return;
        projection.mul(view, VIEW);
        eye = camera;
        ready = true;
    }

    static void draw(GuiGraphics g, DeltaTracker delta) {
        if (SPEAKERS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        long now = System.currentTimeMillis();
        SPEAKERS.values().removeIf(s -> {
            s.lines.removeIf(l -> now >= l.until);
            return s.lines.isEmpty();
        });
        if (mc.level == null || !ready || mc.options.hideGui || g.guiWidth() < 40 || g.guiHeight() < 40) return; // a window dragged almost shut
        ready = false;
        float dt = Math.min(0.1F, (now - lastFrame) / 1000F), follow = 1 - (float) Math.exp(-dt * 14);
        lastFrame = now;
        float partial = delta.getGameTimeDeltaPartialTick(true);
        List<Speaker> boxes = new ArrayList<>();
        for (Speaker s : SPEAKERS.values()) {
            AbstractClientPlayer p = mc.level.getPlayerByUUID(s.id) instanceof AbstractClientPlayer c ? c : null;
            s.boxed = p != null && !Peers.hidden(p) && place(s, p, partial, now, g.guiWidth(), g.guiHeight());
            if (s.boxed) boxes.add(s);
        }
        boxes.sort(Comparator.comparingDouble(s -> s.distance));
        List<Speaker> done = new ArrayList<>();
        for (Speaker s : boxes) {
            float x = s.x, y = s.y;
            if (makeRoom(s, done, g.guiWidth())) {
                done.add(s);
                // Nobody's box jumps: only the part that makes room moves, and it moves softly
                s.shiftX += (s.x - x - s.shiftX) * follow;
                s.shiftY += (s.y - y - s.shiftY) * follow;
                s.x = x + s.shiftX;
                s.y = y + s.shiftY;
            } else s.boxed = false;
        }
        if (done.isEmpty()) return;
        // In one go: otherwise every little rectangle would be a trip to the graphics card of its own
        g.drawManaged(() -> {
            for (Speaker s : done) box(g, s, now);
        });
    }

    /** Where the box should be. False if this player is not to be seen from here. */
    private static boolean place(Speaker s, AbstractClientPlayer p, float partial, long now, int screenW, int screenH) {
        Vec3 at = p.getPosition(partial);
        double height = p.getBbHeight();
        s.distance = at.add(0, height * 0.8, 0).distanceTo(eye);
        if (s.distance > 64) return false;
        if (now - s.looked > 150) {
            s.looked = now;
            s.clear = clear(p, at.add(0, height * 0.9, 0)) || clear(p, at.add(0, height * 0.5, 0));
        }
        if (!s.clear) return false;
        // Over the name, which hangs half a block over the head
        Vector4f v = VIEW.transform(new Vector4f((float) (at.x - eye.x), (float) (at.y + height + 0.72 - eye.y), (float) (at.z - eye.z), 1));
        Vector4f head = VIEW.transform(new Vector4f((float) (at.x - eye.x), (float) (at.y + height * 0.85 - eye.y), (float) (at.z - eye.z), 1));
        if (head.w <= 0.05F || Math.abs(head.x / head.w) > 1.15F || Math.abs(head.y / head.w) > 1.3F) return false;
        // Very close by the point over the head can lie behind the camera, although the player is in view
        float px = (head.x / head.w * 0.5F + 0.5F) * screenW, py = v.w <= 0.05F ? 0 : (0.5F - v.y / v.w * 0.5F) * screenH;
        s.head = px;
        s.scale = (float) (Math.clamp(9 / (s.distance + 5), 0.55, 1.1) * PeekSettings.BOX_SIZE.get());
        int w = 16, rows = 0; // room for the tail, however short the word
        Font font = Minecraft.getInstance().font;
        for (Line l : s.lines) {
            for (FormattedCharSequence row : l.now(now)) {
                w = Math.max(w, font.width(row));
                rows++;
            }
        }
        w += 2 * PAD_X;
        int h = rows * ROW - 1 + 2 * PAD_Y + (s.lines.size() - 1) * 3;
        s.scale = Math.min(s.scale, Math.min((screenW - 8F) / w, (screenH - 8F) / (h + TAIL)));
        s.w = w * s.scale;
        s.h = h * s.scale;
        // Always whole and on the screen, also in a tunnel where the head is as good as at the ceiling
        s.x = Math.clamp(px - s.w / 2, 4, Math.max(4, screenW - 4 - s.w));
        s.y = Math.clamp(py - s.h - TAIL * s.scale, 4, Math.max(4, screenH - 62 - s.h));
        return true;
    }

    private static boolean clear(AbstractClientPlayer p, Vec3 to) {
        return p.level().clip(new ClipContext(eye, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p)).getType() == HitResult.Type.MISS;
    }

    /** The nearer ones have the first choice. The others move up, and if there is no room, to the side. */
    private static boolean makeRoom(Speaker s, List<Speaker> done, int screenW) {
        float x = s.x, y = s.y;
        for (int i = 0; i < 6; i++) {
            Speaker other = meets(s, done);
            if (other == null) return true;
            s.y = other.y - s.h - (TAIL + 2) * s.scale;
            if (s.y >= 4) continue;
            s.y = y;
            boolean right = x + s.w / 2 >= other.x + other.w / 2;
            s.x = right ? other.x + other.w + 3 : other.x - s.w - 3;
            if (s.x < 4 || s.x + s.w > screenW - 4) return false;
        }
        return meets(s, done) == null;
    }

    private static Speaker meets(Speaker s, List<Speaker> done) {
        for (Speaker o : done) if (s.x < o.x + o.w + 1 && o.x < s.x + s.w + 1 && s.y < o.y + o.h + 1 && o.y < s.y + s.h + 1) return o;
        return null;
    }

    private static void box(GuiGraphics g, Speaker s, long now) {
        Font font = Minecraft.getInstance().font;
        float strength = 0;
        for (Line l : s.lines) strength = Math.max(strength, l.strength(now));
        if (strength <= 0.05F) return;
        int w = Math.round(s.w / s.scale), h = Math.round(s.h / s.scale);
        g.pose().pushPose();
        // It grows out of its tail
        float open = 0.7F + 0.3F * Figure.ease(strength);
        g.pose().translate(s.x + Math.clamp(s.head - s.x, 0, s.w) * (1 - open), s.y + s.h * (1 - open), 0);
        g.pose().scale(s.scale * open, s.scale * open, 1);
        int edge = fade(EDGE, strength), paper = fade(PAPER, strength);
        g.fill(2, 0, w - 2, 1, edge);
        g.fill(1, 1, 2, 2, edge);
        g.fill(w - 2, 1, w - 1, 2, edge);
        g.fill(0, 2, 1, h - 2, edge);
        g.fill(w - 1, 2, w, h - 2, edge);
        g.fill(1, h - 2, 2, h - 1, edge);
        g.fill(w - 2, h - 2, w - 1, h - 1, edge);
        g.fill(2, h - 1, w - 2, h, edge);
        g.fill(2, 1, w - 2, 2, paper);
        g.fill(1, 2, w - 1, h - 2, paper);
        g.fill(2, h - 2, w - 2, h - 1, paper);
        int m = Math.clamp(Math.round((s.head - s.x) / s.scale), 7, w - 7); // the tail points at whoever says it, wherever the box had to go
        g.fill(m - 3, h - 1, m + 3, h, paper);
        for (int i = 0; i < TAIL - 1; i++) {
            g.fill(m - 3 + i, h + i, m + 3 - i, h + i + 1, paper);
            g.fill(m - 4 + i, h + i, m - 3 + i, h + i + 1, edge);
            g.fill(m + 3 - i, h + i, m + 4 - i, h + i + 1, edge);
        }
        g.fill(m - 1, h + TAIL - 1, m + 1, h + TAIL, edge);
        int y = PAD_Y + 1;
        for (int i = 0; i < s.lines.size(); i++) {
            Line l = s.lines.get(i);
            int ink = fade(i < s.lines.size() - 1 ? FAINT : INK, strength);
            for (FormattedCharSequence row : l.now(now)) {
                g.drawString(font, row, (w - font.width(row)) / 2, y, ink, false);
                y += ROW;
            }
            y += 3;
        }
        g.pose().popPose();
    }

    private static int fade(int argb, float strength) {
        return Math.max(5, Math.round((argb >>> 24) * strength)) << 24 | argb & 0xFFFFFF;
    }
}
