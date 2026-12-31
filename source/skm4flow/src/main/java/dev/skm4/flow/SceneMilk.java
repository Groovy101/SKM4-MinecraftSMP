package dev.skm4.flow;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Milk takes every effect away, so whoever is invisible can be seen again: somebody walks in who is not there, drinks, and fills up with milk. In the upgrade the bucket is
 * empty, and the milk comes from above: one huge drop, and out of its splash rises a statue of milk.
 */
final class SceneMilk extends Scene {
    private final boolean big;

    /** Steps of the invisible one, every third tick, and when it stands. */
    private static final int STEP = 3, STANDS = 14;
    /** The basic: three gulps, full, the bucket flies and lands, the wipe, the burp. */
    private static final int GULP = 22, EACH = 5, FULL = 37, THROWS = 41, CLANG = 48, WIPES = 45, BURPS = 53;
    /** The upgrade: the bucket is turned over and shaken, the drop lets go, hits, the statue comes up, strikes its pose, runs dry, shakes itself, gets its crown. */
    private static final int SHAKES = 13, SNAPS = 28, FALLS = 31, HIT = 36, RISES = 54, POSES = 62, RUNS = 68, DRY = 85, WET = 84, CROWNED = 93;

    SceneMilk(boolean big) {
        super(big ? "milkcrown" : "milk", big ? 104 : 60, big ? 40 : 34);
        this.big = big;
        out = big ? new Melt() : new Vanish();
    }

    private final Exit out;

    @Override Scene exit() { return out; }

    /** A pixel. */
    private static final float U = 1 / 16F;
    /** Milk in the light, in half shade, in the shade: a soft blue, never grey. */
    private static final int LIT = 0xFFFFFF, HALF = 0xEDF2FA, SHADE = 0xD6E2F3, DEEP = 0xB4C8E4, INSIDE = 0xA3BADC;
    private static final Tex MILK = Tex.SNOW, METAL = Tex.IRON;
    private static final int IRON = 0xD8D8D8, STEEL = 0xA9ABB0, DARK = 0x77797F;

    /** The numbers of 40 pieces that fly: direction, reach, height, size, spin. Always the same ones. */
    private static final float[][] BITS = new float[40][6];
    static {
        RandomSource r = RandomSource.create(77);
        for (int i = 0; i < BITS.length; i++) {
            BITS[i][0] = (i + r.nextFloat() * 0.8F) / BITS.length * Mth.TWO_PI * 5;
            for (int j = 1; j < 6; j++) BITS[i][j] = r.nextFloat();
        }
    }

    /** Milk has to be white. */
    @Override float lamp(float t, Room room, org.joml.Vector3f at) { return super.lamp(t, room, at) * 1.2F; }

    @Override float far() { return big ? 4.3F : 3.1F; }

    @Override float wide() { return big ? 6.5F : 4.5F; }

    @Override int stay() { return big ? 40 : 30; }

    // ---- the way in -------------------------------------------------------------------------------

    /** How far away the walk begins: from behind, on the left. */
    private static float way(Room room) { return Mth.clamp(1.3F * (Math.min(room.left(), room.back()) - 0.35F), 0, 2.3F); }

    private int steps() { return big ? 3 : 5; }

    private int stands() { return big ? 9 : STANDS; }

    /** 0 far away, 1 in place: it goes from step to step and not evenly. */
    private float walked(float t) {
        float n = Mth.clamp(t / STEP, 0, steps() - 1), i = (int) n;
        return (i + Flow.smooth(n - i)) / (steps() - 1);
    }

    /** The bucket is too full: with every step a drop or two jumps out. */
    private void spill(PoseStack ps, VertexConsumer vc, Set s) {
        if (s.t > stands() + 10) return;
        Doll d = new Doll();
        for (int i = 0; i < steps(); i++) for (int j = 0; j < 2; j++) {
            float[] b = BITS[i * 2 + j + 5];
            float at = i * STEP + 1 + j, age = s.t - at;
            if (age < 0 || age > 7) continue;
            walk(at, s.room, d.rest());
            Vector3f from = hand(d, false);
            float y = from.y - 0.08F + 0.09F * age - 0.024F * age * age;
            if (y > U * 0.5F) bit(ps, vc, from.x + (b[1] - 0.5F) * 0.07F * age, y, from.z + 0.03F * age * b[2], U * 0.7F, 0, s.light);
        }
    }

    private void walk(float t, Room room, Doll d) {
        float left = 1 - walked(t), turn = ease(t, stands() - 3, stands() + 2), stride = Mth.sin(t / STEP * Mth.PI) * (1 - turn);
        d.x = 0.74F * way(room) * left * (big ? 0.6F : 1);
        d.z = -0.67F * way(room) * left * (big ? 0.6F : 1);
        d.yaw = -48 * (1 - turn);
        d.y = 0.05F * Math.abs(Mth.cos(t / STEP * Mth.PI)) * (1 - turn);
        d.st.rightSwing = 22 * stride;
        d.st.leftSwing = -22 * stride;
        d.st.rightLeg = -28 * stride;
        d.st.leftLeg = 28 * stride;
    }

    // ---- the figure -------------------------------------------------------------------------------

    @Override void figure(float t, Room room, Doll d) {
        walk(t, room, d);
        if (big) statue(t, d); else drinker(t, d);
    }

    /** The swallow of this moment: 1 when it begins, calms down until the next. */
    private static float gulp(float t) { return t < GULP || t >= FULL + 3 ? 0 : wobble((t - GULP) % EACH, 0, 1.4F, 0.45F) * (t < GULP + 3 * EACH ? 1 : 1 - part(t, FULL, FULL + 3)); }

    private void drinker(float t, Doll d) {
        d.gone = t < FULL;
        d.pivot = 0.7F;
        // Down a little first, then up with both arms, and the head goes back.
        float up = ease(t, 16, 20) * (1 - ease(t, 39, 44)), dip = during(t, 13, 18, 3), tip = ease(t, 19, 22) * (1 - ease(t, 37, 41)), g = gulp(t);
        d.st.rightSwing = -112 * up + 14 * dip;
        d.st.leftSwing = -112 * up;
        d.st.headPitch = -26 * tip - 7 * g * tip + 12 * dip;
        d.pitch = -9 * tip;
        d.squash(0.05F * g - 0.04F * tip);
        // Full: it wobbles like a pudding.
        if (t >= FULL) d.squash(0.1F * wobble(t, FULL, 1.1F, 0.3F) * (1 - part(t, 46, 50)));
        // The bucket goes back over the shoulder in one swing.
        float back = ease(t, 38, THROWS + 1), down = ease(t, THROWS + 1, WIPES + 1);
        d.st.rightSwing = Mth.lerp(back, d.st.rightSwing, -205) * (1 - down);
        d.st.leftSwing *= 1 - back;
        d.roll += 7 * during(t, 38, 45, 3);
        // The wipe: the arm comes across, and the head rubs along it, not the other way round.
        float wipe = during(t, WIPES - 1, WIPES + 7, 2.5F), rub = Mth.sin((t - WIPES - 1) * 1.15F) * during(t, WIPES, WIPES + 6, 1.5F);
        d.st.rightSwing += -124 * wipe;
        d.st.lift += 60 * wipe + 12 * rub;
        d.st.headYaw = 24 * rub;
        d.st.headPitch += 6 * wipe;
        // It swells, holds, and out it comes.
        float swell = ease(t, BURPS - 3, BURPS) * (t < BURPS ? 1 : 0), burp = wobble(t, BURPS, 1.05F, 0.42F) * (1 - part(t, before - 3, before - 1));
        d.squash(d.sy == 1 ? 0 : 1 - d.sy);
        d.sx += 0.13F * swell + 0.05F * burp;
        d.sz += 0.13F * swell + 0.05F * burp;
        d.sy += -0.05F * swell + 0.08F * burp;
        d.st.headPitch += -14 * swell + 15 * burp;
        d.pitch += -6 * swell + 7 * burp;
        d.st.lift += 20 * swell + 16 * Math.max(0, burp);
        d.st.leftOut += 20 * swell + 16 * Math.max(0, burp);
        d.motion = (c, p) -> {
            // From the mouth outwards the skin comes back: first white, then with its colours.
            float x = c.limb.px + c.x, y = c.limb.py + c.y + 2, z = c.limb.pz + c.z + 4, far = Mth.sqrt(x * x + y * y + z * z);
            float k = t - FULL - far * 0.2F - c.r1 * 0.8F;
            p.size = k <= 0 ? 0 : Flow.pop(k / 2.5F);
            p.white = 1 - Flow.smooth((k - 1.5F) / 4);
        };
        if (t >= before - 0.01F) d.rest();
    }

    private void statue(float t, Doll d) {
        d.gone = t < RISES;
        d.pivot = 0.7F;
        if (t < HIT) {
            // Turns the bucket over, right over the head, shakes it, looks in, and then up.
            float up = ease(t, 9, 13) * (1 - ease(t, 23, 28)), shake = Mth.sin((t - SHAKES) * 2.1F) * during(t, SHAKES, 21, 2);
            d.st.rightSwing += -150 * up + 14 * shake;
            d.st.leftSwing += -150 * up + 14 * shake;
            d.y += 0.05F * Math.abs(shake);
            return;
        }
        // Up like a lift, too high, and into place.
        float k = part(t, RISES, RISES + 7);
        d.y = -2.05F * (1 - Flow.pop(k));
        float pose = Flow.pop(part(t, POSES, POSES + 6)) * (1 - ease(t, DRY - 4, DRY + 2)), land = wobble(t, RISES + 7, 1.2F, 0.35F) * (1 - part(t, POSES + 4, RUNS)), strike = wobble(t, POSES + 3, 1.3F, 0.4F) * (1 - part(t, RUNS + 4, RUNS + 8));
        d.st.lift = 14 * (1 - part(t, POSES, POSES + 2)) + 154 * pose + 6 * strike;
        d.st.leftOut = 14 * (1 - part(t, POSES, POSES + 2)) + 40 * pose;
        d.st.leftSwing = 16 * pose;
        d.st.headPitch = -14 * pose;
        d.st.headYaw = 16 * pose;
        d.st.rightApart = 9 * pose;
        d.st.leftApart = 9 * pose;
        d.pitch = -6 * pose;
        d.squash(-0.09F * land - 0.05F * strike);
        // Shakes itself like a wet dog.
        float wet = during(t, WET, WET + 9, 2), swing = Mth.sin((t - WET) * 1.9F) * wet;
        d.yaw = 26 * swing;
        d.st.headYaw += -34 * swing;
        d.st.lift += 32 * wet;
        d.st.leftOut += 32 * wet;
        // The last drop: down with the head, up, and it wears a crown.
        float hit = wobble(t, CROWNED, 1.15F, 0.42F) * (1 - part(t, CROWNED + 5, CROWNED + 8));
        d.squash(d.sy == 1 && hit == 0 ? 0 : 1 - d.sy + 0.13F * hit);
        // Thanks the cow.
        float nod = during(t, 97, before - 1, 2.6F);
        d.st.headYaw += 34 * nod;
        d.st.headPitch += 20 * nod;
        float edge = edge(t);
        float[][] high = heights(d);
        d.motion = (c, p) -> {
            float[] h = high[c.limb.ordinal()];
            // Just over the edge of the milk it is still wet.
            p.white = edge >= 3 ? 1 : 1 - Flow.smooth((h[0] + h[1] * c.x + h[2] * c.y + h[3] * c.z - edge - 0.05F) / 0.3F);
        };
        if (t >= before - 0.01F) d.rest();
    }

    /** For each limb the numbers that give the height of a point of it, which is in skin pixels. */
    private static float[][] heights(Doll d) {
        float[][] all = new float[6][];
        for (Skin.Limb l : Skin.Limb.values()) {
            PoseStack ps = new PoseStack();
            d.place(ps);
            Doll.model(ps);
            Skin.joint(ps, l, d.st);
            Matrix4f m = ps.last().pose();
            all[l.ordinal()] = new float[] {m.m31(), m.m01(), m.m11(), m.m21()};
        }
        return all;
    }

    /** Down to here the statue has run dry. */
    private static float edge(float t) { return t < RUNS ? 3 : Mth.lerp(part(t, RUNS, DRY), 2.05F, -0.45F); }

    @Override void cut(PoseStack ps, Set s) { if (big && s.doll.y < -0.001F) Cut.keep(ps, 0, 1, 0, 0); }

    // ---- the camera -------------------------------------------------------------------------------

    @Override void camera(float t, Room room, Cam c) {
        if (!big) {
            float close = during(t, 14, before + 4, 10);
            c.y = 0.12F * close;
            c.near = 1 - 0.1F * close - 0.1F * during(t, BURPS - 4, before + 3, 4);
            c.shake = t < BURPS ? 0 : 0.03F * (float) Math.exp(-(t - BURPS) * 0.4F) * (1 - part(t, BURPS, before + 4));
            return;
        }
        float up = during(t, 14, HIT + 1, 8), wide = ease(t, 16, HIT + 4) * (1 - ease(t, 60, 86));
        // First up to the drop, and then from above into the crown.
        c.y = (room.roofed() ? 0.25F : 0.85F) * up + (room.roofed() ? 0.7F : 0.95F) * during(t, HIT + 1, RISES + 8, 7);
        c.near = 1 - 0.2F * (1 - ease(t, 12, 26)) + 0.24F * wide * (1 - 0.4F * during(t, HIT + 1, RISES + 4, 7)) - 0.1F * during(t, 88, before + 5, 6);
        c.shake = t < HIT ? 0 : 0.12F * (float) Math.exp(-(t - HIT) * 0.3F) * (1 - part(t, HIT, HIT + 24));
    }

    // ---- milk, made of boxes ------------------------------------------------------------------------

    /** Like a block of the game: every side has its own light, whatever way it looks. deep: 0 to 1, how far in the shade it is. */
    private static void milk(PoseStack ps, VertexConsumer vc, float x0, float y0, float z0, float x1, float y1, float z1, int light, float deep) {
        block(ps, vc, MILK, x0, y0, z0, x1, y1, z1, pale(light), Parts.mix(LIT, HALF, deep), deep > 1 ? Parts.mix(SHADE, DEEP, deep - 1) : Parts.mix(HALF, SHADE, deep), Parts.mix(SHADE, DEEP, deep));
    }

    /** Milk is the brightest thing there is, also at night. */
    private static int pale(int light) { return Parts.lit(light, 9); }

    /** The colour of the top; the sides get the shade that the game gives to blocks. */
    private static void block(PoseStack ps, VertexConsumer vc, Tex tex, float x0, float y0, float z0, float x1, float y1, float z1, int light, int rgb) {
        block(ps, vc, tex, x0, y0, z0, x1, y1, z1, light, rgb, Parts.mix(0, rgb, 0.86F), Parts.mix(0, rgb, 0.7F));
    }

    private static void block(PoseStack ps, VertexConsumer vc, Tex tex, float x0, float y0, float z0, float x1, float y1, float z1, int light, int top, int front, int side) {
        if (x1 <= x0 || y1 <= y0 || z1 <= z0) return;
        PoseStack.Pose p = ps.last();
        int at = tex.now(Parts.time);
        face(p, vc, at, light, front, 2, x0, y0, z0, x1, y1, z0);
        face(p, vc, at, light, front, 2, x0, y0, z1, x1, y1, z1);
        face(p, vc, at, light, side, 0, x0, y0, z0, x0, y1, z1);
        face(p, vc, at, light, side, 0, x1, y0, z0, x1, y1, z1);
        face(p, vc, at, light, top, 1, x0, y1, z0, x1, y1, z1);
        face(p, vc, at, light, side, 1, x0, y0, z0, x1, y0, z1);
    }

    /** One side of a box between two corners. across: the axis it looks along, 0 to 2 for x, y, z. The pixels belong to the place in the pose. */
    private static void face(PoseStack.Pose p, VertexConsumer vc, int at, int light, int rgb, int across, float x0, float y0, float z0, float x1, float y1, float z1) {
        int c = 0xFF000000 | rgb;
        float a0 = across == 0 ? z0 : x0, a1 = across == 0 ? z1 : x1, b0 = across == 1 ? z0 : -y1, b1 = across == 1 ? z1 : -y0, s = Parts.start(a0 * 16), r = Parts.start(b0 * 16);
        float u0 = Parts.u(at, s), u1 = Parts.u(at, s + (a1 - a0) * 16), v0 = Parts.v(at, r), v1 = Parts.v(at, r + (b1 - b0) * 16);
        // Along the upper edge of the picture, then back along the lower one. On a side the upper edge is y1, on a top it is z0.
        float bz = across == 0 ? z1 : z0, cz = across == 2 ? z0 : z1, dz = across == 1 ? z1 : z0;
        if (Cut.on()) {
            Cut.face(p, (x, y, z, u, v) -> end(vc.addVertex(x, y, z), u, v, light, c), x0, y1, z0, u0, v0, x1, y1, bz, u1, v0, x1, y0, cz, u1, v1, x0, y0, dz, u0, v1);
            return;
        }
        end(vc.addVertex(p, x0, y1, z0), u0, v0, light, c);
        end(vc.addVertex(p, x1, y1, bz), u1, v0, light, c);
        end(vc.addVertex(p, x1, y0, cz), u1, v1, light, c);
        end(vc.addVertex(p, x0, y0, dz), u0, v1, light, c);
    }

    /** All with the same normal, towards the light: the shade is in the colours. */
    private static void end(VertexConsumer vc, float u, float v, int light, int c) {
        vc.setColor(c).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0, Glow.inWorld() ? 1 : -0.5F, Glow.inWorld() ? 0 : 0.85F);
    }

    /** One storey of something round, as a pixel circle: three boxes side by side, and four small ones in the corners when it is large. r in pixels. */
    private static void storey(PoseStack ps, VertexConsumer vc, int r, float y0, float y1, int light, float deep) {
        if (r <= 0) return;
        float a = r * U, b = Math.round(r * 0.55F) * U;
        milk(ps, vc, -a, y0, -b, a, y1, b, light, deep);
        if (r < 2) return;
        milk(ps, vc, -b, y0, b, b, y1, a, light, deep);
        milk(ps, vc, -b, y0, -a, b, y1, -b, light, deep);
        if (r < 6) return;
        float c = Math.round(r * 0.8F) * U;
        for (int q = 0; q < 4; q++) {
            float x0 = q % 2 == 0 ? b : -c, z0 = q < 2 ? b : -c;
            milk(ps, vc, x0, y0, z0, x0 + c - b, y1, z0 + c - b, light, deep);
        }
    }

    /** A small cube that tumbles. */
    private static void bit(PoseStack ps, VertexConsumer vc, float x, float y, float z, float half, float turn, int light) {
        if (half < 0.006F) return;
        ps.pushPose();
        ps.translate(x, y, z);
        if (turn != 0) { ps.mulPose(Axis.YP.rotation(turn)); ps.mulPose(Axis.XP.rotation(turn * 0.8F)); }
        milk(ps, vc, -half, -half, -half, half, half, half, light, 0);
        ps.popPose();
    }

    // ---- the ground -------------------------------------------------------------------------------

    @Override void ground(PoseStack ps, VertexConsumer vc, Set s) {
        prints(ps, vc, s);
        if (!big) { Ground.shadow(ps, vc, s.doll.x, s.doll.z, 0.3F, 0.3F, s.doll.y, s.light); return; }
        // It gets dark before one knows why.
        if (s.t > 14 && s.t < HIT) { float r = half(s.room) * U * 1.5F * part(s.t, 14, 30); Ground.shadow(ps, vc, 0, 0, r, r, dropY(s.room, s.t), s.light); }
        plip(ps, vc, s);
        puddle(ps, vc, s, s.t, reach(s.t, s.room), RINGS);
    }

    /** All that is left in the bucket is one drop. */
    private static final int PLIP = 22;

    private void plip(PoseStack ps, VertexConsumer vc, Set s) {
        float age = s.t - PLIP;
        if (age < 0 || s.t >= HIT) return;
        ps.pushPose();
        ps.translate(0, Ground.OVER, 0.28F);
        Ground.disc(ps, vc, 2 * U, 2 * U, s.light, 0xFF000000 | HALF);
        if (age < 7) Ground.ring(ps, vc, 0.08F + 0.045F * age, 0.6F * U, 0, 1, s.light, 0xFF000000 | SHADE);
        ps.popPose();
    }

    /** Somebody comes: one sees only where the feet have been. */
    private void prints(PoseStack ps, VertexConsumer vc, Set s) {
        float fade = big ? 1 - ease(s.t, HIT - 2, HIT) : 1 - ease(s.t, before, before + 20);
        if (fade <= 0) return;
        Doll d = new Doll();
        ps.pushPose();
        ps.translate(0, Ground.OVER, 0);
        for (int i = 0; i <= steps(); i++) {
            float at = i * STEP + 1, age = s.t - at;
            if (age < 0) break;
            boolean last = i >= steps() - 1;
            walk(last ? stands() + 9 : at, s.room, d.rest());
            float side = i % 2 == 0 ? 0.125F : -0.125F;
            print(ps, vc, s, d, 0.002F * i, side, fade);
        }
        ps.popPose();
    }

    /** One foot: the sole and the heel. d: where it stands and how it is turned, side: which foot. */
    private static void print(PoseStack ps, VertexConsumer vc, Set s, Doll d, float y, float side, float fade) {
        ps.pushPose();
        ps.translate(d.x, y, d.z);
        ps.mulPose(Axis.YP.rotationDegrees(d.yaw));
        int c = (int) (120 * fade) << 24 | 0x2C2114;
        Parts.paint(ps, vc, side - 2 * U, -1 * U, side + 2 * U, -1 * U, side + 2 * U, 4 * U, side - 2 * U, 4 * U, s.light, c);
        Parts.paint(ps, vc, side - 2 * U, -4 * U, side + 2 * U, -4 * U, side + 2 * U, -2 * U, side - 2 * U, -2 * U, s.light, c);
        ps.popPose();
    }

    // ---- everything one could touch -----------------------------------------------------------------

    @Override void solid(PoseStack ps, VertexConsumer vc, Set s) {
        swirls(ps, vc, s);
        bucket(ps, vc, s);
        if (big) {
            drip(ps, vc, s);
            drop(ps, vc, s, s.t, half(s.room), dropY(s.room, s.t));
            if (s.t <= before + 2) pool(ps, vc, s, s.t);
            crown(ps, vc, s, s.t - HIT);
            jet(ps, vc, s);
            coat(ps, vc, s, s.t);
            blow(ps, vc, s, s.t - HIT);
            spray(ps, vc, s);
            wear(ps, vc, s);
            cow(ps, vc, s);
        } else {
            spill(ps, vc, s);
            filling(ps, vc, s);
            moustache(ps, vc, s);
        }
    }

    /** The effect that will be gone: small coloured pieces go up round somebody one can't see. */
    private void swirls(PoseStack ps, VertexConsumer vc, Set s) {
        int n = s.few ? 7 : 14, cure = big ? HIT - 1 : FULL;
        Doll d = new Doll();
        Parts.airy = true;
        for (int i = 0; i < n; i++) {
            float[] b = BITS[i];
            float life = 14 + 8 * b[1], pops = cure + 6 * b[4] * (big ? 0 : 1), now = Math.min(s.t, pops), k = (b[2] + now / life) % 1, born = now - k * life;
            if (now < 0 || born < -life * 0.5F) continue;
            float after = s.t - pops;
            if (after > 4) continue;
            walk(Math.max(0, born), s.room, d.rest());
            float turn = b[0] + k * 5, r = 0.3F + 0.12F * b[3], x = d.x + Mth.sin(turn) * r, y = 0.2F + 1.75F * k, z = d.z + Mth.cos(turn) * r, half = U * (k < 0.15F || k > 0.85F ? 0.5F : 0.9F);
            int c = potion(i);
            ps.pushPose();
            ps.translate(x, y, z);
            if (after <= 0) Parts.box(ps, vc, -half, -half, -half, half, half, half, Parts.BRIGHT, c);
            // Pops like a bubble: four crumbs, and gone.
            else for (int j = 0; j < 4; j++) {
                float far = 0.05F + 0.13F * Flow.out(after / 4), h = U * 0.5F * (1 - after / 4), a = (j + 0.5F) * Mth.HALF_PI;
                Parts.box(ps, vc, Mth.sin(a) * far - h, Mth.cos(a) * far - h, -h, Mth.sin(a) * far + h, Mth.cos(a) * far + h, h, Parts.BRIGHT, 0xFFFFFF);
            }
            ps.popPose();
        }
        Parts.airy = false;
    }

    private static int potion(int i) { return i % 3 == 0 ? 0x8E9AD6 : i % 3 == 1 ? 0xB59CE8 : 0x7FC4EE; }

    // ---- the bucket -------------------------------------------------------------------------------

    /** Where the middle of both hands is, or the right one. */
    private static Vector3f hand(Doll d, boolean both) {
        Vector3f at = new Vector3f(), sum = new Vector3f();
        for (int i = 0; i < (both ? 2 : 1); i++) {
            PoseStack own = new PoseStack();
            d.limb(own, i == 0 ? Skin.Limb.RIGHT_ARM : Skin.Limb.LEFT_ARM);
            sum.add(own.last().pose().transformPosition(at.set(0, -0.57F, 0)));
        }
        return both ? sum.mul(0.5F) : sum;
    }

    private void bucket(PoseStack ps, VertexConsumer vc, Set s) {
        float t = s.t, gone = 1 - part(t, before + after - 10, before + after - 8);
        if (gone <= 0.02F) return;
        float full = big ? 0 : 1 - part(t, GULP, FULL), leaves = big ? HIT : THROWS, squeeze = 0;
        ps.pushPose();
        if (t < leaves) {
            float lifted = big ? ease(t, 8, 12) : ease(t, 15, 19), swing = 14 * Mth.sin(t / STEP * Mth.PI) * (1 - lifted);
            Vector3f one = hand(s.doll, false), two = hand(s.doll, true);
            one.add(0, -0.62F, 0);
            float turn;
            if (big) {
                // Upside down over the head, then the right way up in front, to look into it, and then it looks up itself.
                float over = ease(t, 10, 14), look = ease(t, 21, 25), stare = Flow.pop(part(t, 25, 28));
                turn = -180 * over * (1 - look) + 26 * stare;
                two.set(s.doll.x, (s.room.roofed() ? 1.5F : 1.95F) + s.doll.y, 0.28F);
                two.lerp(new Vector3f(-0.42F, 0.62F, 0.12F), look);
            } else {
                turn = -(52 * ease(t, 18, 21) + 62 * part(t, GULP, FULL) + 6 * gulp(t));
                sip(s.doll, turn, two);
            }
            one.lerp(two, lifted);
            ps.translate(one.x, one.y, one.z);
            ps.mulPose(Axis.XP.rotationDegrees(turn + swing));
            squeeze = big ? 0 : 0.2F * gulp(t);
        } else fly(ps, s, t - leaves);
        ps.scale((1 + squeeze * 0.6F) * gone, (1 - squeeze) * gone, (1 + squeeze * 0.6F) * gone);
        pail(ps, vc, s.light, full);
        ps.popPose();
    }

    /** Where the bucket has to be to be drunk from: its near edge stays at the mouth, however far it is tipped. */
    private static void sip(Doll d, float turn, Vector3f to) {
        PoseStack head = new PoseStack();
        d.limb(head, Skin.Limb.HEAD);
        Vector3f mouth = head.last().pose().transformPosition(new Vector3f(0, 0.12F, 0.27F));
        float a = turn * Mth.DEG_TO_RAD, y = 9 * U, z = -5 * U;
        to.set(mouth).sub(0, y * Mth.cos(a) - z * Mth.sin(a), y * Mth.sin(a) + z * Mth.cos(a));
    }

    /** Where the bucket comes to rest: on the right, and a little behind. */
    private float aside(Room room) { return Mth.clamp(room.right() - 0.45F, 0.5F, big ? 1.95F : 1.2F) + 0.12F; }

    private float behind(Room room) { return Mth.clamp(room.back() - 0.45F, 0, big ? 0.7F : 1.15F); }

    /** Thrown away, or shot away by the splash: a bow, a clang, two jumps, and it rocks. */
    private void fly(PoseStack ps, Set s, float age) {
        float side = aside(s.room) - 0.12F, back = behind(s.room), first = big ? 12 : CLANG - THROWS;
        float k = Math.min(1, age / first), on = Flow.out((age - first) / 12);
        float x = Mth.lerp(k, big ? -0.42F : -0.3F, -side) - 0.12F * on, z = Mth.lerp(k, big ? 0.12F : -0.1F, -back), from = big ? 0.62F : 1.5F;
        float y = from * (1 - k) * (1 - k * 0.2F) + 4 * k * (1 - k) * (big ? 1.1F : 1.35F) + hop(age, first, first + 6, 0.42F) + hop(age, first + 6, first + 10, 0.12F);
        float turn = (big ? -26 : -120) * (1 - k) - (big ? 630 : 450) * k, rock = 16 * wobble(age, first + 6, 0.9F, 0.16F);
        ps.translate(x, y + 5 * U * k, z);
        ps.mulPose(Axis.YP.rotationDegrees(38 * k));
        ps.mulPose(Axis.XP.rotationDegrees(turn));
        ps.mulPose(Axis.YP.rotationDegrees(age > first ? rock : 0));
        ps.translate(0, -4.5F * U * k, 0);
        float hit = wobble(age, first, 1.6F, 0.7F);
        ps.scale(1, 1 - 0.18F * hit, 1);
    }

    /** The bucket of the game, stepped, open at the top. The origin is under its bottom. */
    private static void pail(PoseStack ps, VertexConsumer vc, int light, float full) {
        block(ps, vc, METAL, -3 * U, 0, -3 * U, 3 * U, U, 3 * U, light, DARK, STEEL, DARK);
        frame(ps, vc, 4, U, 5 * U, light, STEEL, IRON, STEEL);
        frame(ps, vc, 5, 5 * U, 9 * U, light, 0xF4F4F4, IRON, STEEL);
        if (full > 0.02F) {
            // Filled to the brim at first, so that one sees at once what it is.
            int high = 2 + Math.round(7 * full);
            float half = (high > 5 ? 4 : 3) * U, y = high * U - 0.004F;
            milk(ps, vc, -half, y - U, -half, half, y, half, light, 0);
        }
        for (int i = -1; i <= 1; i += 2) block(ps, vc, METAL, i * 5.5F * U - U / 2, 7 * U, -U / 2, i * 5.5F * U + U / 2, 12 * U, U / 2, light, DARK, DARK, 0x5E6066);
        block(ps, vc, METAL, -6 * U, 12 * U, -U / 2, 6 * U, 13 * U, U / 2, light, STEEL, DARK, 0x5E6066);
    }

    /** Four walls of one pixel. half: in pixels. */
    private static void frame(PoseStack ps, VertexConsumer vc, int half, float y0, float y1, int light, int top, int front, int side) {
        float a = half * U, b = a - U;
        block(ps, vc, METAL, -a, y0, b, a, y1, a, light, top, front, side);
        block(ps, vc, METAL, -a, y0, -a, a, y1, -b, light, top, front, side);
        block(ps, vc, METAL, -a, y0, -b, -b, y1, b, light, top, front, side);
        block(ps, vc, METAL, b, y0, -b, a, y1, b, light, top, front, side);
    }

    // ---- basic: the milk inside -----------------------------------------------------------------------

    /** Half width, half depth, lowest and highest point of a limb, the middle of it to the side: in skin pixels, in the pose of Doll.limb. */
    private static final int[][] LIMBS = {{4, 4, 0, 8, 0}, {4, 2, -12, 0, 0}, {2, 2, -10, 2, -1}, {2, 2, -10, 2, 1}, {2, 2, -12, 0, 0}, {2, 2, -12, 0, 0}};
    /** White on white one would not see the limbs: each has a shade of its own. */
    private static final float[] TONE = {0.15F, 0.9F, 0.4F, 0.6F, 1.25F, 1.7F};
    /** A pixel of the skin in blocks. */
    private static final float S = 0.9375F / 16;

    /** How high the milk stands in the figure: a jump with each gulp, a little too far. */
    private static float level(float t) {
        float l = 0;
        for (int i = 0; i < 3; i++) l += (i == 2 ? 0.75F : 0.62F) * Flow.pop(part(t, GULP + 2 + i * EACH, GULP + 5.5F + i * EACH));
        return l;
    }

    /** The milk runs down inside of somebody who isn't there, and fills the figure from the feet up. */
    private void filling(PoseStack ps, VertexConsumer vc, Set s) {
        float t = s.t, level = level(t);
        if (t < GULP || t > FULL + 9) return;
        for (Skin.Limb l : Skin.Limb.values()) {
            int[] b = LIMBS[l.ordinal()];
            PoseStack own = new PoseStack();
            s.doll.limb(own, l);
            Vector3f lo = own.last().pose().transformPosition(new Vector3f(0, b[2] * S, 0)), hi = own.last().pose().transformPosition(new Vector3f(0, b[3] * S, 0));
            boolean hangs = lo.y <= hi.y;
            float k = Flow.clamp((level - Math.min(lo.y, hi.y)) / Math.max(0.12F, Math.abs(hi.y - lo.y))), long_ = Math.round(k * (b[3] - b[2]));
            if (long_ <= 0) continue;
            float y0 = hangs ? b[2] : b[3] - long_, y1 = hangs ? b[2] + long_ : b[3];
            ps.pushPose();
            s.doll.limb(ps, l);
            // Two halves, and the surface is not level: it swashes from one side to the other.
            int slosh = k < 1 && hangs ? Math.round(1.6F * Mth.sin(t * 1.5F + l.ordinal())) : 0;
            float m = b[4];
            milk(ps, vc, (m - b[0] + 0.3F) * S, y0 * S, (-b[1] + 0.3F) * S, m * S, Math.min(b[3], y1 + Math.max(0, slosh)) * S, (b[1] - 0.3F) * S, s.light, TONE[l.ordinal()]);
            milk(ps, vc, m * S, y0 * S, (-b[1] + 0.3F) * S, (m + b[0] - 0.3F) * S, Math.min(b[3], y1 + Math.max(0, -slosh)) * S, (b[1] - 0.3F) * S, s.light, TONE[l.ordinal()]);
            ps.popPose();
        }
        // The stream, with a lump in it for every gulp.
        float top = 1.44F, runs = Flow.clamp((t - GULP) / 2), stops = part(t, FULL - 3, FULL), low = Math.max(level, top * (1 - runs));
        if (stops >= 1 || low >= top) return;
        int n = 8;
        for (int i = 0; i < n; i++) {
            float y0 = low + (top - low) * i / n, y1 = low + (top - low) * (i + 1) / n, lump = (t - GULP) % EACH / 2.4F, h = 1 - (float) i / n;
            if (1 - h > 1 - stops) continue;
            int r = Math.abs(lump - h) < 0.16F ? 2 : 1;
            float x = Math.round(0.9F * Mth.sin(t * 1.1F + i * 0.9F)) * U;
            milk(ps, vc, x - r * U, y0, -r * U, x + r * U, y1, r * U, s.light, i % 2 * 0.5F);
        }
        // Over the lip, into the mouth.
        if (runs > 0) milk(ps, vc, -U, top - U, -U, U, top + U, 4 * U, s.light, 0);
        // Where it goes in, it splashes.
        if (runs >= 1) for (int i = 0; i < 6; i++) {
            float k = (t * 0.28F + BITS[i][1]) % 1, a = BITS[i][0];
            bit(ps, vc, Mth.sin(a) * 0.16F * k, low + 4 * k * (1 - k) * 0.22F, Mth.cos(a) * 0.12F * k, U * 0.5F, 0, s.light);
        }
    }

    /** What is left on the upper lip. The wipe only makes it larger. It stays on after the scene, over the player. */
    private void moustache(PoseStack ps, VertexConsumer vc, Set s) {
        float t = s.t, end = before + 24;
        if (t < FULL + 3 || t >= end + 9) return;
        ps.pushPose();
        s.doll.limb(ps, Skin.Limb.HEAD);
        float grand = Flow.pop(part(t, WIPES + 2, WIPES + 6)), jump = wobble(t, BURPS, 1.3F, 0.4F) + wobble(t, before, 1.3F, 0.4F), off = t - end;
        ps.translate(0, 2.5F * S + 0.02F * jump, 4.5F * S);
        if (off > 0) { ps.translate(0, 0.09F * off - 0.03F * off * off, 0.05F * off); ps.mulPose(Axis.XP.rotationDegrees(off * 40)); }
        lips(ps, vc, s, grand);
        ps.popPose();
    }

    /** Pixels of the skin. At first two corners that hang down; then thick, and curled up like a gentleman's. g: 0 to 1. */
    private static void lips(PoseStack ps, VertexConsumer vc, Set s, float g) {
        lip(ps, vc, s, 0, -0.5F, 2, 0.5F);
        lip(ps, vc, s, 2, -1.5F, 2 + g, -0.5F + g);
        if (g > 0.05F) {
            lip(ps, vc, s, 1, -1.5F, 2, -0.5F);
            lip(ps, vc, s, 2 + g, -1.5F + g, 2 + 3 * g, -0.5F + g);
            lip(ps, vc, s, 4 * g, 0.5F, 5 * g, 0.5F + 2 * g);
        }
    }

    /** The same on both sides, one pixel thick. */
    private static void lip(PoseStack ps, VertexConsumer vc, Set s, float x0, float y0, float x1, float y1) {
        for (int i = -1; i <= 1; i += 2) milk(ps, vc, (i > 0 ? x0 : -x1) * S, y0 * S, 0, (i > 0 ? x1 : -x0) * S, y1 * S, S, s.light, 0);
    }

    // ---- the upgrade: the drop ------------------------------------------------------------------------

    /** Where the milk hangs before it falls. */
    private static float from(Room room) { return room.roofed() ? room.up() : 4.1F; }

    private static int half(Room room) { return room.roofed() ? 7 : 9; }

    /** The middle of the drop, for whoever looks at it. */
    private static float dropY(Room room, float t) {
        float r = half(room) * U, hangs = from(room) - (0.28F + r) * Flow.out(part(t, 13, 23)) - 0.35F * ease(t, 14, SNAPS);
        return t < FALLS ? hangs - 0.12F * part(t, SNAPS, FALLS) : Mth.lerp(part(t, FALLS, HIT) * part(t, FALLS, HIT), hangs - 0.12F, r);
    }

    /** t: the moment, as the entrance counts. max: how large it gets, half of it in pixels. y: where its middle is. */
    private static void drop(PoseStack ps, VertexConsumer vc, Set s, float t, int max, float y) {
        if (t < 12 || t >= HIT + 3) return;
        int r = Math.round(max * Flow.pop(part(t, 13, 25)));
        float top = from(s.room), wet = Flow.pop(part(t, 12, 18)) * (1 - ease(t, SNAPS + 4, HIT));
        // The skin of the milk overhead, out of which it swells.
        if (wet > 0.02F) {
            storey(ps, vc, Math.round(12 * wet), top - U, top, s.light, 0.35F);
            storey(ps, vc, Math.round(7 * wet), top - 3 * U, top - U, s.light, 0.2F);
        }
        if (t < SNAPS + 4) {
            // The neck: gets thinner and thinner, and lets go.
            float back = Flow.pop(part(t, SNAPS, SNAPS + 4)), low = Mth.lerp(back, y + Math.max(0, r - 2) * U, top - 3 * U);
            int n = 6;
            for (int i = 0; i < n; i++) {
                float k = (i + 0.5F) / n, neck = (Mth.lerp(part(t, 18, SNAPS), 6, 1) * (1 - k) + k * 5) * part(t, 12, 17);
                if (low < top - 3 * U) storey(ps, vc, Math.max(1, Math.round(neck)), Mth.lerp((float) i / n, low, top - 3 * U), Mth.lerp((i + 1F) / n, low, top - 3 * U), s.light, 0.1F);
            }
        }
        if (r <= 0) return;
        float swing = wobble(t, SNAPS, 1.5F, 0.25F), fast = part(t, FALLS, HIT), flat = part(t, HIT, HIT + 3);
        ps.pushPose();
        ps.translate(0, t < HIT ? y : max * U * (1 - flat), 0);
        float tall = t < SNAPS ? 1 + 0.06F * Mth.sin(t * 0.7F) + 0.22F * ease(t, 22, SNAPS) : t < HIT ? 1 + 0.22F * swing + 0.4F * fast : Math.max(0.08F, 1 - flat);
        float broad = t < HIT ? 1 / Mth.sqrt(tall) : 1 + 1.3F * flat;
        ps.scale(broad, tall, broad);
        ball(ps, vc, r, s.light);
        ps.popPose();
    }

    /** Round, the way one builds it of blocks: seven storeys. r in pixels. */
    private static void ball(PoseStack ps, VertexConsumer vc, int r, int light) {
        int n = r > 5 ? 7 : r > 2 ? 5 : 3;
        for (int i = 0; i < n; i++) {
            float y0 = -r + 2F * r * i / n, y1 = -r + 2F * r * (i + 1) / n, m = (y0 + y1) / 2;
            storey(ps, vc, Math.max(1, Math.round(Mth.sqrt(Math.max(0, r * r - m * m * 0.92F)))), y0 * U, y1 * U, light, 0.55F * (1 - (i + 0.5F) / n));
        }
    }

    // ---- the pool ---------------------------------------------------------------------------------

    /** A quarter of a block: the milk on the ground is laid of these. */
    private static final float TILE = 0.25F;

    private static int tiles(Room room) { return Mth.clamp((int) ((Math.min(room.sides(), Math.min(room.front(), room.back())) - 0.1F) / TILE), 3, 6); }

    /** In pixels, how high the milk stands here: 0 there is none. far: in tiles from the middle. */
    private int stands(float t, Room room, int i, int j) {
        float far = Mth.sqrt(i * i + j * j), age = t - HIT;
        if (age < 0 || far * TILE > reach(t, room) - 0.16F) return 0;
        // Rings that run outwards: from the statue, from the crown when it falls in, from what drips, and from the last drop.
        float wave = ripple(far, t - RISES, 1.6F) + ripple(far, t - HIT - STILL - 7, 2.4F) + ripple(far, t - 71, 1.3F) + ripple(far, t - 79, 1) + ripple(far, t - CROWNED - 1, 1.4F);
        return Math.max(1, 1 + Math.round(wave));
    }

    private static float ripple(float far, float age, float high) {
        if (age <= 0 || age > 22) return 0;
        float d = far - age * 0.42F;
        return d > 1 || d < -4.5F ? 0 : high * Mth.cos(d * 1.9F) * (float) Math.exp(-age * 0.09F) * (d > 0 ? 1 - d : 1 + d / 4.5F);
    }

    /** How far the milk has run out over the ground, in blocks. At the end it snaps in to a point. */
    private float reach(float t, Room room) {
        return (tiles(room) * TILE + 0.1F) * Flow.pop(part(t, HIT, HIT + 10)) * (1 - Flow.in(part(t, before - 6, before)));
    }

    /** Milk on the ground, painted with pixels: an uneven edge in the shade, and rings that run through it. */
    private void puddle(PoseStack ps, VertexConsumer vc, Set s, float t, float out, float[] rings) {
        if (t < HIT || out < 0.05F) return;
        // As long as the crown stands, its inside is in the shade.
        float shade = t < HIT + STILL + 5 ? round(s.room) * U : 0;
        ps.pushPose();
        ps.translate(0, Ground.OVER, 0);
        Ground.pixels(ps, vc, MILK, -out - 0.15F, -out - 0.15F, out + 0.15F, out + 0.15F, pale(s.light), (x, z) -> {
            float d = Mth.sqrt(x * x + z * z), a = (float) Mth.atan2(x, z), rim = out * (1 + 0.05F * Mth.sin(a * 5 + 1) + 0.035F * Mth.sin(a * 11));
            if (d > rim) return 0;
            if (d > rim - 1.5F * U) return 0xFF000000 | DEEP;
            // Fresh rings are dark, old ones hardly to be seen.
            float ring = 0;
            for (float at : rings) { float age = t - at, far = age * 0.115F; if (age > 0 && age < 16 && Math.abs(d - far) < 1.6F * U) ring = Math.max(ring, 1 - age / 16); }
            return 0xFF000000 | (d < shade ? ring > 0.1F ? DEEP : SHADE : ring > 0.6F ? DEEP : ring > 0.15F || d > rim - 4 * U ? SHADE : HALF);
        });
        ps.popPose();
    }

    /** When something falls into it: a ring each. */
    private static final float[] RINGS = {HIT + 2, HIT + 8, RISES + 2, HIT + 27, HIT + 33, 76, 82, 88, CROWNED + 1, 99};

    /** The high waves are blocks. */
    private void pool(PoseStack ps, VertexConsumer vc, Set s, float t) {
        if (t < HIT || s.few) return;
        int n = tiles(s.room) + 1, at = MILK.cell, light = pale(s.light);
        PoseStack.Pose p = ps.last();
        for (int i = -n; i <= n; i++) for (int j = -n; j <= n; j++) {
            int h = stands(t, s.room, i, j);
            if (h < 2) continue;
            float x0 = (i - 0.5F) * TILE, x1 = x0 + TILE, z0 = (j - 0.5F) * TILE, z1 = z0 + TILE, y = h * U;
            face(p, vc, at, light, h > 2 ? LIT : 0xFAF8F8, 1, x0, y, z0, x1, y, z1);
            int e = stands(t, s.room, i + 1, j), w = stands(t, s.room, i - 1, j), a = stands(t, s.room, i, j + 1), b = stands(t, s.room, i, j - 1);
            if (e < h) face(p, vc, at, light, DEEP, 0, x1, low(e), z0, x1, y, z1);
            if (w < h) face(p, vc, at, light, DEEP, 0, x0, low(w), z0, x0, y, z1);
            if (a < h) face(p, vc, at, light, SHADE, 2, x0, low(a), z1, x1, y, z1);
            if (b < h) face(p, vc, at, light, SHADE, 2, x0, low(b), z0, x1, y, z0);
        }
    }

    private static float low(int h) { return h < 2 ? 0 : h * U; }

    // ---- the crown --------------------------------------------------------------------------------

    /** The low wall: a circle of pixels two wide, laid in rows. In pixels: x0, z0, x1, z1. */
    private static float[][] wall(int r) {
        List<float[]> out = new ArrayList<>();
        int n = r / 2;
        for (int j = -n; j <= n; j++) for (int i = -n; i <= n; i++) if (on(i, j, n)) {
            int from = i;
            while (on(i + 1, j, n)) i++;
            out.add(new float[] {from * 2 - 1, j * 2 - 1, i * 2 + 1, j * 2 + 1});
        }
        return out.toArray(float[][]::new);
    }

    private static boolean on(int i, int j, int n) { return Math.round(Mth.sqrt(i * i + j * j)) == n; }

    private static final int WIDE = 20, NARROW = 16, PRONGS = 12;
    private static final float[][] WALL = wall(WIDE), LESS = wall(NARROW), SMALL = wall(10);

    private static int round(Room room) { return tiles(room) >= 6 ? WIDE : NARROW; }

    /** How far the crown has come up, 0 to 1: fast, too far, and then it stands quite still, before it falls back into the pool. */
    private static float stood(float age, int i) {
        float a = age - i % 3;
        return Flow.pop(part(a, 0, 8)) * (1 - Flow.in(part(a, STILL, STILL + 8)));
    }

    /** So long after the hit the crown stands still, and so high it is, in pixels. */
    private static final int STILL = 19, HIGH = 18;

    /** A box of a ring: the sides that look inwards are in the shade. dx, dz: from the middle to here, of length 1. deep: 0 to 1, for what is low. */
    private static void rim(PoseStack ps, VertexConsumer vc, float x0, float y0, float z0, float x1, float y1, float z1, float dx, float dz, int light, float deep) {
        if (y1 <= y0) return;
        PoseStack.Pose p = ps.last();
        int at = MILK.cell;
        light = pale(light);
        face(p, vc, at, light, inward(-dz, HALF, deep), 2, x0, y0, z0, x1, y1, z0);
        face(p, vc, at, light, inward(dz, HALF, deep), 2, x0, y0, z1, x1, y1, z1);
        face(p, vc, at, light, inward(-dx, SHADE, deep), 0, x0, y0, z0, x0, y1, z1);
        face(p, vc, at, light, inward(dx, SHADE, deep), 0, x1, y0, z0, x1, y1, z1);
        face(p, vc, at, light, LIT, 1, x0, y1, z0, x1, y1, z1);
        face(p, vc, at, light, DEEP, 1, x0, y0, z0, x1, y0, z1);
    }

    private static int inward(float out, int rgb, float deep) { return Parts.mix(Parts.mix(rgb, DEEP, deep), INSIDE, out < -0.25F ? 1 : 0); }

    /** age: since the hit. */
    private void crown(PoseStack ps, VertexConsumer vc, Set s, float age) {
        if (age <= 0 || age > STILL + 24) return;
        int r = round(s.room);
        float out = 0.3F + 0.7F * Flow.out(age / 8);
        if (age < STILL + 9 && !s.few) {
            float up = 4 * U * stood(age, 0);
            for (float[] w : r == WIDE ? WALL : LESS) {
                float mx = (w[0] + w[2]) / 2, mz = (w[1] + w[3]) / 2, l = Mth.sqrt(mx * mx + mz * mz);
                rim(ps, vc, w[0] * U * out, 0, w[1] * U * out, w[2] * U * out, up, w[3] * U * out, mx / l, mz / l, s.light, 0.55F);
            }
        }
        for (int i = 0; i < PRONGS; i++) {
            float a = (i + 0.5F) * Mth.TWO_PI / PRONGS, dx = Mth.sin(a), dz = Mth.cos(a), up = stood(age, i), h = HIGH * U * up;
            // Three storeys, each a step further out and the last one thin. They keep to whole pixels as soon as they stand.
            float x = Math.round(dx * r) * U * out, z = Math.round(dz * r) * U * out, sx = Math.round(dx * 1.4F) * U, sz = Math.round(dz * 1.4F) * U;
            if (up > 0.02F) {
                rim(ps, vc, x - 3 * U, 0, z - 3 * U, x + 3 * U, Math.min(h, 2 * U), z + 3 * U, dx, dz, s.light, 0.9F);
                rim(ps, vc, x - 2 * U, Math.min(h, 2 * U), z - 2 * U, x + 2 * U, h * 8 / HIGH, z + 2 * U, dx, dz, s.light, 0.5F);
                rim(ps, vc, x + sx - 2 * U, h * 8 / HIGH, z + sz - 2 * U, x + sx + 2 * U, h * 13 / HIGH, z + sz + 2 * U, dx, dz, s.light, 0.15F);
                rim(ps, vc, x + 2 * sx - U, h * 13 / HIGH, z + 2 * sz - U, x + 2 * sx + U, h, z + 2 * sz + U, dx, dz, s.light, 0);
            }
            bead(ps, vc, s, i, x + 2 * sx, z + 2 * sz, dx, dz, h, age);
        }
    }

    /** The drop on the tip of a prong: comes off, hangs over it for a moment, and falls. */
    private void bead(PoseStack ps, VertexConsumer vc, Set s, int i, float x, float z, float dx, float dz, float tip, float age) {
        float[] b = BITS[i];
        float half = (i % 3 == 1 ? 2.5F : 2) * U * Flow.pop(part(age, 2, 7)), off = 8 + i % 3, lets = STILL + 1 + i * 5 % 12 * 0.5F, k = Math.max(0, age - lets);
        if (half < 0.01F) return;
        float rest = HIGH * U + half, hangs = rest + 4 * U * Flow.pop(part(age, off, off + 5)), y = age < off ? tip + half : hangs - 0.02F * k * k, slide = 0.02F * k;
        if (y < half) {
            // It lands: a small pillar jumps up where it went in, and a splash.
            float at = lets + Mth.sqrt((rest + 4 * U) / 0.02F), up = hop(age, at, at + 6, 0.3F);
            x += dx * slide;
            z += dz * slide;
            if (up > 0.02F) milk(ps, vc, x - U, 0, z - U, x + U, up, z + U, s.light, 0.4F);
            return;
        }
        ps.pushPose();
        ps.translate(x + dx * slide, y, z + dz * slide);
        float w = 0.28F * wobble(age, off, 1.2F, 0.25F) + 0.25F * part(k, 0, 5);
        ps.scale(1 - w * 0.4F, 1 + w, 1 - w * 0.4F);
        milk(ps, vc, -half, -half, -half, half, half, half, s.light, 0.1F);
        ps.popPose();
    }

    // ---- the pillar and the statue --------------------------------------------------------------------

    /** Where the last drop is: up out of the pillar, away, and down on the head much later. */
    private static float last(Room room, float t) {
        float high = room.roofed() ? room.up() - 0.12F : 6.4F, shot = HIT + JET + 5, falls = CROWNED - (room.roofed() ? 4 : 7);
        if (t < shot + 7) return Mth.lerp(Flow.out((t - shot) / 7), 2.1F, high);
        if (t < falls) return high;
        float k = part(t, falls, CROWNED);
        return Mth.lerp(k * k, high, 1.95F);
    }

    /** So long after the hit the pillar comes up in the middle. */
    private static final int JET = 14;

    private void jet(PoseStack ps, VertexConsumer vc, Set s) {
        float t = s.t, age = t - HIT, up = Flow.pop(part(age, JET, JET + 6)) * (1 - ease(t, RISES + 1, RISES + 8));
        if (up > 0.02F) {
            // A thin pillar on a wide foot, a pixel wider with every storey further down.
            float high = 2.05F * up;
            int n = 7;
            for (int i = 0; i < n; i++) {
                float k = (i + 0.5F) / n;
                int r = Math.round(2 + 7 * (float) Math.exp(-k * 4) + 5 * part(t, RISES - 2, RISES + 3) * (1 - k * 0.3F));
                storey(ps, vc, r, high * i / n, high * (i + 1) / n, s.light, 0.5F * (1 - k));
            }
        }
        if (age > JET + 1 && t < CROWNED) {
            float y = t < HIT + JET + 5 ? 2.05F * up : last(s.room, t), fast = t > CROWNED - 7 ? 0.35F : 0.1F * Mth.sin(t);
            if (!s.room.roofed() && y > 5.6F) return;
            ps.pushPose();
            ps.translate(0, y + 2.5F * U, 0);
            ps.scale(1 - fast * 0.4F, 1 + fast, 1 - fast * 0.4F);
            ball(ps, vc, 3, s.light);
            ps.popPose();
        }
    }

    /** The milk on the statue, one pixel thick. It runs off from the top down, in columns that are not equally fast. */
    private static void coat(PoseStack ps, VertexConsumer vc, Set s, float t) {
        float edge = edge(t);
        if (t < RISES || t > DRY + 2) return;
        if (s.doll.y < -0.001F) Cut.keep(ps, 0, 1, 0, 0);
        for (Skin.Limb l : Skin.Limb.values()) {
            int[] b = LIMBS[l.ordinal()];
            PoseStack own = new PoseStack();
            s.doll.limb(own, l);
            float lo = own.last().pose().transformPosition(new Vector3f(b[4] * S, b[2] * S, 0)).y, hi = own.last().pose().transformPosition(new Vector3f(b[4] * S, b[3] * S, 0)).y;
            ps.pushPose();
            s.doll.limb(ps, l);
            float fat = l == Skin.Limb.HEAD ? 1 : 0.7F, tone = TONE[l.ordinal()];
            if (l == Skin.Limb.HEAD) features(ps, vc, s, edge);
            if (edge >= 3) {
                milk(ps, vc, (b[4] - b[0] - fat) * S, (b[2] - 0.6F) * S, (-b[1] - fat) * S, (b[4] + b[0] + fat) * S, (b[3] + fat) * S, (b[1] + fat) * S, s.light, tone);
                ps.popPose();
                continue;
            }
            // Columns of two pixels round the limb.
            for (int side = 0; side < 4; side++) {
                int wide = side % 2 == 0 ? b[0] : b[1], out = side % 2 == 0 ? b[1] : b[0];
                int step = s.few ? wide : 1;
                for (int c = 0; c < wide; c += step) {
                    float w = BITS[(l.ordinal() * 7 + side * 5 + c * 3) % BITS.length][1 + c % 4], cut = edge + 0.3F * (w - 0.35F);
                    float k = hi == lo ? 0 : (cut - Math.min(lo, hi)) / Math.abs(hi - lo);
                    float long_ = Mth.clamp(Math.round(k * (b[3] - b[2])), 0, b[3] - b[2]);
                    if (long_ <= 0) continue;
                    boolean whole = long_ >= b[3] - b[2];
                    float y0 = hi >= lo ? b[2] - (l == Skin.Limb.HEAD ? 0.6F + Math.round(2 * w) * part(t, RUNS, RUNS + 4) : fat) : whole ? b[2] - fat : b[3] - long_, y1 = hi >= lo && !whole ? b[2] + long_ : b[3] + fat;
                    float x0 = -wide + 2 * c - (c == 0 ? fat : 0), x1 = -wide + 2 * (c + step) + (c + step >= wide ? fat : 0);
                    // On its way down the milk gathers at its edge.
                    int q = side < 2 ? 1 : -1;
                    if (side % 2 == 0) milk(ps, vc, (b[4] + x0) * S, y0 * S, (q > 0 ? out : -out - fat) * S, (b[4] + x1) * S, y1 * S, (q > 0 ? out + fat : -out) * S, s.light, tone);
                    else milk(ps, vc, (b[4] + (q > 0 ? out : -out - fat)) * S, y0 * S, x0 * S, (b[4] + (q > 0 ? out + fat : -out)) * S, y1 * S, x1 * S, s.light, tone);
                }
            }
            ps.popPose();
        }
        Cut.off();
    }

    /** The face of a statue: only eyes, a nose and a mouth, in the shade. It is gone when the milk has run down to the eyes. */
    private static void features(PoseStack ps, VertexConsumer vc, Set s, float edge) {
        if (edge < 1.75F) return;
        PoseStack.Pose p = ps.last();
        float z = 5.1F * S;
        int at = MILK.cell, light = pale(s.light);
        for (int i = -1; i <= 1; i += 2) face(p, vc, at, light, INSIDE, 2, (i * 2 - 1) * S, 3 * S, z, (i * 2 + 1) * S, 4 * S, z);
        // A small proud smile.
        face(p, vc, at, light, INSIDE, 2, -1 * S, 0, z, S, S, z);
        for (int i = -1; i <= 1; i += 2) face(p, vc, at, light, INSIDE, 2, (i * 1.5F - 0.5F) * S, S, z, (i * 1.5F + 0.5F) * S, 2 * S, z);
        milk(ps, vc, -1 * S, 2 * S, 5 * S, S, 3 * S, 6 * S, s.light, 0);
    }

    /** What falls out of the bucket. */
    private void drip(PoseStack ps, VertexConsumer vc, Set s) {
        float k = part(s.t, PLIP - 5, PLIP);
        if (s.t > PLIP - 7 && k < 1) bit(ps, vc, 0, (s.room.roofed() ? 0.92F : 1.36F) * (1 - k * k) + U, 0.28F, U * Math.min(1, (s.t - PLIP + 7) / 2), 0, s.light);
    }

    /** How far the small drops may fly. */
    private static float flies(Room room) { return Math.min(1, (room.sides() - 0.2F) / 2.6F); }

    /** The small drops of the blow. age: since then. */
    private static void blow(PoseStack ps, VertexConsumer vc, Set s, float age) {
        float room = flies(s.room);
        if (age > 0 && age < 12) for (int i = 0; i < (s.few ? 10 : 24); i++) {
            float[] b = BITS[i];
            float life = 7 + 4 * b[2], k = age / life;
            if (k >= 1) continue;
            float far = (0.5F + (0.8F + 1.4F * b[1]) * k) * room;
            bit(ps, vc, Mth.sin(b[0]) * far, 0.1F + 4 * k * (1 - k) * (0.6F + 0.9F * b[3]), Mth.cos(b[0]) * far, U * (0.7F + 0.8F * b[4]), b[5] * 6 + k * 5, s.light);
        }
    }

    /** The small drops of the statue as it runs dry, and of the shake. */
    private void spray(PoseStack ps, VertexConsumer vc, Set s) {
        float t = s.t, room = flies(s.room);
        int n = s.few ? 10 : 24;
        // Runs down and drips: from the hands, the chin and the elbows of the statue.
        for (int i = 0; i < 12; i++) {
            float[] b = BITS[i];
            float at = RUNS + 1 + 1.5F * i, k = (t - at) / 5;
            if (k <= 0 || k >= 1) continue;
            float high = 0.75F + 0.5F * b[1];
            bit(ps, vc, (b[2] - 0.5F) * 0.9F, high * (1 - k * k), (b[3] - 0.3F) * 0.5F, U * (0.7F + 0.5F * b[4]), 0, s.light);
        }
        float dog = t - WET;
        if (dog > 0 && dog < 20) for (int i = 0; i < n; i++) {
            float[] b = BITS[i];
            float at = 1 + 7 * b[4], k = (dog - at) / (6 + 3 * b[2]);
            if (k <= 0 || k >= 1) continue;
            float far = (0.3F + (0.7F + 1.1F * b[1]) * k) * room;
            bit(ps, vc, Mth.sin(b[0]) * far, 0.5F + 1.2F * b[3] * (1 - k * k) + 0.5F * k * (1 - k) * 4 - 0.5F * k * k, Mth.cos(b[0]) * far, U * (0.6F + 0.6F * b[5]), b[5] * 6 + k * 6, s.light);
        }
    }

    // ---- the small crown --------------------------------------------------------------------------------

    /** The last drop makes a splash of its own, right on the head, and it stays there for a while. */
    private void wear(PoseStack ps, VertexConsumer vc, Set s) {
        float t = s.t, age = t - CROWNED, off = t - before - 22;
        if (age <= 0 || off > 7) return;
        ps.pushPose();
        s.doll.limb(ps, Skin.Limb.HEAD);
        ps.translate(0, 8.5F * S, 0);
        float up = Flow.pop(part(age, 0, 6)) + 0.25F * wobble(t, before, 1.2F, 0.35F) * (t > before ? 1 : 0), wide = 0.4F + 0.6F * Flow.pop(part(age, 0, 5)), melt = 1 - Flow.in(part(off, 0, 7));
        ps.scale(wide, up * melt, wide);
        float a = 5 * S, b = 4 * S, h = 2 * S;
        milk(ps, vc, -a, 0, b, a, h, a, s.light, 0);
        milk(ps, vc, -a, 0, -a, a, h, -b, s.light, 0);
        milk(ps, vc, -a, 0, -b, -b, h, b, s.light, 0);
        milk(ps, vc, b, 0, -b, a, h, b, s.light, 0);
        for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) {
            if (i == 0 && j == 0) continue;
            boolean corner = i != 0 && j != 0;
            float x = i * 4.5F * S, z = j * 4.5F * S, high = (corner ? 5 : 4) * S, o = S * 0.5F;
            milk(ps, vc, x - o, h, z - o, x + o, high, z + o, s.light, 0.3F);
            float y = high + S * during(age, 3, before + 22 - CROWNED, 3);
            o = corner ? S : o;
            milk(ps, vc, x - o, y, z - o, x + o, y + 2 * o, z + o, s.light, 0);
        }
        ps.popPose();
    }

    // ---- the cow ------------------------------------------------------------------------------------

    private static final int WALKS = 62;

    /** And when she nods. */
    private static final int NODS = 96;

    /** Between two walls there is no room for her at all. */
    private static boolean visits(Room room) { return room.left() > 1.1F; }

    /** Without much room it is only a calf. */
    private static boolean calf(Room room) { return room.left() < 3.2F || room.back() < 1.6F; }

    private static float cowX(Room room) { return calf(room) ? room.left() - 0.4F : 2.3F; }

    private static float cowZ(Room room) { return calf(room) ? -0.3F : -0.8F; }

    /** She comes to look at it: three steps, chews, and in the end she nods. */
    private void cow(PoseStack ps, VertexConsumer vc, Set s) {
        float t = s.t;
        boolean calf = calf(s.room);
        float end = before + after - 11, size = calf ? 0.5F : 1;
        if (t < WALKS || t >= end || !visits(s.room)) return;
        float step = Mth.clamp((t - WALKS) / 4, 0, 3), on = ((int) step + Flow.smooth(step - (int) step)) / 3;
        float x = calf ? cowX(s.room) : Mth.lerp(on, Math.min(4.8F, s.room.left() - 0.6F), cowX(s.room)), z = cowZ(s.room);
        float pop = calf ? Flow.pop(part(t, WALKS, WALKS + 6)) : 1, gone = 1 - Flow.in(part(t, end - 2, end)), walking = step < 3 && !calf ? 1 : 0;
        ps.pushPose();
        ps.translate(x, 0.07F * Math.abs(Mth.sin(step * Mth.PI)) * walking, z);
        ps.mulPose(Axis.YP.rotationDegrees(calf ? -58 : -90 + 32 * ease(t, WALKS + 9, WALKS + 15)));
        float bob = 0.05F * wobble(t, WALKS + 12, 1.2F, 0.3F);
        ps.scale(size * pop * gone, size * pop * gone * (1 - bob), size * pop * gone);
        legs(ps, vc, s, 26 * Mth.sin(step * Mth.PI) * walking);
        trunk(ps, vc, s, 0, 14 * Mth.sin(t * 0.4F));
        // The head follows the last drop down, and nods twice.
        float nod = 26 * (during(t, 95, 99.5F, 2.2F) + during(t, 99.5F, 104, 2.2F)) + 20 * during(t, before + 4, before + 10, 3), high = last(s.room, t), look = -28 * during(t, CROWNED - 8, CROWNED + 2, 3) * (high > 2.2F ? 1 : 0.4F);
        ps.pushPose();
        ps.translate(0, 20 * U, 8 * U);
        ps.mulPose(Axis.YP.rotationDegrees(calf ? 0 : -24 * ease(t, WALKS + 12, WALKS + 16)));
        ps.mulPose(Axis.XP.rotationDegrees(nod + look - 16 * wobble(t, WET + 6, 1.4F, 0.4F)));
        // Gets a drop of the shake on the nose, and shakes her head.
        ps.mulPose(Axis.ZP.rotationDegrees(20 * Mth.sin((t - WET - 7) * 2.2F) * during(t, WET + 7, WET + 13, 2)));
        if (calf) ps.scale(1.4F, 1.4F, 1.4F);
        head(ps, vc, s, t, 30 * Mth.sin(t * 1.1F) * Math.max(during(t, WALKS, WALKS + 18, 4), during(t, 95, before + 14, 4)), true);
        ps.popPose();
        ps.popPose();
    }

    private static final int WHITE = 0xF2F2EE, BLACK = 0x2B2A2E, PINK = 0xE8A7A0;

    /** swing: how far the first leg is forwards, in degrees; two go with it, two against it. */
    private static void legs(PoseStack ps, VertexConsumer vc, Set s, float swing) {
        for (int i = 0; i < 4; i++) {
            ps.pushPose();
            ps.translate((i % 2 == 0 ? 4 : -4) * U, 12 * U, (i < 2 ? 6 : -6) * U);
            ps.mulPose(Axis.XP.rotationDegrees(swing * (i == 0 || i == 3 ? 1 : -1)));
            block(ps, vc, Tex.PLAIN, -2 * U, -9 * U, -2 * U, 2 * U, 0, 2 * U, s.light, i == 1 ? BLACK : WHITE);
            block(ps, vc, Tex.PLAIN, -2 * U, -12 * U, -2 * U, 2 * U, -9 * U, 2 * U, s.light, 0x4A4038);
            ps.popPose();
        }
    }

    /** The body with its patches, the udder and the tail. fat: so many pixels rounder on every side. wag: of the tail, degrees. */
    private static void trunk(PoseStack ps, VertexConsumer vc, Set s, int fat, float wag) {
        block(ps, vc, Tex.PLAIN, (-6 - fat) * U, (12 - fat) * U, -9 * U, (6 + fat) * U, 22 * U, 9 * U, s.light, WHITE);
        block(ps, vc, Tex.PLAIN, (-6.2F - fat) * U, 15 * U, -2 * U, (6.2F + fat) * U, 22.2F * U, 5 * U, s.light, BLACK);
        block(ps, vc, Tex.PLAIN, (-6.3F - fat) * U, 13 * U, -9.2F * U, 1 * U, 20 * U, -5 * U, s.light, BLACK);
        block(ps, vc, Tex.PLAIN, -2 * U, (11 - fat) * U, -7 * U, 2 * U, (12 - fat) * U, -1 * U, s.light, PINK);
        ps.pushPose();
        ps.translate(0, 21 * U, -9 * U);
        ps.mulPose(Axis.ZP.rotationDegrees(wag));
        block(ps, vc, Tex.PLAIN, -0.5F * U, -8 * U, -U, 0.5F * U, 0, 0, s.light, WHITE);
        block(ps, vc, Tex.PLAIN, -U, -10 * U, -1.5F * U, U, -8 * U, 0.5F * U, s.light, BLACK);
        ps.popPose();
    }

    /** ring: how far the bell swings, degrees. flower: whether she has one in her mouth. */
    private static void head(PoseStack ps, VertexConsumer vc, Set s, float t, float ring, boolean flower) {
        block(ps, vc, Tex.PLAIN, -4 * U, -4 * U, 0, 4 * U, 4 * U, 6 * U, s.light, BLACK);
        block(ps, vc, Tex.PLAIN, -1.5F * U, -1 * U, 0.1F * U, 1.5F * U, 4.1F * U, 6.1F * U, s.light, WHITE);
        for (int i = -1; i <= 1 && !s.few; i += 2) {
            block(ps, vc, Tex.PLAIN, (i * 2.8F - 0.8F) * U, 0, 6 * U, (i * 2.8F + 0.8F) * U, 1.4F * U, 6.15F * U, s.light, 0xF6F6F6);
            block(ps, vc, Tex.PLAIN, (i * 2.5F - 0.5F) * U, 0, 6 * U, (i * 2.5F + 0.5F) * U, 1.4F * U, 6.25F * U, s.light, 0x101014);
            block(ps, vc, Tex.PLAIN, (i * 4.5F - 0.5F) * U, 3 * U, 2 * U, (i * 4.5F + 0.5F) * U, 6 * U, 3 * U, s.light, 0xC9C2B2);
            block(ps, vc, Tex.PLAIN, (i * 5 - 1) * U, 1 * U, 1.5F * U, (i * 5 + 1) * U, 2.6F * U, 2.5F * U, s.light, BLACK);
        }
        // Chews: the mouth goes round.
        float chew = Mth.sin(t * 0.8F), down = Mth.cos(t * 0.8F);
        ps.pushPose();
        ps.translate(0.7F * chew * U, -0.35F * Math.max(0, down) * U, 0);
        block(ps, vc, Tex.PLAIN, -3 * U, -4.2F * U, 4 * U, 3 * U, -1 * U, 8 * U, s.light, PINK);
        block(ps, vc, Tex.PLAIN, -2 * U, -2 * U, 7.9F * U, -1 * U, -1.2F * U, 8.1F * U, s.light, 0x6E3E3C);
        block(ps, vc, Tex.PLAIN, 1 * U, -2 * U, 7.9F * U, 2 * U, -1.2F * U, 8.1F * U, s.light, 0x6E3E3C);
        if (flower) {
            ps.translate(2.4F * U, -3.2F * U, 7.6F * U);
            ps.mulPose(Axis.ZP.rotationDegrees(-22 + 16 * chew));
            block(ps, vc, Tex.PLAIN, 0, -0.35F * U, 0, 5 * U, 0.35F * U, 0.7F * U, s.light, 0x6DA53A);
            block(ps, vc, Tex.PLAIN, 5 * U, -1 * U, -0.6F * U, 7 * U, U, 1.3F * U, s.light, 0xFFD62E);
        }
        ps.popPose();
        if (s.few) return;
        // The bell on its band.
        block(ps, vc, Tex.PLAIN, -4.3F * U, -4.3F * U, 0.4F * U, 4.3F * U, 4.3F * U, 1.6F * U, s.light, 0xC4202C);
        ps.pushPose();
        ps.translate(0, -4.3F * U, 1 * U);
        ps.mulPose(Axis.ZP.rotationDegrees(ring));
        block(ps, vc, Tex.PLAIN, -1.5F * U, -3 * U, -1.5F * U, 1.5F * U, 0, 1.5F * U, s.light, 0xF2B01E);
        block(ps, vc, Tex.PLAIN, -2 * U, -3.6F * U, -2 * U, 2 * U, -3 * U, 2 * U, s.light, 0xFFD25A);
        ps.popPose();
    }

    // ---- seen through -------------------------------------------------------------------------------

    @Override void soft(PoseStack ps, VertexConsumer vc, Set s) {
        if (big) splashes(ps, vc, s); else burp(ps, vc, s);
        poof(ps, vc, s, before + after - 11, -aside(s.room), 0.3F, -behind(s.room), 0.32F);
        if (!big || !visits(s.room)) return;
        poof(ps, vc, s, before + after - 14, cowX(s.room), calf(s.room) ? 0.4F : 0.8F, cowZ(s.room) + 0.3F, calf(s.room) ? 0.3F : 0.55F);
        if (calf(s.room)) poof(ps, vc, s, WALKS - 1, cowX(s.room), 0.4F, cowZ(s.room) + 0.3F, 0.3F);
        dust(ps, vc, s);
    }

    /** Every step of somebody one can't see raises a little dust. */
    private void dust(PoseStack ps, VertexConsumer vc, Set s) {
        if (s.t > stands() + 12) return;
        Doll d = new Doll();
        for (int i = 0; i < steps(); i++) {
            float age = s.t - i * STEP - 1;
            if (age < 0 || age > 8) continue;
            walk(i * STEP + 1, s.room, d.rest());
            scuff(ps, vc, s, i, age, d.x, d.z);
        }
    }

    private static void scuff(PoseStack ps, VertexConsumer vc, Set s, int step, float age, float x, float z) {
        for (int j = 0; j < 3; j++) {
            float[] b = BITS[step * 3 + j];
            sprite(ps, vc, Tex.PUFF, age / 8, x + Mth.sin(b[0]) * (0.12F + 0.03F * age), 0.08F + 0.02F * age * b[1], z + Mth.cos(b[0]) * (0.12F + 0.03F * age), 0.09F, s.light, 0xB0D8CBB0);
        }
    }

    private static final float[][] GLINTS = {{-0.42F, 1.98F, 0.2F}, {0.24F, 1.75F, 0.34F}, {-0.2F, 1.12F, 0.26F}, {0.46F, 0.92F, 0.24F}};

    /** White mist where the drop hits, and hearts from somebody who knows about milk. */
    private void splashes(PoseStack ps, VertexConsumer vc, Set s) {
        mist(ps, vc, s, s.t - HIT);
        // The statue is polished.
        for (int i = 0; i < 4 && !s.few; i++) {
            float k = (s.t - POSES - 2 - 1.5F * i) / 5;
            if (k > 0 && k < 1) sprite(ps, vc, Tex.SPARK, k, GLINTS[i][0], GLINTS[i][1], GLINTS[i][2], 0.2F, Parts.BRIGHT, 0xFFFFFFFF);
        }
        float love = s.t - NODS - 1;
        if (love > 0 && visits(s.room)) for (int i = 0; i < 4; i++) {
            float k = (love - 5 * i) / 13;
            if (k > 0 && k < 1) sprite(ps, vc, Tex.HEART, 0, cowX(s.room) - (calf(s.room) ? 0.1F : 0.45F) + 0.12F * Mth.sin(i * 2.4F + love * 0.3F), (calf(s.room) ? 0.95F : 1.65F) + 0.55F * k, cowZ(s.room) + 0.25F, 0.13F * Flow.pop(k * 4) * (1 - Flow.in((k - 0.6F) / 0.4F)), s.light, 0xFFFFFFFF);
        }
    }

    private static void mist(PoseStack ps, VertexConsumer vc, Set s, float age) {
        if (age > 0 && age < 9) for (int i = 0; i < (s.few ? 6 : 16); i++) {
            float[] b = BITS[i];
            float far = (0.6F + 0.16F * age) * (round(s.room) / 20F);
            sprite(ps, vc, Tex.PUFF, age / 9, Mth.sin(b[0]) * far, 0.12F + 0.05F * age * b[1], Mth.cos(b[0]) * far, 0.14F, s.light, 0xE0FFFFFF);
        }
    }

    /** Whatever stays behind goes the way things go in this game: in a small white cloud. */
    private static void poof(PoseStack ps, VertexConsumer vc, Set s, float at, float x, float y, float z, float half) {
        float age = s.t - at;
        if (age <= 0 || age >= 9) return;
        for (int i = 0; i < (s.few ? 6 : 14); i++) {
            float[] b = BITS[i + 20];
            float far = half * (0.3F + 0.9F * b[1] + 0.05F * age);
            sprite(ps, vc, Tex.PUFF, age / 9, x + Mth.sin(b[0]) * far, y + (b[2] - 0.5F) * half * 1.8F + 0.02F * age, z + Mth.cos(b[0]) * far * 0.6F, 0.24F, s.light, 0xF0FFFFFF);
        }
    }

    private static void sprite(PoseStack ps, VertexConsumer vc, Tex tex, float life, float x, float y, float z, float half, int light, int argb) {
        ps.pushPose();
        ps.translate(x, y, z);
        Parts.sprite(ps, vc, tex, life, half, light, argb);
        ps.popPose();
    }

    /** One bubble. It grows out of the mouth, wobbles upwards, and its end is the end of the scene. */
    private void burp(PoseStack ps, VertexConsumer vc, Set s) {
        float t = s.t, k = Flow.pop(part(t, BURPS, BURPS + 4));
        if (t < BURPS || t > before + 5) return;
        float up = part(t, BURPS + 2, before), y = 1.5F + 0.34F * up * up, z = 0.42F + 0.22F * Flow.out(part(t, BURPS, BURPS + 5)), x = 0.05F * Mth.sin(t * 0.9F) + 0.12F * up;
        ps.pushPose();
        ps.translate(x, y, z);
        if (t < before) {
            ps.scale(1, 1 - 0.12F * Mth.sin(t * 1.7F), 1);
            Parts.sprite(ps, vc, Tex.BUBBLE, 0, 0.19F * k, s.light, 0xFFFFFFFF);
        } else Parts.sprite(ps, vc, Tex.POP, (t - before) / 5, 0.24F, s.light, 0xFFFFFFFF);
        ps.popPose();
    }

    // ---- light ------------------------------------------------------------------------------------

    /** Only two flashes: of the blow, and of the small crown. */
    @Override void shine(PoseStack ps, VertexConsumer vc, Set s, float unit, float strength) {
        if (!big) return;
        float hit = s.t < HIT ? 0 : (float) Math.exp(-(s.t - HIT) * 0.45F), worn = s.t < CROWNED ? 0 : (float) Math.exp(-(s.t - CROWNED) * 0.35F);
        flash(ps, vc, s.t - HIT, hit, unit, strength);
        ps.pushPose();
        ps.translate(0, 2.05F, 0);
        Glow.add(ps, vc, unit * 0.9F, 0xE8F0FF, 0.8F * worn * strength);
        ps.popPose();
    }

    /** Of the blow. age: since then, hit: how bright it still is. */
    private static void flash(PoseStack ps, VertexConsumer vc, float age, float hit, float unit, float strength) {
        Glow.pool(ps, vc, 1 + 1.6F * Flow.out(age / 6), 0xDCE8FF, 0.7F * hit * strength);
        ps.pushPose();
        ps.translate(0, 0.5F, 0);
        Glow.add(ps, vc, unit * (1.6F + 1.2F * Flow.out(age / 5)), 0xE8F0FF, 0.8F * hit * strength);
        ps.popPose();
    }

    // ---- sound -------------------------------------------------------------------------------------

    @Override void sound(int t, Room room, Noise.At at) {
        if (t % STEP == 1 && t / STEP < steps()) at.play(SoundEvents.GRASS_STEP, 0.6F, 1.1F + 0.1F * (t / STEP % 2));
        if (big) crownSound(t, at); else milkSound(t, at);
    }

    private void milkSound(int t, Noise.At at) {
        if (t == 17) at.play(SoundEvents.CHAIN_HIT, 0.5F, 1.5F);
        for (int i = 0; i < 3; i++) {
            if (t == GULP + i * EACH) at.play(SoundEvents.GENERIC_DRINK, 1, 0.8F + 0.15F * i);
            if (t == GULP + 2 + i * EACH) at.play(SoundEvents.HONEY_BLOCK_SLIDE, 0.35F, 1.3F + 0.2F * i);
        }
        if (t == FULL) at.play(SoundEvents.SLIME_SQUISH, 0.6F, 1.2F);
        if (t == FULL + 2) at.play(SoundEvents.BUBBLE_COLUMN_BUBBLE_POP, 1, 1.2F);
        if (t == THROWS) at.play(SoundEvents.PLAYER_ATTACK_SWEEP, 0.4F, 1.4F);
        if (t == CLANG) at.play(SoundEvents.ANVIL_LAND, 0.25F, 1.8F);
        if (t == CLANG + 6) at.play(SoundEvents.CHAIN_FALL, 0.8F, 1.3F);
        if (t == WIPES + 1) at.play(SoundEvents.WOOL_STEP, 0.7F, 1.4F);
        if (t == BURPS) at.play(SoundEvents.PLAYER_BURP, 1, 0.85F);
        if (t == before) at.play(SoundEvents.BUBBLE_COLUMN_BUBBLE_POP, 1, 0.9F);
        if (t == before + 24) at.play(SoundEvents.ITEM_PICKUP, 0.4F, 1.8F);
    }

    private void crownSound(int t, Noise.At at) {
        if (t == SHAKES + 1 || t == SHAKES + 4 || t == SHAKES + 7) at.play(SoundEvents.CHAIN_HIT, 0.6F, 1.4F);
        if (t == PLIP) at.play(SoundEvents.POINTED_DRIPSTONE_DRIP_WATER, 1, 1.3F);
        if (t == 18) at.play(SoundEvents.HONEY_BLOCK_SLIDE, 0.7F, 0.6F);
        if (t == SNAPS) at.play(SoundEvents.SLIME_SQUISH, 0.7F, 0.6F);
        if (t == HIT) { at.play(SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 0.9F, 0.7F); at.play(SoundEvents.SLIME_BLOCK_FALL, 1, 0.5F); }
        if (t == HIT + 9) at.play(SoundEvents.AMETHYST_BLOCK_RESONATE, 0.8F, 1.4F);
        if (t == HIT + 12) at.play(SoundEvents.ANVIL_LAND, 0.2F, 1.7F);
        if (t >= 65 && t <= 71 && t % 2 == 1) at.play(SoundEvents.POINTED_DRIPSTONE_DRIP_WATER, 0.8F, 0.9F + 0.1F * (t - 65));
        if (t == POSES + 2) at.play(SoundEvents.GENERIC_SPLASH, 0.5F, 1.4F);
        if (t == WALKS + 4 || t == WALKS + 8 || t == WALKS + 12) at.play(SoundEvents.NOTE_BLOCK_COW_BELL, 0.5F, 1);
        if (t == RUNS + 2 || t == RUNS + 10) at.play(SoundEvents.HONEY_BLOCK_SLIDE, 0.5F, 1.2F);
        if (t == WET) at.play(SoundEvents.WOLF_SHAKE, 0.9F, 1.1F);
        if (t == CROWNED) { at.play(SoundEvents.POINTED_DRIPSTONE_DRIP_WATER, 1, 1.7F); at.play(SoundEvents.AMETHYST_BLOCK_CHIME, 1, 1.3F); }
        if (t == NODS) at.play(SoundEvents.COW_AMBIENT, 0.8F, 1);
        if (t == before) { at.play(SoundEvents.POINTED_DRIPSTONE_DRIP_WATER, 1, 0.7F); at.play(SoundEvents.NOTE_BLOCK_COW_BELL, 0.8F, 1.2F); }
        if (t == HIT + JET + 1) at.play(SoundEvents.GENERIC_SPLASH, 0.4F, 1.5F);
        if (t == WET + 7) at.play(SoundEvents.NOTE_BLOCK_COW_BELL, 0.4F, 1.3F);
        if (t == before + 24) at.play(SoundEvents.BUBBLE_COLUMN_BUBBLE_POP, 0.6F, 1.4F);
        if (t == before + after - 14) at.play(SoundEvents.CHICKEN_EGG, 0.4F, 1.2F);
    }

    // ---- the way out --------------------------------------------------------------------------------

    /** The other half of the joke: the same bucket, but this time every gulp takes a part of whoever drinks. What is left is a moustache of milk, and it walks away. */
    private final class Vanish extends Exit {
        /** Out from behind the back; a look at what is left, before the last gulp; the bucket is crushed twice, thrown away and lands; the burp, and off somebody goes. */
        private static final int PULLS = 3, LOOKS = 18, CRUSHED = 32, AGAIN = 34, TOSSED = 36, LANDS = 41, BELCH = 43, GOES = 44;
        private static final int[] GULPS = {10, 15, 26};

        Vanish() { super(SceneMilk.this, 40, 28); }

        @Override float lamp(float t, Room room, Vector3f at) { return super.lamp(t, room, at) * 1.2F; }

        @Override float far() { return SceneMilk.this.far(); }

        @Override float wide() { return SceneMilk.this.wide(); }

        /** The swallow of this moment, 1 when it begins. */
        private static float swallow(float t) {
            float g = 0;
            for (int at : GULPS) if (t >= at) g = wobble(t, at, 1.4F, 0.45F);
            return g * (1 - part(t, GULPS[2] + 3, GULPS[2] + 6));
        }

        /** How much of the milk is gone, 0 to 1. */
        private static float drunk(float t) { return (ease(t, GULPS[0], GULPS[0] + 3) + ease(t, GULPS[1], GULPS[1] + 3) + ease(t, GULPS[2], CRUSHED - 1)) / 3; }

        private static float looks(float t) { return during(t, LOOKS, GULPS[2] + 0.5F, 2); }

        @Override void figure(float t, Room room, Doll d) {
            float back = during(t, 0.5F, 7, 3), up = ease(t, 5, 9), look = looks(t), g = swallow(t), tip = ease(t, 7, 10) * (1 - look) * (1 - ease(t, 30, 34));
            d.gone = t >= GULPS[2] + 6;
            d.pivot = 0.7F;
            // The hand goes behind the back, with a little dip, and comes round with the bucket.
            d.yaw = 20 * back;
            d.st.rightSwing = 46 * back * (1 - up) - 112 * up;
            d.st.leftSwing = -112 * up;
            d.st.headYaw = -16 * back;
            d.pitch = -9 * tip;
            d.squash(0.07F * during(t, 1, 6, 2.5F) + 0.05F * g - 0.04F * tip);
            // Only the head is left: it looks for the rest, and then at whoever watches.
            float down = during(t, LOOKS + 1, LOOKS + 5, 1.8F), well = during(t, LOOKS + 4, GULPS[2] + 0.5F, 1.8F);
            d.st.headPitch = -26 * tip - 7 * g * tip + 27 * down - 5 * well;
            d.st.headTilt = 15 * well;
            // Without legs one hangs in the air, or so it looks.
            d.y += 0.04F * Mth.sin((t - GULPS[0]) * 0.8F) * during(t, GULPS[0] + 3, GULPS[2] + 6, 4);
            belch(t, d);
            d.motion = (c, p) -> {
                float at = switch (c.limb) {
                    case RIGHT_LEG, LEFT_LEG -> GULPS[0] + 1 + 2.4F * (1 - c.y / 12);
                    case BODY -> GULPS[1] + 0.5F + 1.8F * (1 - c.y / 12);
                    // From the shoulder on, so that the hands hold the bucket as long as they can.
                    case RIGHT_ARM, LEFT_ARM -> GULPS[1] + 1.5F + 1.8F * (c.y + 2) / 12;
                    default -> GULPS[2] + 1 + 2.4F * -c.y / 8;
                } + c.r1 * 0.9F;
                float k = (t - at) / 2.2F;
                if (k < -1) return;
                // Next to a gap the cubes have to be closed on all sides, and any turn does that.
                p.spin = 0.0001F;
                p.white = Flow.smooth((k + 0.5F) / 0.7F);
                if (k <= 0) return;
                p.spin += 0.9F * k * (c.r2 - 0.5F);
                p.size = k >= 1 ? 0 : (1 + 0.3F * Mth.sin(k * Mth.PI)) * (1 - Flow.in(k));
                p.dx = (c.limb.px + c.x) * 0.22F * k;
                p.dy = -3 * k * k * c.r3;
                p.dz = c.z * 0.3F * k;
            };
        }

        /** Swells, holds, and out it comes: also of somebody who can't be seen. */
        private void belch(float t, Doll d) {
            float swell = ease(t, BELCH - 3, BELCH) * (t < BELCH ? 1 : 0), burp = wobble(t, BELCH, 1.05F, 0.42F);
            d.st.headPitch += -16 * swell + 20 * burp;
            d.y += 0.04F * swell + 0.09F * Math.max(0, burp);
        }

        /** Where whoever is not there any more is. They leave to the side, step by step. */
        private void ghost(float t, Room room, Doll d) {
            if (t < before) { figure(t, room, d); return; }
            float n = Math.max(0, (t - GOES) / STEP), i = (int) n, each = Mth.clamp((room.left() - 0.5F) / 6, 0, 0.42F);
            d.pivot = 0.7F;
            d.yaw = 74 * ease(t, GOES - 1, GOES + 2);
            d.x = each * (i + Flow.smooth(n - i));
            d.z = 0.25F * d.x * Mth.clamp(room.front() - 1, 0, 1);
            d.y = 0.06F * Math.abs(Mth.sin(n * Mth.PI));
            belch(t, d);
        }

        @Override void camera(float t, Room room, Cam c) {
            float close = ease(t, 4, 14);
            c.y = 0.1F * close;
            c.near = 1 - 0.12F * close + 0.08F * ease(t, TOSSED - 2, LANDS);
            c.x = 0.15F * ease(t, GOES, GOES + 8);
            c.shake = t < BELCH ? 0 : 0.03F * (float) Math.exp(-(t - BELCH) * 0.4F);
        }

        @Override void ground(PoseStack ps, VertexConsumer vc, Set s) {
            float t = s.t, there = 1 - ease(t, GULPS[2] + 1, GULPS[2] + 5), stands = ease(t, GULPS[0] + 2, GULPS[0] + 5), fade = 1 - ease(t, before + 14, before + after - 2);
            if (there > 0) Ground.shadow(ps, vc, 0, 0, 0.3F * there, 0.3F * there, 0, s.light);
            Doll d = new Doll();
            ps.pushPose();
            ps.translate(0, Ground.OVER, 0);
            for (int i = -2; i < 5; i++) {
                if (i >= 0) ghost(GOES + STEP * (i + 1), s.room, d.rest());
                if (i < 0 ? stands > 0 : t >= GOES + STEP * i + 2) print(ps, vc, s, d, 0.002F * (i + 2), i % 2 == 0 ? 0.125F : -0.125F, (i < 0 ? stands : 1) * fade);
            }
            ps.popPose();
        }

        @Override void solid(PoseStack ps, VertexConsumer vc, Set s) {
            Doll d = new Doll();
            ghost(s.t, s.room, d);
            motes(ps, vc, s, d);
            vessel(ps, vc, s);
            swallowed(ps, vc, s);
            floats(ps, vc, s, d);
        }

        /** The effect comes with the first gulp: a burst round what has just gone, and then small pieces that go up round somebody one can't see. */
        private void motes(PoseStack ps, VertexConsumer vc, Set s, Doll d) {
            float t = s.t, jump = Math.max(0, wobble(t, BELCH, 0.7F, 0.25F)), fade = 1 - part(t, before + 15, before + 20);
            Parts.airy = true;
            for (int i = 0; i < (s.few ? 7 : 14); i++) {
                float[] b = BITS[i];
                float life = 14 + 8 * b[1], k = (b[2] + t / life) % 1, born = t - k * life, turn = b[0] + k * 5, r = 0.32F + 0.12F * b[3] + 0.3F * jump;
                if (born < GULPS[0] + 1) continue;
                mote(ps, vc, i, d.x + Mth.sin(turn) * r, 0.2F + 1.75F * k + 0.25F * jump * b[4], d.z + Mth.cos(turn) * r, U * (k < 0.15F || k > 0.85F ? 0.5F : 0.9F) * fade);
            }
            for (int g = 0; g < 3; g++) for (int i = 0; i < (s.few ? 5 : 10); i++) {
                float[] b = BITS[i + g * 10];
                float k = (t - GULPS[g] - 2 - 2 * b[4]) / (6 + 3 * b[1]), r = (g == 1 ? 0.35F : 0.22F) + 0.4F * Flow.out(k);
                if (k > 0 && k < 1) mote(ps, vc, i, Mth.sin(b[0]) * r, (g == 0 ? 0.1F + 0.6F * b[3] : g == 1 ? 0.75F + 0.6F * b[3] : 1.42F + 0.4F * b[3]) + 0.35F * k, Mth.cos(b[0]) * r, U * 0.9F * (1 - k * k));
            }
            Parts.airy = false;
        }

        private static void mote(PoseStack ps, VertexConsumer vc, int i, float x, float y, float z, float half) {
            if (half > 0.004F) Parts.box(ps, vc, x - half, y - half, z - half, x + half, y + half, z + half, Parts.BRIGHT, potion(i));
        }

        private void vessel(PoseStack ps, VertexConsumer vc, Set s) {
            float t = s.t, size = Flow.pop(part(t, PULLS, PULLS + 3)) * (1 - part(t, before + after - 10, before + after - 8));
            if (size <= 0.02F) return;
            int dent = t < CRUSHED ? 0 : t < AGAIN ? 1 : 2;
            ps.pushPose();
            if (t < TOSSED) {
                float lifted = ease(t, 5, 9), low = Math.max(looks(t), ease(t, CRUSHED - 4, CRUSHED - 1)), wind = ease(t, TOSSED - 2, TOSSED), turn = -(52 * ease(t, 7, 10) + 62 * drunk(t) + 6 * swallow(t));
                Vector3f one = hand(s.doll, false), two = new Vector3f();
                one.add(0, -0.62F, 0);
                sip(s.doll, turn, two);
                // Down before the chest: so one sees who is drinking there, and later that nobody is.
                two.lerp(new Vector3f(0, t < GULPS[2] ? 0.4F : 0.62F, 0.46F), low);
                turn = Mth.lerp(low, turn, -16);
                two.add(-0.25F * wind, 0.1F * wind, 0.1F * wind);
                one.lerp(two, lifted);
                ps.translate(one.x, one.y, one.z);
                ps.mulPose(Axis.XP.rotationDegrees(turn + 30 * wind));
                // Two hands that are not there press it flat.
                float press = wobble(t, CRUSHED, 1.8F, 0.6F) + wobble(t, AGAIN, 1.8F, 0.6F), held = 0.16F * (part(t, CRUSHED - 2, CRUSHED) * (t < CRUSHED ? 1 : 0) + part(t, AGAIN - 1, AGAIN) * (t >= CRUSHED && t < AGAIN ? 1 : 0)), squeeze = 0.2F * swallow(t) + 0.2F * press + held;
                ps.scale((1 + squeeze * 0.6F) * size, (1 - squeeze) * size, (1 + squeeze * 0.6F) * size);
            } else {
                thrown(ps, s.room, t - TOSSED);
                ps.scale(size, size, size);
            }
            dented(ps, vc, s.light, 1 - drunk(t), dent);
            ps.popPose();
        }

        /** Over a shoulder that is not there: a bow, a clang, two jumps, and it rocks. */
        private void thrown(PoseStack ps, Room room, float age) {
            float first = LANDS - TOSSED, k = Math.min(1, age / first), on = Flow.out((age - first) / 10);
            float x = Mth.lerp(k, -0.25F, -aside(room) + 0.12F) - 0.12F * on, z = Mth.lerp(k, 0.56F, -behind(room));
            float rock = age > first ? 24 * wobble(age, first, 1.1F, 0.22F) : 0;
            float y = 0.72F * (1 - k) + 4 * k * (1 - k) * 1.3F + hop(age, first, first + 6, 0.36F) + hop(age, first + 6, first + 10, 0.1F);
            ps.translate(x, y + 2 * U + 5 * U * Mth.sin(Math.abs(rock) * Mth.DEG_TO_RAD), z);
            ps.mulPose(Axis.YP.rotationDegrees(38 * k));
            ps.mulPose(Axis.XP.rotationDegrees(14 * (1 - k) - 360 * k));
            // It has a flat bottom now: it lands on it and dances like a lid.
            ps.mulPose(Axis.ZP.rotationDegrees(rock));
            ps.translate(0, -2 * U, 0);
        }

        /** The bucket as it is, or pressed together once or twice: wider and lower each time, and crooked. */
        private static void dented(PoseStack ps, VertexConsumer vc, int light, float full, int dent) {
            if (dent == 0) { pail(ps, vc, light, full); return; }
            boolean flat = dent == 2;
            float a = (flat ? 2 : 3) * U, b = (flat ? 4 : 6) * U;
            float under = (flat ? 6 : 4) * U;
            block(ps, vc, METAL, -under, 0, -under, under, U, under, light, DARK, STEEL, DARK);
            frame(ps, vc, flat ? 6 : 4, U, a, light, STEEL, IRON, STEEL);
            ps.pushPose();
            ps.translate((flat ? -1 : 1) * U, 0, flat ? U : 0);
            frame(ps, vc, 5, a, b, light, 0xF4F4F4, IRON, STEEL);
            // The handle has fallen over.
            block(ps, vc, METAL, -6 * U, b, 2 * U, 6 * U, b + U, 3 * U, light, STEEL, DARK, 0x5E6066);
            for (int i = -1; i <= 1; i += 2) block(ps, vc, METAL, i * 5.5F * U - U / 2, b, -2 * U, i * 5.5F * U + U / 2, b + U, 2 * U, light, DARK, DARK, 0x5E6066);
            ps.popPose();
        }

        /** The last gulp goes down where a neck used to be, and what is still in the bucket jumps out of it when it is crushed. */
        private void swallowed(PoseStack ps, VertexConsumer vc, Set s) {
            float t = s.t;
            for (int i = 0; i < 4; i++) {
                float k = (t - GULPS[2] - 1.6F * i) / 5;
                if (k > 0 && k < 1) bit(ps, vc, 0, 1.46F - 0.75F * k * k, 0.03F, U * 1.7F * (1 - k * k * k), 0, s.light);
            }
            for (int i = 0; i < 8; i++) {
                float[] b = BITS[i];
                float k = (t - (i < 5 ? CRUSHED : AGAIN)) / 6;
                if (k > 0 && k < 1) bit(ps, vc, Mth.sin(b[0]) * 0.45F * k, 1.1F + 4 * k * (1 - k) * (0.25F + 0.25F * b[1]) - 1.1F * k * k, 0.5F + Mth.cos(b[0]) * 0.35F * k, U * 0.7F, k * 5, s.light);
            }
        }

        /** The moustache: grown under the bucket, and the last one can see of whoever wears it. */
        private void floats(PoseStack ps, VertexConsumer vc, Set s, Doll d) {
            float t = s.t, off = t - before - 17;
            if (t < GULPS[1] || off > 7) return;
            ps.pushPose();
            d.limb(ps, Skin.Limb.HEAD);
            float jump = wobble(t, BELCH, 1.3F, 0.35F);
            ps.translate(0, 2.5F * S + 0.05F * jump, 4.5F * S);
            if (off > 0) { ps.translate(0, 0.09F * off - 0.045F * off * off, 0); ps.mulPose(Axis.XP.rotationDegrees(off * 30)); }
            ps.mulPose(Axis.ZP.rotationDegrees(14 * jump));
            lips(ps, vc, s, 1);
            // With nobody behind it there has to be more of it.
            if (t > GULPS[2] + 3) {
                lip(ps, vc, s, 0, 0.5F, 2, 1.5F);
                lip(ps, vc, s, 3, 0.5F, 4, 1.5F);
            }
            ps.popPose();
        }

        @Override void soft(PoseStack ps, VertexConsumer vc, Set s) {
            float t = s.t, age = t - BELCH;
            // Out of nowhere: a small cloud, and the bubble of the entrance.
            if (age > 0) {
                for (int i = 0; i < 5; i++) {
                    float[] b = BITS[i + 8];
                    float k = age / (7 + 3 * b[1]);
                    if (k < 1) sprite(ps, vc, Tex.PUFF, k, -0.12F - (0.15F + 0.4F * b[2]) * Flow.out(k), 1.52F + (0.1F + 0.45F * b[3]) * Flow.out(k), 0.34F + 0.2F * b[4] * k, 0.07F + 0.06F * k, s.light, 0xF0E8E4FF);
                }
                float pops = 9, up = part(age, 1, pops);
                ps.pushPose();
                ps.translate(0.05F * Mth.sin(t * 0.9F) - 0.2F * up, 1.5F + 0.55F * up * up, 0.4F + 0.2F * Flow.out(age / 5));
                if (age < pops) sprite(ps, vc, Tex.BUBBLE, 0, 0, 0, 0, 0.17F * Flow.pop(part(age, 0, 4)), s.light, 0xFFFFFFFF);
                else if (age < pops + 5) sprite(ps, vc, Tex.POP, (age - pops) / 5, 0, 0, 0, 0.22F, s.light, 0xFFFFFFFF);
                ps.popPose();
            }
            Doll d = new Doll();
            for (int i = 0; i < 5; i++) {
                float since = t - GOES - STEP * i - 2;
                if (since < 0 || since > 8) continue;
                ghost(GOES + STEP * (i + 1), s.room, d.rest());
                scuff(ps, vc, s, i, since, d.x, d.z);
            }
            poof(ps, vc, s, before + after - 11, -aside(s.room), 0.2F, -behind(s.room), 0.3F);
        }

        @Override void sound(int t, Room room, Noise.At at) {
            if (t == PULLS) at.play(SoundEvents.ARMOR_EQUIP_LEATHER, 0.7F, 1.2F);
            if (t == 6) at.play(SoundEvents.CHAIN_HIT, 0.5F, 1.5F);
            for (int i = 0; i < 3; i++) {
                if (t == GULPS[i]) at.play(SoundEvents.GENERIC_DRINK, 1, 0.8F + 0.15F * i);
                if (t == GULPS[i] + 2) at.play(SoundEvents.ILLUSIONER_MIRROR_MOVE, 0.35F, 1.3F + 0.2F * i);
            }
            if (t == LOOKS + 5) at.play(SoundEvents.VILLAGER_NO, 0.35F, 1.4F);
            if (t == CRUSHED) at.play(SoundEvents.ANVIL_LAND, 0.2F, 1.9F);
            if (t == AGAIN) at.play(SoundEvents.CHAIN_BREAK, 0.8F, 0.8F);
            if (t == TOSSED) at.play(SoundEvents.PLAYER_ATTACK_SWEEP, 0.4F, 1.4F);
            if (t == BELCH) at.play(SoundEvents.PLAYER_BURP, 1, 0.8F);
            if (t == BELCH + 9) at.play(SoundEvents.BUBBLE_COLUMN_BUBBLE_POP, 0.8F, 1.1F);
            if (t == LANDS) at.play(SoundEvents.ANVIL_LAND, 0.22F, 1.7F);
            if (t == LANDS + 6) at.play(SoundEvents.CHAIN_FALL, 0.7F, 1.3F);
            if (t >= GOES + 2 && (t - GOES - 2) % STEP == 0 && t < GOES + 5 * STEP) at.play(SoundEvents.GRASS_STEP, 0.7F, 1.1F + 0.1F * (t % 2));
            if (t == before + 17) at.play(SoundEvents.ITEM_PICKUP, 0.4F, 1.8F);
        }
    }

    /** The huge drop once more, but now somebody stands under it: a crown, a statue that says goodbye, and both melt into the puddle. The milk goes back to where it came from: into the cow. */
    private final class Melt extends Exit {
        /** A first drop on the head; the large one lets go and hits; the statue greets, melts and has sunk; one hand comes up again and waves. STOOD: so long the crown stands. */
        private static final int DRIPS = 4, LETS = 13, HITS = 20, GREETS = 22, STOOD = 32, MELTS = 32, SUNK = 44;
        /** The cow comes, puts her head down, takes three gulps, and looks up. */
        private static final int COMES = 30, BENDS = 41, UP = 55;
        private static final int[] SLURPS = {45, 49, 53};
        private static final float[] CIRCLES = {HIT + 2, HIT + 8, 55};

        Melt() { super(SceneMilk.this, 52, 28); }

        @Override float lamp(float t, Room room, Vector3f at) { return super.lamp(t, room, at) * 1.2F; }

        @Override float far() { return SceneMilk.this.far(); }

        @Override float wide() { return SceneMilk.this.wide(); }

        /** Drop, crown and puddle are those of the entrance, only faster: the moment there for a moment here. */
        private static float then(float t) {
            if (t < LETS) return SNAPS - (LETS - t) * 1.4F;
            if (t < HITS) return SNAPS + (t - LETS) * (HIT - SNAPS) / (HITS - LETS);
            if (t < STOOD - 4) return HIT + t - HITS;
            return t < STOOD ? HIT + 8 + (t - STOOD + 4) * (STILL - 8) / 4F : HIT + STILL + t - STOOD;
        }

        /** Half of the drop, in pixels. Under a low roof there is not much room between it and the head. */
        private static int size(Room room) { return room.roofed() ? Mth.clamp(Math.round((room.up() - 1.95F) * 8), 3, 7) : 9; }

        private static float dropped(Room room, float t) {
            float r = size(room) * U, a = then(t), hangs = Math.max(1.95F + r, from(room) - (0.28F + r) * Flow.out(part(a, 13, 23)) - 0.35F * ease(a, 14, SNAPS)), k = part(a, FALLS, HIT);
            return Mth.lerp(k * k, hangs, r);
        }

        @Override void figure(float t, Room room, Doll d) {
            d.pivot = 0.7F;
            if (t < HITS) {
                // Something wet on the head. What is that up there? Oh.
                float wet = wobble(t, DRIPS, 1.5F, 0.6F), up = ease(t, DRIPS + 2, DRIPS + 6), oh = ease(t, LETS, LETS + 3);
                float low = dropped(room, t) - size(room) * U * 1.1F, under = Mth.clamp(1 - low / 1.9F, 0, 0.55F);
                d.squash(Math.max(0.09F * wet * (1 - up) + 0.1F * oh, under));
                d.st.headPitch = 10 * wet * (1 - up) - 36 * up * (1 - part(t, HITS - 3, HITS));
                d.pitch = -7 * up * (1 - oh);
                // The hand over the eyes, and then both up, as if that would help.
                d.st.rightSwing = Mth.lerp(oh, -146 * up, -165);
                d.st.lift = 30 * up * (1 - oh) + 12 * oh;
                d.st.leftSwing = -165 * oh;
                d.st.leftOut = 12 * oh;
                float edge = dropped(room, t);
                if (under <= 0) return;
                float[][] high = heights(d);
                d.motion = (c, p) -> { float[] h = high[c.limb.ordinal()]; p.white = Flow.smooth((h[0] + h[1] * c.x + h[2] * c.y + h[3] * c.z - edge + 0.3F) / 0.2F); };
                return;
            }
            d.gone = t >= SUNK;
            d.white = 1;
            // Pressed flat, up again, too far, and there it stands like the statue of the entrance.
            float pose = Flow.pop(part(t, GREETS, GREETS + 6)), m = part(t, MELTS, SUNK), wave = Mth.sin((t - MELTS) * 1.15F) * during(t, MELTS - 2, SUNK + 2, 4);
            d.squash(0.55F * (1 - Flow.pop(part(t, HITS + 0.5F, GREETS + 5))));
            d.st.rightSwing = -165 * (1 - part(t, HITS, GREETS + 1));
            d.st.leftSwing = -165 * (1 - part(t, HITS, GREETS + 1)) + 16 * pose;
            d.st.lift = 12 + 128 * pose + 17 * wave;
            d.st.leftOut = 12 + 42 * pose - 24 * m;
            d.st.headPitch = -14 * pose + 16 * m;
            d.st.headYaw = 16 * pose;
            d.st.headTilt = -16 * m;
            d.st.rightApart = d.st.leftApart = 9 * pose;
            d.pitch = -6 * pose * (1 - m);
            // Like ice cream in the sun: down into itself, and wider and wider.
            d.roll = -9 * m;
            d.y = -2.25F * (0.2F * m + 0.8F * m * m);
            d.sx *= 1 + 0.45F * m;
            d.sz *= 1 + 0.45F * m;
        }

        @Override void cut(PoseStack ps, Set s) { if (s.doll.y < -0.001F) Cut.keep(ps, 0, 1, 0, 0); }

        @Override void camera(float t, Room room, Cam c) {
            float up = during(t, 3, HITS + 2, 7), above = during(t, HITS, MELTS + 6, 7), cow = ease(t, BENDS, BENDS + 8);
            c.y = (room.roofed() ? 0.15F : 0.55F) * up + (room.roofed() ? 0.4F : 0.7F) * above - 0.3F * cow;
            c.x = (calf(room) ? 0.1F : 0.75F) * cow;
            c.near = 1 + 0.16F * ease(t, 3, 12) - 0.1F * ease(t, HITS + 2, MELTS) - 0.18F * cow;
            c.shake = t < HITS ? 0 : 0.12F * (float) Math.exp(-(t - HITS) * 0.3F);
        }

        // ---- the milk

        /** How much of the puddle is still there: three gulps. */
        private static float left(float t) {
            float l = 1;
            for (int i = 0; i < 3; i++) l -= (i == 2 ? 0.3F : 0.35F) * Flow.smooth(part(t, SLURPS[i], SLURPS[i] + 3));
            return Math.max(0, l);
        }

        @Override void ground(PoseStack ps, VertexConsumer vc, Set s) {
            float t = s.t, a = then(t);
            if (t < HITS) {
                Ground.shadow(ps, vc, 0, 0, 0.3F, 0.3F, 0, s.light);
                // It gets dark before one knows why.
                float r = size(s.room) * U * 1.7F * part(t, 2, LETS);
                Ground.shadow(ps, vc, 0, 0, r, r, 0.4F * dropped(s.room, t), s.light);
                return;
            }
            float left = left(t);
            if (left <= 0.01F) return;
            float[] at = muzzle(s.room);
            ps.pushPose();
            ps.translate(at[0] * (1 - left), 0, at[1] * (1 - left));
            puddle(ps, vc, s, a, reach(Math.min(a, 90), s.room) * left, CIRCLES);
            ps.popPose();
        }

        @Override void solid(PoseStack ps, VertexConsumer vc, Set s) {
            float t = s.t, a = then(t), tear = part(t, 0, DRIPS);
            if (t < DRIPS) bit(ps, vc, 0, Mth.lerp(tear * tear, Math.min(s.room.up(), 3.4F), 1.92F), 0, U, 0, s.light);
            else splat(ps, vc, s, t - DRIPS, 0, 1.92F, 0, 5, 0.3F);
            SceneMilk.drop(ps, vc, s, a, size(s.room), dropped(s.room, t));
            if (t >= HITS) {
                if (t < SLURPS[0]) pool(ps, vc, s, a);
                // It falls in twice as fast as it does in the entrance.
                crown(ps, vc, s, a - HIT + Math.max(0, t - STOOD));
                blow(ps, vc, s, t - HITS);
                // The statue itself: under the milk there is still somebody, but only until it melts.
                if (t < SUNK) coat(ps, vc, s, RISES);
                mound(ps, vc, s);
                bye(ps, vc, s);
            }
            cow(ps, vc, s);
        }

        /** Something small falls on something: a few drops jump. */
        private static void splat(PoseStack ps, VertexConsumer vc, Set s, float age, float x, float y, float z, int n, float far) {
            for (int i = 0; i < n; i++) {
                float[] b = BITS[i];
                float k = age / (5 + 3 * b[1]), d = far * k * (0.6F + 0.6F * b[2]);
                if (k > 0 && k < 1) bit(ps, vc, x + Mth.sin(b[0]) * d, y + 4 * k * (1 - k) * 0.22F * (0.6F + b[3]) - 0.2F * k * k, z + Mth.cos(b[0]) * d, U * 0.6F, 0, s.light);
            }
        }

        /** What has run off already lies round the feet, in steps, and gets wider and flatter. */
        private void mound(PoseStack ps, VertexConsumer vc, Set s) {
            float t = s.t, m = part(t, MELTS, SUNK);
            int high = Math.round(10 * ease(t, MELTS - 1, MELTS + 6) * (1 - ease(t, SUNK - 5, SUNK + 2))), wide = Math.round(Math.min(tiles(s.room) * 4, 7 + 11 * m));
            for (int i = 0; i < high; i += 2) {
                float k = i / 10F;
                storey(ps, vc, Math.round(wide * (1 - 0.62F * Mth.sqrt(k))), i * U, Math.min(high, i + 2) * U, s.light, 0.75F * (1 - k));
            }
            // Runs down the statue and drips from its arm and chin.
            for (int i = 0; i < 10; i++) {
                float[] b = BITS[i];
                float k = (t - MELTS + 2 - 1.1F * i) / 4.5F, top = Math.max(0.2F, 1.5F + s.doll.y * 0.9F);
                if (k > 0 && k < 1) bit(ps, vc, (b[2] - 0.5F) * 1.1F, top * (1 - k * k) + U, 0.15F + 0.3F * b[3], U * (0.9F + 0.5F * b[4]), 0, s.light);
            }
        }

        /** Where the statue has gone down one hand comes up again and waves, until the cow has drunk the ground away under it. */
        private void bye(PoseStack ps, VertexConsumer vc, Set s) {
            float t = s.t, up = Flow.pop(part(t, SUNK - 1, SUNK + 3)) * (1 - Flow.in(part(t, SLURPS[1], before)));
            if (t < SUNK - 1 || up <= 0.01F) return;
            // It is drawn along with the puddle, and leans back against it.
            float size = calf(s.room) ? 0.7F : 1, a = (calf(s.room) ? 2 : 2.5F) * U, left = left(t);
            float[] to = muzzle(s.room);
            ps.pushPose();
            ps.translate(Mth.lerp(left, to[0], calf(s.room) ? -0.35F : -0.25F), 0, Mth.lerp(left, to[1], 0.1F));
            storey(ps, vc, Math.round(5 * size), 0, U, s.light, 0.7F);
            storey(ps, vc, Math.round(4 * size), U, 2 * U, s.light, 0.3F);
            Cut.keep(ps, 0, 1, 0, 0);
            ps.mulPose(Axis.ZP.rotationDegrees(20 * Mth.sin((t - SUNK) * 1.7F) + 22 * during(t, SLURPS[0], SLURPS[0] + 3.5F, 1.5F) + 30 * part(t, SLURPS[1], SLURPS[1] + 2)));
            milk(ps, vc, -a, -4 * U, -a, a, 13 * U * up * size, a, s.light, 0.5F);
            Cut.off();
            ps.popPose();
        }

        // ---- the cow

        /** Where she stands in the end, how far she is turned there, and how large she is. Without any room at the side the place in the middle is free by now. */
        private static float[] place(Room room) {
            if (!calf(room)) return new float[] {2.15F, -0.75F, -58, 1};
            return visits(room) ? new float[] {room.left() - 0.4F, -0.3F, -58, 0.5F} : new float[] {0.1F, -Mth.clamp(room.back() - 0.45F, 0, 0.3F), -14, 0.5F};
        }

        /** Where her way begins, on the left. */
        private static float comes(Room room) { return Math.min(4.9F, room.left() - 0.6F); }

        /** Where her mouth is when she drinks. */
        private static float[] muzzle(Room room) {
            float[] p = place(room);
            float a = p[2] * Mth.DEG_TO_RAD, far = 1.02F * p[3];
            return new float[] {p[0] + Mth.sin(a) * far, p[1] + Mth.cos(a) * far};
        }

        private void cow(PoseStack ps, VertexConsumer vc, Set s) {
            float t = s.t, end = before + after - 9;
            boolean calf = calf(s.room);
            float from = calf ? BENDS - 3 : COMES;
            if (t < from || t >= end) return;
            float[] p = place(s.room);
            float step = calf ? 3 : Mth.clamp((t - COMES) / 3.5F, 0, 3), on = ((int) step + Flow.smooth(step - (int) step)) / 3, walking = step < 3 ? 1 : 0;
            float size = p[3] * Flow.pop(part(t, from, from + 5)) * (1 - Flow.in(part(t, end - 2, end))), yaw = Mth.lerp(ease(on, 0.6F, 1), calf ? p[2] : -90, p[2]);
            int fat = 0;
            float bulge = 0;
            for (int at : SLURPS) if (t >= at + 1.5F) { fat++; bulge = wobble(t, at + 1.5F, 1.2F, 0.35F); }
            float down = ease(t, BENDS, BENDS + 3.5F) * (1 - ease(t, UP, UP + 3)), sips = 0;
            for (int at : SLURPS) sips += during(t, at - 0.5F, at + 3, 1.5F);
            ps.pushPose();
            ps.translate(Mth.lerp(on, comes(s.room), p[0]), 0.07F * Math.abs(Mth.sin(step * Mth.PI)) * walking, p[1]);
            ps.mulPose(Axis.YP.rotationDegrees(yaw));
            ps.scale(size * (1 + 0.07F * bulge), size * (1 - 0.05F * bulge), size);
            legs(ps, vc, s, 26 * Mth.sin(step * Mth.PI) * walking);
            trunk(ps, vc, s, fat, 14 * Mth.sin(t * 0.4F) + 30 * during(t, UP, before + 12, 3) * Mth.sin(t * 1.3F));
            // The neck goes down to the ground, and the head hangs on its end.
            float bow = 62 * down * Mth.DEG_TO_RAD, neck = 9 * down;
            if (down > 0.05F) {
                ps.pushPose();
                ps.translate(0, 19 * U, 7 * U);
                ps.mulPose(Axis.XP.rotation(bow));
                block(ps, vc, Tex.PLAIN, -2.5F * U, -2.5F * U, 0, 2.5F * U, 2.5F * U, (neck + 3) * U, s.light, BLACK);
                ps.popPose();
            }
            ps.translate(0, (20 - down - neck * Mth.sin(bow)) * U, (8 - down + neck * Mth.cos(bow)) * U);
            // Afterwards she looks at whoever looks at her.
            float look = ease(t, UP + 1, UP + 3.5F) * (1 - ease(t, before + 14, before + 17)), aim = (float) Math.toDegrees(s.flat ? Mth.atan2(s.eye.x, s.eye.z) : Mth.atan2(s.eye.x - p[0], s.eye.z - p[1]));
            ps.mulPose(Axis.YP.rotationDegrees(Mth.clamp(Mth.wrapDegrees(aim - yaw), -75, 75) * look));
            ps.mulPose(Axis.XP.rotationDegrees(34 * down + 12 * sips * down + 14 * wobble(t, UP + 3, 1.3F, 0.4F)));
            ps.mulPose(Axis.ZP.rotationDegrees(12 * look * Mth.sin((t - UP) * 0.7F)));
            if (calf) ps.scale(1.4F, 1.4F, 1.4F);
            head(ps, vc, s, t, 34 * Mth.sin(t * 1.2F) * Math.max(during(t, COMES, COMES + 14, 4), during(t, UP + 1, before + 18, 3)), false);
            if (t > SLURPS[0] + 1) whiskers(ps, vc, s);
            ps.popPose();
        }

        /** She has one too now. */
        private static void whiskers(PoseStack ps, VertexConsumer vc, Set s) {
            milk(ps, vc, -3 * U, -3 * U, 7 * U, 3 * U, -2 * U, 9 * U, s.light, 0);
            for (int i = -1; i <= 1; i += 2) {
                milk(ps, vc, (i * 3 - 1) * U, -4 * U, 7 * U, (i * 3 + 1) * U, -2.5F * U, 9 * U, s.light, 0);
                milk(ps, vc, (i * 4.5F - 0.5F) * U, -3 * U, 7 * U, (i * 4.5F + 0.5F) * U, -U, 9 * U, s.light, 0);
            }
        }

        @Override void soft(PoseStack ps, VertexConsumer vc, Set s) {
            float t = s.t;
            mist(ps, vc, s, t - HITS);
            for (int i = 0; i < 4 && !s.few; i++) {
                float k = (t - GREETS - 4 - 1.2F * i) / 5;
                if (k > 0 && k < 1) sprite(ps, vc, Tex.SPARK, k, GLINTS[i][0], GLINTS[i][1], GLINTS[i][2], 0.2F, Parts.BRIGHT, 0xFFFFFFFF);
            }
            float[] p = place(s.room);
            float high = p[3] < 1 ? 0.4F : 0.8F;
            // She has to come from somewhere: out of a small cloud.
            boolean calf = calf(s.room);
            poof(ps, vc, s, calf ? BENDS - 4 : COMES - 1, calf ? p[0] : comes(s.room), high, p[1] + 0.2F, calf ? 0.3F : 0.5F);
            poof(ps, vc, s, before + after - 12, p[0], high, p[1] + 0.3F, p[3] < 1 ? 0.3F : 0.55F);
        }

        @Override void shine(PoseStack ps, VertexConsumer vc, Set s, float unit, float strength) {
            float age = s.t - HITS;
            if (age >= 0 && age < 20) flash(ps, vc, age, (float) Math.exp(-age * 0.45F), unit, strength);
        }

        @Override void sound(int t, Room room, Noise.At at) {
            if (t == DRIPS) at.play(SoundEvents.POINTED_DRIPSTONE_DRIP_WATER, 1, 1.3F);
            if (t == DRIPS + 3) at.play(SoundEvents.HONEY_BLOCK_SLIDE, 0.7F, 0.6F);
            if (t == LETS) at.play(SoundEvents.SLIME_SQUISH, 0.7F, 0.6F);
            if (t == HITS) { at.play(SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 0.9F, 0.7F); at.play(SoundEvents.SLIME_BLOCK_FALL, 1, 0.5F); }
            if (t == GREETS + 3) at.play(SoundEvents.AMETHYST_BLOCK_RESONATE, 0.8F, 1.4F);
            if (t == MELTS || t == MELTS + 6) at.play(SoundEvents.HONEY_BLOCK_SLIDE, 0.7F, 0.9F);
            if (!calf(room) && (t == COMES + 3 || t == COMES + 7 || t == COMES + 10)) at.play(SoundEvents.NOTE_BLOCK_COW_BELL, 0.4F, 1);
            if (t == SUNK) at.play(SoundEvents.BUBBLE_COLUMN_BUBBLE_POP, 1, 0.7F);
            for (int i = 0; i < 3; i++) if (t == SLURPS[i]) at.play(SoundEvents.GENERIC_DRINK, 1, 0.75F - 0.08F * i);
            if (t == before) at.play(SoundEvents.BUBBLE_COLUMN_BUBBLE_POP, 1, 1.2F);
            if (t == UP + 2) { at.play(SoundEvents.NOTE_BLOCK_COW_BELL, 0.9F, 1.2F); at.play(SoundEvents.COW_AMBIENT, 0.8F, 1.1F); }
            if (t == UP + 5) at.play(SoundEvents.NOTE_BLOCK_COW_BELL, 0.8F, 1);
            if (t == before + after - 12) at.play(SoundEvents.CHICKEN_EGG, 0.4F, 1.2F);
        }
    }

    // ---- the picture in the shop --------------------------------------------------------------------

    @Override void icon(PoseStack ps, VertexConsumer vc, float t) {
        ps.pushPose();
        ps.mulPose(Axis.XP.rotationDegrees(24));
        ps.mulPose(Axis.YP.rotationDegrees(-30 + 6 * Mth.sin(Math.max(0, t) * 0.1F)));
        if (big) {
            // The crown as it stands still: eight prongs, a drop over each.
            ps.scale(0.5F, 0.5F, 0.5F);
            ps.translate(0, -0.55F, 0);
            for (float[] w : SMALL) { float mx = (w[0] + w[2]) / 2, mz = (w[1] + w[3]) / 2, l = Mth.sqrt(mx * mx + mz * mz); rim(ps, vc, w[0] * U, 0, w[1] * U, w[2] * U, 5 * U, w[3] * U, mx / l, mz / l, Parts.BRIGHT, 0.5F); }
            for (int i = 0; i < 8; i++) {
                float a = i * Mth.TWO_PI / 8, dx = Mth.sin(a), dz = Mth.cos(a), x = Math.round(dx * 11) * U, z = Math.round(dz * 11) * U;
                rim(ps, vc, x - 2 * U, 0, z - 2 * U, x + 2 * U, 11 * U, z + 2 * U, dx, dz, Parts.BRIGHT, 0);
                milk(ps, vc, x - 2 * U, 13 * U, z - 2 * U, x + 2 * U, 17 * U, z + 2 * U, Parts.BRIGHT, 0);
            }
        } else {
            ps.translate(0, -0.4F, 0);
            pail(ps, vc, Parts.BRIGHT, 1);
        }
        ps.popPose();
    }
}
