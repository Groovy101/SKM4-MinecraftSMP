package dev.skm4.flow;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.skm4.flow.Petals.Act;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import org.joml.Vector3f;

/**
 * All that brings somebody here other than petals. Like the petals everything is worked out from the time alone, in blocks around the feet of the player with y up.
 * GATHER and SCATTER run from 0 to 1, FALL counts ticks.
 */
final class Winds {
    private static final int MANY = 460;
    private static final float[][] R = new float[MANY][8];

    static {
        RandomSource r = RandomSource.create(71);
        for (float[] f : R) for (int i = 0; i < f.length; i++) f[i] = r.nextFloat();
    }

    private static final int[] SAND = {0xE8C98A, 0xD9B26F, 0xF3DDA8, 0xC99A55, 0xEFD39A, 0xB9874A}, GREEN = {0xD8FF6A, 0xF2FFB0, 0xB8F04A},
            SHEET = {0xFFFFFF, 0xFFF8E6, 0xF2F6FF, 0xFFFFFF, 0xFFF3C8, 0xFFE3EA, 0xE2F0FF}, FIRE = {0xFFB02E, 0xFF7A1A, 0xFFD868, 0xF04A12, 0xFF9626}, CLOUD = {0x59627A, 0x747E98, 0x474F64, 0x8D97B0},
            CODE = {0x2BFF6E, 0x18D858, 0x5CFF94, 0x10B848}, FOAM = {0xFFFFFF, 0xFFF1DC, 0xFFE2BC, 0xFFFFFF}, TEA = {0xC8783C, 0xD58A4C, 0xB9682F, 0xE0A066}, PLAIN = {0xFFFFFF},
            WAU = {0xE8322E, 0xFFC53A, 0x2FA8A0, 0x3FA7E0, 0xFFFFFF}, LEAVES = {0xFFFFFF, 0xE8FFD0, 0xFFE9A0};

    private enum Shape { CARD, CROSS, STAR, FLAT, PLANE, BOX }

    private static float px, py, pz, size, wide, yaw, pitch, roll, light;
    private static int cell, tint;
    private static Shape shape;

    private Winds() {}

    private static int count(Style s) {
        return switch (s) {
            case SANDSTORM -> 420; case FIREFLIES -> 84; case PAPERS -> 130; case DRAGONFIRE -> 320; case THUNDER -> 150; case BUBBLES -> 200;
            case KITES -> 170; case ANGPAU -> 160; case KETUPAT -> 130; case CODEFALL -> 440; default -> 0;
        };
    }

    private static int[] tints(Style s) {
        return switch (s) {
            case SANDSTORM -> SAND; case FIREFLIES -> GREEN; case PAPERS -> SHEET; case DRAGONFIRE -> FIRE; case THUNDER -> CLOUD; case BUBBLES -> FOAM;
            case KITES -> WAU; case KETUPAT -> LEAVES; case CODEFALL -> CODE; default -> PLAIN;
        };
    }

    private static float ramp(float t, float from, float to) { return Flow.smooth((t - from) / (to - from)); }

    // ---- where each piece is ----------------------------------------------------------------------

    /** False: this piece is not there now. */
    private static boolean place(Style s, Act act, int i, float t) {
        light = wide = 1;
        yaw = pitch = roll = 0;
        tint = -1;
        shape = Shape.STAR;
        boolean there = switch (s) {
            case SANDSTORM -> sand(act, R[i], i, t);
            case FIREFLIES -> firefly(act, R[i], i, t);
            case PAPERS -> paper(act, R[i], i, t);
            case DRAGONFIRE -> fire(act, R[i], i, t);
            case THUNDER -> cloud(act, R[i], i, t);
            case BUBBLES -> bubble(act, R[i], i, t);
            case KITES -> { shape = Shape.CARD; cell = i % 3 == 0 ? Parts.LEAF : Parts.BIT; size = 0.05F + 0.04F * R[i][6]; wide = i % 3 == 0 ? 1 : 0.5F; yield whirl(act, R[i], t, 0.9F, 3.6F); }
            case ANGPAU -> packet(act, R[i], i, t);
            case KETUPAT -> { shape = Shape.CARD; cell = Parts.LEAF; size = 0.09F + 0.05F * R[i][6]; yield whirl(act, R[i], t, 0.6F, 3.1F); }
            default -> code(act, R[i], i, t);
        };
        return there && size > 0.004F;
    }

    /** A dust devil: thin at the ground and wide at the top, with sand racing over the ground around it. When it lets go, the sand just drops. */
    private static boolean sand(Act act, float[] r, int i, float t) {
        cell = Parts.SAND;
        shape = Shape.CARD;
        boolean low = r[6] < 0.3F;
        float turns = 0.9F * t + 4.6F * t * t, base = 0.11F + 0.1F * r[4];
        switch (act) {
            case GATHER -> {
                float start = r[0] * 0.25F, u = Flow.clamp((t - start) / (1 - start));
                if (u <= 0) return false;
                float g = ramp(t, 0.56F, 0.86F), h = low ? 0.05F + r[2] * 0.3F : (float) Math.pow(r[2], 0.8) * 4.1F * ramp(u, 0.02F, 0.5F);
                float funnel = low ? Mth.lerp(ramp(t, 0, 0.8F), 3.6F, 0.8F) + r[3] * 0.9F : 0.3F + 0.4F * (float) Math.pow(h, 1.25) * (0.75F + 0.4F * r[4]);
                float reach = Mth.lerp(ramp(u, 0, 0.35F), 4.6F * (0.6F + 0.4F * r[3]), funnel), tall = r[2] * 2;
                py = low ? h : Mth.lerp(g, h, tall);
                reach = low ? reach : Mth.lerp(g, reach, 0.55F + 0.3F * r[4]);
                float a = r[1] * Mth.TWO_PI + turns * Mth.TWO_PI * (low ? 0.7F : 1.25F - 0.12F * Math.min(4, h)) * (0.85F + 0.3F * r[5]);
                px = Mth.cos(a) * reach;
                pz = Mth.sin(a) * reach;
                size = base * ramp(u, 0, 0.15F);
                yaw = -a;
            }
            case FALL -> {
                float tall = low ? 0.05F + r[2] * 0.3F : r[2] * 2, out = 1 - (float) Math.exp(-t * 0.28), a = r[1] * Mth.TWO_PI + 5.5F * Mth.TWO_PI + out * 1.6F;
                float reach = (low ? 0.9F + r[3] * 0.9F : 0.55F + 0.3F * r[4]) + out * (0.5F + 1.7F * r[3]);
                py = Math.max(0.03F + 0.02F * r[4], tall + out * 0.5F * r[5] - 0.012F * t * t * (0.7F + 0.6F * r[6]));
                px = Mth.cos(a) * reach;
                pz = Mth.sin(a) * reach;
                boolean lies = py < 0.06F;
                pitch = lies ? 0 : t;
                size = base * (lies ? 1.25F : 1) * (1 - ramp(t - r[0] * 8, 26, 40));
                light = 1 - ramp(t, 0, 16);
            }
            default -> {
                float k = Flow.clamp((t - 0.08F - (1 - r[2]) * 0.3F) / 0.62F);
                if (k <= 0) return false;
                py = r[2] * 2 + 0.4F * k + 4.4F * k * k;
                float reach = 0.4F + 0.45F * (float) Math.pow(py * 0.6F, 1.25), a = r[1] * Mth.TWO_PI + (0.5F * k + 3 * k * k) * Mth.TWO_PI;
                px = Mth.cos(a) * reach;
                pz = Mth.sin(a) * reach;
                yaw = -a;
                size = base * ramp(k, 0, 0.1F) * (1 - Flow.in((k - 0.5F) / 0.5F));
            }
        }
        yaw += Mth.HALF_PI + (r[4] - 0.5F) * 1.6F;
        if (act == Act.FALL && py < 0.06F) { shape = Shape.FLAT; yaw = r[1] * 6; }
        return true;
    }

    /** They come one by one out of the dark, wander, and settle on somebody who was not to be seen. */
    private static boolean firefly(Act act, float[] r, int i, float t) {
        float a = r[1] * Mth.TWO_PI, tall = 0.1F + r[2] * 1.8F, near = 0.34F + 0.12F * r[4], blink;
        cell = Parts.FLY;
        size = 0.034F + 0.018F * r[6];
        switch (act) {
            case GATHER -> {
                float start = r[0] * 0.38F, u = Flow.clamp((t - start) / (0.86F - start));
                float in = Flow.smooth(u), far = 1 - in;
                a += far * (2.6F + 2.4F * r[5]) * (r[3] < 0.5F ? 1 : -1);
                float reach = near + far * (3 + 3.6F * r[3]);
                px = Mth.cos(a) * reach + far * 0.35F * Mth.sin(t * 17 + r[4] * 9);
                pz = Mth.sin(a) * reach + far * 0.35F * Mth.cos(t * 15 + r[5] * 9);
                py = tall + far * (0.5F * Mth.sin(t * 13 + r[6] * 9) + 1.1F * r[6]);
                blink = Mth.lerp(in, 0.5F + 0.5F * Mth.sin(t * 40 * (0.6F + 0.5F * r[5]) + r[7] * 9), 1);
                light = blink * ramp(t, start * 0.5F, start * 0.5F + 0.12F) * (1 - 0.62F * in);
            }
            case FALL -> {
                float out = 1 - (float) Math.exp(-t * 0.09), ends = 14 + 32 * r[0];
                a += out * (0.8F + r[5]) * (r[3] < 0.5F ? 1 : -1);
                float reach = near + out * (0.7F + 2.4F * r[3]);
                px = Mth.cos(a) * reach + 0.12F * Mth.sin(t * 0.3F + r[4] * 9);
                pz = Mth.sin(a) * reach + 0.12F * Mth.cos(t * 0.27F + r[5] * 9);
                py = tall + out * (0.2F + 1.3F * r[6]) + 0.1F * Mth.sin(t * 0.22F + r[7] * 9);
                light = (0.55F + 0.45F * Mth.sin(t * 0.8F * (0.6F + 0.5F * r[5]) + r[7] * 9)) * (1 - ramp(t, ends - 8, ends));
            }
            default -> {
                float k = Flow.clamp((t - r[0] * 0.3F) / 0.7F);
                a += k * 2.4F * (r[3] < 0.5F ? 1 : -1);
                float reach = near + k * (0.6F + 1.6F * r[3]);
                px = Mth.cos(a) * reach;
                pz = Mth.sin(a) * reach;
                py = tall + k * k * (2 + 2.4F * r[6]);
                light = (0.6F + 0.4F * Mth.sin(t * 24 + r[7] * 9)) * ramp(t, 0, 0.12F) * (1 - ramp(k, 0.6F, 1));
            }
        }
        size *= 0.35F + 0.65F * light;
        roll = i;
        return light > 0.03F;
    }

    /** Sheets of paper, and every tenth one is a paper plane that flies round the others. */
    private static boolean paper(Act act, float[] r, int i, float t) {
        boolean plane = i % 10 == 0;
        cell = Parts.PAPER;
        shape = plane ? Shape.PLANE : Shape.FLAT;
        float tall = r[2] * 1.95F, turns = 0.4F * t + 2.1F * t * t, a;
        size = plane ? 0.17F : 0.12F + 0.035F * r[6];
        wide = 0.76F;
        switch (act) {
            case GATHER -> {
                float start = r[0] * 0.3F, u = Flow.clamp((t - start) / (1 - start));
                if (u <= 0) return false;
                float g = ramp(t, 0.55F, 0.86F), h = (float) Math.pow(r[2], 0.8) * 3.3F * ramp(u, 0.04F, 0.55F);
                float reach = plane ? 1.9F - 0.6F * g + 0.4F * r[3] : Mth.lerp(ramp(u, 0, 0.45F), 3 + 2 * r[3], 0.7F + 0.34F * h * (0.8F + 0.4F * r[4]));
                if (!plane) reach = Mth.lerp(g, reach, 0.5F + 0.24F * r[4]);
                py = plane ? 0.5F + 2 * r[2] + 0.3F * Mth.sin(t * 9 + r[5] * 6) : Mth.lerp(g, h + 0.05F, tall);
                a = r[1] * Mth.TWO_PI + turns * Mth.TWO_PI * (plane ? 1.35F : 0.85F + 0.3F * r[5]);
                px = Mth.cos(a) * reach;
                pz = Mth.sin(a) * reach;
                size *= ramp(u, 0, 0.12F);
                yaw = -a;
                // In the end they stand round the figure like the pages of a book.
                pitch = plane ? 0.15F : Mth.lerp(g, r[4] * 6 + t * 7 * (0.5F + r[5]), Mth.HALF_PI);
                roll = plane ? -0.5F : Mth.lerp(g, r[6] * 6 + t * 3, 0.3F * (r[6] - 0.5F));
            }
            case FALL -> {
                float out = 1 - (float) Math.exp(-t * 0.17), sway = Mth.sin(t * 0.2F + r[1] * 9);
                a = r[1] * Mth.TWO_PI + 2.5F * Mth.TWO_PI * (plane ? 1.35F : 0.85F + 0.3F * r[5]) + (plane ? t * 0.05F : out * 1.4F);
                float reach = plane ? 1.3F + 0.4F * r[3] + t * 0.11F : 0.5F + 0.24F * r[4] + out * (0.7F + 2.2F * r[3]) + 0.12F * sway;
                py = plane ? 0.5F + 2 * r[2] + t * 0.035F : tall + out * (0.6F + 1.4F * r[5]) - Math.max(0, t - 4) * 0.052F * (0.75F + 0.5F * r[6]) + 0.08F * Mth.abs(sway);
                px = Mth.cos(a) * reach;
                pz = Mth.sin(a) * reach;
                yaw = -a;
                pitch = plane ? 0.15F : 0.6F * sway;
                roll = plane ? -0.4F : 0.5F * Mth.cos(t * 0.2F + r[1] * 9);
                if (!plane && py < 0.04F) { py = 0.03F + 0.012F * r[4]; pitch = roll = 0; }
                size *= 1 - ramp(t - r[0] * 5, 34, 43);
                light = 1 - ramp(t, 0, 20);
            }
            default -> {
                float k = Flow.clamp((t - 0.1F - (1 - r[2]) * 0.3F) / 0.6F);
                if (k <= 0) return false;
                a = r[1] * Mth.TWO_PI + (0.35F * k + 1.8F * k * k) * Mth.TWO_PI;
                py = tall + 0.5F * k + 4 * k * k;
                float reach = 0.4F + 0.4F * py * 0.7F;
                px = Mth.cos(a) * reach;
                pz = Mth.sin(a) * reach;
                yaw = -a;
                pitch = r[4] * 6 + t * 9;
                size *= ramp(k, 0, 0.12F) * (1 - Flow.in((k - 0.55F) / 0.45F));
            }
        }
        return true;
    }

    /** Pieces of the two dragons, SNAKE for each, then the flames on the ground, then embers. */
    private static final int SNAKE = 46, RING = 80;
    /** How much of their way a dragon is long. */
    private static final float LONG = 0.4F;

    /** The way of a dragon: in from outside, and in coils round the figure from the feet to over the head. k from 0 to 1. */
    private static void dragon(int which, float k) {
        float in = Flow.clamp(k / 0.5F), up = Flow.clamp((k - 0.4F) / 0.6F), a = which * Mth.PI + (1.15F * k + 1.35F * k * k) * Mth.TWO_PI;
        float reach = Mth.lerp(Flow.smooth(in), 4.6F, 0.98F) - 0.22F * up;
        px = Mth.cos(a) * reach;
        pz = Mth.sin(a) * reach;
        py = 0.35F + 0.5F * Mth.sin(in * Mth.PI) + 2.05F * up + 0.1F * Mth.sin(k * 34);
    }

    /** The same, and looks where it flies. */
    private static void along(int which, float k) {
        dragon(which, k + 0.012F);
        float x = px, y = py, z = pz;
        dragon(which, k);
        x -= px; y -= py; z -= pz;
        yaw = (float) Mth.atan2(x, z);
        pitch = (float) -Mth.atan2(y, Mth.sqrt(x * x + z * z));
    }

    private static boolean fire(Act act, float[] r, int i, float t) {
        cell = Parts.FLAME;
        if (i < SNAKE * 2) {
            if (act == Act.SCATTER) return false;
            float back = i / 2 / (float) SNAKE, k = (act == Act.GATHER ? t : 1) * (1 + 0.02F) - back * LONG;
            if (k <= 0.01F) return false;
            along(i % 2, Math.min(1, k));
            float body = Mth.sin((0.1F + 0.9F * (1 - back)) * Mth.HALF_PI), rgb = back;
            size = (0.05F + 0.1F * body) * ramp(k, 0.01F, 0.08F);
            tint = rgb < 0.12F ? 0xFFE89A : rgb < 0.4F ? Parts.mix(0xFFB52E, 0xFF8A1E, (rgb - 0.12F) / 0.28F) : Parts.mix(0xFF8A1E, 0xD8300C, (rgb - 0.4F) / 0.6F);
            // Scales.
            if (i / 2 % 2 == 1) tint = Parts.mix(tint, 0x7A1C06, 0.2F);
            light = 1.1F - 0.5F * back;
            shape = Shape.BOX;
            if (act == Act.FALL) {
                // Let go, they fly apart into pieces.
                float out = 1 - (float) Math.exp(-t * 0.3F), l = Mth.sqrt(px * px + pz * pz);
                px += px / l * out * (0.8F + 1.6F * r[3]);
                pz += pz / l * out * (0.8F + 1.6F * r[3]);
                py += out * 0.9F * r[5] - 0.006F * t * t;
                pitch += t * 0.5F;
                size *= (1 - 0.45F * ramp(t, 0, 3)) * (1 - ramp(t, 3 + 5 * r[0], 13 + 5 * r[0]));
                light *= 1 - ramp(t, 2, 14);
            }
            return py > 0;
        }
        if (i < SNAKE * 2 + RING) {
            shape = Shape.CROSS;
            return act == Act.FALL && ring(r, i - SNAKE * 2, t);
        }
        cell = Parts.BIT;
        size = 0.028F + 0.03F * r[6];
        float a = r[1] * Mth.TWO_PI;
        switch (act) {
            case GATHER -> {
                float u = (t * 1.4F + r[0]) % 1, on = ramp(t, 0.06F, 0.3F);
                a += u * 1.8F;
                float reach = Mth.lerp(ramp(t, 0.2F, 0.85F), 1.9F, 0.8F) * (0.5F + 0.7F * r[3]) * (1 - 0.35F * u);
                px = Mth.cos(a) * reach;
                pz = Mth.sin(a) * reach;
                py = u * (1.6F + 1.8F * r[2]);
                size *= on * (1 - ramp(u, 0.65F, 1));
            }
            case FALL -> {
                float out = 1 - (float) Math.exp(-t * 0.16), reach = 0.4F + out * (0.9F + 2.4F * r[3]);
                px = Mth.cos(a + 0.4F * out) * reach;
                pz = Mth.sin(a + 0.4F * out) * reach;
                py = r[2] * 1.9F + out * (0.6F + 1.9F * r[5]) + 0.05F * Mth.sin(t * 0.5F + r[7] * 9);
                size *= 1 - ramp(t - 14 * r[0], 10, 30);
                light = 1 - ramp(t - 14 * r[0], 6, 30);
            }
            default -> {
                float k = Flow.clamp((t - 0.05F - (1 - r[2]) * 0.4F) / 0.55F);
                if (k <= 0) return false;
                px = Mth.cos(a + k * 2) * (0.35F + 0.5F * k * r[3]);
                pz = Mth.sin(a + k * 2) * (0.35F + 0.5F * k * r[3]);
                py = r[2] * 1.9F + k * k * 3.6F;
                size *= 1.8F * (1 - ramp(k, 0.5F, 1));
            }
        }
        roll = r[5] * 6 + t * (act == Act.FALL ? 0.1F : 5);
        return true;
    }

    /** Flames that run outwards over the ground. */
    private static boolean ring(float[] r, int i, float t) {
        float k = t / 17, a = (i + 0.6F * r[1]) / RING * Mth.TWO_PI;
        if (k >= 1) return false;
        float reach = 0.5F + 3.4F * Flow.out(k);
        px = Mth.cos(a) * reach;
        pz = Mth.sin(a) * reach;
        size = (0.13F + 0.14F * r[4]) * (1 - Flow.in(k)) * ramp(t, 0, 2);
        py = size * 0.9F;
        yaw = -a;
        light = 1 - k;
        return true;
    }

    /** Where a dragon's head is, for {@link #extras}. Horns, a snout, and the jaw. */
    private static void head(PoseStack ps, VertexConsumer vc, int which, float t) {
        float k = t * 1.02F;
        if (k <= 0.02F) return;
        along(which, Math.min(1, k));
        float s = 0.22F * ramp(k, 0.02F, 0.1F) * Glow.clear(at(ps));
        ps.mulPose(Axis.YP.rotation(yaw));
        ps.mulPose(Axis.XP.rotation(pitch));
        skull(ps, vc, s, 0.25F + 0.25F * Mth.sin(t * 40));
        ps.popPose();
    }

    private static void skull(PoseStack ps, VertexConsumer vc, float s, float bite) {
        ps.pushPose();
        ps.scale(s, s, s);
        Parts.box(ps, vc, -1, -0.6F, -1, 1, 0.9F, 0.9F, Parts.BRIGHT, 0xFFC23A);
        Parts.box(ps, vc, -0.7F, -0.2F, 0.9F, 0.7F, 0.5F, 2.1F, Parts.BRIGHT, 0xFFD868);
        Parts.box(ps, vc, -0.6F, -0.55F - bite, 0.7F, 0.6F, -0.25F - bite, 1.9F, Parts.BRIGHT, 0xFF8A1E);
        for (int e = -1; e <= 1; e += 2) {
            Parts.box(ps, vc, e * 0.62F - 0.2F, 0.8F, -1.9F, e * 0.62F + 0.2F, 1.25F, -0.3F, Parts.BRIGHT, 0xFFF3C8);
            Parts.box(ps, vc, e * 0.92F - 0.14F, 0.15F, 0.25F, e * 0.92F + 0.14F, 0.55F, 0.7F, Parts.BRIGHT, 0x5A1206);
            Parts.box(ps, vc, e * 0.45F - 0.12F, 0.45F, 1.8F, e * 0.45F + 0.12F, 0.7F, 2.12F, Parts.BRIGHT, 0xD8300C);
        }
        ps.popPose();
    }

    private static PoseStack at(PoseStack ps) {
        ps.pushPose();
        ps.translate(px, py, pz);
        return ps;
    }

    private static final float HIGH = 3.7F;

    /** A small thundercloud over the place, and rain below it. */
    private static boolean cloud(Act act, float[] r, int i, float t) {
        boolean rain = i >= 92;
        cell = rain ? Parts.WHITE : Parts.CLOUD;
        if (act == Act.SCATTER) return !rain && cloud(Act.FALL, r, i, t * 34);
        float a = r[1] * Mth.TWO_PI + (act == Act.GATHER ? t * 2.2F : 2.2F + t * 0.02F) * (1.2F - 0.5F * r[3]);
        if (rain) {
            if (act != Act.GATHER) return false;
            float on = ramp(t, 0.25F, 0.4F) * (1 - ramp(t, 0.78F, 0.86F)), u = (t * 5 + r[0]) % 1;
            float reach = 1.75F * (float) Math.sqrt(r[3]);
            px = Mth.cos(r[1] * Mth.TWO_PI) * reach;
            pz = Mth.sin(r[1] * Mth.TWO_PI) * reach;
            py = HIGH * (1 - u);
            size = 0.11F * on;
            wide = 0.1F;
            shape = Shape.CARD;
            tint = 0xA9C4F0;
            yaw = r[4] * 3;
            light = 0.4F;
            return true;
        }
        float come = act == Act.GATHER ? Flow.smooth((t - r[0] * 0.18F) / 0.36F) : 1, gone = act == Act.FALL ? ramp(t - r[0] * 8, 6, 26) : 0;
        float reach = (Mth.lerp(come, 4.2F, 1.55F * (float) Math.sqrt(r[3])) + 1.6F * gone);
        px = Mth.cos(a) * reach;
        pz = Mth.sin(a) * reach;
        py = HIGH + 0.42F * (r[2] - 0.35F) * (1.5F - r[3]) + 0.5F * gone;
        size = (0.3F + 0.28F * r[4]) * come * (1 - gone);
        yaw = r[5] * 6 + t * (act == Act.GATHER ? 0.8F : 0.02F);
        pitch = 0.25F * (r[6] - 0.5F);
        light = 0.25F;
        return true;
    }

    /** The common way of light things: in from outside, up in a funnel, and close round the figure. Then they flutter down, or away with whoever leaves. The size is set before. */
    private static boolean whirl(Act act, float[] r, float t, float near, float high) {
        float tall = r[2] * 1.95F, turns = 0.4F * t + 2.1F * t * t, a;
        switch (act) {
            case GATHER -> {
                float start = r[0] * 0.3F, u = Flow.clamp((t - start) / (1 - start));
                if (u <= 0) return false;
                float g = ramp(t, 0.55F, 0.86F), h = (float) Math.pow(r[2], 0.8) * high * ramp(u, 0.04F, 0.55F);
                float reach = Mth.lerp(ramp(u, 0, 0.45F), 3 + 2 * r[3], near + 0.34F * h * (0.8F + 0.4F * r[4]));
                reach = Mth.lerp(g, reach, 0.5F + 0.3F * r[4]);
                py = Mth.lerp(g, h + 0.05F, tall);
                a = r[1] * Mth.TWO_PI + turns * Mth.TWO_PI * (0.85F + 0.3F * r[5]);
                px = Mth.cos(a) * reach;
                pz = Mth.sin(a) * reach;
                size *= ramp(u, 0, 0.12F);
                pitch = r[4] * 6 + t * 7 * (0.5F + r[5]);
                roll = r[6] * 6 + t * 3;
            }
            case FALL -> {
                float out = 1 - (float) Math.exp(-t * 0.17), sway = Mth.sin(t * 0.2F + r[1] * 9);
                a = r[1] * Mth.TWO_PI + 2.5F * Mth.TWO_PI * (0.85F + 0.3F * r[5]) + out * 1.4F;
                float reach = 0.5F + 0.3F * r[4] + out * (0.7F + 2.2F * r[3]) + 0.12F * sway;
                py = tall + out * (0.6F + 1.4F * r[5]) - Math.max(0, t - 4) * 0.052F * (0.75F + 0.5F * r[6]) + 0.08F * Mth.abs(sway);
                px = Mth.cos(a) * reach;
                pz = Mth.sin(a) * reach;
                pitch = 0.6F * sway + r[4] * 6 + t * 0.09F;
                roll = 0.5F * Mth.cos(t * 0.2F + r[1] * 9);
                if (py < 0.04F) { py = 0.03F + 0.012F * r[4]; pitch = Mth.HALF_PI; roll = 0; }
                size *= 1 - ramp(t - r[0] * 5, 34, 43);
                light = 1 - ramp(t, 0, 20);
            }
            default -> {
                float k = Flow.clamp((t - 0.1F - (1 - r[2]) * 0.3F) / 0.6F);
                if (k <= 0) return false;
                a = r[1] * Mth.TWO_PI + (0.35F * k + 1.8F * k * k) * Mth.TWO_PI;
                py = tall + 0.5F * k + 4 * k * k;
                float reach = 0.4F + 0.4F * py * 0.7F;
                px = Mth.cos(a) * reach;
                pz = Mth.sin(a) * reach;
                pitch = r[4] * 6 + t * 9;
                size *= ramp(k, 0, 0.12F) * (1 - Flow.in((k - 0.55F) / 0.45F));
            }
        }
        yaw = -a;
        return true;
    }

    private static final int FOAMS = 110;

    /** The tea on its way from the upper mug to the lower one, once and a half round the figure. k: 0 above, 1 below. */
    private static void tea(float k, float t) {
        float a = 0.6F + 1.6F * t + k * 1.35F * Mth.TWO_PI, reach = 1.05F + 0.3F * Mth.sin(k * Mth.PI);
        px = Mth.cos(a) * reach;
        pz = Mth.sin(a) * reach;
        py = Mth.lerp((float) Math.pow(k, 1.35), 3.2F, 0.75F);
        yaw = -a;
    }

    private static boolean bubble(Act act, float[] r, int i, float t) {
        float a = r[1] * Mth.TWO_PI;
        if (i >= FOAMS) {
            shape = Shape.BOX;
            int n = i - FOAMS, all = 200 - FOAMS;
            float k = n / (float) all;
            tint = TEA[n % 4];
            size = 0.062F + 0.022F * Mth.sin(n * 1.3F + t * 30);
            light = 0.25F;
            if (act == Act.GATHER) {
                // It runs from the upper mug, and at the end the last of it runs out.
                float first = ramp(t, 0.08F, 0.5F), rest = ramp(t, 0.62F, 0.95F);
                if (k > first || k < rest) return false;
                tea(k, t);
                if (first - k < 0.05F && first < 1) { tint = 0xFFE9CC; size *= 1.5F; }
                return true;
            }
            if (act != Act.FALL) return false;
            // The splash.
            float out = 1 - (float) Math.exp(-t * 0.2), reach = 0.3F + out * (0.8F + 1.7F * r[3]);
            px = Mth.cos(a) * reach;
            pz = Mth.sin(a) * reach;
            py = 0.5F + (0.12F + 0.22F * r[5]) * t - 0.021F * t * t;
            size *= 0.8F;
            pitch = t * 0.4F;
            return py > 0;
        }
        cell = Parts.BUBBLE;
        shape = Shape.CARD;
        float grown = 0.07F + 0.13F * r[6] * r[6];
        switch (act) {
            case GATHER -> {
                float u = (t * (0.9F + 0.5F * r[5]) + r[0]) % 1, on = ramp(t, 0.05F + 0.4F * r[7], 0.2F + 0.4F * r[7]), g = ramp(t, 0.5F, 0.9F);
                a += u * 2.4F + 1.4F * t;
                float reach = Mth.lerp(g, 0.7F + 1.5F * r[3], 0.45F + 0.4F * r[3]) + 0.08F * Mth.sin(u * 14 + r[4] * 6);
                px = Mth.cos(a) * reach;
                pz = Mth.sin(a) * reach;
                py = 0.05F + u * (1.5F + 1.3F * r[2]);
                size = grown * on * (u > 0.93F ? 1.35F : ramp(u, 0, 0.2F));
            }
            case FALL -> {
                float out = 1 - (float) Math.exp(-t * 0.13), ends = 12 + 28 * r[0];
                if (t > ends) return false;
                a += 0.8F * out;
                float reach = 0.45F + 0.4F * r[3] + out * (0.6F + 1.8F * r[3]);
                px = Mth.cos(a) * reach;
                pz = Mth.sin(a) * reach;
                py = r[2] * 1.9F + out * 0.5F + t * 0.03F * (0.6F + r[5]) + 0.06F * Mth.sin(t * 0.3F + r[4] * 9);
                size = grown * (1.15F + (t > ends - 1.5F ? 0.4F : 0));
                light = 0.6F;
            }
            default -> {
                float k = Flow.clamp((t - r[0] * 0.35F) / 0.65F);
                if (k <= 0 || k >= 1) return false;
                float reach = 0.35F + 0.7F * k * r[3];
                px = Mth.cos(a + k) * reach;
                pz = Mth.sin(a + k) * reach;
                py = r[2] * 1.9F + 2.6F * k * k + 0.3F * k;
                size = grown * (k > 0.92F ? 1.4F : ramp(k, 0, 0.15F));
            }
        }
        // They look at whoever looks at them.
        yaw = facing();
        return true;
    }

    /** Turned to the camera, in the world as in a menu. */
    private static float facing() { return Glow.yaw(); }

    private static final int PACKETS = 70;

    private static boolean packet(Act act, float[] r, int i, float t) {
        shape = Shape.CARD;
        if (i < PACKETS) {
            cell = Parts.PACKET;
            size = 0.13F + 0.05F * r[6];
            return whirl(act, r, t, 0.75F, 3.4F);
        }
        cell = Parts.COIN;
        size = 0.075F + 0.035F * r[6];
        if (act != Act.FALL) { boolean on = whirl(act, r, t, 0.6F, 2.8F); yaw = r[5] * 6 + t * 26; pitch = roll = 0; return on; }
        // The fountain.
        float a = r[1] * Mth.TWO_PI, up = 0.3F + 0.26F * r[5], g = 0.026F, from = 1.2F, fall = (up + Mth.sqrt(up * up + 4 * g * from)) / (2 * g), late = Math.max(0, t - r[0] * 5);
        float way = Math.min(late, fall), hop = late - fall, reach = 0.15F + way * (0.03F + 0.075F * r[3]);
        py = from + up * way - g * way * way;
        yaw = r[5] * 6 + t * 0.9F;
        if (hop > 0) {
            // One little jump, and it lies.
            float h = Math.min(1, hop / 6);
            py = 0.55F * h * (1 - h) + 0.04F;
            reach += 0.12F * h;
            if (h >= 1) { pitch = Mth.HALF_PI; yaw = r[5] * 6; }
        }
        px = Mth.cos(a) * reach;
        pz = Mth.sin(a) * reach;
        size *= 1 - ramp(t - r[0] * 4, 38, 44);
        return true;
    }

    private static final int LINE = 11;

    /** Signs that run down in columns, and stand still where somebody lets them go. */
    private static boolean code(Act act, float[] unused, int i, float t) {
        int column = i / LINE, n = i % LINE;
        float[] r = R[column];
        float a = column * 2.39996F, tick = act == Act.FALL ? t : t * 36;
        cell = Parts.GLYPH + Math.floorMod(i * 7 + (int) (tick * 0.35F + r[5] * 9), Parts.GLYPHS);
        shape = Shape.CARD;
        size = 0.115F;
        // Nothing glides here: it goes in steps.
        switch (act) {
            case GATHER -> {
                float start = r[0] * 0.3F, u = t - start;
                if (u <= 0) return false;
                float head = 5.2F - (u * (7.5F + 5 * r[2])) % 7.2F, g = ramp(t, 0.5F, 0.88F);
                py = (float) Math.floor(head / 0.24F) * 0.24F + n * 0.24F;
                if (py < 0.08F || py > 4.7F) return false;
                float reach = Mth.lerp(g, 0.75F + 2.1F * r[3], 0.5F + 0.22F * r[3]);
                a += 0.25F * t;
                px = Mth.cos(a) * reach;
                pz = Mth.sin(a) * reach;
                light = n == 0 ? 1.4F : 1 - n / (float) LINE;
            }
            case FALL -> {
                float step = (float) Math.floor(t / 1.5F) * 1.5F, out = 1 - (float) Math.exp(-step * 0.22), off = 7 + 26 * R[i][0];
                if (t > off || t > off - 5 && (int) (t * 1.4F + i) % 2 == 0) return false;
                a += 0.25F;
                float reach = 0.5F + 0.22F * r[3] + out * (0.5F + 2.2F * r[3]);
                px = Mth.cos(a) * reach;
                pz = Mth.sin(a) * reach;
                py = 0.2F + n * 0.24F + out * 0.3F * r[4];
                light = 1 - t / off;
            }
            default -> {
                float u = t - (1 - r[2]) * 0.25F;
                py = n * 0.24F + (float) Math.floor(u * 7 / 0.24F) * 0.24F - 1.2F;
                if (u <= 0 || py < 0.08F || py > 5) return false;
                float reach = 0.45F + 0.35F * r[3];
                px = Mth.cos(a) * reach;
                pz = Mth.sin(a) * reach;
                light = (1 - n / (float) LINE) * (1 - ramp(t, 0.7F, 1));
            }
        }
        size *= 0.45F + 0.55F * Math.min(1, light);
        if (n == 0 && act == Act.GATHER) tint = 0xE8FFF0;
        yaw = Mth.HALF_PI - a;
        return light > 0.03F;
    }

    // ---- the few big things -------------------------------------------------------------------------

    private static void extras(Style s, PoseStack ps, VertexConsumer vc, Act act, float t, int around) {
        int lit = Parts.lit(around, 10);
        switch (s) {
            case DRAGONFIRE -> { if (act == Act.GATHER) for (int i = 0; i < 2; i++) head(ps, vc, i, t); }
            case BUBBLES -> {
                if (act != Act.GATHER) return;
                float come = Flow.pop(ramp(t, 0.02F, 0.18F)) * (1 - ramp(t, 0.9F, 1));
                tea(0, t);
                mug(ps, vc, come, 0.25F + 1.75F * ramp(t, 0.08F, 0.45F), lit);
                tea(1, t);
                py -= 0.3F;
                mug(ps, vc, come, 0.1F * Mth.sin(t * 50), lit);
            }
            case KITES -> {
                for (int i = 0; i < KITES; i++) {
                    if (!kite(act, i, t)) continue;
                    ps.pushPose();
                    ps.translate(px, py, pz);
                    ps.mulPose(Axis.YP.rotation(yaw));
                    ps.mulPose(Axis.XP.rotation(pitch));
                    ps.mulPose(Axis.ZP.rotation(roll));
                    size *= Glow.clear(ps, 1.5F, 1.6F);
                    Parts.upright(ps.last(), vc, Parts.KITE, size, size, Parts.lit(around, 12), 0xFFFFFFFF);
                    // Two tails of ribbon.
                    for (int e = -1; e <= 1; e += 2) for (int k = 0; k < 7; k++) {
                        float w = Mth.sin(t * (act == Act.FALL ? 0.35F : 22) + k * 0.8F + e) * 0.06F * k * size;
                        ps.pushPose();
                        ps.translate(e * 0.55F * size + w, -size * (1.0F + k * 0.24F), -0.04F * k);
                        Parts.upright(ps.last(), vc, Parts.WHITE, 0.055F * size, 0.13F * size, Parts.lit(around, 12), 0xFF000000 | (k % 2 == 0 ? 0xFFC53A : 0xE8322E));
                        ps.popPose();
                    }
                    ps.popPose();
                }
            }
            case ANGPAU -> {
                if (act != Act.GATHER) return;
                for (int e = -1; e <= 1; e += 2) {
                    float come = Flow.pop(ramp(t, 0.04F, 0.2F));
                    for (int n = 0; n < CRACKERS; n++) {
                        if (n < burnt(t)) continue;
                        cracker(e, n, t);
                        ps.pushPose();
                        ps.translate(px, py + (1 - come) * 2, pz);
                        ps.mulPose(Axis.ZP.rotation((n % 2 == 0 ? 1 : -1) * 0.9F));
                        Parts.box(ps, vc, -0.05F * come, -0.12F * come, -0.05F * come, 0.05F * come, 0.12F * come, 0.05F * come, lit, n % 5 == 4 ? 0xFFCB3D : 0xE0262A);
                        ps.popPose();
                    }
                }
            }
            case KETUPAT -> {
                for (int i = 0; i < LAMPS; i++) {
                    float on = lamp(act, i, t);
                    if (on <= 0.01F) continue;
                    ps.pushPose();
                    ps.translate(px, 0, pz);
                    ps.scale(on, on, on);
                    Parts.box(ps, vc, -0.035F, 0, -0.035F, 0.035F, 0.42F, 0.035F, lit, 0xC9A24A);
                    Parts.box(ps, vc, -0.07F, 0.42F, -0.07F, 0.07F, 0.54F, 0.07F, lit, 0x8A5A24);
                    float f = 0.1F + 0.015F * Mth.sin(t * (act == Act.FALL ? 1.3F : 47) + i * 2);
                    ps.translate(0, 0.54F + f * 0.9F, 0);
                    ps.mulPose(Axis.YP.rotation(facing()));
                    Parts.upright(ps.last(), vc, Parts.FLAME, f * 0.8F, f, Parts.BRIGHT, 0xFFFFC23A);
                    ps.popPose();
                }
                for (int i = 0; i < WOVEN; i++) {
                    if (!woven(act, i, t)) continue;
                    ps.pushPose();
                    ps.translate(px, py, pz);
                    ps.mulPose(Axis.YP.rotation(yaw));
                    ps.mulPose(Axis.ZP.rotation(roll));
                    size *= Glow.clear(ps);
                    Parts.box(ps, vc, -0.05F * size, size, -0.05F * size, 0.05F * size, 2.6F * size, 0.05F * size, lit, 0xE0C060);
                    for (int e = -1; e <= 1; e += 2) Parts.box(ps, vc, e * 0.35F * size - 0.1F * size, -2.2F * size, -0.03F * size, e * 0.35F * size + 0.1F * size, -size, 0.03F * size, lit, 0x7CC84A);
                    ps.mulPose(Axis.ZP.rotation(Mth.PI / 4));
                    Parts.cube(ps, vc, Parts.KETUPAT, size * 0.8F, lit, 0xFFFFFF);
                    ps.popPose();
                }
            }
            default -> {}
        }
    }

    private static void mug(PoseStack ps, VertexConsumer vc, float s, float tip, int lit) {
        if (s <= 0.02F) return;
        ps.pushPose();
        ps.translate(px, py, pz);
        ps.mulPose(Axis.YP.rotation(yaw));
        ps.mulPose(Axis.XP.rotation(-tip));
        s *= 0.3F * Glow.clear(ps);
        ps.scale(s, s, s);
        // Tin, dented by many years at a stall.
        Parts.box(ps, vc, -0.7F, -0.8F, -0.7F, 0.7F, 0.7F, 0.7F, lit, 0xC4CCD8);
        Parts.box(ps, vc, -0.8F, 0.6F, -0.8F, 0.8F, 0.85F, 0.8F, lit, 0xE8EDF4);
        Parts.box(ps, vc, -0.6F, 0.84F, -0.6F, 0.6F, 0.9F, 0.6F, lit, 0xC8783C);
        Parts.box(ps, vc, -0.8F, -0.95F, -0.8F, 0.8F, -0.75F, 0.8F, lit, 0x9AA4B4);
        Parts.box(ps, vc, -0.15F, 0.15F, -1.2F, 0.15F, 0.4F, -0.7F, lit, 0x9AA4B4);
        Parts.box(ps, vc, -0.15F, -0.5F, -1.2F, 0.15F, -0.25F, -0.7F, lit, 0x9AA4B4);
        Parts.box(ps, vc, -0.15F, -0.5F, -1.4F, 0.15F, 0.4F, -1.15F, lit, 0x9AA4B4);
        ps.popPose();
    }

    /** The small picture of a wind that is more than cards. */
    static void icon(Style s, PoseStack ps, VertexConsumer vc, float t) {
        px = py = pz = 0;
        if (s == Style.DRAGONFIRE) {
            ps.pushPose();
            ps.mulPose(Axis.YP.rotation(-0.75F + 0.12F * Mth.sin(t * 0.2F)));
            ps.mulPose(Axis.XP.rotation(0.15F));
            ps.scale(1.05F, 1.05F, 1.05F);
            yaw = pitch = 0;
            skull(ps, vc, 0.22F, 0.25F + 0.25F * Mth.sin(t * 0.6F));
            ps.popPose();
        } else if (s == Style.BUBBLES) {
            yaw = 0.6F;
            ps.pushPose();
            ps.mulPose(Axis.XP.rotation(0.35F));
            ps.translate(0, -0.08F, 0);
            mug(ps, vc, 1.1F, 0.1F * Mth.sin(t * 0.3F), Parts.BRIGHT);
            ps.popPose();
            for (int i = 0; i < 4; i++) {
                ps.pushPose();
                ps.translate(new float[] {-0.3F, 0.02F, 0.26F, -0.1F}[i], 0.3F + 0.05F * Mth.sin(t * 0.2F + i * 2) - (i == 2 ? 0.06F : 0), 0.3F);
                float h = new float[] {0.1F, 0.14F, 0.09F, 0.06F}[i];
                Parts.upright(ps.last(), vc, Parts.BUBBLE, h, h, Parts.BRIGHT, 0xFFFFF1DC);
                ps.popPose();
            }
        } else {
            ps.pushPose();
            ps.translate(0, 0.04F, 0);
            ps.mulPose(Axis.ZP.rotation(0.12F * Mth.sin(t * 0.25F)));
            Parts.box(ps, vc, -0.015F, 0.3F, -0.015F, 0.015F, 0.5F, 0.015F, Parts.BRIGHT, 0xE0C060);
            for (int e = -1; e <= 1; e += 2) Parts.box(ps, vc, e * 0.08F - 0.025F, -0.52F, -0.01F, e * 0.08F + 0.025F, -0.28F, 0.01F, Parts.BRIGHT, 0x7CC84A);
            ps.mulPose(Axis.XP.rotation(0.5F));
            ps.mulPose(Axis.YP.rotation(0.6F));
            ps.mulPose(Axis.ZP.rotation(Mth.PI / 4));
            Parts.cube(ps, vc, Parts.KETUPAT, 0.22F, Parts.BRIGHT, 0xFFFFFF);
            ps.popPose();
        }
    }

    private static final int KITES = 3;

    private static boolean kite(Act act, int i, float t) {
        float a = i * Mth.TWO_PI / KITES, reach;
        size = 0.62F;
        light = 1;
        switch (act) {
            case GATHER -> {
                a += (0.35F * t + 1.25F * t * t) * Mth.TWO_PI;
                reach = Mth.lerp(ramp(t, 0, 0.75F), 5, 1.25F);
                py = Mth.lerp(ramp(t, 0, 0.8F), 5.2F, 2.7F) + 0.25F * Mth.sin(t * 16 + i * 2) - 1.4F * ramp(t, 0.84F, 1);
                reach *= 1 - 0.75F * ramp(t, 0.84F, 1);
                size *= ramp(t, 0, 0.12F) * (1 - 0.7F * ramp(t, 0.86F, 1));
                pitch = -0.45F;
                roll = 0.3F * Mth.sin(t * 14 + i * 2);
            }
            case FALL -> {
                float out = 1 - (float) Math.exp(-t * 0.12);
                a += 1.6F * Mth.TWO_PI + 0.7F * out;
                reach = 0.4F + 1.35F * out;
                py = 1.3F + 2.5F * out + 0.12F * Mth.sin(t * 0.25F + i * 2) + 0.012F * t;
                size *= (0.3F + 0.7F * Flow.pop(t / 9)) * (1 - Flow.in((t - 32) / 12));
                pitch = -0.3F;
                roll = 0.22F * Mth.sin(t * 0.22F + i * 2);
            }
            default -> {
                reach = 0.4F + 1.8F * ramp(t, 0.05F, 0.5F);
                a += t * 3;
                py = 1.2F + 5 * t * t;
                size *= ramp(t, 0.05F, 0.3F) * (1 - ramp(t, 0.75F, 1));
                pitch = -0.4F;
            }
        }
        px = Mth.cos(a) * reach;
        pz = Mth.sin(a) * reach;
        yaw = Mth.HALF_PI - a;
        return size > 0.02F;
    }

    private static final int CRACKERS = 24;

    /** So many of a string have gone off, from below. */
    private static float burnt(float t) { return CRACKERS * Flow.clamp((t - 0.26F) / 0.6F); }

    private static void cracker(int e, int n, float t) {
        px = e * 1.35F + 0.05F * Mth.sin(t * 30 + n * 0.5F);
        py = 0.35F + n * 0.13F;
        pz = 0.05F * Mth.cos(t * 26 + n * 0.6F);
    }

    private static final int LAMPS = 12, WOVEN = 7;

    /** How big a lamp is, 0 to 1. They are lit one after the other. */
    private static float lamp(Act act, int i, float t) {
        float a = (i + 0.5F) * Mth.TWO_PI / LAMPS;
        px = Mth.cos(a) * 1.75F;
        pz = Mth.sin(a) * 1.75F;
        return switch (act) { case GATHER -> Flow.pop((t - 0.06F - i * 0.06F) / 0.14F); case FALL -> 1 - ramp(t - i * 0.6F, 28, 38); default -> 0; };
    }

    private static boolean woven(Act act, int i, float t) {
        float a = i * Mth.TWO_PI / WOVEN, reach;
        size = 0.17F;
        light = 1;
        switch (act) {
            case GATHER -> {
                a += (0.3F * t + 0.9F * t * t) * Mth.TWO_PI;
                reach = Mth.lerp(ramp(t, 0, 0.7F), 3.6F, 1.15F);
                py = 2.35F + 0.25F * Mth.sin(t * 15 + i * 1.7F) + 1.2F * (1 - ramp(t, 0, 0.5F));
                size *= Flow.pop((t - i * 0.03F) / 0.2F);
                roll = 0.45F * Mth.sin(t * 18 + i);
            }
            case FALL -> {
                // They hop away over the ground.
                float hop = t / 9, h = hop % 1, high = 1.5F / (1 + 1.6F * (float) Math.floor(hop));
                a += 1.2F * Mth.TWO_PI;
                reach = 1.15F + 1.7F * (1 - (float) Math.exp(-t * 0.08));
                py = Mth.lerp(Flow.clamp(t / 4), 2.35F, 0.25F) + (hop < 3 ? 4 * h * (1 - h) * high * 0.6F : 0);
                size *= 1 - Flow.in((t - 34) / 9);
                roll = 0.3F * Mth.sin(t * 0.5F + i) * (1 - Flow.clamp(t / 27));
            }
            default -> { return false; }
        }
        px = Mth.cos(a) * reach;
        pz = Mth.sin(a) * reach;
        yaw = -a;
        return size > 0.01F;
    }

    // ---- drawing ----------------------------------------------------------------------------------

    static void draw(Style s, PoseStack ps, VertexConsumer vc, Act act, float t, int around, boolean sparse) {
        int[] tints = tints(s);
        Parts.airy = s == Style.DRAGONFIRE;
        // The cloud is lit by its own lightning.
        float flash = s == Style.THUNDER ? flash(act, t) : 0;
        boolean own = s == Style.FIREFLIES || s == Style.DRAGONFIRE || s == Style.CODEFALL;
        for (int i = 0; i < count(s); i += sparse ? 2 : 1) {
            if (!place(s, act, i, t)) continue;
            int rgb = tint >= 0 ? tint : tints[i % tints.length];
            if (flash > 0) rgb = Parts.mix(rgb, 0xE4ECFF, flash * 0.8F);
            ps.pushPose();
            ps.translate(px, py, pz);
            ps.mulPose(Axis.YP.rotation(yaw));
            ps.mulPose(Axis.XP.rotation(pitch));
            ps.mulPose(Axis.ZP.rotation(roll));
            size *= Glow.clear(ps);
            ps.scale(size, size, size);
            int lit = own ? Parts.BRIGHT : Parts.lit(around, (int) (15 * (0.6F + 0.4F * Math.min(1, light))));
            PoseStack.Pose p = ps.last();
            int c = 0xFF000000 | rgb;
            switch (shape) {
                case PLANE -> plane(p, vc, lit, c);
                case FLAT -> Parts.flat(p, vc, cell, wide, 1, lit, c);
                case CARD -> Parts.upright(p, vc, cell, wide, 1, lit, c);
                case BOX -> Parts.box(ps, vc, -1, -1, -1.15F, 1, 1, 1.15F, lit, rgb);
                default -> {
                    Parts.upright(p, vc, cell, 1, 1, lit, c);
                    if (shape == Shape.STAR) Parts.flat(p, vc, cell, 1, 1, lit, c);
                    if (s != Style.FIREFLIES) {
                        ps.mulPose(Axis.YP.rotation(Mth.HALF_PI));
                        Parts.upright(ps.last(), vc, cell, 1, 1, lit, c);
                    }
                }
            }
            ps.popPose();
        }
        extras(s, ps, vc, act, t, around);
        Parts.airy = false;
    }

    /** Two wings and the keel, the nose in the direction it flies. */
    private static void plane(PoseStack.Pose p, VertexConsumer vc, int lit, int tint) {
        for (int side = -1; side <= 1; side += 2) {
            Parts.vertex(p, vc, Parts.PAPER, 0, 0, 1.3F, 0.5F, 0.1F, lit, tint);
            Parts.vertex(p, vc, Parts.PAPER, 0, 0, -0.9F, 0.5F, 0.9F, lit, tint);
            Parts.vertex(p, vc, Parts.PAPER, side * 0.85F, 0.22F, -0.9F, 0.9F, 0.9F, lit, tint);
            Parts.vertex(p, vc, Parts.PAPER, side * 0.85F, 0.22F, -0.9F, 0.9F, 0.9F, lit, tint);
        }
        Parts.vertex(p, vc, Parts.WHITE, 0, 0, 1.3F, 0.5F, 0.1F, lit, 0xFFD6DCE6);
        Parts.vertex(p, vc, Parts.WHITE, 0, 0, -0.9F, 0.5F, 0.9F, lit, 0xFFD6DCE6);
        Parts.vertex(p, vc, Parts.WHITE, 0, -0.35F, -0.8F, 0.7F, 0.9F, lit, 0xFFD6DCE6);
        Parts.vertex(p, vc, Parts.WHITE, 0, -0.35F, -0.8F, 0.7F, 0.9F, lit, 0xFFD6DCE6);
    }

    // ---- light ------------------------------------------------------------------------------------

    static void shine(Style s, PoseStack ps, VertexConsumer vc, Act act, float t, float unit, float strength, boolean sparse) {
        // size of the light around a piece, its strength, and how many tails
        float big, power;
        int rgb = s.light, tails = 1, core = 0;
        switch (s) {
            case SANDSTORM -> { big = 1.1F; power = 0.035F; }
            case FIREFLIES -> { big = 8.5F; power = 0.62F; tails = 5; core = 0xFFFFD0; }
            case PAPERS -> { big = 1.9F; power = 0.09F; }
            case DRAGONFIRE -> { big = 3.2F; power = 0.16F; }
            case CODEFALL -> { big = 1.9F; power = 0.17F; }
            case BUBBLES -> { big = 1.5F; power = 0.05F; rgb = 0xFFE6C4; }
            case ANGPAU -> { big = 1.9F; power = 0.12F; rgb = 0xFFB02E; }
            default -> { big = 1.6F; power = 0.06F; }
        }
        float step = act == Act.FALL ? 0.8F : 0.016F;
        for (int tail = 0; tail < (sparse ? 1 : tails); tail++) {
            float back = t - tail * step;
            if (back <= 0) break;
            for (int i = 0; i < count(s); i += sparse ? 2 : 1) {
                if (!place(s, act, i, back) || light < 0.05F) continue;
                ps.pushPose();
                ps.translate(px, py, pz);
                size *= Glow.clear(ps);
                float fade = 1 - tail / (float) tails;
                Glow.add(ps, vc, unit * size * big * fade, rgb, power * fade * light * strength);
                if (core != 0 && tail == 0) Glow.add(ps, vc, unit * size * big * 0.4F, core, power * 1.3F * light * strength);
                ps.popPose();
            }
        }
        switch (s) {
            case THUNDER -> lightning(ps, vc, act, t, strength);
            case SANDSTORM -> dust(ps, vc, act, t, unit, strength);
            case KITES -> strings(ps, vc, act, t, strength);
            case ANGPAU -> { if (act == Act.GATHER) crackle(ps, vc, t, unit, strength); }
            case KETUPAT -> {
                for (int i = 0; i < LAMPS; i++) {
                    float on = lamp(act, i, t);
                    if (on > 0.02F) glow(ps, vc, px, 0.66F, pz, unit * 0.55F * on, 0xFFA02E, 0.42F * on * strength);
                }
            }
            case CODEFALL -> {
                // A grid on the ground.
                float on = act == Act.GATHER ? ramp(t, 0.1F, 0.4F) : act == Act.FALL ? 1 - ramp(t, 4, 22) : 0;
                for (int i = -4; i <= 4; i++) {
                    float half = Mth.sqrt(Math.max(0, 6.2F - i * i * 0.36F));
                    line(ps, vc, i * 0.6F, 0.05F, -half, i * 0.6F, 0.05F, half, 0.02F, s.light, 0.45F * on * strength);
                    line(ps, vc, -half, 0.05F, i * 0.6F, half, 0.05F, i * 0.6F, 0.02F, s.light, 0.45F * on * strength);
                }
            }
            default -> {}
        }
        if (act != Act.FALL && s != Style.FIREFLIES && s != Style.THUNDER && s != Style.CODEFALL)
            Petals.wind(ps, vc, act, t, Parts.mix(s.light, 0xFFFFFF, 0.6F), strength * (s == Style.SANDSTORM ? 1.4F : 0.75F));
    }

    private static void glow(PoseStack ps, VertexConsumer vc, float x, float y, float z, float half, int rgb, float alpha) {
        ps.pushPose();
        ps.translate(x, y, z);
        Glow.add(ps, vc, half * Glow.clear(ps), rgb, alpha);
        ps.popPose();
    }

    private static final Vector3f FROM = new Vector3f(), TO = new Vector3f();

    private static void line(PoseStack ps, VertexConsumer vc, float x0, float y0, float z0, float x1, float y1, float z1, float half, int rgb, float alpha) {
        Glow.line(ps, vc, FROM.set(x0, y0, z0), TO.set(x1, y1, z1), half, rgb, alpha);
    }

    /** Soft clouds of dust between the grains. */
    private static void dust(PoseStack ps, VertexConsumer vc, Act act, float t, float unit, float strength) {
        for (int i = 0; i < 26; i++) {
            if (!sand(act, R[i * 7], i, t)) continue;
            glow(ps, vc, px, py, pz, unit * (0.45F + 0.4F * R[i][3]), 0xE0A860, 0.1F * (act == Act.FALL ? 1 - ramp(t, 0, 14) : 1) * strength);
        }
    }

    /** From each kite to the hand that is not there yet. */
    private static void strings(PoseStack ps, VertexConsumer vc, Act act, float t, float strength) {
        for (int i = 0; i < KITES; i++) {
            if (!kite(act, i, t)) continue;
            float x = px, y = py, z = pz, power = act == Act.FALL ? 1 - ramp(t, 22, 36) : ramp(t, 0.08F, 0.25F), lx = x, ly = y, lz = z;
            for (int k = 1; k <= 10; k++) {
                float u = k / 10F, sag = -0.35F * Mth.sin(u * Mth.PI), nx = x * (1 - u), ny = Mth.lerp(u, y, 1.1F) + sag, nz = z * (1 - u);
                line(ps, vc, lx, ly, lz, nx, ny, nz, 0.045F, 0xFFC53A, 0.35F * power * strength);
                line(ps, vc, lx, ly, lz, nx, ny, nz, 0.012F, 0xFFF6DC, 0.9F * power * strength);
                lx = nx; ly = ny; lz = nz;
            }
        }
    }

    /** Where the strings burn now. */
    private static void crackle(PoseStack ps, VertexConsumer vc, float t, float unit, float strength) {
        float at = burnt(t);
        if (at <= 0 || at >= CRACKERS) return;
        for (int e = -1; e <= 1; e += 2) {
            cracker(e, (int) at, t);
            float x = px, y = py, z = pz, flick = 0.6F + 0.4F * Mth.sin(t * 190 + e);
            glow(ps, vc, x, y, z, unit * 0.75F * flick, 0xFFB02E, 0.8F * strength);
            glow(ps, vc, x, y, z, unit * 0.28F, 0xFFFFE8, strength);
            RandomSource r = RandomSource.create((long) (t * 60) * 31 + e);
            for (int i = 0; i < 9; i++) {
                float a = r.nextFloat() * Mth.TWO_PI, up = r.nextFloat() * 2 - 0.7F, l = 0.2F + 0.45F * r.nextFloat();
                line(ps, vc, x, y, z, x + Mth.cos(a) * l, y + up * l, z + Mth.sin(a) * l, 0.018F, 0xFFE9A0, 0.9F * strength);
            }
        }
    }

    /** When the three great bolts strike, in parts of the gathering. */
    private static final float[] STRIKES = {0.72F, 0.8F, 0.9F};

    /** How bright the sky is lit now, 0 to 1. */
    private static float flash(Act act, float t) {
        float f = 0;
        if (act == Act.GATHER) for (float s : STRIKES) if (t >= s) f = Math.max(f, (float) Math.exp(-(t - s) * 26));
        if (act == Act.FALL) f = (float) Math.exp(-t * 0.35);
        if (act == Act.SCATTER) f = t >= 0.12F ? (float) Math.exp(-(t - 0.12F) * 14) : 0;
        return f;
    }

    private static void lightning(PoseStack ps, VertexConsumer vc, Act act, float t, float strength) {
        if (act == Act.GATHER) {
            // Small ones first, that feel their way down.
            for (int i = 0; i < 9; i++) {
                float at = 0.34F + i * 0.045F, k = (t - at) / 0.05F;
                if (k < 0 || k > 1) continue;
                float a = R[i][1] * Mth.TWO_PI, r0 = 1.1F * R[i][2], r1 = 0.5F + 1.2F * R[i][3];
                bolt(ps, vc, Mth.cos(a) * r0, HIGH - 0.2F, Mth.sin(a) * r0, Mth.cos(a + 0.5F) * r1, 0.05F, Mth.sin(a + 0.5F) * r1, 0.028F, 0.75F * (1 - k * k) * strength, 100 + i + (int) (k * 2) * 31, 0.22F, 0);
            }
            for (int i = 0; i < STRIKES.length; i++) great(ps, vc, (t - STRIKES[i]) * 36, i, strength);
        } else if (act == Act.FALL) {
            great(ps, vc, t + 0.6F, 3, strength);
            // What is left of it creeps over the ground.
            for (int i = 0; i < 11; i++) {
                float k = (t - i % 4 * 1.5F) / 9;
                if (k < 0 || k > 1) continue;
                float a = i * 0.571F + R[i][1], r0 = 0.3F + 2 * k, r1 = r0 + 0.9F;
                bolt(ps, vc, Mth.cos(a) * r0, 0.07F, Mth.sin(a) * r0, Mth.cos(a + 0.25F) * r1, 0.07F, Mth.sin(a + 0.25F) * r1, 0.02F, 0.8F * (1 - k) * strength, 200 + i + (int) t * 17, 0.12F, 0);
            }
        } else great(ps, vc, (t - 0.12F) * 28, 4, strength);
    }

    /** One from high up in the sky into the player. ticks since it struck. */
    private static void great(PoseStack ps, VertexConsumer vc, float ticks, int which, float strength) {
        if (ticks < 0 || ticks > 4.5F) return;
        // It flickers once, as real ones do.
        float power = (ticks > 1.4F && ticks < 2.1F ? 0.25F : 1) * (1 - ticks / 4.5F) * strength, a = which * 2.1F;
        bolt(ps, vc, Mth.cos(a) * 1.6F, 15, Mth.sin(a) * 1.6F, 0, 0.05F, 0, 0.075F, power, 300 + which * 7 + (ticks > 2.1F ? 3 : 0), 0.55F, 3);
        ps.pushPose();
        ps.translate(0, 0.1F, 0);
        Glow.pool(ps, vc, 3.4F, 0xBFD0FF, 0.6F * power);
        ps.popPose();
    }

    /** A jagged line of light. rough: how far it leaves the straight way. arms: branches. */
    private static void bolt(PoseStack ps, VertexConsumer vc, float x0, float y0, float z0, float x1, float y1, float z1, float half, float power, int seed, float rough, int arms) {
        RandomSource r = RandomSource.create(seed * 7919L);
        float dx = x1 - x0, dy = y1 - y0, dz = z1 - z0, long_ = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        int n = Math.max(4, Math.round(long_ / 0.42F));
        Vector3f a = new Vector3f(x0, y0, z0), b = new Vector3f();
        for (int i = 1; i <= n; i++) {
            float k = i / (float) n, off = i == n ? 0 : rough;
            b.set(x0 + dx * k + (r.nextFloat() - 0.5F) * off, y0 + dy * k + (r.nextFloat() - 0.5F) * off * 0.4F, z0 + dz * k + (r.nextFloat() - 0.5F) * off);
            Glow.line(ps, vc, a, b, half * 5, 0x6E8CFF, 0.5F * power);
            Glow.line(ps, vc, a, b, half, 0xF4F7FF, power);
            if (arms > 0 && i > n / 3 && i < n * 5 / 6 && r.nextInt(4) == 0) {
                arms--;
                float w = r.nextFloat() * Mth.TWO_PI, reach = 0.8F + 1.2F * r.nextFloat();
                bolt(ps, vc, b.x, b.y, b.z, b.x + Mth.cos(w) * reach, b.y - 1.2F - r.nextFloat(), b.z + Mth.sin(w) * reach, half * 0.5F, 0.7F * power, seed + 50 + i, 0.3F, 0);
            }
            a.set(b);
        }
    }
}
