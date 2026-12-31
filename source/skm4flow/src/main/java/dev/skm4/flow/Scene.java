package dev.skm4.flow;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.List;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * A special entrance: out of the ground, out of a parcel, out of a car. It is played instead of the wind, the reveal and the mark. Seven of them, each with an upgrade, and one that has to be earned.
 *
 * <p>t counts ticks from 0. At t = before the figure stands at the origin in its normal pose, and from then on the game draws the player itself, so nothing of the figure
 * may jump there. The things of the scene go on until before + after. All poses are blocks, the origin is where the feet are in the end, x to the left of the
 * figure, y up, z forwards. The camera stands in front, mostly at z of about 4, a little to one side.
 *
 * <p>Everything has to be worked out from t alone (and from the room and the seed): it is drawn at any moment, between two ticks too, and in the shop it runs again and again.
 */
abstract class Scene {
    /** The place and the moment. eye: where the camera is, in the pose of the scene; with `flat` only the direction to it, because a stage in a menu has no distance. */
    static final class Set {
        float t;
        Room room = Room.OPEN;
        int light;
        /** Far away, or many at once: leave the small things out. */
        boolean few;
        final Vector3f eye = new Vector3f(0, 1.5F, 5);
        boolean flat;
        /** The name of the player, as it would be written on something: capitals. */
        String name = "PLAYER";
        /** The same for everybody who looks, another one for each time. */
        long seed;
        /** Where it is in the world and how far it is turned there, radians, for the lines of the blocks; and the block under it, a place on the {@link Sheet}. */
        double x, z;
        float turned;
        int here = Tex.DIRT.cell;
        /** The figure as it is in this moment, to hang something on it. */
        final Doll doll = new Doll();

        /** Fills it for this moment. ps: the pose of the scene. */
        Set at(Scene scene, float t, Room room, PoseStack ps) {
            this.t = t;
            this.room = room;
            surfaces(ps, t, turned, x, z, here);
            flat = !Glow.inWorld();
            // In the world everything is drawn relative to the camera, so it sits at the origin; on a stage it looks along z from far away.
            Matrix4f back = new Matrix4f(ps.last().pose()).invert();
            if (flat) back.transformDirection(eye.set(0, 0, 1)).normalize(); else back.transformPosition(eye.set(0, 0, 0));
            doll.rest();
            if (t < scene.before) scene.figure(t, room, doll); else doll.gone = scene.leaves();
            return this;
        }
    }

    /** From here on everything is drawn with the pixels of the game, until {@link #done}. */
    static void surfaces(PoseStack ps, float t, float turned, double x, double z, int here) {
        Parts.rough = true;
        Parts.time = t;
        Sheet.here = here;
        Ground.stand(ps, turned, x, z);
    }

    static void done() {
        Cut.off();
        Parts.rough = false;
    }

    /** What the camera of whoever comes in does. */
    static final class Cam {
        /** Where it looks: moved by so many blocks from the chest at the place of the figure. */
        float x, y, z;
        /** Closer or further away than usual, 1 is as far as the scene wants it. */
        float near;
        /** Trembles, in blocks. */
        float shake;

        Cam rest() { x = y = z = shake = 0; near = 1; return this; }
    }

    final String id;
    final int before, after;

    Scene(String id, int before, int after) { this.id = id; this.before = before; this.after = after; }

    /** No scene: the wind does it. */
    static final Scene NONE = new Scene("none", Bodies.GATHER, 0) {
        @Override void figure(float t, Room room, Doll d) {}
        @Override void icon(PoseStack ps, VertexConsumer vc, float t) {}
    };

    static final List<Scene> ALL = List.of(new SceneCrawl(false), new SceneCrawl(true),
            new SceneParcel(false), new SceneParcel(true),
            new ScenePortal(false), new ScenePortal(true),
            new SceneGerak(false), new SceneGerak(true),
            new SceneBook(false), new SceneBook(true),
            new SceneMilk(false), new SceneMilk(true),
            new SceneFall(false), new SceneFall(true),
            new SceneVault());

    static Scene find(String id) {
        for (Scene s : ALL) {
            if (s.id.equalsIgnoreCase(id)) return s;
            // For the pictures of the lab. Nobody can wear a way out by itself.
            if (s.exit().id.equalsIgnoreCase(id) && s.exit() != NONE) return s.exit();
        }
        return NONE;
    }

    // ---- the way out ------------------------------------------------------------------------------

    /** What is played when somebody with this entrance leaves the server. Every one has its own. */
    Scene exit() { return NONE; }

    /** This is a way out: the figure stands there at t = 0, and at t = before it is gone. */
    boolean leaves() { return false; }

    /** How long whoever leaves still looks on after the figure is gone, before the sheet closes: for the last hit of the scene. */
    static final int LAST = 8;

    /** The same for this one, if its end needs more. */
    int last() { return LAST; }

    /** How long the sheet takes to close. Until then the scene has to go on, see {@link Exit}. */
    static final int VEIL = 10;

    /**
     * The way out of a scene. The same rules, the other way round: at t = 0 the figure stands at the origin in its normal pose, because until then the game drew the player.
     * From t = before on it is not drawn any more, so before that it has to be out of sight: behind something, high up, or `gone`. What is left goes on until before + after,
     * at least LAST + VEIL ticks. It has to be short: whoever leaves wants to leave.
     */
    abstract static class Exit extends Scene {
        Exit(Scene of, int before, int after) { super(of.id + ".exit", before, Math.max(after, LAST + VEIL)); }

        @Override final boolean leaves() { return true; }

        /** The lamp comes up with the scene and goes out with it. */
        @Override float lamp(float t, Room room, Vector3f at) { return STAGE * ease(t, 0, 8) * (1 - ease(t, before + after - 12, before + after)); }

        @Override final void icon(PoseStack ps, VertexConsumer vc, float t) {}
    }

    // ---- what a scene does ------------------------------------------------------------------------

    /** Where the figure is and how it is held, for t from 0 to before. It gets a doll that stands at the origin. */
    abstract void figure(float t, Room room, Doll d);

    /** Before the figure is drawn: planes that cut it off, see {@link Cut}. */
    void cut(PoseStack ps, Set s) {}

    /** Everything one could touch, of {@link Parts} boxes. */
    void solid(PoseStack ps, VertexConsumer vc, Set s) {}

    /** What lies flat on the ground: holes, cracks, shadows. Drawn before everything else. Seen through: glass, smoke, mist. */
    void ground(PoseStack ps, VertexConsumer vc, Set s) {}
    void soft(PoseStack ps, VertexConsumer vc, Set s) {}

    /** Only light, added to the picture. unit: blocks in the units outside of the pose, for the sizes of {@link Glow}.add. Multiply every strength with `strength`. */
    void shine(PoseStack ps, VertexConsumer vc, Set s, float unit, float strength) {}

    /** Walls and shafts of light, see {@link Glow#wall} and {@link Glow#shaft}. It is asked twice: first with {@link Glow#tint} for the colour one sees through, then for the light itself. */
    void rays(PoseStack ps, VertexConsumer vc, Set s, float strength) {}

    /** Has it any? Then nothing is asked for the others. */
    boolean rays() { return false; }

    /**
     * The scene is a lamp for everything around it, as bright as a block of the game: 0 to 14. at: from where, blocks in the pose. SKM4 Light does it, with a shader pack and
     * without. So nobody comes in the dark either, and the props are lit like on a stage.
     */
    float lamp(float t, Room room, Vector3f at) { return STAGE * (1 - ease(t, before + 4, before + Math.max(after, 20))); }

    static final float STAGE = 10;

    /** Shader packs let lamps fall off much faster. */
    float lit(float t, Room room, Vector3f at, boolean pack) { float l = Math.max(0, lamp(t, room, at)); return pack ? Math.min(14, l * 1.35F) : l; }

    /** Once in every whole tick. */
    void sound(int t, Room room, Noise.At at) {}

    /** How far the camera wants to be, in blocks. */
    float far() { return 4; }

    void camera(float t, Room room, Cam c) {}

    /** How many ticks the camera of the player stays in front after the landing, before it goes into their eyes. */
    int stay() { return 28; }

    /** How many blocks have to fit on the stage in the shop, from left to right. */
    float wide() { return 5; }

    /** The small picture in the shop: everything within half a unit around the origin, x to the right, y up, z to whoever looks. t: ticks, below 0 it stands still. */
    abstract void icon(PoseStack ps, VertexConsumer vc, float t);

    // ---- for moving things ------------------------------------------------------------------------

    /** How far t is on the way from a to b: 0 to 1. */
    static float part(float t, float a, float b) { return Flow.clamp((t - a) / (b - a)); }

    /** The same, soft at both ends. */
    static float ease(float t, float a, float b) { return Flow.smooth(part(t, a, b)); }

    /** Up at a, down again at b, each within `over` ticks. */
    static float during(float t, float a, float b, float over) { return Flow.smooth((t - a) / over) * (1 - Flow.smooth((t - b + over) / over)); }

    /** 1 at the moment `at`, swings out below and above 0 and calms down. For everything that has just been hit. */
    static float wobble(float t, float at, float speed, float calm) { return t < at ? 0 : (float) (Math.exp(-(t - at) * calm) * Math.cos((t - at) * speed)); }

    /** The height of something thrown: 0 at a and at b, `high` in the middle. */
    /** From the sole to the hip, and from the middle of a leg to its edge, in blocks. */
    private static final float LEG = 0.703F, HALF = 0.117F;

    /**
     * Walks straight ahead in `steps` steps, the first and the last one only halves, so that it begins and ends with the feet together. The foot on the ground stays on its spot and
     * the body goes over it; everything else follows from that. s: 0 to steps, how far it is; whatever the pace, nothing slides. length: of the whole way, in blocks.
     * sway: how far it leans over the foot it stands on, degrees. Sets legs, height and hips; the lean of the body (d.pitch) has to be there before. Gives the blocks still to go.
     * The right foot goes first and comes down at s = 0.5, the left one at 1.5, and so on: arms and head can follow sin(PI * s).
     */
    static float walk(Doll d, float s, int steps, float length, float sway) {
        float unit = length / steps, hip = s * unit;
        int i = Mth.clamp(Mth.floor(s + 0.5F), 0, steps);
        // The other foot swings from the last place to the next one.
        float swung = Flow.smooth(part(s, Math.max(0, i - 0.5F), Math.min(steps, i + 0.5F))), foot = Mth.lerp(0.25F * part(s, Math.max(0, i - 0.5F), Math.min(steps, i + 0.5F)) + 0.75F * swung, Math.max(0, i - 1), Math.min(steps, i + 1)) * unit;
        float stands = (float) Math.asin(Mth.clamp((i * unit - hip) / LEG, -0.8F, 0.8F)), swings = (float) Math.asin(Mth.clamp((foot - hip) / LEG, -0.8F, 0.8F));
        float full = Flow.smooth(2 * s) * Flow.smooth(2 * (steps - s)), over = Mth.cos(Mth.PI * s) * full, hipX = 0.045F * over, side = (float) Math.toDegrees(Math.atan(hipX / LEG));
        boolean left = i % 2 == 0;
        d.pivot = LEG;
        d.roll = -sway * over;
        d.x += hipX;
        d.yaw += 5 * Mth.sin(Mth.PI * s) * full;
        float right = left ? swings : stands, other = left ? stands : swings;
        d.st.rightLeg = -right * Mth.RAD_TO_DEG - d.pitch;
        d.st.leftLeg = -other * Mth.RAD_TO_DEG - d.pitch;
        d.st.rightApart = d.roll + side;
        d.st.leftApart = -d.roll - side;
        // As high as the leg that needs it; the hip over the free foot is a little higher.
        float tilt = HALF * Mth.sin(Math.abs(d.roll) * Mth.DEG_TO_RAD);
        d.y += Math.max(high(stands) + tilt, high(swings) - tilt) - LEG;
        return length - hip;
    }

    /** As many steps as go into a way of this length without running or shuffling. */
    static int steps(float length, int most) { return Mth.clamp(Math.round(length / 0.42F), 1, most); }

    /** How high the hip is over the ground with the leg turned like this. */
    private static float high(float turned) { return LEG * Mth.cos(turned) + HALF * Math.abs(Mth.sin(turned)); }

    static float hop(float t, float a, float b, float high) { float k = part(t, a, b); return 4 * k * (1 - k) * high; }

    /** Falls from 1 to 0 between a and b, faster and faster, and jumps up again a little, twice. */
    static float drop(float t, float a, float b, float bounce) {
        if (t <= a) return 1;
        float k = (t - a) / (b - a), l = b - a;
        if (k < 1) return 1 - k * k;
        return hop(t, b, b + l * 0.7F, bounce) + hop(t, b + l * 0.7F, b + l * 1.1F, bounce * 0.3F);
    }
}
