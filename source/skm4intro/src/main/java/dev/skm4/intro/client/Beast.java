package dev.skm4.intro.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * A creature of another mod, drawn from the files which that mod brings (Bedrock models and animations), so nothing of it is in this jar and none of its code runs.
 * It never ticks, thinks or makes a sound. For every picture: pose() and mix() with any moment of any animation, then place(), then draw().
 */
public final class Beast {
    /** corners: four times x, y, z, u, v in the space of the bone. */
    private record Quad(float[] corners, Vector3f normal) {}
    /** middle: of its blocks, or the joint when it has none. */
    private record Bone(String name, int parent, Vector3f pivot, Vector3f rest, Vector3f middle, List<Quad> quads) {}
    /** Key times and three numbers for each. */
    private record Track(float[] at, float[] to) {
        void read(float t, Vector3f out) {
            int n = at.length, i = 0;
            while (i < n && at[i] < t) i++;
            int a = Math.max(0, i - 1), b = Math.min(n - 1, i);
            float k = a == b ? 0 : (t - at[a]) / (at[b] - at[a]);
            out.set(Mth.lerp(k, to[a * 3], to[b * 3]), Mth.lerp(k, to[a * 3 + 1], to[b * 3 + 1]), Mth.lerp(k, to[a * 3 + 2], to[b * 3 + 2]));
        }
    }
    private record Clip(Track[] turn, Track[] move, Track[] size) {}

    private final RenderType skin, shine;
    private final List<Bone> bones = new ArrayList<>();
    private final Map<String, Integer> names = new HashMap<>();
    private final Map<String, Clip> clips = new HashMap<>();

    /**
     * The pose, for each bone by itself and not relative to the one before: how it is turned, how it is stretched or skewed before that, and where its middle is.
     * These animations turn the whole body around far away points, so anything else would send it off into the distance half way between two of them.
     */
    private final Quaternionf[] turn;
    private final Matrix3f[] form;
    /** Turned inside out in this animation, which cannot be blended: it changes at half way. */
    private final boolean[] flip;
    private final Vector3f[] middle;
    private final Matrix4f[] where;
    private Vec3 at = Vec3.ZERO;

    /** hidden: a bone that is left out with everything on it. clips: the animations that are needed, by their names in the file. Null when the mod is not there or has other files by now. */
    public static Beast of(String mod, String name, String animations, String hidden, String... clips) {
        ResourceLocation geo = ResourceLocation.fromNamespaceAndPath(mod, "geo/entity/" + name + ".geo.json"), anim = ResourceLocation.fromNamespaceAndPath(mod, animations + "/" + name + ".animation.json");
        var files = Minecraft.getInstance().getResourceManager();
        if (files.getResource(geo).isEmpty() || files.getResource(anim).isEmpty()) return null;
        try (Reader g = files.openAsReader(geo); Reader a = files.openAsReader(anim)) {
            return new Beast(mod, name, JsonParser.parseReader(g).getAsJsonObject(), JsonParser.parseReader(a).getAsJsonObject(), hidden, clips);
        } catch (IOException | RuntimeException e) {
            dev.skm4.intro.SKM4Intro.LOG.warn("[SKM4 Intro] Could not read the model {} of {}: {}", name, mod, e.toString());
            return null;
        }
    }

    private Beast(String mod, String name, JsonObject geo, JsonObject anim, String hidden, String[] wanted) {
        ResourceLocation glow = ResourceLocation.fromNamespaceAndPath(mod, "textures/entity/" + name + "_emissive.png");
        skin = RenderType.entityCutoutNoCull(ResourceLocation.fromNamespaceAndPath(mod, "textures/entity/" + name + ".png"));
        shine = Minecraft.getInstance().getResourceManager().getResource(glow).isPresent() ? RenderType.entityTranslucentEmissive(glow) : null;

        JsonObject g = geo.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject(), about = g.getAsJsonObject("description");
        float wide = about.get("texture_width").getAsFloat(), high = about.get("texture_height").getAsFloat();
        Map<String, JsonObject> all = new java.util.LinkedHashMap<>();
        for (JsonElement e : g.getAsJsonArray("bones")) all.put(e.getAsJsonObject().get("name").getAsString(), e.getAsJsonObject());
        for (String s : all.keySet()) add(s, all, hidden, wide, high);

        JsonObject moves = anim.getAsJsonObject("animations");
        for (String s : wanted) {
            JsonObject on = moves.getAsJsonObject(s).getAsJsonObject("bones");
            int n = bones.size();
            Clip c = new Clip(new Track[n], new Track[n], new Track[n]);
            for (int i = 0; i < n; i++) {
                JsonObject b = on.getAsJsonObject(bones.get(i).name);
                if (b == null) continue;
                c.turn[i] = track(b.get("rotation"));
                c.move[i] = track(b.get("position"));
                c.size[i] = track(b.get("scale"));
            }
            clips.put(s, c);
        }
        turn = new Quaternionf[bones.size()];
        form = new Matrix3f[bones.size()];
        flip = new boolean[bones.size()];
        middle = new Vector3f[bones.size()];
        where = new Matrix4f[bones.size()];
        for (int i = 0; i < turn.length; i++) { turn[i] = new Quaternionf(); form[i] = new Matrix3f(); middle[i] = new Vector3f(); where[i] = new Matrix4f(); }
    }

    /** Parents first. -1: this one is hidden. */
    private int add(String name, Map<String, JsonObject> all, String hidden, float wide, float high) {
        Integer known = names.get(name);
        if (known != null) return known;
        JsonObject b = all.get(name);
        String on = b.has("parent") ? b.get("parent").getAsString() : null;
        int parent = on == null || !all.containsKey(on) ? -2 : add(on, all, hidden, wide, high);
        if (name.equals(hidden) || parent == -1) { names.put(name, -1); return -1; }
        List<Quad> quads = new ArrayList<>();
        if (b.has("cubes")) for (JsonElement c : b.getAsJsonArray("cubes")) cube(quads, c.getAsJsonObject(), wide, high);
        Vector3f middle = new Vector3f();
        for (Quad q : quads) for (int i = 0; i < 20; i += 5) middle.add(q.corners[i], q.corners[i + 1], q.corners[i + 2]);
        bones.add(new Bone(name, parent, pivot(b), rest(b), quads.isEmpty() ? pivot(b) : middle.div(quads.size() * 4), quads));
        names.put(name, bones.size() - 1);
        return bones.size() - 1;
    }

    private static Vector3f vector(JsonElement e) {
        if (e == null) return new Vector3f();
        JsonArray a = e.getAsJsonArray();
        return new Vector3f(a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat());
    }

    /** These files count x the other way round, in sixteenths of a block. */
    private static Vector3f pivot(JsonObject o) { return vector(o.get("pivot")).mul(-1 / 16F, 1 / 16F, 1 / 16F); }
    private static Vector3f rest(JsonObject o) { return vector(o.get("rotation")).mul(-Mth.DEG_TO_RAD, -Mth.DEG_TO_RAD, Mth.DEG_TO_RAD); }
    private static Quaternionf spin(Vector3f r) { return new Quaternionf().rotationZYX(r.z, r.y, r.x); }

    private static void cube(List<Quad> out, JsonObject c, float wide, float high) {
        Vector3f o = vector(c.get("origin")), s = vector(c.get("size"));
        float more = c.has("inflate") ? c.get("inflate").getAsFloat() / 16 : 0;
        boolean mirror = c.has("mirror") && c.get("mirror").getAsBoolean();
        float x0 = -(o.x + s.x) / 16 - more, x1 = -o.x / 16 + more, y0 = o.y / 16 - more, y1 = (o.y + s.y) / 16 + more, z0 = o.z / 16 - more, z1 = (o.z + s.z) / 16 + more;
        JsonArray uv = c.getAsJsonArray("uv");
        float u = uv.get(0).getAsFloat(), v = uv.get(1).getAsFloat(), sx = Mth.floor(s.x), sy = Mth.floor(s.y), sz = Mth.floor(s.z);
        Vector3f middle = pivot(c);
        Matrix4f m = new Matrix4f().translate(middle).rotate(spin(rest(c))).translate(-middle.x, -middle.y, -middle.z);
        float[] west = {x0, y1, z1, x0, y1, z0, x0, y0, z0, x0, y0, z1}, east = {x1, y1, z0, x1, y1, z1, x1, y0, z1, x1, y0, z0};
        side(out, m, mirror ? east : west, u + sz + sx, v + sz, sz, sy, wide, high, mirror, -1, 0, 0);
        side(out, m, mirror ? west : east, u, v + sz, sz, sy, wide, high, mirror, 1, 0, 0);
        side(out, m, new float[] {x0, y1, z0, x1, y1, z0, x1, y0, z0, x0, y0, z0}, u + sz, v + sz, sx, sy, wide, high, mirror, 0, 0, -1);
        side(out, m, new float[] {x1, y1, z1, x0, y1, z1, x0, y0, z1, x1, y0, z1}, u + sz + sx + sz, v + sz, sx, sy, wide, high, mirror, 0, 0, 1);
        side(out, m, new float[] {x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0}, u + sz, v, sx, sz, wide, high, mirror, 0, 1, 0);
        side(out, m, new float[] {x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1}, u + sz + sx, v + sz, sx, -sz, wide, high, mirror, 0, -1, 0);
    }

    private static void side(List<Quad> out, Matrix4f m, float[] p, float u, float v, float du, float dv, float wide, float high, boolean mirror, int nx, int ny, int nz) {
        float left = (mirror ? u : u + du) / wide, right = (mirror ? u + du : u) / wide, top = v / high, low = (v + dv) / high;
        float[] c = new float[20];
        Vector3f q = new Vector3f();
        for (int i = 0; i < 4; i++) {
            m.transformPosition(q.set(p[i * 3], p[i * 3 + 1], p[i * 3 + 2]));
            c[i * 5] = q.x; c[i * 5 + 1] = q.y; c[i * 5 + 2] = q.z;
            c[i * 5 + 3] = i == 0 || i == 3 ? left : right;
            c[i * 5 + 4] = i < 2 ? top : low;
        }
        out.add(new Quad(c, m.transformDirection(new Vector3f(mirror ? -nx : nx, ny, nz)).normalize()));
    }

    /** One value for the whole time, or a list of moments. Formulas in the files count as 0: the animations used here have none. */
    private static Track track(JsonElement e) {
        if (e == null) return null;
        if (!e.isJsonObject() || e.getAsJsonObject().has("vector")) return new Track(new float[] {0}, three(e));
        TreeMap<Float, float[]> keys = new TreeMap<>();
        for (var k : e.getAsJsonObject().entrySet()) keys.put(Float.parseFloat(k.getKey()), three(k.getValue()));
        float[] at = new float[keys.size()], to = new float[keys.size() * 3];
        int i = 0;
        for (var k : keys.entrySet()) { at[i] = k.getKey(); System.arraycopy(k.getValue(), 0, to, i++ * 3, 3); }
        return new Track(at, to);
    }

    private static float[] three(JsonElement e) {
        while (e.isJsonObject()) { JsonObject o = e.getAsJsonObject(); e = o.has("vector") ? o.get("vector") : o.has("post") ? o.get("post") : o.get("pre"); }
        float[] f = new float[3];
        for (int i = 0; i < 3; i++) f[i] = number(e.isJsonArray() ? e.getAsJsonArray().get(i) : e);
        return f;
    }

    private static float number(JsonElement e) {
        try { return e.getAsFloat(); } catch (NumberFormatException x) { return 0; }
    }

    // ---- for every picture ----

    /** All of the body as in this animation at t seconds. */
    public Beast pose(String clip, float t) { return mix(clip, t, 1); }

    /** So much (0 to 1) of the way from what it is now to this moment of an animation. */
    public Beast mix(String clip, float t, float k) {
        if (k <= 0) return this;
        Matrix4f[] m = sample(clip, t);
        for (int i = 0; i < m.length; i++) toward(i, m[i], k);
        return this;
    }

    /** The same only for the bones with this in their names, for example its wings. They stay where they are on that other bone. */
    public Beast mix(String part, String on, String clip, float t, float k) {
        if (k <= 0) return this;
        int n = names.get(on);
        Matrix4f[] m = sample(clip, t);
        Matrix4f there = here(n, new Matrix4f()).mul(m[n].invert(new Matrix4f()));
        for (int i = 0; i < m.length; i++) if (bones.get(i).name.contains(part)) toward(i, there.mul(m[i], new Matrix4f()), k);
        return this;
    }

    /** All bones at this moment, in blocks of the model. */
    private Matrix4f[] sample(String clip, float t) {
        Clip c = clips.get(clip);
        Vector3f v = new Vector3f();
        Quaternionf q = new Quaternionf();
        Matrix4f[] m = new Matrix4f[turn.length];
        for (int i = 0; i < turn.length; i++) {
            Bone b = bones.get(i);
            Vector3f size = new Vector3f(1);
            if (c.size[i] != null) c.size[i].read(t, size);
            // Some animations have the whole body mirrored, left is right there. The others are mirrored too, so that they fit together.
            m[i] = b.parent >= 0 ? new Matrix4f(m[b.parent]) : new Matrix4f().scaling(size.x * size.y * size.z < 0 ? 1 : -1, 1, 1);
            if (c.move[i] != null) { c.move[i].read(t, v); m[i].translate(-v.x / 16, v.y / 16, v.z / 16); }
            v.zero();
            if (c.turn[i] != null) c.turn[i].read(t, v);
            q.rotationZYX(b.rest.z + v.z * Mth.DEG_TO_RAD, b.rest.y - v.y * Mth.DEG_TO_RAD, b.rest.x - v.x * Mth.DEG_TO_RAD);
            m[i].translate(b.pivot).rotate(q).scale(size).translate(-b.pivot.x, -b.pivot.y, -b.pivot.z);
        }
        return m;
    }

    private void toward(int i, Matrix4f to, float k) {
        Vector3f v = to.transformPosition(new Vector3f(bones.get(i).middle));
        if (k >= 1) middle[i].set(v); else middle[i].lerp(v, k);
        Matrix3f all = to.get3x3(new Matrix3f());
        float full = all.determinant();
        if (k >= 0.5F) flip[i] = full < 0;
        if (full < 0) all.scale(-1, 1, 1);
        Quaternionf q = new Quaternionf(turn[i]);
        // Scaled down to nothing: it has no direction any more, so it keeps the one it had.
        if (Math.abs(full) > 1.0e-6F) { all.getUnnormalizedRotation(q).normalize(); if (k >= 1) turn[i].set(q); else turn[i].slerp(q, k); }
        Matrix3f shape = new Matrix3f().rotation(q.conjugate()).mul(all);
        if (k >= 1) form[i].set(shape); else form[i].lerp(shape, k);
    }

    /** One bone as it is now. */
    private Matrix4f here(int i, Matrix4f m) {
        Vector3f b = bones.get(i).middle;
        return m.translate(middle[i]).rotate(turn[i]).mul(new Matrix4f(form[i])).scale(flip[i] ? -1 : 1, 1, 1).translate(-b.x, -b.y, -b.z);
    }

    /** Where it stands and which way it looks, like an animal of the game. big: 1 is the size it has in the game, tall: squashed (below 1) or stretched. */
    public Beast place(Vec3 at, float yaw, float big, float tall) {
        this.at = at;
        float wide = big / Mth.sqrt(tall);
        Matrix4f root = new Matrix4f().rotate(Axis.YP.rotationDegrees(180 - yaw)).scale(wide, big * tall, wide);
        for (int i = 0; i < turn.length; i++) here(i, where[i].set(root));
        return this;
    }

    /** The middle of the largest block of this bone, in the world. Known after place(). */
    public Vec3 middle(String bone) { Vector3f[] c = box(bone); return at.add(new Vec3(new Vector3f(c[0]).add(c[1]).mul(0.5F))); }

    /** The same, but on top of it. */
    public Vec3 top(String bone) { Vector3f[] c = box(bone); return at.add((c[0].x + c[1].x) / 2, c[1].y, (c[0].z + c[1].z) / 2); }

    private Vector3f[] box(String bone) {
        int n = names.get(bone);
        List<Quad> q = bones.get(n).quads;
        int best = 0;
        float most = -1;
        for (int i = 0; i < q.size(); i += 6) {
            float[] a = q.get(i).corners, b = q.get(i + 1).corners;
            float far = Vector3f.distance(a[0], a[1], a[2], b[10], b[11], b[12]) + Vector3f.distance(a[5], a[6], a[7], a[15], a[16], a[17]);
            if (far > most) { most = far; best = i; }
        }
        Vector3f low = new Vector3f(Float.MAX_VALUE), high = new Vector3f(-Float.MAX_VALUE), p = new Vector3f();
        for (int i = best; i < best + 2; i++) for (int j = 0; j < 4; j++) {
            float[] c = q.get(i).corners;
            where[n].transformPosition(p.set(c[j * 5], c[j * 5 + 1], c[j * 5 + 2]));
            low.min(p);
            high.max(p);
        }
        return new Vector3f[] {low, high};
    }

    /** hurt: red, as when the game's creatures are hit. */
    public void draw(WorldDraw w, int light, boolean hurt) {
        if (!w.solid()) return;
        layer(w, w.buffers().getBuffer(skin), light, OverlayTexture.pack(0, hurt ? 3 : 10));
        if (shine != null) layer(w, w.buffers().getBuffer(shine), 0xF000F0, OverlayTexture.NO_OVERLAY);
    }

    private void layer(WorldDraw w, VertexConsumer v, int light, int overlay) {
        PoseStack.Pose p = w.pose().last();
        Matrix4f here = new Matrix4f(p.pose()).translate((float) (at.x - w.cam().x), (float) (at.y - w.cam().y), (float) (at.z - w.cam().z)), m = new Matrix4f();
        Matrix3f n = new Matrix3f();
        Vector3f a = new Vector3f(), d = new Vector3f();
        for (int i = 0; i < turn.length; i++) {
            Bone b = bones.get(i);
            if (b.quads.isEmpty() || Math.abs(where[i].determinant3x3()) < 1.0e-6F) continue;
            here.mul(where[i], m);
            where[i].normal(n).mulLocal(p.normal());
            for (Quad q : b.quads) {
                n.transform(d.set(q.normal)).normalize();
                for (int j = 0; j < 4; j++) {
                    float[] c = q.corners;
                    m.transformPosition(a.set(c[j * 5], c[j * 5 + 1], c[j * 5 + 2]));
                    v.addVertex(a.x, a.y, a.z, -1, c[j * 5 + 3], c[j * 5 + 4], overlay, light, d.x, d.y, d.z);
                }
            }
        }
    }
}
