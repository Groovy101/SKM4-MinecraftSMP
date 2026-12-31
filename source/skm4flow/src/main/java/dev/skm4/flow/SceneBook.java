package dev.skm4.flow;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Out of a book: its pages flip faster and faster until the drawing on them is real. The upgrade is a giant pop-up book with a whole school of paper in it. */
final class SceneBook extends Scene {
    private final boolean big;

    SceneBook(boolean big) {
        super(big ? "popup" : "book", big ? 104 : 64, big ? 40 : 34);
        this.big = big;
        way = big ? new Folded() : new Wiped();
    }

    /** How somebody leaves who came like this. */
    private final Scene way;

    @Override Scene exit() { return way; }

    /** One pixel. Everything here is measured in them. */
    private static final float P = 1 / 16F;
    private static final int LEATHER = 0x8E2430, DEEP = 0x6B1823, PAGE = 0xFFF4DA, OLD = 0xE4D3AC, INK = 0x4A4038, CUT = 0xFFFFFF;

    /** The numbers of 40 pieces that fly: direction, reach, height, size, spin, colour. Always the same ones. */
    private static final float[][] BITS = new float[40][6];
    static {
        RandomSource r = RandomSource.create(77);
        for (int i = 0; i < BITS.length; i++) {
            BITS[i][0] = (i + r.nextFloat() * 0.8F) / BITS.length * Mth.TWO_PI * 5;
            for (int j = 1; j < 6; j++) BITS[i][j] = r.nextFloat();
        }
    }

    @Override float far() { return big ? 4.9F : 4.2F; }

    @Override float wide() { return big ? 6 : 5; }

    @Override int stay() { return big ? 32 : 26; }

    @Override void figure(float t, Room room, Doll d) { if (big) cutout(t, room, d); else drawn(t, room, d); }

    // ==== the flip book ==============================================================================

    /** It hits the ground, jumps up, stands open and flips; the drawing is finished, comes alive, stands; the book shuts, falls over and is gone. */
    private static final int THUD = 7, JUMP = 13, OPEN = 18, LAST = 41, POP = 44, LAND = 51, SHUT = 53, BLOWN = 59, TILT = 66, DOWN = 73, GONE = 86;
    /** How thick all the pages are together, in pixels, and how far the open covers come towards whoever looks, in degrees. */
    private static final int THICK = 5, LEAN = 16, PAGES = 18;
    private static final float[] STARTS = new float[PAGES], TAKES = new float[PAGES];
    static {
        // One after the other at first, each a little sooner than the one before, and at the end eight at once.
        float at = OPEN + 3.6F, wait = 2.8F;
        for (int i = 0; i < PAGES; i++) { STARTS[i] = at; TAKES[i] = 7 - 3 * i / (PAGES - 1F); at += wait; wait *= 0.86F; }
    }

    private static boolean tight(Room room) { return room.sides() < 2.2F || room.back() < 2 || room.up() < 2.7F; }

    private static int width(Room room) { return tight(room) ? 16 : 22; }

    private static int high(Room room) { return tight(room) ? 26 : 32; }

    /** Where the spine stands. The right page is behind the place of the figure. */
    private static float spineX(Room room) { return -width(room) * P * 0.48F; }

    private static float spineZ(Room room) { return tight(room) ? -Mth.clamp(room.back() - 0.12F, 0.35F, 0.72F) : -1.02F; }

    private static float small(Room room) { return tight(room) ? 0.75F : 0.875F; }

    /** How many of the pages are over on the left, 0 to 1. */
    private static float turned(float t) {
        float sum = 0;
        for (int i = 0; i < PAGES; i++) sum += part(t, STARTS[i], STARTS[i] + TAKES[i]);
        return sum / PAGES;
    }

    /** How far it is open. In the first moments it only snaps at the air. */
    private static float open(float t) {
        float snaps = 0;
        for (int i = 0; i < 3; i++) snaps += hop(t, THUD + 1.5F + i * 1.7F, THUD + 3.2F + i * 1.7F, 0.05F + 0.05F * i);
        return Math.max(snaps, Flow.pop(part(t, OPEN - 4, OPEN + 3))) * (1 - Flow.in(part(t, SHUT - 4, SHUT)));
    }

    /** The blow with which it shuts throws it to the side, so that one can read whose book it is. */
    private static float aside(float t) { return 0.5F * Flow.smooth(part(t, SHUT - 2, SHUT + 3)); }

    /** The whole book jumps with the pages. */
    private static float jig(float t) { return 0.03F * during(t, OPEN + 4, LAST + 3, 6) * Math.abs(Mth.sin(t * 1.35F)); }

    /** What the drawing does on each page: right arm, left arm, right leg, left leg, head to the side, and how high it jumps. */
    private static final float[][] POSES = {
            {14, 14, 6, 6, 0, 0}, {150, 14, 6, 6, 10, 0}, {118, 18, 6, 6, -8, 0}, {145, 145, 32, 32, 0, 0.13F}, {38, 38, 14, 14, 0, 0},
            {160, 62, 4, 38, 14, 0.04F}, {62, 160, 38, 4, -14, 0.04F}, {140, 140, 30, 30, 0, 0.15F}, {52, 52, 10, 10, 0, 0}};
    /** From when on each of them is seen: whenever a page goes, and later with every second one. */
    private static final float[] TURNS = {OPEN + 1, STARTS[0], STARTS[1], STARTS[2], STARTS[3], STARTS[4], STARTS[6], STARTS[8], STARTS[12]};

    private static float[] pose(float t) {
        int i = 0;
        while (i + 1 < TURNS.length && t >= TURNS[i + 1]) i++;
        return POSES[i];
    }

    private void drawn(float t, Room room, Doll d) {
        float small = small(room), slope = LEAN * Mth.DEG_TO_RAD, along = width(room) * P * 0.5F, over = (Math.max(1, THICK * (1 - turned(t))) + 0.8F) * P;
        float px = spineX(room) + along * Mth.cos(slope) - over * Mth.sin(slope), pz = spineZ(room) + along * Mth.sin(slope) + over * Mth.cos(slope);
        d.gone = t < TURNS[2];
        d.pivot = 0.9F;
        if (t < POP) {
            // Flat, and a new drawing with each page. Nothing in between: that is what a flip book looks like.
            float[] p = pose(t);
            d.x = px; d.z = pz;
            d.yaw = -LEAN;
            d.y = 2 * P + p[5] * small + jig(t);
            d.sx = d.sy = small;
            d.sz = 0.08F;
            d.st.lift = p[0]; d.st.leftOut = p[1]; d.st.rightApart = p[2]; d.st.leftApart = p[3]; d.st.headTilt = p[4];
            // Lines first, row after row from the feet up, then the colours in the same way.
            float line = (float) Math.floor(16 * part(t, TURNS[2] - 1, TURNS[4] + 1)) / 16, colour = (float) Math.floor(16 * part(t, TURNS[4] + 1, LAST)) / 16;
            d.motion = (c, q) -> {
                if (c.rise > line + 0.001F) { q.size = 0; return; }
                if (c.rise > colour) { q.white = 1; q.tint = 0xB4B0B8; }
            };
            // It has noticed something: about to come.
            float wants = ease(t, LAST + 1, POP);
            d.sy *= 1 - 0.14F * wants;
            d.sx *= 1 + 0.1F * wants;
            return;
        }
        // Round all at once, and out: it turns once in the air, so that one sees it from all sides.
        float way = part(t, POP, LAND), full = wobble(t, POP, 1.1F, 0.42F) * (1 - part(t, before - 4, before)), size = Mth.lerp(Flow.smooth(way), small, 1);
        d.x = px * (1 - way);
        d.z = pz * (1 - way);
        d.y = 2 * P * (1 - way) + hop(t, POP, LAND, Mth.clamp(room.up() - 2.4F, 0.15F, 0.75F));
        d.yaw = Mth.lerp(Flow.smooth(way), -LEAN, 360);
        if (t >= LAND) d.yaw = 0;
        float air = Mth.sin(way * Mth.PI), hit = wobble(t, LAND, 1.4F, 0.6F) * (1 - part(t, before - 3, before));
        d.squash(0.2F * hit - 0.1F * air);
        d.sx *= size; d.sy *= size;
        d.sz *= size * (1 - 0.92F * full);
        d.st.lift = d.st.leftOut = Math.max(150 * air, 52 * (1 - part(t, POP, POP + 3))) + 24 * hit;
        d.st.rightApart = d.st.leftApart = 26 * air;
        // The bang behind it, and then a page right in the face.
        float slap = wobble(t, SHUT + 2, 1.5F, 0.5F) * (1 - part(t, BLOWN - 2, BLOWN)), stiff = during(t, SHUT + 1, BLOWN, 2), blow = during(t, BLOWN - 3, BLOWN + 1, 2), snap = during(t, BLOWN, before - 0.5F, 2);
        d.st.headPitch = -16 * slap - 18 * blow + 15 * snap;
        d.st.lift += 20 * stiff;
        d.st.leftOut += 20 * stiff;
        d.pitch = -5 * slap;
        if (t >= before - 0.01F) d.rest();
    }

    /** To the bottom of the spine: x along the right cover, y up the spine, z to whoever reads. */
    private static void place(PoseStack ps, float t, Room room) {
        int w = width(room), h = high(room);
        float from = room.roofed() ? room.up() - 0.45F : 7, up = ease(t, JUMP, OPEN - 1), fall = part(t, 0, THUD), y = t < THUD ? from * (1 - fall * fall) : 0;
        // Lying: its middle is where it will stand. It squats before it jumps.
        float squat = 0.3F * during(t, JUMP - 3, JUMP + 1, 2), hit = wobble(t, THUD, 1.5F, 0.6F) * (1 - part(t, JUMP - 2, JUMP)), stands = wobble(t, OPEN, 1.3F, 0.5F), shut = wobble(t, SHUT, 1.4F, 0.4F);
        y += hop(t, THUD, THUD + 4, 0.14F) + hop(t, JUMP, OPEN, 0.8F) + jig(t) + hop(t, SHUT, SHUT + 4, 0.1F);
        ps.translate(spineX(room) - aside(t), y, spineZ(room) + (1 - up) * h * P * 0.5F);
        // Trembles, more and more, until it cannot hold it any longer.
        float shake = part(t, THUD + 2, JUMP) * (t < JUMP ? 1 : 0);
        ps.translate(0.03F * shake * Mth.sin(t * 5.1F), 0, 0.02F * shake * Mth.sin(t * 4.3F));
        if (t < THUD) { go(ps, w / 2F, 0, -h / 2F); ps.mulPose(Axis.YP.rotationDegrees(-70 * (1 - fall))); ps.mulPose(Axis.ZP.rotationDegrees(24 * (1 - fall))); go(ps, -w / 2F, 0, h / 2F); }
        // Falls over backwards at the end, as far as there is room.
        float most = (float) Math.toDegrees(Math.asin(Mth.clamp((room.back() + spineZ(room)) / (h * P), 0, 1))), over = most * (1 - drop(t, TILT, DOWN, 0.09F)) + 5 * wobble(t, SHUT + 1, 0.8F, 0.18F) * part(t, SHUT + 1, SHUT + 3) * (1 - part(t, TILT - 3, TILT));
        ps.mulPose(Axis.XP.rotationDegrees(-90 * (1 - up) - over + 12 * Mth.sin(up * Mth.PI)));
        // The back cover is a pixel thick, and must not go into the ground.
        ps.translate(0, 0, P * Math.max(1 - up, over / 90));
        ps.scale(1 + 0.05F * hit, 1 - 0.1F * stands - 0.07F * shut, Math.max(0.4F, 1 - (0.18F * hit + squat) * (1 - up)));
        float gone = part(t, GONE - 8, GONE);
        if (gone > 0) { float s = 1 + 0.12F * Mth.sin(Math.min(1, gone * 3) * Mth.PI) - Flow.in(gone); go(ps, w / 2F, h / 2F, 0); ps.scale(s, s, s); ps.mulPose(Axis.ZP.rotationDegrees(70 * gone * gone)); go(ps, -w / 2F, -h / 2F, 0); }
    }

    /** Turns the pose so that x runs along a page that is open so far: 0 to the right, 90 towards whoever reads, 180 to the left. */
    private static void leaf(PoseStack ps, float degrees) { ps.mulPose(Axis.YP.rotationDegrees(-degrees)); }

    private static void flipbook(PoseStack ps, VertexConsumer vc, Set s) {
        float t = s.t, open = open(t), p = turned(t);
        if (t >= GONE) return;
        int w = width(s.room), h = high(s.room), inside = inside(s.light, open);
        ps.pushPose();
        place(ps, t, s.room);
        float right = LEAN * Flow.clamp(open), left = (180 - LEAN) * open;
        tome(ps, vc, s, w, h, open, left, p, t >= SHUT - 4);
        if (open > 0.6F) {
            matchstick(ps, vc, t, w, right, Math.max(1, THICK * (1 - p)), inside);
            for (int i = 0; i < PAGES; i += s.few ? 2 : 1) {
                float k = part(t, STARTS[i], STARTS[i] + TAKES[i]);
                if (k <= 0 || k >= 1) continue;
                // Quickly off the drawing, and slowly down on the other side: so one sees what is on the next page.
                float gone = (0.6F - 0.3F * i / PAGES) / TAKES[i], q = (k - gone) / (1 - gone), at = q < 0 ? 0.5F * k / gone : 1 - 0.5F * (1 - q) * (1 - q);
                page(ps, vc, w, h, open, left, p, k, Mth.lerp(at, right, left), inside, i);
            }
        }
        ps.popPose();
        letters(ps, vc, s);
    }

    /** The paper is bright by itself as soon as the book is open. */
    private static int inside(int light, float open) { return Parts.lit(light, (int) (12 * Math.min(1, open * 3))); }

    /** The covers, the spine and both piles. open: 0 to 1, left: where the front cover is, degrees. p: how much lies on the left, 0 to 1. told: the name is on it. */
    private static void tome(PoseStack ps, VertexConsumer vc, Set s, int w, int h, float open, float left, float p, boolean told) {
        int light = s.light, inside = inside(light, open);
        float right = LEAN * Flow.clamp(open), back = 90 + 90 * Flow.clamp(open), rest = Math.max(1, THICK * (1 - p)), over = Math.min(THICK - 1, THICK * p), br = back * Mth.DEG_TO_RAD;
        float ax = THICK * Mth.cos(br), az = THICK * Mth.sin(br);
        ps.pushPose();
        leaf(ps, right);
        cover(ps, vc, w, h, -1, light);
        pages(ps, vc, w, h, 0, rest, inside);
        ps.popPose();
        // The spine, with its golden bands.
        ps.pushPose();
        leaf(ps, back);
        box(ps, vc, Tex.WOOL, 0, 0, 0, THICK, h, 1, light, DEEP);
        for (int i = 0; i < 3; i++) box(ps, vc, Tex.GOLD, -0.1F, 5 + i * (h - 12) / 2, 0.2F, THICK + 0.1F, 7 + i * (h - 12) / 2, 1.2F, light, CUT);
        ps.popPose();
        ps.pushPose();
        go(ps, ax, 0, az);
        leaf(ps, left);
        cover(ps, vc, w, h, 0, light);
        front(ps, vc, s, w, h, told);
        if (over > 0.05F) pages(ps, vc, w, h, -over, 0, inside);
        if (p > 0.1F && open > 0.2F) { go(ps, 0, 0, -over - 0.06F); writing(ps, vc, w, h, 0, inside, 0); }
        ps.popPose();
    }

    /** A page on its way from the right pile, k = 0, to the left one, k = 1. angle: how it stands there. i: which one, for its writing. */
    private static void page(PoseStack ps, VertexConsumer vc, int w, int h, float open, float left, float p, float k, float angle, int light, int i) {
        float rest = Math.max(1, THICK * (1 - p)), over = Math.min(THICK - 1, THICK * p), br = (90 + 90 * Flow.clamp(open)) * Mth.DEG_TO_RAD, rr = LEAN * Flow.clamp(open) * Mth.DEG_TO_RAD, lr = left * Mth.DEG_TO_RAD;
        float x0 = -(rest + 0.4F) * Mth.sin(rr), z0 = (rest + 0.4F) * Mth.cos(rr), x1 = THICK * Mth.cos(br) + (over + 0.4F) * Mth.sin(lr), z1 = THICK * Mth.sin(br) - (over + 0.4F) * Mth.cos(lr);
        // Darker the more it stands on edge.
        int paper = Parts.mix(PAGE, 0xC4B493, Mth.sin(angle * Mth.DEG_TO_RAD) * 0.8F);
        ps.pushPose();
        go(ps, Mth.lerp(k, x0, x1), 0, Mth.lerp(k, z0, z1));
        leaf(ps, angle);
        Parts.airy = true;
        box(ps, vc, Tex.SNOW, 0, 1, -0.15F, w - 1, h - 1, 0.15F, light, paper);
        Parts.airy = false;
        writing(ps, vc, w, h, -0.22F, light, i);
        writing(ps, vc, w, h, 0.22F, light, i + 3);
        ps.popPose();
    }

    private static void cover(PoseStack ps, VertexConsumer vc, int w, int h, float z, int light) {
        box(ps, vc, Tex.WOOL, 0, 0, z, w, h, z + 1, light, LEATHER);
        for (int i = 0; i < 2; i++) {
            float y = i == 0 ? -0.2F : h - 3.8F;
            box(ps, vc, Tex.GOLD, w - 3.8F, y, z - 0.2F, w + 0.2F, y + 4, z + 1.2F, light, CUT);
        }
    }

    /** A pile of pages, one pixel for each layer. */
    private static void pages(PoseStack ps, VertexConsumer vc, int w, int h, float z0, float z1, int light) {
        Parts.airy = true;
        for (float z = z0; z < z1 - 0.02F; z++) {
            boolean top = z == z0 && z0 < 0 || z1 > 0 && z + 1 >= z1 - 0.02F;
            box(ps, vc, Tex.SNOW, 0, 1, z, w - 1, h - 1, Math.min(z1, z + 1), light, top || Math.round(z - z0) % 2 == 0 ? PAGE : OLD);
        }
        Parts.airy = false;
    }

    /** Two golden lines, a star, and the name of whoever is in it. The name is only there when the story is told. */
    private static void front(PoseStack ps, VertexConsumer vc, Set s, int w, int h, boolean told) {
        float z = 1.08F, mid = w / 2;
        int light = s.light, shines = told ? Parts.lit(light, 13) : light;
        for (int y : new int[] {3, h - 13, h - 6}) print(ps, vc, Tex.GOLD, 1, y, w - 1, y + 1, z, light, CUT);
        int foot = 4 + (h - 25) / 2;
        for (int[] q : STAR) print(ps, vc, Tex.GOLD, mid + q[0], foot + q[1], mid + q[2], foot + q[3], z, shines, CUT);
        if (!told) return;
        // Letters of half a pixel; a long name goes into two lines.
        int n = s.name.length(), most = w / 2 - 1, cut = n <= most ? n : Math.min(most, (n + 1) / 2);
        for (int i = 0; i < (n > cut ? 2 : 1); i++) {
            ps.pushPose();
            go(ps, mid, h - 9 + (n > cut ? 1.5F - 3 * i : 0), z);
            letter(ps, vc, i == 0 ? s.name.substring(0, cut) : s.name.substring(cut, Math.min(n, 2 * cut)), 0.5F, shines, 0xFFE9A8);
            ps.popPose();
        }
    }

    private static final int[][] STAR = {{-1, 6, 1, 8}, {-4, 4, 4, 6}, {-3, 2, 3, 4}, {-3, 0, -1, 2}, {1, 0, 3, 2}};

    /** Letters on something upright, to be read from +z, around the origin. u: how large a square is, in pixels. */
    private static void letter(PoseStack ps, VertexConsumer vc, String text, float u, int light, int rgb) {
        ps.mulPose(Axis.ZP.rotationDegrees(180));
        ps.mulPose(Axis.XP.rotationDegrees(90));
        Parts.write(ps, vc, text, 0, 0, u * P, light, 0xFF000000 | rgb);
    }

    /** Lines of writing: a row of words, one pixel high. */
    private static void writing(PoseStack ps, VertexConsumer vc, int w, int h, float z, int light, int page) {
        for (int i = 0; i < 5; i++) {
            float y = h - 6 - i * 4, end = w - 4 - (page * 3 + i * 5) % 7;
            print(ps, vc, Tex.PLAIN, 3, y, end, y + 1, z, light, 0xA89A80);
        }
    }

    /** The first two drawings: a man of lines, as somebody draws him who is bored in class. He waves in the second. */
    private static final int[][] MAN = {{-4, 17, 4, 18}, {-4, 24, 4, 25}, {-4, 18, -3, 24}, {3, 18, 4, 24}, {-1, 8, 1, 17}, {-3, 6, -1, 8}, {-4, 2, -3, 6}, {-6, 1, -3, 2}, {1, 6, 3, 8}, {3, 2, 4, 6}, {3, 1, 6, 2}, {1, 13, 4, 14}, {4, 9, 5, 13}, {-2, 20, 2, 21}},
            DOWN_ARM = {{-4, 13, -1, 14}, {-5, 9, -4, 13}}, UP_ARM = {{-4, 13, -1, 14}, {-6, 14, -4, 15}, {-7, 15, -6, 20}};

    private static void matchstick(PoseStack ps, VertexConsumer vc, float t, int w, float right, float rest, int light) {
        if (t < TURNS[0] || t >= TURNS[2]) return;
        boolean first = t < TURNS[1];
        ps.pushPose();
        leaf(ps, right);
        go(ps, w / 2, first ? 0 : 1, rest + 0.1F);
        for (int[] q : MAN) print(ps, vc, Tex.PLAIN, q[0], q[1], q[2], q[3], 0, light, INK);
        for (int[] q : first ? DOWN_ARM : UP_ARM) print(ps, vc, Tex.PLAIN, q[0], q[1], q[2], q[3], 0, light, INK);
        ps.popPose();
    }

    /** Letters come off the pages, like those round an enchanting table, and fly into the drawing. */
    private static void letters(PoseStack ps, VertexConsumer vc, Set s) {
        int n = s.few ? 10 : 26;
        for (int i = 0; i < n; i++) {
            float[] b = BITS[i];
            float k = (s.t - (OPEN + 6 + (LAST - OPEN - 8F) * i / n)) / (7 + 3 * b[1]);
            if (k <= 0 || k >= 1) continue;
            float size = 0.11F * Math.min(1, Math.min(k * 5, (1 - k) * 4)), bow = Mth.sin(k * Mth.PI);
            ps.pushPose();
            ps.translate(Mth.lerp(k * k, spineX(s.room) - (0.2F + 0.9F * b[2]), s.doll.x + 0.3F * (b[3] - 0.5F)) - 0.25F * bow, Mth.lerp(k, 0.5F + 1.2F * b[4], 0.5F + b[5]) + 0.75F * bow * (0.4F + b[3]), spineZ(s.room) + 0.35F + 0.55F * bow);
            Parts.upright(ps.last(), vc, Parts.GLYPH + 4 + i % 12, size, size, Parts.BRIGHT, 0xFF000000 | (i % 3 == 0 ? 0xFFF2C0 : i % 3 == 1 ? 0xD8B8FF : 0xB48CF0));
            ps.popPose();
        }
    }

    /** Pages that have had enough: up out of the middle, and down in zigzags. */
    private void loose(PoseStack ps, VertexConsumer vc, Set s) {
        for (int i = 0; i < 7; i += s.few ? 2 : 1) {
            stray(ps, vc, s, i, s.t - (OPEN + 10 + 2.6F * i), 1 - part(s.t, before + 10 + 12 * BITS[i][4], before + 18 + 12 * BITS[i][4]));
        }
        // The last one finds a face, and is blown off it.
        float t = s.t;
        if (t < SHUT || t >= before + 24) return;
        ps.pushPose();
        if (t < BLOWN) {
            float in = part(t, SHUT, SHUT + 2);
            s.doll.limb(ps, Skin.Limb.HEAD);
            ps.translate(0.2F * (1 - in), 0.22F + 0.5F * (1 - in), 0.29F + 0.6F * (1 - in));
            ps.mulPose(Axis.ZP.rotationDegrees(9 + 60 * (1 - in)));
            ps.mulPose(Axis.XP.rotationDegrees(90 - 25 * wobble(t, SHUT + 2, 1.4F, 0.4F) * part(t, SHUT + 2, SHUT + 3) - 50 * part(t, BLOWN - 1.5F, BLOWN)));
        } else {
            float age = t - BLOWN, y = age < 8 ? 1.65F + 0.7F * Flow.out(age / 8) : Math.max(0.09F, 2.35F - (age - 8) * 0.13F);
            ps.translate(0.3F + 0.9F * Flow.out(age / 18) + 0.14F * Mth.sin(age * 0.5F), y, 0.45F + 0.35F * Flow.out(age / 10));
            if (y > 0.1F) { ps.mulPose(Axis.XP.rotation(-0.9F + age * 0.35F)); ps.mulPose(Axis.ZP.rotation(0.5F * Mth.cos(age * 0.5F))); }
            float size = 1 - part(t, before + 17, before + 24);
            ps.scale(size, size, size);
        }
        sheet(ps, vc, Parts.lit(s.light, 6));
        ps.popPose();
    }

    /** One of them. age: since it came loose, left: how much of it is still there. */
    private static void stray(PoseStack ps, VertexConsumer vc, Set s, int i, float age, float left) {
        if (age <= 0) return;
        float[] b = BITS[i];
        float side = i % 2 == 0 ? -1 : 1, top = Math.min(1.5F + 1.2F * b[2], s.room.up() - 0.3F), out = side * (0.3F + Math.min(s.room.sides() - 0.4F, 1 + 1.2F * b[1]) * Flow.out(age / 22));
        float y = age < 7 ? 1 + (top - 1) * Flow.out(age / 7) : top - (age - 7) * (0.09F + 0.03F * b[3]), size = Flow.clamp(age / 2) * left;
        if (size <= 0.02F) return;
        boolean lies = y < 0.05F;
        ps.pushPose();
        ps.translate(spineX(s.room) * 0.6F + out + (lies ? 0 : 0.16F * Mth.sin(age * 0.45F)), Math.max(y, 0.05F + 0.004F * i), spineZ(s.room) + 0.3F + 0.8F * b[5] * Flow.out(age / 16));
        ps.mulPose(Axis.YP.rotation(b[0] + (lies ? 0 : age * 0.05F)));
        if (!lies) { float calm = part(age, 5, 12); ps.mulPose(Axis.XP.rotation(Mth.lerp(calm, age * 0.9F, 0.5F * Mth.sin(age * 0.45F)))); ps.mulPose(Axis.ZP.rotation(0.45F * Mth.cos(age * 0.45F))); }
        ps.scale(size, size, size);
        sheet(ps, vc, Parts.lit(s.light, 6));
        ps.popPose();
    }

    /** A loose page, lying: 8 by 10 pixels, with writing on both sides. */
    private static void sheet(PoseStack ps, VertexConsumer vc, int light) {
        Parts.airy = true;
        box(ps, vc, Tex.SNOW, -4, -0.15F, -5, 4, 0.15F, 5, light, PAGE);
        Parts.airy = false;
        ps.mulPose(Axis.XP.rotationDegrees(-90));
        for (int side = -1; side <= 1; side += 2) for (int i = 0; i < 4; i++) print(ps, vc, Tex.PLAIN, -3, 3 - 2 * i, 3 - i % 2, 4 - 2 * i, 0.22F * side, light, 0x9C8E74);
    }

    // ==== the pop-up book ============================================================================

    /** It hits the ground, opens; the figure stands up, the tab moves it and tears; it turns to the side, shows its back, fills up, steps off; the book shuts. */
    private static final int SLAM = 8, CREAK = 10, WIDE = 20, ME = 33, TORN = 49, NOTICE = 51, SIDE = 54, BACK = 63, ROUND = 68, BREATH = 75, FULL = 81, OFF = 86, STEPS = 94, FOLD = 89, CLAP = 99;
    /** When things stand up. */
    private static final float HILLS = 17, CLOUDS = 20, SCHOOL = 21, TOWER = 25, TREE = 26, SUN = 29, BUS = 30, FENCE = 31;
    /**
     * When the things of the pop-up book stand up and go down again. blow: something hits the book, and all of them feel it. fold: the first one goes down, takes: how long each one needs.
     * out: on the way out those in front go first, and in the middle, where the figure stands, nothing falls on its feet.
     */
    private record Acts(float hills, float clouds, float school, float tower, float tree, float sun, float bus, float fence, float blow, float fold, float takes, boolean out) {
        /** order: 0 at the back to 5 in front. Gives when it is its turn, counted from the first one. */
        float turn(float order) { return out ? 1.1F * (5 - order) : order; }

        /** How many pixels at the front edge of the page stay free of what falls down there. */
        float free(float x) { return out && Math.abs(x) < 16 ? 8 : 1; }
    }

    private static final Acts IN = new Acts(HILLS, CLOUDS, SCHOOL, TOWER, TREE, SUN, BUS, FENCE, FULL, FOLD, 5, false);

    /** Half as wide as the open book, and how deep one side is, in pixels; how high the pages lie. */
    private static final int HALF = 32, DEEPNESS = 40;
    private static final float FLOOR = 3;
    /** When somebody pulls the tab. */
    private static final float[] PULLS = {38, 41.5F, 44.5F, 46.5F, 48};

    /** How large the whole book is: it has to fit between the walls. */
    private static float fit(Room room) {
        float has = Math.min(Math.min((room.back() - 0.25F) / (DEEPNESS * P), (room.sides() + 0.1F) / (HALF * P)), (room.up() - 0.1F) / 3.4F);
        // Whole steps, so that its pixels stay pixels.
        return has >= 1 ? 1 : has >= 0.75F ? 0.75F : 0.5F;
    }

    private static float edge(Room room) { return room.back() < 3 ? -0.25F : -0.45F; }

    /** Stiff paper: up at once, too far, and trembles. 1: lying, 0: upright. */
    private static float stiff(float t, float at) { return t <= at ? 1 : wobble(t, at, 0.95F, 0.3F); }

    /** The blow when the figure fills up, and the bus that goes by, are felt by everything that stands there. */
    private static float gust(float t, float blow) { return t < blow ? 0 : 16 * (float) (Math.exp(-(t - blow) * 0.28F) * Math.sin((t - blow) * 0.95F)); }

    private void cutout(float t, Room room, Doll d) {
        float k = fit(room), small = Math.max(0.5F, 0.75F * k), pz = edge(room) - 6 * P * k, py = FLOOR * P * k;
        d.gone = t < ME;
        if (d.gone) return;
        if (t < FULL) {
            float down = stiff(t, ME), arm = 0, jerk = 0;
            for (int i = 0; i < PULLS.length; i++) {
                float in = Flow.pop(part(t, PULLS[i], PULLS[i] + 1.6F));
                arm += (i % 2 == 0 ? 1 : -1) * in;
                jerk += wobble(t, PULLS[i], 1.7F, 0.55F) * (i % 2 == 0 ? 1 : -1);
            }
            d.y = py;
            d.z = pz;
            d.sx = small;
            // Folded away it would stick out of the book.
            d.sy = small * (1 - 0.6F * Math.max(0, down));
            d.sz = 0.08F;
            d.pitch = 88 * down + 3 * Mth.sin(t * 0.7F) * during(t, ME + 6, SIDE, 4);
            // One arm hangs on the tab, the other one was made like that.
            float drops = ease(t, NOTICE - 1, NOTICE + 2);
            d.st.lift = 26 + 118 * arm * (1 - drops);
            d.st.leftOut = 26;
            d.st.rightApart = d.st.leftApart = 5;
            d.st.headTilt = 11 * jerk * (1 - drops);
            d.roll = 5 * jerk + 3.5F * Mth.sin(t * 3.3F) * during(t, TORN, NOTICE + 1, 1.5F);
            d.st.headTilt += 15 * during(t, NOTICE - 0.5F, NOTICE + 1.5F, 1) - 15 * during(t, NOTICE + 1, SIDE, 1);
            // To the side, as whoever films it sees it: nothing but a line, long enough to be understood. Then its back: nothing but cardboard. Then quickly round to the front again.
            d.yaw = 64 * Flow.pop(part(t, SIDE, SIDE + 3)) + 92 * Flow.pop(part(t, BACK, BACK + 3)) + 204 * Flow.pop(part(t, ROUND, ROUND + 4));
            d.yaw += 26 * Mth.sin(t * 2.3F) * during(t, ROUND + 3, BREATH + 1, 1.5F);
            // It cannot believe it.
            d.y += hop(t, BACK - 2, BACK, 0.07F) + hop(t, BACK + 3.5F, BACK + 5, 0.09F);
            // As much air as there is.
            float air = ease(t, BREATH, FULL - 1), tremble = ease(t, BREATH + 2, FULL) * Mth.sin(t * 4.4F);
            d.pitch -= 13 * air;
            d.sy *= 1 + 0.12F * air;
            d.sx *= 1 + 0.12F * air + 0.02F * tremble;
            d.roll += 1.5F * tremble;
            d.st.lift += 30 * air;
            d.st.leftOut += 30 * air;
            return;
        }
        float swing = wobble(t, FULL, 1.05F, 0.36F) * (1 - part(t, before - 4, before)), way = part(t, OFF, STEPS), size = Mth.lerp(Flow.pop(part(t, FULL, FULL + 5)), small, 1);
        float air = Mth.sin(way * Mth.PI), hit = wobble(t, STEPS, 1.4F, 0.6F) * (1 - part(t, before - 3, before)), ready = during(t, OFF - 3, OFF + 1, 2), joy = 1 - ease(t, OFF - 2, OFF);
        d.pivot = 0.9F;
        d.z = pz * (1 - way);
        float mid = 2 * way - 1;
        // Hangs in the air for a moment, as one does.
        d.y = py * (1 - way) + Mth.clamp(room.up() - 2.5F, 0.12F, 0.62F) * (1 - mid * mid * mid * mid) + hop(t, FULL, FULL + 4, 0.25F);
        d.squash(0.22F * hit + 0.18F * ready - 0.1F * air);
        d.sx = d.sx * size + 0.14F * swing;
        d.sy = d.sy * size - 0.1F * swing;
        d.sz *= size * (1 - 0.92F * swing);
        d.st.lift = d.st.leftOut = (56 + 40 * during(t, FULL, OFF, 2)) * joy + 120 * air + 26 * hit;
        d.st.rightApart = d.st.leftApart = 14 * joy + 22 * air;
        d.st.headPitch = -12 * during(t, FULL, OFF, 2);
        // One look back, and then the clap.
        float look = during(t, STEPS + 0.5F, CLAP + 1, 2.4F), push = t < CLAP ? 0 : (float) Math.exp(-(t - CLAP - 1) * 0.6F) * (1 - part(t, before - 2, before)) * part(t, CLAP, CLAP + 1);
        d.st.headYaw = 58 * look;
        d.yaw = 22 * look;
        // The wind of it pushes, and nearly throws the figure over.
        d.pitch = 20 * push;
        d.z += 0.16F * push;
        d.st.headPitch -= 14 * push;
        d.y += hop(t, CLAP, CLAP + 3.4F, 0.17F);
        d.st.rightSwing = d.st.leftSwing = -34 * push;
        d.st.lift += 50 * push;
        d.st.leftOut += 50 * push;
        if (t >= before - 0.01F) d.rest();
    }

    /** To the front edge of the open book, on the ground. When it lands, claps shut and gets smaller, and how long that takes. */
    private static void lay(PoseStack ps, float t, Room room, int slam, int shuts, int goes, int takes) {
        float k = fit(room), from = room.roofed() ? room.up() - 0.6F : 8, fall = part(t, 0, slam), hit = wobble(t, slam, 1.3F, 0.45F) * (1 - part(t, slam + 6, slam + 9)), clap = wobble(t, shuts, 1.3F, 0.4F) * (1 - part(t, shuts + 8, shuts + 12)), gone = part(t, goes, goes + takes);
        ps.translate(0, t < slam ? from * (1 - fall * fall) : hop(t, slam, slam + 4, 0.16F) + hop(t, shuts, shuts + 4, 0.12F) + 0.5F * Mth.sin(gone * Mth.PI), edge(room) - DEEPNESS * P * k / 2);
        if (t < slam) { ps.mulPose(Axis.YP.rotationDegrees(38 * (1 - fall))); ps.mulPose(Axis.ZP.rotationDegrees(-16 * (1 - fall))); ps.mulPose(Axis.XP.rotationDegrees(10 * (1 - fall))); }
        if (room.roofed() && t < 4) k *= Flow.pop(t / 4);
        float s = k * (1 - Flow.in(gone));
        ps.mulPose(Axis.YP.rotationDegrees(200 * gone * gone));
        ps.scale(s * (1 + 0.04F * hit + 0.03F * clap), Math.max(0.3F * s, s * (1 - 0.3F * hit - 0.25F * clap)), s * (1 + 0.04F * hit));
        go(ps, 0, 0, DEEPNESS / 2F);
    }

    /** How far the upper half has come down: 90 shut, 0 upright, and a little further back. */
    private float lid(float t) {
        // A first try that does not help, and then all of it.
        float open = 0.12F * during(t, CREAK, CREAK + 5, 2) + Flow.smooth(part(t, CREAK + 3, WIDE)), shut = part(t, CLAP - 8, CLAP);
        float angle = 90 * (1 - Math.min(1, open)) - 7 * ease(t, WIDE - 3, WIDE) - 9 * wobble(t, WIDE, 0.8F, 0.25F) * part(t, WIDE, WIDE + 1) - 0.35F * gust(t, FULL);
        angle = Mth.lerp(shut * shut * shut, angle, 90);
        // Something in there does not want to stay in there.
        return angle - 13 * during(t, before + 7, before + 21, 2.5F) * (1 + 0.15F * Mth.sin(t * 1.4F));
    }

    private void popup(PoseStack ps, VertexConsumer vc, Set s) {
        float t = s.t;
        if (t >= before + 37) return;
        int paper = Parts.lit(s.light, 8);
        ps.pushPose();
        lay(ps, t, s.room, SLAM, CLAP, before + 27, 10);
        float lid = lid(t);
        spread(ps, vc, s, lid, paper);
        if (lid < 88 && t > CREAK && (t < CLAP || t > before)) world(ps, vc, s, IN, paper);
        if (t > before) leftover(ps, vc, t, paper);
        ps.popPose();
        if (t >= ME && t < FULL) backing(ps, vc, s, paper);
        tab(ps, vc, s, paper);
    }

    /** The book itself, below and above, with what is printed on its pages. lid: see there. */
    private static void spread(PoseStack ps, VertexConsumer vc, Set s, float lid, int paper) {
        int light = s.light;
        // Below: cover, pages, and the meadow printed on them.
        box(ps, vc, Tex.WOOL, -HALF - 1, 0, -DEEPNESS - 1, HALF + 1, 1, 1, light, LEATHER);
        Parts.airy = true;
        for (int i = 0; i < 2; i++) box(ps, vc, Tex.SNOW, -HALF, 1 + i, -DEEPNESS, HALF, 2 + i, 0, paper, i == 0 ? OLD : PAGE);
        Parts.airy = false;
        for (int e = 0; e < 2; e++) box(ps, vc, Tex.GOLD, e == 0 ? -HALF - 1.2F : HALF - 3, -0.05F, -2.8F, e == 0 ? -HALF + 3 : HALF + 1.2F, 1.2F, 1.2F, light, CUT);
        // The spine at the back.
        box(ps, vc, Tex.WOOL, -HALF - 1, 0, -DEEPNESS - 2, HALF + 1, 6, -DEEPNESS - 1, light, DEEP);
        for (int i = -1; i <= 1; i++) box(ps, vc, Tex.GOLD, i * 18 - 1, -0.05F, -DEEPNESS - 2.2F, i * 18 + 1, 6.2F, -DEEPNESS - 0.9F, light, CUT);
        boolean seen = lid < 88;
        if (seen) meadow(ps, vc, paper);
        ps.pushPose();
        go(ps, 0, FLOOR, -DEEPNESS);
        ps.mulPose(Axis.XP.rotationDegrees(lid));
        Parts.airy = true;
        for (int i = 0; i < 2; i++) box(ps, vc, Tex.SNOW, -HALF, 0, i - 2, HALF, DEEPNESS, i - 1, paper, i == 0 ? OLD : PAGE);
        Parts.airy = false;
        box(ps, vc, Tex.WOOL, -HALF - 1, -1, -3, HALF + 1, DEEPNESS + 1, -2, light, LEATHER);
        for (int e = 0; e < 2; e++) box(ps, vc, Tex.GOLD, e == 0 ? -HALF - 1.2F : HALF - 3, DEEPNESS - 2.8F, -3.2F, e == 0 ? -HALF + 3 : HALF + 1.2F, DEEPNESS + 1.2F, -1.8F, light, CUT);
        title(ps, vc, s);
        if (seen) sky(ps, vc, paper);
        ps.popPose();
    }

    /** The name on the cover, to be read from the front when it is shut. */
    private static void title(PoseStack ps, VertexConsumer vc, Set s) {
        ps.pushPose();
        go(ps, 0, DEEPNESS / 2F, -3.08F);
        ps.mulPose(Axis.XP.rotationDegrees(180));
        for (int i = 0; i < 2; i++) {
            float y = i == 0 ? -14 : 13, x = i == 0 ? -29 : 28;
            print(ps, vc, Tex.GOLD, -29, y, 29, y + 1, 0, s.light, CUT);
            print(ps, vc, Tex.GOLD, x, -14, x + 1, 14, 0, s.light, CUT);
        }
        // Squares of whole pixels, or of half ones for a long name.
        int n = Math.min(s.name.length(), 16);
        letter(ps, vc, s.name.substring(0, n), n < 7 ? 2 : n < 14 ? 1 : 0.5F, Parts.lit(s.light, 12), 0xFFE9A8);
        ps.popPose();
    }

    private static void meadow(PoseStack ps, VertexConsumer vc, int light) {
        lawn(ps, vc, Tex.WOOL, -HALF + 1, -DEEPNESS + 1, HALF - 1, -1, 0.06F, light, 0x7CC250);
        lawn(ps, vc, Tex.GRAVEL, -HALF + 1, -14, HALF - 1, -7, 0.12F, light, 0xF4ECDC);
        // The slot in which the bus goes.
        lawn(ps, vc, Tex.PLAIN, -HALF + 3, -11, HALF - 3, -10, 0.18F, light, 0x4A463E);
        for (int i = 0; i < 9; i++) {
            float x = -28 + i * 7, z = i % 2 == 0 ? -4 - i % 3 : -18 - i % 4 * 2;
            lawn(ps, vc, Tex.PLAIN, x, z, x + 1, z + 1, 0.12F, light, i % 3 == 0 ? 0xE8463C : i % 3 == 1 ? 0xFFE24A : 0xF4F4FA);
        }
    }

    private static void sky(PoseStack ps, VertexConsumer vc, int light) {
        print(ps, vc, Tex.PLAIN, -HALF + 1, 1, HALF - 1, DEEPNESS - 1, 0.06F, light, 0x7DB4F2);
        // Lighter below, in one row of steps.
        for (int i = 0; i < 8; i++) print(ps, vc, Tex.PLAIN, -HALF + 1 + i * 8, 1, Math.min(HALF - 1, -HALF + 9 + i * 8), 24 - i * 5 % 4 * 2, 0.12F, light, 0x9CCBF8);
    }

    /** Down again, one after the other. */
    private static float folds(Acts a, float t, float order) { return 90 * Flow.in(part(t, a.fold + a.turn(order), a.fold + a.turn(order) + a.takes)); }

    /** To the foot of a card so many pixels behind the front edge. It lies towards the front when it is folded, and must not stick out of the book there. */
    private static void stand(PoseStack ps, Acts a, float t, float at, float order, float x, float deep, float high, float swing) {
        float angle = 90 * stiff(t, at) + folds(a, t, order) - gust(t, a.blow) * swing, flat = Mth.sin(Mth.clamp(angle, 0, 90) * Mth.DEG_TO_RAD);
        ps.pushPose();
        // Those further in front lie on top of the others.
        go(ps, x, FLOOR + 0.2F + 0.1F * a.turn(order) * flat, -deep);
        ps.mulPose(Axis.XP.rotationDegrees(Math.min(angle, 90)));
        ps.scale(1, Mth.lerp(flat * flat, 1, Math.min(1, (deep - a.free(x)) / high)), 1);
    }

    /** Each: from, to, how high. Like a cut through the ground. */
    private static final int[][] HILL = {{-31, -23, 9}, {-23, -13, 15}, {-13, -5, 12}, {-5, 7, 8}, {7, 13, 11}, {13, 24, 16}, {24, 31, 12}};

    private static void world(PoseStack ps, VertexConsumer vc, Set s, Acts a, int light) {
        float t = s.t;
        stand(ps, a, t, a.hills, 0.5F, 0, 34, 22, 0.4F);
        for (int[] q : HILL) card(ps, vc, Tex.GRASS_SIDE, q[0], 0, q[1], q[2], 0, light, CUT);
        if (!s.few) for (int i = 0; i < 2; i++) {
            float x = i == 0 ? -20 : 20, y = i == 0 ? 15 : 16;
            card(ps, vc, Tex.JUNGLE_LOG, x, y, x + 1, y + 2, -0.1F, light, CUT);
            card(ps, vc, Tex.WOOL, x - 2, y + 2, x + 3, y + 5, -0.1F, light, 0x4E9A34);
            card(ps, vc, Tex.WOOL, x - 1, y + 5, x + 2, y + 6, -0.1F, light, 0x5DAE40);
        }
        ps.popPose();
        for (int i = 0; i < 3; i++) if (!s.few || i == 0) cloud(ps, vc, a, t, a.clouds + i * 1.5F, new int[] {-13, 16, 25}[i], new int[] {36, 34, 27}[i], 31 - i, light);
        school(ps, vc, a, t, light, s.few);
        palm(ps, vc, a, t, a.tree, -24, 17, light, s.few);
        palm(ps, vc, a, t, a.tree + 2, 25, 19, light, s.few);
        sun(ps, vc, a, t, light);
        bus(ps, vc, a, t, light);
        if (s.few) return;
        fence(ps, vc, a, t, a.fence, -21, light);
        fence(ps, vc, a, t, a.fence + 1.5F, 21, light);
    }

    /** Flat and square, as they are up there. */
    private static void cloud(PoseStack ps, VertexConsumer vc, Acts a, float t, float at, float x, float high, float deep, int light) {
        stand(ps, a, t, at, 1, x + Math.round(1.6F * Mth.sin(t * 0.16F + x)), deep, high + 5, 0.9F);
        box(ps, vc, Tex.IRON, 0, 0, -1.2F, 1, high, -0.2F, light, 0xDDE9F2);
        card(ps, vc, Tex.PLAIN, -7, high, 7, high + 3, 0, light, 0xE2EEFA);
        card(ps, vc, Tex.PLAIN, -4, high + 3, 5, high + 5, 0, light, 0xF6FBFF);
        ps.popPose();
    }

    /** Two floors, and the sign so high that nobody stands in front of it. */
    private static void school(PoseStack ps, VertexConsumer vc, Acts a, float t, int light, boolean few) {
        stand(ps, a, t, a.school, 2, 0, 24, 42, 0.5F);
        int wall = 0xFFEFC4, roof = 0xF0604A, tile = 0xC9463A;
        card(ps, vc, Tex.QUARTZ, -17, 0, 17, 22, 0, light, wall);
        print(ps, vc, Tex.COBBLE, -17, 0, 17, 2, 0.14F, light, CUT);
        // The way along the upper floor.
        print(ps, vc, Tex.OAK, -17, 10, 17, 12, 0.14F, light, CUT);
        for (int y = 4; y < 20; y += 9) for (int x : new int[] {-15, -9, 5, 11}) {
            print(ps, vc, Tex.SPRUCE, x, y, x + 4, y + 5, 0.16F, light, CUT);
            print(ps, vc, Tex.PLAIN, x + 1, y + 1, x + 3, y + 4, 0.24F, light, 0x7CC4F0);
            if (!few) print(ps, vc, Tex.PLAIN, x + 1, y + 3, x + 2, y + 4, 0.32F, light, 0xE4F6FF);
        }
        print(ps, vc, Tex.DARK_OAK, -3, 0, 3, 8, 0.24F, light, CUT);
        print(ps, vc, Tex.PLAIN, 0, 0, 1, 8, 0.32F, light, 0x2C1C10);
        // The tower shoots up out of the roof, and goes back in before the book shuts.
        float falls = a.fold + a.turn(2) - 3, up = Flow.pop(part(t, a.tower, a.tower + 5)) * (1 - ease(t, falls, falls + 4));
        ps.pushPose();
        go(ps, 0, -18 * (1 - up), -1.3F);
        card(ps, vc, Tex.QUARTZ, -5, 20, 5, 45, 0, light, wall);
        for (int i = 0; i < 3; i++) card(ps, vc, Tex.CONCRETE, -6 + i * 2, 45 + i * 2, 6 - i * 2, 47 + i * 2, 0.2F, light, i % 2 == 0 ? roof : tile);
        print(ps, vc, Tex.DARK_OAK, -4, 36, 3, 43, 0.14F, light, CUT);
        print(ps, vc, Tex.PLAIN, -3, 37, 2, 42, 0.2F, light, CUT);
        // One hand goes round in quarters while the paper is still trembling, the other one takes its time.
        int quarter = Math.floorMod((int) ((t - a.tower) / 1.5F), 4);
        print(ps, vc, Tex.PLAIN, quarter == 3 ? -3 : -1, quarter == 2 ? 37 : 39, quarter == 1 ? 2 : 0, quarter == 0 ? 42 : 40, 0.26F, light, 0x2A2A30);
        print(ps, vc, Tex.PLAIN, -1, 38, 0, 40, 0.32F, light, 0xC0343C);
        // The flag waves in whole pixels.
        box(ps, vc, Tex.IRON, -0.5F, 51, -0.5F, 0.5F, 58, 0.5F, light, CUT);
        for (int i = 0; i < (few ? 2 : 4); i++) {
            float y = 54 + Math.round(0.45F * i * Mth.sin(t * 0.6F - i * 1.3F));
            box(ps, vc, Tex.WOOL, 0.5F + 2 * i, y, -0.3F, 2.5F + 2 * i, y + 4, 0.3F, light, i % 2 == 0 ? 0xE0343C : 0xFFD23A);
        }
        ps.popPose();
        for (int i = 0; i < 2; i++) {
            card(ps, vc, Tex.CONCRETE, -19 + i * 4, 29 + i * 2, 19 - i * 4, 31 + i * 2, 0.3F, light, roof);
            print(ps, vc, Tex.CONCRETE, -19 + i * 4, 29 + i * 2, 19 - i * 4, 30 + i * 2, 0.44F, light, tile);
        }
        // The sign, across the whole wall: one square of a letter is one pixel.
        card(ps, vc, Tex.DARK_OAK, -16, 22, 16, 29, 0.6F, light, CUT);
        go(ps, 0, 25.5F, 0.8F);
        letter(ps, vc, "SK MONA", 1, Parts.lit(light, 12), 0xFFFFFF);
        ps.popPose();
    }

    /** One half of the leaves of a palm. */
    private static final int[][] LEAF = {{0, 1, 6, 3}, {5, 0, 9, 2}, {8, -3, 11, 0}, {1, 3, 5, 5}, {4, 4, 8, 6}, {2, -2, 5, 1}, {4, -5, 7, -2}};

    /** A trunk, and leaves that unfold a moment later. */
    private static void palm(PoseStack ps, VertexConsumer vc, Acts a, float t, float at, float x, float deep, int light, boolean few) {
        stand(ps, a, t, at, 3, x, deep, 22, 0.8F);
        int lean = x < 0 ? 1 : -1;
        for (int i = 0; i < 4; i++) card(ps, vc, Tex.JUNGLE_LOG, -1 + lean * i, i * 4, 2 + lean * i, i * 4 + 4, 0, light, CUT);
        go(ps, 0.5F + 3 * lean, 15, 0.6F);
        float open = Math.max(0.12F, Flow.pop(part(t, at + 3, at + 8)));
        int step = Math.round(0.7F * Mth.sin(t * 0.25F + x));
        for (int e = -1; e <= 1; e += 2) {
            ps.pushPose();
            ps.scale(open, 1 + 0.5F * (1 - open), 1);
            for (int i = 0; i < (few ? 3 : LEAF.length); i++) {
                int[] q = LEAF[i];
                // The tips move by a pixel, up on one side and down on the other.
                int y = i == 2 || i == 6 ? step * e : 0;
                card(ps, vc, Tex.WOOL, e < 0 ? -q[2] : q[0], q[1] + y, e < 0 ? -q[0] : q[2], q[3] + y, 0.02F * i, light, i % 3 == 0 ? 0x5CB83C : i % 3 == 1 ? 0x4AA030 : 0x3C8A28);
            }
            ps.popPose();
        }
        print(ps, vc, Tex.SPRUCE, -3, -2, -1, 0, 0.4F, light, CUT);
        print(ps, vc, Tex.SPRUCE, 0, -1, 2, 1, 0.4F, light, 0xE8D8C8);
        ps.popPose();
    }

    /** The sun is square, as it has to be, and sits on a spring. */
    private static void sun(PoseStack ps, VertexConsumer vc, Acts a, float t, int light) {
        float up = t < a.sun ? 0 : 1 - wobble(t, a.sun, 0.7F, 0.13F), down = ease(t, a.fold, a.fold + 5), high = 28 * Math.max(0.05F, up) * (1 - down);
        if (t < a.sun || down >= 1) return;
        ps.pushPose();
        go(ps, -24, FLOOR, -29);
        ps.mulPose(Axis.ZP.rotationDegrees(7 * wobble(t, a.sun + 1, 0.5F, 0.08F) + gust(t, a.blow)));
        spring(ps, vc, high, 9, light);
        go(ps, 0, high, 0);
        rays(ps, vc, t, light);
        ps.popPose();
    }

    /** Steps to the left and to the right, as a spring looks from the side. */
    private static void spring(PoseStack ps, VertexConsumer vc, float high, int n, int light) {
        for (int i = 0; i < n; i++) {
            float y = high * i / n, step = high / n;
            box(ps, vc, Tex.IRON, -2, y, -0.5F, 2, y + Math.min(1, step * 0.5F), 0.5F, light, CUT);
            box(ps, vc, Tex.IRON, i % 2 == 0 ? 1 : -2, y, -0.4F, i % 2 == 0 ? 2 : -1, y + step, 0.4F, light, 0xC8CCD8);
        }
    }

    private static void rays(PoseStack ps, VertexConsumer vc, float t, int light) {
        int bright = Parts.lit(light, 13);
        card(ps, vc, Tex.PLAIN, -4, 0, 4, 8, 0, bright, 0xFFDC4A);
        print(ps, vc, Tex.PLAIN, -3, 1, 3, 7, 0.16F, bright, 0xFFF4A8);
        // Straight and at the corners in turn.
        boolean cross = Mth.floor(t / 5) % 2 == 0;
        for (int i = 0; i < 4; i++) {
            int x = cross ? new int[] {0, 7, 0, -7}[i] : i % 2 == 0 ? 6 : -6, y = cross ? new int[] {7, 0, -7, 0}[i] : i < 2 ? 6 : -6;
            card(ps, vc, Tex.PLAIN, x - 1, y + 3, x + 1, y + 5, -0.2F, bright, 0xFFC02E);
        }
    }

    private static void bus(PoseStack ps, VertexConsumer vc, Acts a, float t, int light) {
        // In jerks, as somebody pulls.
        float way = 0, speed = 0;
        for (int i = 0; i < 5; i++) { way += ease(t, a.bus + 3 + i * 3, a.bus + 5.4F + i * 3) / 5; speed += during(t, a.bus + 3 + i * 3, a.bus + 5.4F + i * 3, 1.2F); }
        float x = Mth.lerp(way, -21, 17);
        stand(ps, a, t, a.bus, 4, x, 10.5F, 12, 0.6F);
        ps.mulPose(Axis.ZP.rotationDegrees(3.5F * speed));
        go(ps, 0, 0.5F * Math.abs(Mth.sin(t * 1.4F)) * speed, 0);
        card(ps, vc, Tex.CONCRETE, -9, 2, 9, 10, 0, light, 0xFFCC30);
        card(ps, vc, Tex.CONCRETE, -8, 10, 7, 11, 0, light, 0xFFE070);
        print(ps, vc, Tex.PLAIN, -9, 4, 9, 5, 0.16F, light, 0x2A2A30);
        for (int i = 0; i < 4; i++) {
            print(ps, vc, Tex.PLAIN, -8 + i * 4, 6, -5 + i * 4, 9, 0.16F, light, 0x7CC4F0);
            print(ps, vc, Tex.PLAIN, -8 + i * 4, 8, -7 + i * 4, 9, 0.24F, light, 0xE4F6FF);
        }
        print(ps, vc, Tex.PLAIN, 8, 2, 9, 4, 0.24F, light, 0xFFF6C8);
        int turn = Math.floorMod((int) (x * 1.2F), 4);
        for (int e = -1; e <= 1; e += 2) {
            card(ps, vc, Tex.CONCRETE, e * 5 - 2, 0, e * 5 + 2, 4, 0.8F, light, 0x303038);
            // A spot on the wheel goes round.
            int px = turn == 0 || turn == 3 ? -1 : 0, py = turn < 2 ? 2 : 1;
            print(ps, vc, Tex.PLAIN, e * 5 + px, py, e * 5 + px + 1, py + 1, 0.96F, light, 0xE0E4EC);
        }
        ps.popPose();
    }

    private static void fence(PoseStack ps, VertexConsumer vc, Acts a, float t, float at, float x, int light) {
        stand(ps, a, t, at, 5, x, 3, 7, 1.2F);
        card(ps, vc, Tex.OAK, -9, 2, 9, 3, -0.6F, light, 0xE8D8C8);
        for (int i = 0; i < 4; i++) card(ps, vc, Tex.OAK, -9 + i * 5, 0, -7 + i * 5, 5 + i % 2, 0, light, CUT);
        ps.popPose();
    }

    /** The white cardboard behind the figure, and what holds it upright. */
    private static void backing(PoseStack ps, VertexConsumer vc, Set s, int light) {
        Parts.airy = true;
        for (Skin.Limb l : Skin.Limb.values()) {
            ps.pushPose();
            s.doll.limb(ps, l);
            boolean head = l == Skin.Limb.HEAD, body = l == Skin.Limb.BODY, arm = l == Skin.Limb.LEFT_ARM || l == Skin.Limb.RIGHT_ARM;
            float half = head ? 0.31F : body ? 0.3F : 0.185F, top = head ? 0.54F : arm ? 0.19F : 0.07F, low = head ? -0.04F : arm ? -0.66F : -0.77F, off = arm ? (l == Skin.Limb.LEFT_ARM ? 0.0585F : -0.0585F) : 0;
            Parts.box(ps, vc, Tex.SNOW, off - half, low, -0.85F, off + half, top, head ? -0.3F : -0.2F, light, CUT);
            ps.popPose();
        }
        // The foot: a strip across, and a leg behind.
        Doll d = s.doll;
        ps.pushPose();
        ps.translate(d.x, d.y, d.z);
        ps.mulPose(Axis.YP.rotationDegrees(d.yaw));
        ps.mulPose(Axis.XP.rotationDegrees(d.pitch));
        ps.scale(d.sx, d.sy, d.sx);
        box(ps, vc, Tex.SNOW, -6, 0, -1, 6, 1, 1, light, 0xF0E8D4);
        go(ps, 0, 13, -1);
        ps.mulPose(Axis.XP.rotationDegrees(24));
        box(ps, vc, Tex.OAK, -1.5F, -14, -1, 1.5F, 0, 0, light, CUT);
        ps.popPose();
        Parts.airy = false;
    }

    /** Somebody pulls it in and out, faster and faster, until they have it in their hand. */
    private void tab(PoseStack ps, VertexConsumer vc, Set s, int light) {
        float t = s.t, k = fit(s.room);
        if (t < ME + 1 || t >= before + 20) return;
        float out = 5 * Flow.pop(part(t, ME + 1, ME + 4));
        for (int i = 0; i < PULLS.length; i++) out += (i % 2 == 0 ? 7 : -7) * Flow.pop(part(t, PULLS[i], PULLS[i] + 1.6F));
        ps.pushPose();
        float x = 11 * P * k, z = edge(s.room) + out * P * k, y = 2.5F * P * k;
        if (t > TORN) {
            float age = t - TORN, high = age < 14 ? hop(age, 0, 14, 0.95F) : hop(age, 14, 19, 0.12F), far = Flow.out(age / 16);
            ps.translate(x + Math.min(1.1F, s.room.left() - 0.9F) * far, y * (1 - part(age, 0, 14)) + 0.05F + high, z + 0.75F * far);
            ps.mulPose(Axis.YP.rotationDegrees(40 * far));
            ps.mulPose(Axis.XP.rotationDegrees(age < 14 ? -age / 14 * 720 : 0));
            float size = 1 - part(t, before + 10, before + 20);
            ps.scale(size, size, size);
        } else ps.translate(x, y, z);
        ps.scale(k, k, k);
        strip(ps, vc, t > TORN ? 8 : 14, light);
        ps.popPose();
    }

    /** A yellow strip so many pixels long, with a handle and an arrow on it. */
    private static void strip(PoseStack ps, VertexConsumer vc, float length, int light) {
        box(ps, vc, Tex.CONCRETE, -2.5F, -0.4F, -length, 2.5F, 0.4F, 0, light, 0xFFDA3A);
        box(ps, vc, Tex.CONCRETE, -3.5F, -0.5F, 0, 3.5F, 0.5F, 3, light, 0xFFDA3A);
        // An arrow, in pixels, on both sides.
        for (int e = -1; e <= 1; e += 2) {
            for (int i = 0; i < 3; i++) lawn(ps, vc, Tex.PLAIN, -0.5F - i, 1.5F - i, 0.5F + i, 2.5F - i, 0.6F * e - FLOOR, light, 0xE0343C);
            lawn(ps, vc, Tex.PLAIN, -0.5F, -4.5F, 0.5F, -0.5F, 0.6F * e - FLOOR, light, 0xE0343C);
        }
    }

    /** The sun has not had enough yet. */
    private void leftover(PoseStack ps, VertexConsumer vc, float t, int light) {
        float up = during(t, before + 7, before + 21, 2.5F) * (1 - 0.35F * wobble(t, before + 9, 0.9F, 0.16F) * part(t, before + 9, before + 10));
        if (up <= 0.01F) return;
        ps.pushPose();
        go(ps, 17, 4, -3);
        ps.mulPose(Axis.XP.rotationDegrees(38));
        ps.mulPose(Axis.ZP.rotationDegrees(-14 + 16 * Mth.sin((t - before) * 0.55F) * up));
        spring(ps, vc, 13 * up, 5, light);
        go(ps, 0, 13 * up, 0);
        ps.scale(up, up, up);
        rays(ps, vc, t, light);
        ps.popPose();
    }

    // ---- cardboard, all in pixels -------------------------------------------------------------------

    private static void go(PoseStack ps, float x, float y, float z) { ps.translate(x * P, y * P, z * P); }

    private static void box(PoseStack ps, VertexConsumer vc, Tex tex, float x0, float y0, float z0, float x1, float y1, float z1, int light, int rgb) { Parts.box(ps, vc, tex, x0 * P, y0 * P, z0 * P, x1 * P, y1 * P, z1 * P, light, rgb); }

    /** A piece of cardboard, one pixel thick: white where it is cut, with a white edge all round, printed in front. */
    private static void card(PoseStack ps, VertexConsumer vc, Tex tex, float x0, float y0, float x1, float y1, float z, int light, int rgb) {
        Parts.airy = true;
        box(ps, vc, Tex.SNOW, x0 - 1, y0 - 1, z - 1, x1 + 1, y1 + 1, z, light, CUT);
        Parts.airy = false;
        print(ps, vc, tex, x0, y0, x1, y1, z + 0.08F, light, rgb);
    }

    /** A surface printed on something upright, to be seen from +z. Its picture begins at the top on the left. */
    private static void print(PoseStack ps, VertexConsumer vc, Tex tex, float x0, float y0, float x1, float y1, float z, int light, int rgb) {
        // No more than 48 pixels lie next to each other on the sheet.
        for (float x = x0; x < x1 - 0.001F; x += 48) face(ps, vc, tex, x, y1, z, Math.min(48, x1 - x), y1 - y0, false, light, rgb);
    }

    /** And on the lower page, over it by so much. */
    private static void lawn(PoseStack ps, VertexConsumer vc, Tex tex, float x0, float z0, float x1, float z1, float over, int light, int rgb) {
        for (float x = x0; x < x1 - 0.001F; x += 48) face(ps, vc, tex, x, FLOOR + over, z0, Math.min(48, x1 - x), z1 - z0, true, light, rgb);
    }

    private static void face(PoseStack ps, VertexConsumer vc, Tex tex, float x, float y, float z, float w, float h, boolean lies, int light, int rgb) {
        PoseStack.Pose p = ps.last();
        int cell = tex.now(Parts.time);
        for (int i = 0; i < 4; i++) {
            float a = i == 1 || i == 2 ? w : 0, b = i >= 2 ? h : 0;
            vc.addVertex(p, (x + a) * P, (lies ? y : y - b) * P, (lies ? z + b : z) * P).setColor(0xFF000000 | rgb).setUv(Parts.u(cell, a > 0 ? a - 0.02F : 0.02F), Parts.v(cell, b > 0 ? b - 0.02F : 0.02F))
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0, Glow.inWorld() ? 1 : -0.5F, Glow.inWorld() ? 0 : 0.85F);
        }
    }

    // ==== both =======================================================================================

    @Override void camera(float t, Room room, Cam c) {
        if (!big) {
            float reads = during(t, 0, LAND + 3, 9);
            c.y = 0.3F * during(t, 0, OPEN + 2, 7) - 0.12F * during(t, OPEN, LAND, 8);
            c.near = 1 - 0.06F * reads;
            c.z = -0.85F * reads;
            c.x = -0.3F * during(t, OPEN - 4, LAND + 2, 8);
            c.shake = 0.09F * jolt(t, THUD) + 0.03F * part(t, THUD + 2, JUMP) * (t < JUMP ? 1 : 0) + 0.05F * jolt(t, OPEN) + 0.07F * jolt(t, SHUT) + 0.012F * during(t, OPEN + 8, LAST, 6);
            c.shake *= 1 - part(t, before, before + 5);
            return;
        }
        float close = during(t, ME + 2, OFF, 8);
        c.y = 1.05F * during(t, 0, ME + 6, 9) + 0.12F * during(t, ME, STEPS, 9);
        c.near = 1 + 0.06F * during(t, 0, ME + 6, 9) - 0.22F * close;
        // A small book in a small room: closer.
        c.near -= 0.35F * (1 - fit(room)) * during(t, 0, OFF + 7, 9);
        c.z = -1 * during(t, 0, OFF + 7, 9);
        c.shake = (0.2F * jolt(t, SLAM) + 0.05F * jolt(t, WIDE) + 0.06F * jolt(t, FULL) + 0.17F * jolt(t, CLAP)) * (1 - part(t, before, before + 5));
    }

    /** Something heavy has hit the ground. */
    private static float jolt(float t, float at) { return t < at ? 0 : (float) Math.exp(-(t - at) * 0.4F); }

    @Override void ground(PoseStack ps, VertexConsumer vc, Set s) {
        float t = s.t;
        // Once it lies there, a shadow far away is not worth its pixels.
        if (s.few && t > (big ? SLAM : OPEN)) return;
        if (!big) {
            int w = width(s.room), h = high(s.room);
            float mid = spineZ(s.room), size = 1 - part(t, GONE - 8, GONE), shut = part(t, SHUT - 4, SHUT), lies = part(t, TILT, DOWN);
            if (t < OPEN) Ground.shadow(ps, vc, 0, mid, w * P * 0.6F * part(t, 0, THUD), h * P * 0.6F * part(t, 0, THUD), t < THUD ? 4 * (1 - part(t, 0, THUD)) : 0, s.light);
            else if (size > 0 && lies < 1) Ground.shadow(ps, vc, spineX(s.room) * (1 - shut) - aside(t), mid + 0.1F, w * P * (1.15F - 0.45F * shut) * size, 0.45F * size, 0, s.light);
            if (t >= POP && t < before) Ground.shadow(ps, vc, s.doll.x, s.doll.z, 0.5F, 0.5F, s.doll.y, s.light);
            return;
        }
        float k = fit(s.room), size = 1 - part(t, before + 27, before + 37), grown = part(t, 0, SLAM);
        if (size > 0) Ground.shadow(ps, vc, 0, edge(s.room) - DEEPNESS * P * k / 2, HALF * P * k * 1.2F * size * grown, DEEPNESS * P * k * 0.72F * size * grown, 4 * (1 - grown), s.light);
        if (t >= OFF && t < before) Ground.shadow(ps, vc, s.doll.x, s.doll.z, 0.5F, 0.5F, s.doll.y, s.light);
    }

    @Override void solid(PoseStack ps, VertexConsumer vc, Set s) {
        if (big) {
            popup(ps, vc, s);
            scraps(ps, vc, s);
            escapes(ps, vc, s);
            float k = fit(s.room), mid = edge(s.room) - DEEPNESS * P * k / 2;
            crumbs(ps, vc, s, SLAM, mid, HALF * P * k, DEEPNESS * P * k / 2, 16);
            crumbs(ps, vc, s, CLAP, mid, HALF * P * k, DEEPNESS * P * k / 2, 8);
            sparks(ps, vc, s, FULL, 1);
            return;
        }
        flipbook(ps, vc, s);
        loose(ps, vc, s);
        crumbs(ps, vc, s, THUD, spineZ(s.room), width(s.room) * P / 2, high(s.room) * P / 2, 9);
        sparks(ps, vc, s, POP, 0.8F);
    }

    /** Small pieces of the ground jump when something heavy lands next to them. */
    private static void crumbs(PoseStack ps, VertexConsumer vc, Set s, float at, float z, float halfX, float halfZ, int n) {
        float age = s.t - at;
        if (age <= 0 || age > 12 || s.few) return;
        for (int i = 0; i < n; i++) {
            float[] b = BITS[i + 11];
            float dx = Mth.sin(b[0]), dz = Mth.cos(b[0]), edge = Math.min(halfX / Math.max(0.01F, Math.abs(dx)), halfZ / Math.max(0.01F, Math.abs(dz))) + 0.05F + (0.4F + 0.5F * b[1]) * Flow.out(age / 10);
            float half = P * (b[3] > 0.6F ? 1 : 0.5F) * (1 - part(age, 9, 12));
            ps.pushPose();
            ps.translate(dx * edge, half + hop(age, 0, 6 + 3 * b[2], 0.25F + 0.55F * b[2]), z + dz * edge);
            ps.mulPose(Axis.YP.rotation(b[4] * 6 + age * 0.3F));
            Parts.airy = true;
            Parts.cube(ps, vc, Tex.HERE, half, s.light, 0xFFFFFF);
            Parts.airy = false;
            ps.popPose();
        }
    }

    /** Out of the figure in all directions, in the moment when it is real. */
    private static void sparks(PoseStack ps, VertexConsumer vc, Set s, float at, float reach) {
        float age = s.t - at;
        if (age <= 0 || age > 9) return;
        for (int i = 0; i < 18; i += s.few ? 3 : 1) {
            float[] b = BITS[i];
            float k = age / (6 + 3 * b[1]), far = 0.35F + reach * (0.5F + 0.7F * b[2]) * Flow.out(k);
            if (k >= 1) continue;
            ps.pushPose();
            ps.translate(s.doll.x + Mth.sin(b[0]) * far, s.doll.y + 0.9F + (b[3] - 0.4F) * 1.8F * far, s.doll.z + Mth.cos(b[0]) * far * 0.8F);
            Parts.sprite(ps, vc, Tex.SPARK, k, 0.13F, Parts.BRIGHT, 0xFF000000 | (i % 2 == 0 ? 0xFFF2B8 : 0xFFFFFF));
            ps.popPose();
        }
    }

    /** What was not flat enough in time is thrown out when the book claps shut: a cloud, a tree and a piece of the fence. */
    private void escapes(PoseStack ps, VertexConsumer vc, Set s) {
        for (int i = 0; i < (s.few ? 1 : 3); i++) {
            float age = s.t - CLAP - 0.4F * i, size = fit(s.room) * (1 - part(s.t, before + 12 + 3 * i, before + 20 + 3 * i));
            if (age <= 0 || size <= 0) continue;
            float k = Math.min(1, age / (11 + 2 * i)), side = i == 1 ? 1 : -1, far = Flow.out(k * 0.9F) / 0.999F, reach = i == 2 ? 1.75F : 1.25F;
            ps.pushPose();
            ps.translate(Mth.clamp(side * (0.5F + reach * far), -s.room.right() + 0.3F, s.room.left() - 0.3F), 0.06F + hop(k, 0, 1, 1.25F - 0.3F * i) + hop(age, 11 + 2 * i, 15 + 2 * i, 0.1F), edge(s.room) + Math.min(s.room.front(), 1.3F - 0.45F * i) * far);
            ps.mulPose(Axis.YP.rotationDegrees(side * 35 * far));
            // Ends on its back, after two turns in the air.
            ps.mulPose(Axis.XP.rotationDegrees(-90 - 720 * (1 - k)));
            ps.scale(size, size, size);
            int light = Parts.lit(s.light, 8);
            if (i == 0) {
                card(ps, vc, Tex.PLAIN, -7, -2, 7, 1, 0, light, 0xE2EEFA);
                card(ps, vc, Tex.PLAIN, -4, 1, 5, 3, 0, light, 0xF6FBFF);
            } else if (i == 1) {
                card(ps, vc, Tex.JUNGLE_LOG, -1, -6, 1, 0, 0, light, CUT);
                card(ps, vc, Tex.WOOL, -4, 0, 4, 4, 0, light, 0x4AA030);
                card(ps, vc, Tex.WOOL, -2, 4, 2, 6, 0, light, 0x5CB83C);
            } else for (int j = 0; j < 2; j++) card(ps, vc, Tex.OAK, -4 + j * 5, -3, -2 + j * 5, 3, 0, light, CUT);
            ps.popPose();
        }
    }

    private static final int[] COLOURS = {0xFFFFFF, 0x7CC250, 0xFFDA3A, 0xE0343C, 0x8CC4F5, 0xF7EFD8};

    /** Scraps of paper: a few when the figure tears itself off, and a whole wind of them when the book claps shut. */
    private void scraps(PoseStack ps, VertexConsumer vc, Set s) {
        for (int i = 0; i < BITS.length; i += s.few ? 3 : 1) {
            float[] b = BITS[i];
            boolean first = i % 4 == 0;
            float age = s.t - (first ? FULL : CLAP + 0.3F + b[4]), size = 1 - part(s.t, before + 14 + 12 * b[5], before + 24 + 12 * b[5]);
            if (age <= 0 || size <= 0) continue;
            float far = Flow.out(age / (12 + 8 * b[1])), side = (first ? i % 8 == 0 : i % 2 == 0) ? 1 : -1;
            // Never through the place where the figure stands.
            side *= 0.32F + 0.86F * b[2];
            float x = Mth.clamp(first ? side * 1.1F * far : side * (1.3F + 0.8F * far), -s.room.right(), s.room.left()), z = first ? edge(s.room) - 0.3F + Mth.cos(b[0]) * 0.8F * far : edge(s.room) + Math.min(s.room.front(), 1.1F + 1.5F * b[1]) * far;
            float y = Math.max(0.05F, (first ? 1.2F + 0.8F * b[3] : 0.35F + 1.5F * b[3]) * Mth.sin(Math.min(1, age / 8) * Mth.HALF_PI) - Math.max(0, age - 6) * (0.05F + 0.05F * b[2]));
            boolean lies = y < 0.06F;
            ps.pushPose();
            ps.translate(x + (lies ? 0 : 0.1F * Mth.sin(age * 0.5F + i)), y, z);
            ps.mulPose(Axis.YP.rotation(b[0]));
            if (!lies) { ps.mulPose(Axis.XP.rotation(age * (0.3F + 0.4F * b[4]))); ps.mulPose(Axis.ZP.rotation(0.6F * Mth.sin(age * 0.6F + i))); }
            ps.scale(size, size, size);
            float h = b[3] > 0.7F ? 2 : b[3] > 0.35F ? 1.5F : 1;
            box(ps, vc, Tex.PLAIN, -h, -0.25F, -h, h, 0.25F, h, Parts.lit(s.light, 5), COLOURS[i % COLOURS.length]);
            ps.popPose();
        }
    }

    @Override void soft(PoseStack ps, VertexConsumer vc, Set s) {
        if (big) {
            float k = fit(s.room), mid = edge(s.room) - DEEPNESS * P * k / 2;
            dust(ps, vc, s, SLAM, 0, mid, HALF * P * k, DEEPNESS * P * k / 2, 40, 1);
            dust(ps, vc, s, STEPS, 0, 0, 0.2F, 0.2F, 12, 0.7F);
            dust(ps, vc, s, CLAP, 0, mid, HALF * P * k, DEEPNESS * P * k / 2, 30, 1);
            dust(ps, vc, s, before + 35, 0, mid, 0.3F, 0.3F, 14, 0.8F);
            return;
        }
        int w = width(s.room), h = high(s.room);
        boolean falls = s.room.back() > 2;
        dust(ps, vc, s, THUD, 0, spineZ(s.room), w * P / 2, h * P / 2, 26, 0.8F);
        dust(ps, vc, s, OPEN, spineX(s.room), spineZ(s.room), w * P * 0.8F, 0.15F, 14, 0.7F);
        dust(ps, vc, s, LAND, 0, 0, 0.2F, 0.2F, 10, 0.6F);
        if (falls) dust(ps, vc, s, DOWN, -aside(DOWN), spineZ(s.room) - h * P / 2, w * P / 2, h * P / 2, 20, 0.8F);
        dust(ps, vc, s, GONE - 2, -aside(GONE), spineZ(s.room) - (falls ? h * P / 2 : 0), 0.2F, 0.2F, 10, 0.7F);
    }

    /** Out from under the edges of something that has just landed. */
    private static void dust(PoseStack ps, VertexConsumer vc, Set s, float at, float x, float z, float halfX, float halfZ, int n, float much) {
        float age = s.t - at;
        if (age <= 0 || age > 16) return;
        for (int i = 0; i < n; i += s.few ? 2 : 1) {
            float[] b = BITS[i];
            float k = age / (8 + 8 * b[2]);
            if (k >= 1) continue;
            float dx = Mth.sin(b[0]), dz = Mth.cos(b[0]), edge = Math.min(halfX / Math.max(0.01F, Math.abs(dx)), halfZ / Math.max(0.01F, Math.abs(dz))) + 0.9F * much * Flow.out(k) * (0.4F + b[1]);
            ps.pushPose();
            ps.translate(x + dx * edge, 0.1F + 0.45F * much * b[4] * Flow.out(k), z + dz * edge);
            Parts.sprite(ps, vc, Tex.PUFF, k, (0.12F + 0.14F * b[3]) * much, s.light, 0xE0000000 | (i % 2 == 0 ? 0xF0E6D0 : 0xDCCFB4));
            ps.popPose();
        }
    }

    @Override void shine(PoseStack ps, VertexConsumer vc, Set s, float unit, float strength) {
        float t = s.t;
        // A flash when the figure is real, and one when the giant book opens. The rest is done by bright paper.
        int real = big ? FULL : POP;
        ps.pushPose();
        ps.translate(s.doll.x, s.doll.y + 0.9F, s.doll.z - 0.45F);
        if (t >= real) Glow.add(ps, vc, unit * (1.2F + 1.2F * Flow.out((t - real) / 5)), 0xFFF3D0, 0.7F * jolt(t, real) * strength);
        ps.popPose();
        if (!big) return;
        float k = fit(s.room);
        ps.pushPose();
        ps.translate(0, 0.35F * k, edge(s.room) - 0.1F);
        Glow.add(ps, vc, unit * 1.7F * k, unit * 0.7F * k, Glow.WARM, 0.5F * during(t, CREAK + 1, WIDE, 3) * strength);
        ps.popPose();
    }

    @Override void sound(int t, Room room, Noise.At at) {
        if (!big) {
            if (t == THUD) { at.play(SoundEvents.CHISELED_BOOKSHELF_INSERT, 1, 0.6F); at.play(SoundEvents.PLAYER_BIG_FALL, 0.8F, 0.7F); }
            if (t == THUD + 2 || t == THUD + 4 || t == THUD + 5) at.play(SoundEvents.BOOK_PUT, 0.6F, 0.8F + 0.1F * (t - THUD));
            if (t == JUMP) at.play(SoundEvents.SLIME_JUMP_SMALL, 0.6F, 0.8F);
            if (t == OPEN) at.play(SoundEvents.CHISELED_BOOKSHELF_INSERT, 1, 0.8F);
            for (int i = 0; i < PAGES; i += i < 8 ? 1 : 3) if (t == Math.round(STARTS[i])) { at.play(SoundEvents.BOOK_PAGE_TURN, 0.7F + 0.3F * i / PAGES, 0.8F + 1.1F * i / PAGES); break; }
            if (t == POP) { at.play(SoundEvents.CHICKEN_EGG, 1, 1.2F); at.play(SoundEvents.AMETHYST_BLOCK_CHIME, 0.9F, 1.4F); }
            if (t == LAND) at.play(SoundEvents.PLAYER_SMALL_FALL, 1, 1.1F);
            if (t == SHUT) at.play(SoundEvents.BOOK_PUT, 1, 0.8F);
            if (t == SHUT + 2) at.play(SoundEvents.WOOL_HIT, 1, 1.3F);
            if (t == BLOWN) at.play(SoundEvents.PUFFER_FISH_BLOW_OUT, 0.6F, 1.4F);
            if (t == DOWN) at.play(SoundEvents.CHISELED_BOOKSHELF_INSERT, 0.9F, 0.7F);
            if (t == GONE - 5) at.play(SoundEvents.CHICKEN_EGG, 0.5F, 1.6F);
            return;
        }
        if (t == SLAM) { at.play(SoundEvents.CHISELED_BOOKSHELF_INSERT, 1, 0.5F); at.play(SoundEvents.MACE_SMASH_GROUND, 0.7F, 0.7F); }
        if (t == CREAK || t == CREAK + 4) at.play(SoundEvents.WOODEN_DOOR_OPEN, 0.7F, t == CREAK ? 0.5F : 0.6F);
        if (t == WIDE) at.play(SoundEvents.BOOK_PUT, 1, 0.7F);
        float[] stands = {HILLS, SCHOOL, TOWER, TREE + 2, FENCE};
        for (int i = 0; i < stands.length; i++) if (t == Math.round(stands[i])) { at.play(SoundEvents.BOOK_PAGE_TURN, 0.9F, 1.1F + 0.1F * i); at.play(SoundEvents.NOTE_BLOCK_XYLOPHONE, 0.5F, new float[] {1, 1.26F, 1.5F, 1.68F, 2}[i]); }
        if (t == SUN) { at.play(SoundEvents.SLIME_BLOCK_PLACE, 0.8F, 1.7F); at.play(SoundEvents.NOTE_BLOCK_BELL, 0.6F, 1.2F); }
        if (t == ME) at.play(SoundEvents.BOOK_PAGE_TURN, 1, 0.8F);
        for (int i = 0; i < PULLS.length; i++) if (t == Math.round(PULLS[i])) at.play(SoundEvents.WOODEN_BUTTON_CLICK_ON, 0.7F, 1 + 0.22F * i);
        if (t == TORN) at.play(SoundEvents.SHEEP_SHEAR, 0.9F, 1.2F);
        if (t == SIDE) at.play(SoundEvents.NOTE_BLOCK_BIT, 0.5F, 0.8F);
        if (t == SIDE + 3) at.play(SoundEvents.NOTE_BLOCK_BIT, 0.5F, 0.6F);
        if (t == BACK || t == ROUND) at.play(SoundEvents.BOOK_PAGE_TURN, 0.8F, t == BACK ? 0.9F : 1.5F);
        if (t == ROUND + 4 || t == ROUND + 6) at.play(SoundEvents.WOOL_HIT, 0.6F, 1.6F);
        if (t == BREATH) at.play(SoundEvents.PUFFER_FISH_BLOW_UP, 0.8F, 1.1F);
        if (t == FULL) { at.play(SoundEvents.CHICKEN_EGG, 1, 0.8F); at.play(SoundEvents.NOTE_BLOCK_CHIME, 0.9F, 1.5F); }
        if (t == STEPS) at.play(SoundEvents.PLAYER_SMALL_FALL, 1, 1.1F);
        if (t == FOLD || t == FOLD + 3 || t == FOLD + 5) at.play(SoundEvents.BOOK_PAGE_TURN, 0.8F, 1.3F - 0.1F * (t - FOLD));
        if (t == CLAP) { at.play(SoundEvents.CHISELED_BOOKSHELF_INSERT, 1, 0.5F); at.play(SoundEvents.BOOK_PUT, 1, 0.6F); }
        if (t == before + 8) at.play(SoundEvents.SLIME_BLOCK_PLACE, 0.7F, 1.8F);
        if (t == before + 19) at.play(SoundEvents.BOOK_PUT, 0.9F, 0.9F);
        if (t == before + 34) at.play(SoundEvents.CHICKEN_EGG, 0.5F, 1.5F);
    }

    // ---- the way out --------------------------------------------------------------------------------

    /** Bits of paper out of a book that has just shut, from a line `half` long to both sides. age: since then, left: how large they still are. */
    private static void bits(PoseStack ps, VertexConsumer vc, Set s, float age, float y, float z, float half, float left, boolean coloured) {
        if (age <= 0 || left <= 0.02F) return;
        for (int i = 0; i < BITS.length; i += s.few ? 3 : 1) {
            float[] b = BITS[i];
            float side = 2 * b[1] - 1, far = Flow.out(age / (9 + 6 * b[2])), out = side * (half + 0.9F * far), high = y + (0.5F + 1.1F * b[3]) * Mth.sin(Math.min(1, age / 7) * Mth.HALF_PI) - Math.max(0, age - 5) * (0.06F + 0.05F * b[4]);
            float size = left * Flow.clamp(age), h = b[5] > 0.6F ? 1.5F : 1;
            boolean lies = high < 0.05F;
            ps.pushPose();
            ps.translate(Mth.clamp(out, 0.1F - s.room.right(), s.room.left() - 0.1F) + (lies ? 0 : 0.08F * Mth.sin(age * 0.6F + i)), Mth.clamp(high, 0.04F, s.room.up() - 0.1F), z + Math.min(s.room.front(), 0.3F + 1.2F * b[4]) * far * (i % 3 == 0 ? -0.4F : 1));
            ps.mulPose(Axis.YP.rotation(b[0]));
            if (!lies) { ps.mulPose(Axis.XP.rotation(age * (0.4F + 0.4F * b[2]))); ps.mulPose(Axis.ZP.rotation(0.6F * Mth.sin(age * 0.6F + i))); }
            ps.scale(size, size, size);
            Parts.airy = true;
            box(ps, vc, Tex.SNOW, -h, -0.25F, -h, h, 0.25F, h, Parts.lit(s.light, 7), coloured ? COLOURS[i % COLOURS.length] : i % 4 == 0 ? OLD : PAGE);
            Parts.airy = false;
            ps.popPose();
        }
    }

    /** The flip book the other way round: every page that sweeps past takes a slice of whoever stands there with it, this time from the hat down. */
    private final class Wiped extends Exit {
        /** The book stands, is open; the hands look for the head, they give up; the legs jump and are down again; the book is shut, is kicked from inside, begins to fall over, lies, is gone. */
        private static final int FELL = 7, STANDS = 11, FEELS = 21, SHRUG = 26, JUMPS = 37, DOWN_AGAIN = 41, CLOSED = 47, KICK = 50, TIPS = 54, LIES = 60, AWAY = 69;
        /** Each page: when it goes, how long it takes, and how much of the figure is left when it is past, in pixels from the ground. */
        private static final float[] GOES = {12, 17, 27.5F, 28.4F, 29.3F, 30.2F, 31, 31.8F, 40.2F}, NEEDS = {5.5F, 4.5F, 3.4F, 3.2F, 3, 2.9F, 2.8F, 2.7F, 3.4F};
        private static final int[] LEFT = {28, 24, 22, 20, 18, 16, 14, 12, 0};

        Wiped() { super(SceneBook.this, 44, 26); }

        @Override float far() { return SceneBook.this.far(); }

        @Override float wide() { return SceneBook.this.wide(); }

        private static float open(float t) { return Flow.pop(part(t, FELL + 1, STANDS + 2)) * (1 - Flow.in(part(t, CLOSED - 4, CLOSED))) + 0.1F * hop(t, KICK, KICK + 1.6F, 1) + 0.13F * hop(t, KICK + 2, KICK + 3.8F, 1); }

        /** How far the front cover can open before it meets a wall. */
        private static float widest(Room room) {
            float has = Flow.clamp((room.right() + spineX(room) - THICK * P) / (width(room) * P));
            return Math.min(180 - LEAN, 90 + (float) Math.toDegrees(Math.asin(has)));
        }

        /** Where page i stands, k: how far it is on its way from the left to the right. */
        private static float angle(Room room, float k) { return Mth.lerp(k * k * (3 - 2 * k), widest(room), LEAN); }

        private static float way(float t, int i) { return part(t, GOES[i], GOES[i] + NEEDS[i]); }

        @Override void figure(float t, Room room, Doll d) {
            d.gone = t >= before - 0.2F;
            // The ground shakes; a look over the shoulder; that is where the first page comes from.
            float fright = during(t, FELL, FELL + 5, 1.6F), look = during(t, 8.5F, GOES[0] + 4.5F, 2.6F), what = during(t, GOES[0] + 4, GOES[1] + 3, 2);
            d.y = hop(t, FELL, FELL + 4, 0.16F);
            d.yaw = -26 * look;
            d.st.headYaw = 58 * look;
            d.st.headPitch = -26 * what;
            d.st.headTilt = 8 * what;
            d.st.lift = 12 * look + 48 * fright + 16 * what;
            d.st.leftOut = 12 * look + 48 * fright + 16 * what;
            d.squash(0.14F * wobble(t, FELL + 4, 1.4F, 0.6F) * (1 - part(t, FELL + 8, FELL + 10)));
            // Nothing there. Both hands pat the air where the head was.
            float feels = during(t, FEELS - 1, SHRUG + 0.5F, 1.8F), pat = Mth.sin((t - FEELS) * 2.1F), shrug = during(t, SHRUG - 0.5F, SHRUG + 4, 1.6F);
            d.pivot = 0.7F;
            d.st.lift += (186 + 17 * pat) * feels + 58 * shrug;
            d.st.leftOut += (186 - 17 * pat) * feels + 58 * shrug;
            d.roll = 5 * pat * feels;
            d.pitch = -4 * feels;
            // Only legs: their knees knock, then they jump as high as they can.
            float knock = during(t, 33.5F, JUMPS + 0.5F, 1.2F), way = part(t, JUMPS, DOWN_AGAIN), air = Mth.sin(way * Mth.PI), low = during(t, JUMPS - 1.8F, JUMPS + 0.8F, 1.3F), hit = wobble(t, DOWN_AGAIN, 1.5F, 0.6F);
            d.x = 0.03F * Mth.sin(t * 5.2F) * knock;
            d.y += hop(t, JUMPS, DOWN_AGAIN, 0.42F);
            d.st.rightApart = 34 * air + (6 + 6 * Mth.sin(t * 5.2F)) * knock;
            d.st.leftApart = 34 * air + (6 - 6 * Mth.sin(t * 5.2F)) * knock;
            d.st.rightLeg = -16 * air;
            d.st.leftLeg = 16 * air;
            if (t > JUMPS - 2) d.squash(0.24F * low + 0.2F * hit - 0.12F * air);
            if (t > GOES[0]) d.motion = taken(t, room, d);
        }

        /** What a page has met goes along with it on its front, and is flat when the page is down. */
        private static Skin.Motion taken(float t, Room room, Doll d) {
            Skin.Limb[] limbs = Skin.Limb.values();
            Matrix4f[] to = new Matrix4f[limbs.length], back = new Matrix4f[limbs.length];
            for (Skin.Limb l : limbs) {
                PoseStack q = new PoseStack();
                d.place(q);
                Doll.model(q);
                Skin.joint(q, l, d.st);
                to[l.ordinal()] = new Matrix4f(q.last().pose());
                back[l.ordinal()] = new Matrix4f(q.last().pose()).invert();
            }
            float sx = spineX(room), sz = spineZ(room), edge = (width(room) - 2) * P, top = (high(room) - 2) * P;
            Vector3f at = new Vector3f();
            return (c, p) -> {
                float high = 32 * c.rise;
                int i = 0;
                while (high < LEFT[i]) i++;
                float k = way(t, i);
                // Next to what is missing the cubes need their inner sides.
                if (k <= 0) { if (i > 0 && t > GOES[i - 1] && high > LEFT[i - 1] - 2) p.spin = 1e-4F; return; }
                p.spin = 1e-4F;
                to[c.limb.ordinal()].transformPosition(c.x, c.y, c.z, at);
                float dx = at.x - sx, dz = at.z - sz, was = (float) Math.toDegrees(Math.atan2(dz, dx)), now = angle(room, k);
                if (was < now) return;
                float left = part(now, LEAN + 1, was);
                if (k >= 1 || left < 0.03F) { p.size = 0; return; }
                float r = Mth.sqrt(dx * dx + dz * dz), on = Mth.lerp(Flow.smooth((was - now) / 14), r, Math.min(r, edge)), turned = now * Mth.DEG_TO_RAD - 1.4F * P / Math.max(0.2F, on);
                at.set(sx + on * Mth.cos(turned), Mth.lerp(1 - left, at.y, Mth.clamp(at.y, 2 * P, top)), sz + on * Mth.sin(turned));
                back[c.limb.ordinal()].transformPosition(at);
                p.dx = at.x - c.x;
                p.dy = at.y - c.y;
                p.dz = at.z - c.z;
                p.size = 0.3F + 0.7F * left;
            };
        }

        /** To the foot of the spine. It comes down standing, as somebody puts a book on a table. */
        private void put(PoseStack ps, float t, Room room) {
            int w = width(room), h = high(room);
            float from = room.roofed() ? Math.max(0.1F, room.up() - h * P - 0.1F) : 7, fall = part(t, 0, FELL), hit = wobble(t, FELL, 1.5F, 0.5F) * (1 - part(t, FELL + 7, FELL + 9)), shut = wobble(t, CLOSED, 1.4F, 0.4F);
            float jig = 0.03F * during(t, GOES[2], CLOSED - 3, 3) * Math.abs(Mth.sin(t * 1.9F));
            ps.translate(spineX(room), (t < FELL ? from * (1 - fall * fall) : 0) + hop(t, FELL, FELL + 3.5F, 0.12F) + jig + hop(t, CLOSED, CLOSED + 3, 0.16F) + hop(t, KICK, KICK + 1.8F, 0.1F) + hop(t, KICK + 2, KICK + 4, 0.14F), spineZ(room));
            // The legs have not given up in there.
            float kicked = 7 * hop(t, KICK, KICK + 1.8F, 1) - 9 * hop(t, KICK + 2, KICK + 4, 1);
            if (kicked != 0) { go(ps, w / 2F, 0, 0); ps.mulPose(Axis.ZP.rotationDegrees(kicked)); go(ps, -w / 2F, 0, 0); }
            if (t < FELL) { go(ps, w / 2F, 0, 0); ps.mulPose(Axis.ZP.rotationDegrees((room.roofed() ? -4 : -14) * (1 - fall))); go(ps, -w / 2F, 0, 0); }
            if (room.roofed() && t < 3) { float s = Flow.pop(t / 3); go(ps, w / 2F, h / 2F, 0); ps.scale(s, s, s); go(ps, -w / 2F, -h / 2F, 0); }
            float most = (float) Math.toDegrees(Math.asin(Mth.clamp((room.back() + spineZ(room)) / (h * P), 0, 1))), over = most * (1 - drop(t, TIPS, LIES, 0.09F));
            ps.mulPose(Axis.XP.rotationDegrees(-over - 4 * hit + 6 * shut * (1 - part(t, TIPS - 3, TIPS))));
            ps.translate(0, 0, P * over / 90);
            ps.scale(1 + 0.05F * hit + 0.04F * shut, 1 - 0.12F * hit - 0.1F * shut, 1);
            float gone = part(t, AWAY - 7, AWAY);
            if (gone > 0) { float s = 1 + 0.12F * Mth.sin(Math.min(1, gone * 3) * Mth.PI) - Flow.in(gone); go(ps, w / 2F, h / 2F, 0); ps.scale(s, s, s); ps.mulPose(Axis.ZP.rotationDegrees(70 * gone * gone)); go(ps, -w / 2F, -h / 2F, 0); }
        }

        @Override void ground(PoseStack ps, VertexConsumer vc, Set s) {
            if (s.few) return;
            float t = s.t, size = part(t, 0, FELL) * (1 - part(t, AWAY - 7, AWAY)), shut = 1 - Flow.clamp(open(t)), w = width(s.room) * P;
            if (size > 0 && t < TIPS) Ground.shadow(ps, vc, spineX(s.room) * (1 - shut), spineZ(s.room) + 0.1F, w * (1.15F - 0.45F * shut) * size, 0.45F * size, 4 * (1 - part(t, 0, FELL)), s.light);
            if (t < GOES[8] + 2) Ground.shadow(ps, vc, s.doll.x, 0, 0.5F, 0.5F, s.doll.y, s.light);
        }

        @Override void solid(PoseStack ps, VertexConsumer vc, Set s) {
            float t = s.t;
            if (t < AWAY && t > 0) {
                int w = width(s.room), h = high(s.room);
                float open = open(t), over = 1, left = widest(s.room) * open;
                for (int i = 0; i < GOES.length; i++) over -= way(t, i) / GOES.length;
                int light = inside(s.light, open);
                ps.pushPose();
                put(ps, t, s.room);
                tome(ps, vc, s, w, h, open, left, over, true);
                if (open > 0.3F) {
                    ps.pushPose();
                    leaf(ps, LEAN * Flow.clamp(open));
                    go(ps, 0, 0, Math.max(1, THICK * (1 - over)) + 0.06F);
                    writing(ps, vc, w, h, 0, light, 2);
                    ps.popPose();
                }
                for (int i = 0; i < GOES.length; i++) {
                    float k = way(t, i);
                    // The third one can hardly wait.
                    float peeks = i == 2 && k <= 0 ? during(t, FEELS + 2, GOES[2] + 4, 2) * (24 + 5 * Mth.sin(t * 2.7F)) : 0;
                    if (k <= 0 && peeks <= 0 || k >= 1) continue;
                    float dip = i == 2 ? 24 * (1 - k) * (k > 0 ? 1 : 0) : 0;
                    page(ps, vc, w, h, open, left, over, 1 - k, angle(s.room, k) - peeks - dip, light, i);
                }
                ps.popPose();
            }
            // What a head is made of here: paper.
            if (t > GOES[0] + 2 && t < GOES[1] + NEEDS[1] * 0.5F && !s.doll.gone) {
                ps.pushPose();
                s.doll.limb(ps, Skin.Limb.HEAD);
                Parts.airy = true;
                Parts.box(ps, vc, Tex.SNOW, -0.13F, 0.02F, -0.13F, 0.13F, 0.225F, 0.13F, Parts.lit(s.light, 6), PAGE);
                Parts.airy = false;
                ps.popPose();
            }
            for (int i = 0; i < 5; i += s.few ? 2 : 1) stray(ps, vc, s, i, t - (GOES[2] + 1.5F * i), 1 - part(t, before + 10 + 10 * BITS[i][4], before + 15 + 10 * BITS[i][4]));
            crumbs(ps, vc, s, FELL, spineZ(s.room), width(s.room) * P / 2, 0.2F, 9);
            bits(ps, vc, s, t - CLOSED, high(s.room) * P - 0.15F, spineZ(s.room) + 0.15F, 0.55F, 1.3F * (1 - part(t, before + 16, before + 25)), false);
        }

        @Override void soft(PoseStack ps, VertexConsumer vc, Set s) {
            float w = width(s.room) * P / 2, z = spineZ(s.room);
            boolean falls = s.room.back() > 2;
            dust(ps, vc, s, FELL, 0, z, w, 0.2F, 18, 0.7F);
            dust(ps, vc, s, DOWN_AGAIN, 0, 0, 0.2F, 0.2F, 8, 0.5F);
            dust(ps, vc, s, CLOSED, 0, z, w, 0.2F, 18, 0.8F);
            if (falls) dust(ps, vc, s, LIES, 0, z - w, w, w, 16, 0.8F);
            dust(ps, vc, s, AWAY - 2, 0, z - (falls ? 1 : 0), 0.2F, 0.2F, 10, 0.7F);
        }

        @Override void camera(float t, Room room, Cam c) {
            float reads = during(t, 2, CLOSED + 6, 8), legs = during(t, 31, CLOSED + 1, 5);
            c.near = 1 - 0.14F * reads - 0.08F * legs;
            c.z = -0.4F * reads;
            c.x = -0.3F * reads;
            c.y = -0.12F * reads - 0.22F * legs;
            c.shake = 0.08F * jolt(t, FELL) + 0.1F * jolt(t, CLOSED);
        }

        @Override void sound(int t, Room room, Noise.At at) {
            if (t == FELL) { at.play(SoundEvents.CHISELED_BOOKSHELF_INSERT, 1, 0.6F); at.play(SoundEvents.PLAYER_BIG_FALL, 0.7F, 0.7F); }
            if (t == STANDS - 1) at.play(SoundEvents.BOOK_PUT, 0.8F, 0.8F);
            if (t == GOES[0] || t == GOES[1]) at.play(SoundEvents.BOOK_PAGE_TURN, 1, t == GOES[0] ? 0.8F : 0.9F);
            if (t == GOES[0] + 3 || t == GOES[1] + 3) at.play(SoundEvents.CHICKEN_EGG, 0.7F, t == GOES[0] + 3 ? 1.3F : 1.1F);
            if (t == FEELS + 1 || t == FEELS + 3 || t == FEELS + 4) at.play(SoundEvents.WOOL_HIT, 0.7F, 1.3F);
            if (t >= 28 && t <= 33) at.play(SoundEvents.BOOK_PAGE_TURN, 0.8F, 1.1F + 0.13F * (t - 28));
            if (t == JUMPS) at.play(SoundEvents.SLIME_JUMP_SMALL, 0.8F, 1.4F);
            if (t == DOWN_AGAIN) { at.play(SoundEvents.PLAYER_SMALL_FALL, 0.8F, 1.3F); at.play(SoundEvents.BOOK_PAGE_TURN, 1, 1.2F); }
            if (t == CLOSED) { at.play(SoundEvents.CHISELED_BOOKSHELF_INSERT, 1, 0.7F); at.play(SoundEvents.BOOK_PUT, 1, 0.8F); }
            if (t == KICK || t == KICK + 2) at.play(SoundEvents.CHISELED_BOOKSHELF_PICKUP, 1, t == KICK ? 0.9F : 1.1F);
            if (t == LIES) at.play(SoundEvents.CHISELED_BOOKSHELF_INSERT, 0.8F, 0.7F);
            if (t == AWAY - 4) at.play(SoundEvents.CHICKEN_EGG, 0.5F, 1.6F);
        }
    }

    /** Back into the pop-up book: it falls open behind the figure, the school stands up, and whoever jumps in there is cardboard, waves goodbye and is folded away with everything else. */
    private final class Folded extends Exit {
        /** The book lands and is open; the figure jumps and is flat; it falls on its back; the book is shut, swallows the tab, and burps. */
        private static final int LANDS = 7, OPENED = 13, JUMPS = 21, FLAT = 28, FALLS = 52, SHUTS = 58, GULP = SHUTS + 5, BURP = SHUTS + 7;
        private static final Acts OUT = new Acts(10.5F, 12.5F, 13, 16, 15.5F, 17.5F, 19, 18, FLAT, 43.5F, 4.5F, true);
        /** Somebody pulls the tab, out and in: goodbye, goodbye, and the last one leaves the arm up. */
        private static final float[] WAVES = {32.5F, 35.3F, 37.8F, 40.2F, 42.4F};

        Folded() { super(SceneBook.this, SHUTS, 24); }

        @Override float far() { return SceneBook.this.far(); }

        @Override float wide() { return SceneBook.this.wide(); }

        @Override void figure(float t, Room room, Doll d) {
            d.gone = t >= before - 0.3F;
            float k = fit(room), small = Math.max(0.5F, 0.75F * k), pz = edge(room) - 6 * P * k, py = FLOOR * P * k;
            if (t < FLAT) {
                // It is thrown up a little; it looks round; it knows this school; and in, backwards.
                float fright = during(t, LANDS, LANDS + 5, 1.6F), look = during(t, 9, JUMPS - 2, 3), way = part(t, JUMPS, FLAT), low = during(t, JUMPS - 3.5F, JUMPS + 0.8F, 2), air = Mth.sin(way * Mth.PI), mid = 2 * way - 1, joy = hop(t, 14.5F, 17.5F, 0.16F);
                d.y = hop(t, LANDS, LANDS + 4, 0.18F) + joy + py * way + Mth.clamp(room.up() - 2.5F, 0.12F, 0.7F) * (1 - mid * mid);
                d.z = pz * way;
                d.pivot = 0.9F;
                d.yaw = -30 * look;
                d.st.headYaw = 62 * look;
                d.pitch = -14 * air;
                d.squash(0.24F * low - 0.12F * air);
                float size = Mth.lerp(way, 1, small);
                d.sx *= size; d.sy *= size; d.sz *= size;
                d.st.lift = d.st.leftOut = 44 * fright + 380 * joy + 130 * air;
                d.st.rightSwing = d.st.leftSwing = 50 * low;
                d.st.rightApart = d.st.leftApart = 24 * air;
                return;
            }
            // Slap: too wide, too low, and as thick as cardboard.
            float slap = wobble(t, FLAT, 1.2F, 0.36F), wave = 0, jerk = 0, arms = 1 - ease(t, FLAT + 1, FLAT + 4);
            for (int i = 0; i < WAVES.length; i++) {
                float e = i % 2 == 0 ? 1 : -1;
                wave += e * Flow.pop(part(t, WAVES[i], WAVES[i] + 1.6F));
                jerk += e * wobble(t, WAVES[i], 1.7F, 0.55F);
            }
            d.z = pz;
            // At the end it lies on top of everything else.
            float down = 1 - drop(t, FALLS, FALLS + 3.6F, 0.07F);
            d.y = py + hop(t, FLAT, FLAT + 3, 0.1F) + 3.4F * P * k * down;
            d.sx = small * (1 + 0.3F * slap);
            d.sy = small * (1 - 0.26F * slap);
            d.sz = Mth.lerp(Flow.out((t - FLAT) / 1.4F), small, 0.08F);
            // It trembles as card does, and once one sees how thin it is.
            d.pitch = 13 * (float) (Math.exp(-(t - FLAT) * 0.2F) * Math.sin((t - FLAT) * 1.05F)) - 88 * down;
            d.yaw = 58 * during(t, FLAT + 1, FLAT + 4.6F, 1.7F);
            // Everybody else is gone already.
            float alone = during(t, FALLS - 3.2F, FALLS + 1, 1.4F) * Mth.sin((t - FALLS) * 2.6F), again = 26 * Mth.sin((t - FALLS) * 2.4F) * during(t, FALLS + 2.6F, SHUTS, 1.2F);
            d.roll = 5 * jerk + 3 * alone;
            d.st.lift = 26 + 118 * wave + again;
            d.st.leftOut = 26 + 60 * arms;
            d.st.lift += 60 * arms;
            d.st.rightApart = d.st.leftApart = 5 + 14 * arms;
            d.st.headTilt = 11 * jerk + 16 * alone;
        }

        /** As in {@link #lid(float)}, only quicker. */
        private float cover(float t) {
            float shut = part(t, SHUTS - 7, SHUTS), angle = 90 * (1 - Flow.smooth(part(t, LANDS + 0.5F, OPENED))) - 7 * ease(t, OPENED - 3, OPENED) - 9 * wobble(t, OPENED, 0.8F, 0.25F) * part(t, OPENED, OPENED + 1) - 0.35F * gust(t, FLAT);
            return Mth.lerp(shut * shut * shut, angle, 90) - 13 * hop(t, BURP - 0.6F, BURP + 2.6F, 1);
        }

        @Override void ground(PoseStack ps, VertexConsumer vc, Set s) {
            float t = s.t, k = fit(s.room), size = 1 - part(t, before + 13, before + 22), grown = part(t, 0, LANDS);
            if (s.few && t > LANDS) return;
            if (size > 0) Ground.shadow(ps, vc, 0, edge(s.room) - DEEPNESS * P * k / 2, HALF * P * k * 1.2F * size * grown, DEEPNESS * P * k * 0.72F * size * grown, 4 * (1 - grown), s.light);
            if (t < FLAT) Ground.shadow(ps, vc, s.doll.x, s.doll.z, 0.5F, 0.5F, s.doll.y, s.light);
        }

        @Override void solid(PoseStack ps, VertexConsumer vc, Set s) {
            float t = s.t, k = fit(s.room), mid = edge(s.room) - DEEPNESS * P * k / 2;
            int paper = Parts.lit(s.light, 8);
            if (t < before + 22 && t > 0) {
                ps.pushPose();
                lay(ps, t, s.room, LANDS, SHUTS, before + 12, 10);
                // It has it down.
                float full = wobble(t, GULP, 1.2F, 0.4F);
                ps.scale(1 - 0.03F * full, 1 + 0.3F * full, 1);
                float lid = cover(t);
                spread(ps, vc, s, lid, paper);
                if (lid < 88 && t > LANDS && t < SHUTS) world(ps, vc, s, OUT, paper);
                handle(ps, vc, t, paper);
                ps.popPose();
            }
            if (t > FLAT + 0.7F && !s.doll.gone) backing(ps, vc, s, paper);
            crumbs(ps, vc, s, LANDS, mid, HALF * P * k, DEEPNESS * P * k / 2, 16);
            sparks(ps, vc, s, FLAT, 0.8F);
            crumbs(ps, vc, s, SHUTS, mid, HALF * P * k, DEEPNESS * P * k / 2, 8);
            bits(ps, vc, s, t - SHUTS, 0.3F * k, edge(s.room) - 0.1F, HALF * P * k * 0.8F, (0.7F + 0.9F * k) * (1 - part(t, before + 13, before + 23)), true);
        }

        /** The tab for the arm. It is still out when the book is shut, and then the book swallows it. */
        private static void handle(PoseStack ps, VertexConsumer vc, float t, int light) {
            if (t < FLAT + 1) return;
            float out = 5 * Flow.pop(part(t, FLAT + 1, FLAT + 4));
            for (int i = 0; i < WAVES.length; i++) out += (i % 2 == 0 ? 7 : -7) * Flow.pop(part(t, WAVES[i], WAVES[i] + 1.6F));
            out += 2 * wobble(t, SHUTS, 1.8F, 0.3F) - 17 * Flow.in(part(t, GULP - 2.5F, GULP));
            if (out < -4) return;
            ps.pushPose();
            go(ps, 11, 2.5F, out);
            strip(ps, vc, 14, light);
            ps.popPose();
        }

        @Override void soft(PoseStack ps, VertexConsumer vc, Set s) {
            float k = fit(s.room), mid = edge(s.room) - DEEPNESS * P * k / 2;
            dust(ps, vc, s, LANDS, 0, mid, HALF * P * k, DEEPNESS * P * k / 2, 36, 1);
            dust(ps, vc, s, SHUTS, 0, mid, HALF * P * k, DEEPNESS * P * k / 2, 30, 1);
            dust(ps, vc, s, BURP, 0, edge(s.room) + 0.05F, HALF * P * k * 0.5F, 0.1F, 14, 0.8F);
            dust(ps, vc, s, before + 20, 0, mid, 0.3F, 0.3F, 14, 0.8F);
        }

        @Override void shine(PoseStack ps, VertexConsumer vc, Set s, float unit, float strength) {
            float k = fit(s.room);
            ps.pushPose();
            ps.translate(0, 0.35F * k, edge(s.room) - 0.1F);
            Glow.add(ps, vc, unit * 1.7F * k, unit * 0.7F * k, Glow.WARM, 0.5F * during(s.t, LANDS + 1, OPENED + 2, 3) * strength);
            ps.popPose();
        }

        @Override void camera(float t, Room room, Cam c) {
            float all = during(t, 3, SHUTS + 8, 9), close = during(t, FLAT, FALLS + 2, 6), shut = during(t, SHUTS - 6, SHUTS + 12, 6);
            c.y = 0.35F * during(t, 6, FALLS + 5, 9) - 0.3F * close - 0.45F * shut;
            c.near = 1 + 0.03F * all - 0.2F * close - 0.24F * shut - 0.35F * (1 - fit(room)) * all;
            c.z = -1 * all;
            c.shake = 0.18F * jolt(t, LANDS) + 0.05F * jolt(t, OPENED) + 0.06F * jolt(t, FLAT) + 0.17F * jolt(t, SHUTS);
        }

        @Override void sound(int t, Room room, Noise.At at) {
            if (t == LANDS) { at.play(SoundEvents.CHISELED_BOOKSHELF_INSERT, 1, 0.5F); at.play(SoundEvents.MACE_SMASH_GROUND, 0.7F, 0.7F); }
            if (t == LANDS + 2) at.play(SoundEvents.WOODEN_DOOR_OPEN, 0.7F, 0.6F);
            if (t == OPENED) at.play(SoundEvents.BOOK_PUT, 1, 0.7F);
            float[] stands = {OUT.hills, OUT.school + 1, OUT.tower, OUT.fence};
            for (int i = 0; i < stands.length; i++) if (t == Mth.ceil(stands[i])) { at.play(SoundEvents.BOOK_PAGE_TURN, 0.9F, 1.1F + 0.1F * i); at.play(SoundEvents.NOTE_BLOCK_XYLOPHONE, 0.5F, new float[] {1, 1.26F, 1.5F, 2}[i]); }
            if (t == JUMPS) at.play(SoundEvents.SLIME_JUMP_SMALL, 0.8F, 1);
            if (t == FLAT) { at.play(SoundEvents.WOOL_HIT, 1, 0.8F); at.play(SoundEvents.BOOK_PUT, 1, 1.4F); }
            for (int i = 0; i < WAVES.length; i++) if (t == Math.round(WAVES[i])) at.play(SoundEvents.WOODEN_BUTTON_CLICK_ON, 0.7F, i % 2 == 0 ? 1.3F : 1);
            if (t == 44 || t == 46 || t == 48) at.play(SoundEvents.BOOK_PAGE_TURN, 0.8F, 1.3F - 0.05F * (t - 44));
            if (t == FALLS + 3) at.play(SoundEvents.WOOL_HIT, 0.8F, 1.1F);
            if (t == SHUTS) { at.play(SoundEvents.CHISELED_BOOKSHELF_INSERT, 1, 0.5F); at.play(SoundEvents.BOOK_PUT, 1, 0.6F); }
            if (t == GULP - 1) at.play(SoundEvents.SLIME_BLOCK_PLACE, 0.8F, 1.5F);
            if (t == BURP) at.play(SoundEvents.PLAYER_BURP, 0.8F, 0.8F);
            if (t == before + 19) at.play(SoundEvents.CHICKEN_EGG, 0.5F, 1.5F);
        }
    }

    // ---- the picture in the shop ----------------------------------------------------------------------

    @Override void icon(PoseStack ps, VertexConsumer vc, float t) {
        float a = Math.max(0, t);
        int light = Parts.BRIGHT;
        ps.pushPose();
        ps.mulPose(Axis.XP.rotationDegrees(24));
        ps.mulPose(Axis.YP.rotationDegrees(-16));
        ps.scale(16 / 26F, 16 / 26F, 16 / 26F);
        go(ps, 0, big ? -8 : -5, 0);
        for (int e = -1; e <= 1; e += 2) {
            ps.pushPose();
            ps.mulPose(Axis.ZP.rotationDegrees(e * 7));
            box(ps, vc, Tex.WOOL, e < 0 ? -12 : 0, -2, -7, e < 0 ? 0 : 12, -1, 7, light, LEATHER);
            Parts.airy = true;
            for (int i = 0; i < 2; i++) box(ps, vc, Tex.SNOW, e < 0 ? -11 : 0, i - 1, -6, e < 0 ? 0 : 11, i, 6, light, i == 0 ? OLD : PAGE);
            Parts.airy = false;
            box(ps, vc, Tex.GOLD, e < 0 ? -12.2F : 9.2F, -2.2F, 4.2F, e < 0 ? -9.2F : 12.2F, -0.8F, 7.2F, light, CUT);
            ps.popPose();
        }
        if (big) {
            go(ps, 0, 1, 0);
            card(ps, vc, Tex.QUARTZ, -7, 0, 7, 7, -2, light, 0xFFEFC4);
            card(ps, vc, Tex.CONCRETE, -8, 7, 8, 9, -2, light, 0xF0604A);
            card(ps, vc, Tex.QUARTZ, -3, 9, 3, 14, -2.4F, light, 0xFFEFC4);
            card(ps, vc, Tex.CONCRETE, -4, 14, 4, 16, -2, light, 0xF0604A);
            print(ps, vc, Tex.SPRUCE, -2, 0, 2, 5, -1.7F, light, CUT);
            for (int e = -1; e <= 1; e += 2) {
                float y = 5 + 0.5F * Mth.sin(a * 0.3F + e);
                card(ps, vc, Tex.JUNGLE_LOG, e * 9 - 1, 0, e * 9 + 1, y, 2, light, CUT);
                card(ps, vc, Tex.WOOL, e * 9 - 3, y, e * 9 + 3, y + 3, 2.1F, light, 0x4AA030);
                card(ps, vc, Tex.WOOL, e * 9 - 2, y + 3, e * 9 + 2, y + 5, 2.1F, light, 0x5CB83C);
            }
        } else for (int i = 0; i < 4; i++) {
            // Pages in the air.
            float k = (a * 0.04F + i / 4F + 0.1F) % 1;
            ps.pushPose();
            go(ps, 0, 1.6F, 0);
            ps.mulPose(Axis.ZP.rotationDegrees(12 + 156 * k));
            box(ps, vc, Tex.SNOW, 0, -0.25F, -6, 11, 0.25F, 6, light, i % 2 == 0 ? 0xFFF8E2 : 0xF0E0B8);
            ps.popPose();
        }
        ps.popPose();
    }
}
