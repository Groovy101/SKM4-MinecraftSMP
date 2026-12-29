import dev.skm4.menu.stage.*;
import org.joml.*;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL;
import org.lwjgl.stb.*;
import org.lwjgl.system.MemoryUtil;

import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;

import static org.lwjgl.opengl.GL32C.*;

/** Draws the menu without the game. java Bench <commands>; see run.sh. */
public class Bench {
    static int W = 1280, H = 720, fbo, tex, atlas;
    static Show show = new Show();
    static Stage stage = new Stage();
    public static Map<String, Kind> kinds = new HashMap<>();
    static Path data = Path.of(System.getProperty("bench.data", "bench/data")), res = Path.of("src/main/resources/assets/skm4menu"), out = Path.of("bench/out");

    static ByteBuffer file(Path p) throws IOException { byte[] b = Files.readAllBytes(p); return MemoryUtil.memAlloc(b.length).put(b).flip(); }
    static ByteBuffer image(Path p, int[] w, int[] h, int n) throws IOException { ByteBuffer b = STBImage.stbi_load_from_memory(file(p), w, h, new int[1], n); if (b == null) throw new IOException(p + ": " + STBImage.stbi_failure_reason()); return b; }

    public static void kinds() throws IOException {
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(data.resolve("kinds.bin"))))) {
            int n = in.readInt();
            for (int i = 0; i < n; i++) {
                String s = in.readUTF();
                boolean solid = in.readByte() != 0;
                float occ = in.readFloat();
                int emit = in.readInt();
                float[] avg = {in.readFloat(), in.readFloat(), in.readFloat()};
                in.readByte();
                Kind.Face[] f = new Kind.Face[in.readInt()];
                for (int q = 0; q < f.length; q++) {
                    float[] p = new float[12], uv = new float[8];
                    for (int k = 0; k < 12; k++) p[k] = in.readFloat();
                    for (int k = 0; k < 8; k++) uv[k] = in.readFloat();
                    float nx = in.readFloat(), ny = in.readFloat(), nz = in.readFloat();
                    int cull = in.readByte(), tint = in.readInt(), flags = in.readByte();
                    f[q] = new Kind.Face(p, uv, nx, ny, nz, cull, tint, (flags & 1) != 0, (flags & 4) != 0);
                }
                kinds.put(s, new Kind(s, f, solid, Kind.stops(s, solid), emit, avg));
            }
        }
    }

    public static void main(String[] a) throws Exception {
        GLFW.glfwInit();
        GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, 0);
        GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MAJOR, 3); GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MINOR, 2);
        GLFW.glfwWindowHint(GLFW.GLFW_OPENGL_PROFILE, GLFW.GLFW_OPENGL_CORE_PROFILE); GLFW.glfwWindowHint(GLFW.GLFW_OPENGL_FORWARD_COMPAT, 1);
        long win = GLFW.glfwCreateWindow(64, 64, "bench", 0, 0);
        GLFW.glfwMakeContextCurrent(win);
        GL.createCapabilities();
        Files.createDirectories(out);
        int[] w = new int[1], h = new int[1];
        ByteBuffer sheet = file(data.resolve("sheet.rgba"));
        atlas = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, atlas);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAX_LEVEL, 4);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, 1024, 1024, 0, GL_RGBA, GL_UNSIGNED_BYTE, sheet);
        glGenerateMipmap(GL_TEXTURE_2D);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST_MIPMAP_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        stage.init(image(res.resolve("textures/skins.png"), w, h, 4));
        ui.init(image(res.resolve("textures/title.png"), w, h, 4), w[0], h[0]);
        for (int i = 0; i < keys.length; i++) keys[i] = new Ui.Key();
        List<String> cmd = new ArrayList<>(List.of(a));
        boolean live = !cmd.remove("still");
        if (live) {
            kinds();
            long t = System.nanoTime();
            Stage.Baked b = School.bake(s -> { Kind k = kinds.get(s); if (k == null) { System.out.println("no kind: " + s); return Kind.AIR; } return k; }, n -> Files.newInputStream(res.resolve("set/" + n + ".set")));
            System.out.printf("bake %.2f s, yard %d faces, hall %d faces, %.1f MB%n", (System.nanoTime() - t) / 1e9, b.yard.quads, b.hall.quads, (b.yard.data.remaining() + b.hall.data.remaining()) / 1e6);
            stage.take(b);
        }
        Path plate = res.resolve("textures/yard.jpg");
        if (Files.exists(plate) && !cmd.contains("plate")) { ByteBuffer p = image(plate, w, h, 3); stage.plate(p, w[0], h[0]); }
        size(W, H);
        for (int i = 0; i < 40; i++) stage.draw(show, W, H, live ? atlas : 0, 0, .05);
        for (String c : cmd) run(c, live);
        GLFW.glfwTerminate();
    }

    static void size(int w, int h) {
        W = w; H = h;
        if (fbo != 0) { glDeleteFramebuffers(fbo); glDeleteTextures(tex); }
        tex = glGenTextures(); glBindTexture(GL_TEXTURE_2D, tex); glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, W, H, 0, GL_RGBA, GL_UNSIGNED_BYTE, (ByteBuffer) null);
        fbo = glGenFramebuffers(); glBindFramebuffer(GL_FRAMEBUFFER, fbo); glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, tex, 0); glViewport(0, 0, W, H);
    }

    static void save(Path p, ByteBuffer px, int w, int h) { STBImageWrite.stbi_flip_vertically_on_write(true); if (p.toString().endsWith(".jpg")) STBImageWrite.stbi_write_jpg(p.toString(), w, h, 3, px, 88); else STBImageWrite.stbi_write_png(p.toString(), w, h, 3, px, w * 3); }

    static ByteBuffer read() { ByteBuffer b = MemoryUtil.memAlloc(W * H * 3); glPixelStorei(GL_PACK_ALIGNMENT, 1); glBindFramebuffer(GL_FRAMEBUFFER, fbo); glReadPixels(0, 0, W, H, GL_RGB, GL_UNSIGNED_BYTE, b); return b; }

    static Ui ui = new Ui(); static Front front = new Front(ui); static Ui.Key[] keys = new Ui.Key[Front.MENU.size()]; static String over = null, note = null; static double done = .42; static boolean busy;
    static void overlay(double dt) { if (over == null) return; ui.begin(W, H, show.clock); stage.shadeLeft = over.equals("menu") ? .42f : 0;
        if (over.equals("menu")) { front.loading(1, true, ""); front.menu(keys, 1, dt, "MINECRAFT 1.21.1"); }
        if (over.equals("load")) { front.opened = 0; front.loading(done, busy, busy ? "LAST STEP. THIS CAN TAKE A MINUTE." : "LOADING TEXTURES AND SOUNDS"); }
        if (over.equals("first")) { front.opened = 0; front.first("STARTING UP  1/2"); }
        if (over.equals("open")) { front.opened = java.lang.Math.min(1, front.opened + dt / 1.6); front.loading(1, true, ""); for (Ui.Key k : keys) if (front.opened < .5) k.age = -.1 * java.util.Arrays.asList(keys).indexOf(k); front.menu(keys, front.opened < .5 ? 0 : 1, dt, "MINECRAFT 1.21.1"); }
        if (over.equals("note")) front.notice("SCHOOL'S FULL", List.of("EVERY SEAT IS TAKEN.", "TRY AGAIN WHEN SOMEONE LEAVES."), "Server is full! Max players 20.", Calc.ss(.9, 1.3, show.sentFor()));
        if (over.equals("pause")) pause();
        if (over.equals("wait")) front.waiting("JOINING SKM4", "BIG MODPACK. THIS IS NORMAL.", 1);
        ui.end(); }
    /* The pause menu as Pause and Menu lay it out, with a figure of plain blocks. pause:small keys,mouse on key|figure|none,new|seen */
    static int smalls; static String mouse = "none"; static boolean calls = true; static double open = 1.3;
    static void pause() {
        String[] labels = {"OPEN TO LAN", "PLAYERS", "LINKS", "FEEDBACK", "REPORT BUGS", "MAP: SCHOOL", "FEEDBACK", "PLAYERS"};
        stage.shadeLeft = 0;
        PauseLook.ground(ui, 1, 0);
        double[] widths = new double[smalls];
        for (int i = 0; i < smalls; i++) widths[i] = java.lang.Math.min(120, Letters.width(labels[i]) + 13);
        String hint = "CHANGE YOUR SKIN, YOUR CAPE AND HOW YOU ENTER";
        double[][] small = PauseLook.small(widths, PauseLook.X + 26 + PauseLook.GAP, java.lang.Math.max(PauseLook.X + PauseLook.WIDE + 14, PauseLook.hintEnd(ui, hint) + PauseLook.GAP));
        double[] key = PauseLook.key(small);
        double feet = PauseLook.feet(ui, key), size = PauseLook.size(feet);
        boolean lit = mouse.equals("figure"), over = lit || mouse.equals("key");
        PauseLook.under(ui, feet, lit ? 1 : 0, 1, 1);
        double u = ui.scale * size * 1.76 / 32, x = ui.x(PauseLook.FIGURE), y = ui.y(feet);
        int[][] body = {{-4, 32, 4, 24, 0xc8906a}, {-4, 32, 4, 30, 0x3a2416}, {-4, 24, 4, 12, 0x2f8f8a}, {-8, 24, -4, 12, 0xc8906a}, {4, 24, 8, 12, 0xc8906a}, {-4, 12, 4, 0, 0x3b3f8c}};
        for (int[] q : body) ui.rect(x + q[0] * u, y - q[1] * u, x + q[2] * u, y - q[3] * u, Ui.solid(q[4]));
        PauseLook.plate(ui, "GROOVY101", "14 PLAYERS ONLINE  48 MS", feet, 1);
        String[][] column = {{"BACK TO GAME", "play"}, {"ADVANCEMENTS", "credits"}, {"STATISTICS", "stats"}, {"OPTIONS", "options"}, {"KEYS", "keys"}, {"MODS", "mods"}, {"LEAVE SERVER", "quit"}};
        Ui.Paint[] paint = {Ui.GOLD, Ui.BLUE, Ui.GREEN, Ui.CREAM, Ui.CREAM, Ui.CREAM, Ui.RED};
        double[][] at = {{24, 110, 222, 34}, {24, 152, 108, 20}, {138, 152, 108, 20}, {24, 180, 76, 20}, {106, 180, 66, 20}, {178, 180, 66, 20}, {24, 208, 222, 20}};
        for (int i = 0; i < at.length; i++) {
            double[] b = {ui.x(at[i][0]), ui.y(at[i][1]), at[i][2] * ui.scale, at[i][3] * ui.scale};
            ui.button(new Ui.Key(), column[i][0], column[i][1], paint[i], b[0], b[1], b[2], b[3], front.letter(column[i][0], column[i][1], i == 0 ? 2 : 1, b));
        }
        Ui.Key k = new Ui.Key(); k.over = over; for (int i = 0; i < 40; i++) k.update(1 / 60.);
        PauseLook.wardrobe(ui, k, new double[] {ui.x(key[0]), ui.y(key[1]), key[2] * ui.scale, key[3] * ui.scale}, open, calls, false);
        for (int i = 0; i < smalls; i++) {
            double[] b = {ui.x(small[i][0]), ui.y(small[i][1]), small[i][2] * ui.scale, small[i][3] * ui.scale};
            ui.button(new Ui.Key(), labels[i], null, Ui.CREAM, b[0], b[1], b[2], b[3], front.letter(labels[i], null, 1, b));
        }
        front.hint(over ? hint : "", 233, 1, 1);
    }
    static Runnable beside;
    static void draw(boolean live, double dt) { if (beside != null) beside.run(); glBindFramebuffer(GL_FRAMEBUFFER, fbo); glViewport(0, 0, W, H); stage.draw(show, W, H, live ? atlas : 0, 0, dt); overlay(dt); }

    static void step(double s) { for (int n = (int) java.lang.Math.round(s * 60), i = 0; i < n; i++) show.update(1 / 60.); }

    /** place:NAME  cut:NAME  wait:s  shot:name  sheet:name,n,step  size:WxH  film:name,seconds  eye:x,y,z,lx,ly,lz  plate  time  hover */
    static void run(String c, boolean live) throws Exception {
        String[] k = c.split(":", 2), v = k.length > 1 ? k[1].split(",") : new String[0];
        switch (k[0]) {
            case "place" -> show.go(Show.Place.valueOf(v[0]));
            case "cut" -> { show.cut(Show.Place.valueOf(v[0])); show.update(0); }
            case "over" -> over = v[0];
            case "key" -> { Ui.Key q = keys[Integer.parseInt(v[0])]; q.over = v[1].contains("o"); q.down = v[1].contains("d"); q.focus = v[1].contains("f"); q.enabled = !v[1].contains("x"); for (int i = 0; i < 30; i++) q.update(1 / 60.); }
            case "pause" -> { smalls = Integer.parseInt(v[0]); mouse = v[1]; calls = v[2].equals("new"); if (v.length > 3) open = Double.parseDouble(v[3]); over = "pause"; }
            case "bar" -> { done = Double.parseDouble(v[0]); busy = done >= 1; }
            case "hover" -> show.hover(true);
            case "wait" -> step(Double.parseDouble(v[0]));
            case "clock" -> { show.clock = Double.parseDouble(v[0]); show.update(0); }
            case "size" -> size(Integer.parseInt(v[0].split("x")[0]), Integer.parseInt(v[0].split("x")[1]));
            case "eye" -> { show.eye.set(Float.parseFloat(v[0]), Float.parseFloat(v[1]), Float.parseFloat(v[2])); show.look.set(Float.parseFloat(v[3]), Float.parseFloat(v[4]), Float.parseFloat(v[5])); if (v.length > 6) show.fov = Double.parseDouble(v[6]); }
            case "shot" -> { draw(live, .05); ByteBuffer b = read(); save(out.resolve(v[0] + ".png"), b, W, H); MemoryUtil.memFree(b); }
            case "sheet" -> {
                int n = Integer.parseInt(v[1]), cols = v.length > 3 ? Integer.parseInt(v[3]) : 4, rows = (n + cols - 1) / cols;
                ByteBuffer big = MemoryUtil.memCalloc(W * cols * H * rows * 3);
                for (int i = 0; i < n; i++) {
                    draw(live, .05);
                    ByteBuffer b = read();
                    int cx = i % cols, cy = rows - 1 - i / cols;
                    for (int y = 0; y < H; y++) MemoryUtil.memCopy(MemoryUtil.memAddress(b, y * W * 3), MemoryUtil.memAddress(big, ((cy * H + y) * W * cols + cx * W) * 3), W * 3L);
                    MemoryUtil.memFree(b);
                    step(Double.parseDouble(v[2]));
                }
                save(out.resolve(v[0] + ".png"), big, W * cols, H * rows);
                MemoryUtil.memFree(big);
            }
            case "beside" -> { int n = Integer.parseInt(v[1]), who = Integer.parseInt(v[3]); beside = () -> show.beside(who, Double.parseDouble(v[4]), Double.parseDouble(v[5]), Double.parseDouble(v[6]), 70); run("sheet:" + v[0] + "," + n + "," + v[2] + "," + (v.length > 7 ? v[7] : "6"), live); beside = null; }
            case "film" -> {
                Process p = new ProcessBuilder("ffmpeg", "-y", "-v", "error", "-f", "rawvideo", "-pix_fmt", "rgb24", "-s", W + "x" + H, "-r", "60", "-i", "-", "-vf", "vflip", "-pix_fmt", "yuv420p", "-crf", "20", out.resolve(v[0] + ".mp4").toString()).redirectErrorStream(true).start();
                byte[] row = new byte[W * H * 3];
                for (int i = 0; i < Double.parseDouble(v[1]) * 60; i++) { show.update(1 / 60.); draw(live, 1 / 60.); ByteBuffer b = read(); b.get(row); p.getOutputStream().write(row); MemoryUtil.memFree(b); }
                p.getOutputStream().close();
                p.waitFor();
            }
            case "loop" -> {   // loop:name,fps,seconds : pictures without loss, for the animation of the first window
                int fps = Integer.parseInt(v[1]); show.still = true;
                Process p = new ProcessBuilder("ffmpeg", "-y", "-v", "error", "-f", "rawvideo", "-pix_fmt", "rgb24", "-s", W + "x" + H, "-r", v[1], "-i", "-", "-vf", "vflip", "-plays", "0", "-f", "apng", "-pred", "mixed", out.resolve(v[0] + ".apng").toString()).redirectErrorStream(true).inheritIO().redirectInput(ProcessBuilder.Redirect.PIPE).start();
                byte[] row = new byte[W * H * 3];
                for (int i = 0; i < Double.parseDouble(v[2]) * fps; i++) { draw(live, 0); ByteBuffer b = read(); b.get(row); p.getOutputStream().write(row); MemoryUtil.memFree(b); for (int q = 0; q < 4; q++) show.update(1. / fps / 4); }
                p.getOutputStream().close();
                p.waitFor();
            }
            case "plate" -> { show.cut(Show.Place.LOADING); show.update(0); int pw = 2400, ph = 1420; ByteBuffer b = stage.makePlate(show, pw, ph, atlas); save(res.resolve("textures/yard.jpg"), b, pw, ph); System.out.println("still picture " + Files.size(res.resolve("textures/yard.jpg")) / 1024 + " KB"); }
            case "time" -> { glFinish(); long t = System.nanoTime(); for (int i = 0; i < 200; i++) { show.update(1 / 60.); draw(live, 1 / 60.); } glFinish(); System.out.printf("%.2f ms per picture at %dx%d%n", (System.nanoTime() - t) / 2e8, W, H); }
            default -> System.out.println("? " + c);
        }
        int e = glGetError();
        if (e != 0) System.out.println(c + ": GL error " + Integer.toHexString(e));
    }
}
