package dev.skm4.light.client;

import dev.skm4.light.SKM4Light;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.opengl.GL20C;

/** The few lines of shader code that read the {@link Volume}, and the places where they go in. */
public final class Shading {
    /** Position from the camera and direction of the face in, light level out. */
    private static final String READ = """
            uniform sampler3D skm4light_Volume;
            uniform vec4 skm4light_Camera;
            uniform vec3 skm4light_Away;
            float skm4light_level(vec3 at, vec3 normal) {
                vec3 away = abs(at + skm4light_Away);
                if (skm4light_Camera.w < 0.5 || max(max(away.x, away.z), away.y * 2.0) > 127.0) return 0.0;
                vec2 light = textureLod(skm4light_Volume, (at + normal * 0.5 + skm4light_Camera.xyz) / vec3(256.0, 128.0, 256.0), 0.0).rg;
                return light.g > 0.0 ? 15.0 * light.r / light.g : 0.0;
            }
            """;
    /** Sodium keeps no direction for a face, so {@link #facing} puts it into three free bits. Polytone does the same, with the same numbers in the same bits. */
    private static final String SODIUM = READ + """
            vec2 skm4light_coord(vec2 light, vec3 at) {
                uint side = (_material_params >> 5u) & 7u;
                vec3 normal = vec3(float(side == 6u) - float(side == 5u), float(side == 2u) - float(side == 1u), float(side == 4u) - float(side == 3u));
                return vec2(max(light.x, min(skm4light_level(at, normal), 15.0) / 16.0), light.y);
            }
            """;
    private static final String FLYWHEEL = """
            uniform sampler3D skm4light_Volume;
            void skm4light_add() {
                vec3 at = flw_vertexPos.xyz + vec3(flw_renderOrigin & ivec3(255, 127, 255)) + normalize(flw_vertexNormal) * 0.5;
                vec3 away = abs(flw_vertexPos.xyz - flw_cameraPos);
                if (max(max(away.x, away.z), away.y * 2.0) > 127.0) return;
                vec2 light = textureLod(skm4light_Volume, at / vec3(256.0, 128.0, 256.0), 0.0).rg;
                if (light.g > 0.0) flw_fragLight.x = max(flw_fragLight.x, 15.0 / 16.0 * light.r / light.g);
            }
            """;

    private record Slots(int volume, int camera, int away) {}

    private static final Slots NONE = new Slots(-1, -1, -1);
    private static final Int2ObjectOpenHashMap<Slots> PROGRAMS = new Int2ObjectOpenHashMap<>();
    /** Where Sodium draws the blocks from right now. Behind a portal of Antarchy that is not where the player looks from. */
    private static Vec3 view;

    private Shading() {}

    public static String sodium(String source) {
        return put("Sodium", source, "void main() {", SODIUM + "void main() {",
                // in front of the line, because Polytone looks for the line itself
                "v_Color = _vert_color *", "_vert_tex_light_coord = skm4light_coord(_vert_tex_light_coord, position);\n    v_Color = _vert_color *");
    }

    /** What Iris made out of the terrain shader of a shader pack. */
    public static String iris(String name, String source) {
        if (!source.contains("uniform vec3 u_RegionOffset;")) return source;
        String call = "_vert_init();", start = "_vert_tex_light_coord = vec2(a_LightAndData.xy)";
        String at = "_vert_position + u_RegionOffset + _get_draw_translation(_draw_id)";
        String normal = source.contains("irs_Normal = ") || source.contains("irs_Normal=") ? "irs_Normal" : "vec3(0.0)";
        int main = source.indexOf("void main(");
        if (main < 0 || !source.contains(start)) return source;
        // packs in the newer style read the light straight from the vertex
        source = source.replace(start, "\0").replace("a_LightAndData.xy", "uvec2(_vert_tex_light_coord)").replace("\0", start);
        return put("the shader pack (" + name + ")", source, "void main(", READ + "void main(",
                call, call + " _vert_tex_light_coord.x = max(_vert_tex_light_coord.x, 16.0 * skm4light_level(" + at + ", " + normal + "));");
    }

    public static String flywheel(String source) {
        return put("Flywheel", source, "void _flw_main() {", FLYWHEEL + "void _flw_main() {",
                "vec4 lightColor = vec4(1.);", "skm4light_add();\n    vec4 lightColor = vec4(1.);");
    }

    /** Both places have to be there exactly once, or the shader stays as it was. */
    private static String put(String who, String source, String... change) {
        String out = source;
        for (int i = 0; i < change.length; i += 2) {
            int at = out.indexOf(change[i]);
            if (at < 0 || out.indexOf(change[i], at + 1) >= 0) {
                SKM4Light.LOG.warn("[SKM4 Light] The shader of {} looks different than expected, so blocks get no moving light there", who);
                return source;
            }
            out = out.substring(0, at) + change[i + 1] + out.substring(at + change[i].length());
        }
        return out;
    }

    public static void view(Vec3 from) { view = from; }

    /** A shader program of Sodium (or of Iris, inside Sodium) is about to draw. */
    public static void use(int program) {
        Slots slots = PROGRAMS.get(program);
        if (slots == null) {
            slots = new Slots(GL20C.glGetUniformLocation(program, "skm4light_Volume"), GL20C.glGetUniformLocation(program, "skm4light_Camera"),
                    GL20C.glGetUniformLocation(program, "skm4light_Away"));
            if (slots.volume < 0 || slots.camera < 0) slots = NONE;
            else GL20C.glUniform1i(slots.volume, Volume.unit());
            PROGRAMS.put(program, slots);
        }
        if (slots == NONE) return;
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        Vec3 from = view == null ? eye : view;
        GL20C.glUniform4f(slots.camera, wrap(from.x, Volume.WIDE), wrap(from.y, Volume.HIGH), wrap(from.z, Volume.WIDE), Lights.any() ? 1 : 0);
        GL20C.glUniform3f(slots.away, (float) (from.x - eye.x), (float) (from.y - eye.y), (float) (from.z - eye.z));
    }

    /** The card gives the number to another program later. */
    public static void forget(int program) { PROGRAMS.remove(program); }

    public static int unit() { return Volume.unit(); }

    private static float wrap(double x, int size) { return (float) (x - Math.floor(x / size) * size); }

    /** Which way a quad looks, for bits 5 to 7 of its material: 1 to 6 down, up, north, south, west, east, 7 not straight. */
    public static int facing(float x0, float y0, float z0, float x1, float y1, float z1, float x2, float y2, float z2, float x3, float y3, float z3) {
        float ax = x2 - x0, ay = y2 - y0, az = z2 - z0, bx = x3 - x1, by = y3 - y1, bz = z3 - z1;
        float x = ay * bz - az * by, y = az * bx - ax * bz, z = ax * by - ay * bx;
        float px = Math.abs(x), py = Math.abs(y), pz = Math.abs(z);
        int side;
        if (py >= px && py >= pz) side = py < 2 * (px + pz) ? 0 : y > 0 ? 2 : 1;
        else if (pz >= px) side = pz < 2 * (px + py) ? 0 : z > 0 ? 4 : 3;
        else side = px < 2 * (py + pz) ? 0 : x > 0 ? 6 : 5;
        // 7 for slanted faces like plants, because Polytone would add its own guess to a 0
        return (side == 0 ? 7 : side) << 5;
    }
}
