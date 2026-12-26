package dev.skm4.menu.stage;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.function.Function;

import static org.lwjgl.opengl.GL32C.*;

/** Draws the school with the graphics card. Only plain OpenGL 3.2, nothing of the game, so the same code also runs in the test bench. */
public final class Stage {
    public static final Vector3f SUN = new Vector3f(.46f, .62f, .64f).normalize(), HALL_SUN = new Vector3f(.42f, .62f, -.66f).normalize();
    public static final float[] SUN_COLOUR = {2.6f, 2.08f, 1.5f};
    private static final String[] ATTRIBUTES = {"aPos", "aUv", "aNor", "aTint", "aAmb", "aLamp"};
    private static final int MAX_INDEX_QUADS = 1 << 18;

    /** Everything baked for the live school. Made on a background thread, handed over with upload(). */
    public static final class Baked {
        public Baker.Mesh yard, hall;
        public Baker yardLight, hallLight;
        public Props props;
    }

    private int block, shadow, ground, sky, plateIn, plateOut, down, up, fin, copy;
    private int full, fullVao, index, actorsVbo, actorsVao, propsVbo, propsVao, groundVbo, groundVao, skins, plate, plateW, plateH;
    private final int[] meshVbo = new int[2], meshVao = new int[2];
    private Baked baked;
    private long uploaded;
    private boolean ready;
    private Gl.Shadow sunMap, hallMap, near;
    private final Matrix4f sunM = new Matrix4f(), hallM = new Matrix4f(), nearM = new Matrix4f(), projection = new Matrix4f(), vp = new Matrix4f(), inv = new Matrix4f();
    private int w, h, samples, msFbo, msColour, msDepth;
    private Gl.Target scene, last;
    private Gl.Target[] bloom;
    private final Stream actors = new Stream(), props = new Stream();
    private double fade, fadeFor = .25;
    private boolean haveLast;
    /** 1 = as sharp as the window. Lower on slow computers. */
    public double sharpness = 1;
    public int antialias = 4;
    /** Darkening: left side strength, width of it, whole picture. */
    public float shadeLeft, shadeWidth = .6f, shadeAll;
    /** 0 = still picture, 1 = live school, for the change from one to the other. */
    public double live;

    /* ---------- set up ---------- */

    /** skins: 256 x 256 RGBA with both skins and a white spot. */
    public void init(ByteBuffer skinPixels) { try (Gl.Guard g = new Gl.Guard()) { setUp(skinPixels); } }

    private void setUp(ByteBuffer skinPixels) {
        block = Gl.program(Shaders.BLOCK_V, Shaders.BLOCK_F, ATTRIBUTES);
        shadow = Gl.program(Shaders.BLOCK_V, Shaders.SHADOW_F, ATTRIBUTES);
        ground = Gl.program(Shaders.BLOCK_V, Shaders.GROUND_F, ATTRIBUTES);
        sky = Gl.program(Shaders.FULL_V, Shaders.SKY_F, "aPos");
        plateIn = Gl.program(Shaders.FULL_V, Shaders.PLATE_F, "aPos");
        plateOut = Gl.program(Shaders.FULL_V, Shaders.PLATE_OUT_F, "aPos");
        down = Gl.program(Shaders.FULL_V, Shaders.DOWN_F, "aPos");
        up = Gl.program(Shaders.FULL_V, Shaders.UP_F, "aPos");
        fin = Gl.program(Shaders.FULL_V, Shaders.FINAL_F, "aPos");
        copy = Gl.program(Shaders.FULL_V, Shaders.COPY_F, "aPos");
        fullVao = glGenVertexArrays();
        glBindVertexArray(fullVao);
        full = glGenBuffers();
        glBindBuffer(GL_ARRAY_BUFFER, full);
        glBufferData(GL_ARRAY_BUFFER, new float[] {-1, -1, 3, -1, -1, 3}, GL_STATIC_DRAW);
        glEnableVertexAttribArray(0);
        glVertexAttribPointer(0, 2, GL_FLOAT, false, 0, 0);
        glBindVertexArray(0);
        index = glGenBuffers();
        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, index);
        IntBuffer q = MemoryUtil.memAllocInt(MAX_INDEX_QUADS * 6);
        for (int i = 0; i < MAX_INDEX_QUADS; i++) q.put(i * 4).put(i * 4 + 1).put(i * 4 + 2).put(i * 4).put(i * 4 + 2).put(i * 4 + 3);
        glBufferData(GL_ELEMENT_ARRAY_BUFFER, q.flip(), GL_STATIC_DRAW);
        MemoryUtil.memFree(q);
        actorsVbo = glGenBuffers(); actorsVao = layout(actorsVbo);
        propsVbo = glGenBuffers(); propsVao = layout(propsVbo);
        groundVbo = glGenBuffers(); groundVao = layout(groundVbo);
        ByteBuffer g = MemoryUtil.memCalloc(Baker.STRIDE * 4);
        float[] no = new float[3];
        Baker.put(g, -30, 0, -1, 0, 0, 0, 1, 0, 0, 0, 0, no, 1, no, 0); Baker.put(g, -30, 0, 26, 0, 0, 0, 1, 0, 0, 0, 0, no, 1, no, 0);
        Baker.put(g, 45, 0, 26, 0, 0, 0, 1, 0, 0, 0, 0, no, 1, no, 0); Baker.put(g, 45, 0, -1, 0, 0, 0, 1, 0, 0, 0, 0, no, 1, no, 0);
        glBindBuffer(GL_ARRAY_BUFFER, groundVbo);
        glBufferData(GL_ARRAY_BUFFER, g.flip(), GL_STATIC_DRAW);
        MemoryUtil.memFree(g);
        skins = Gl.texture(GL_RGBA8, 256, 256, GL_RGBA, GL_UNSIGNED_BYTE, skinPixels, GL_NEAREST);
        near = new Gl.Shadow(1024);
    }

    private int layout(int vbo) {
        int vao = glGenVertexArrays();
        glBindVertexArray(vao);
        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, index);
        for (int i = 0; i < 6; i++) glEnableVertexAttribArray(i);
        glVertexAttribPointer(0, 3, GL_FLOAT, false, Baker.STRIDE, 0);
        glVertexAttribPointer(1, 2, GL_FLOAT, false, Baker.STRIDE, 12);
        glVertexAttribPointer(2, 4, GL_BYTE, true, Baker.STRIDE, 20);
        glVertexAttribPointer(3, 4, GL_UNSIGNED_BYTE, true, Baker.STRIDE, 24);
        glVertexAttribPointer(4, 4, GL_UNSIGNED_BYTE, true, Baker.STRIDE, 28);
        glVertexAttribPointer(5, 4, GL_UNSIGNED_BYTE, true, Baker.STRIDE, 32);
        glBindVertexArray(0);
        return vao;
    }

    /** The still picture of the loading screen, RGB. */
    public void plate(ByteBuffer rgb, int width, int height) {
        try (Gl.Guard g = new Gl.Guard()) { plate = Gl.texture(GL_RGB8, width, height, GL_RGB, GL_UNSIGNED_BYTE, rgb, GL_LINEAR); }
        plateW = width; plateH = height;
    }

    public boolean hasPlate() { return plate != 0; }
    public boolean ready() { return ready; }

    /** Takes the finished school. It reaches the graphics card in small pieces, so that no picture is late. */
    public void take(Baked b) { try (Gl.Guard g = new Gl.Guard()) { store(b); } }

    private void store(Baked b) {
        dropMesh();
        baked = b;
        uploaded = 0;
        ready = false;
        Baker.Mesh[] m = {b.yard, b.hall};
        for (int i = 0; i < 2; i++) {
            meshVbo[i] = glGenBuffers();
            meshVao[i] = layout(meshVbo[i]);
            glBindBuffer(GL_ARRAY_BUFFER, meshVbo[i]);
            glBufferData(GL_ARRAY_BUFFER, m[i].data.remaining(), GL_STATIC_DRAW);
        }
    }

    /** Sends the next piece. True when the live school can be drawn. */
    private void feed(int atlas) {
        if (ready || baked == null) return;
        long budget = 1 << 20, skip = uploaded;
        Baker.Mesh[] m = {baked.yard, baked.hall};
        for (int i = 0; i < 2 && budget > 0; i++) {
            int size = m[i].data.limit();
            if (skip >= size) { skip -= size; continue; }
            int n = (int) Math.min(budget, size - skip);
            glBindBuffer(GL_ARRAY_BUFFER, meshVbo[i]);
            glBufferSubData(GL_ARRAY_BUFFER, skip, m[i].data.slice((int) skip, n));
            uploaded += n; budget -= n; skip = 0;
        }
        if (budget == 0) return;
        glBindBuffer(GL_ARRAY_BUFFER, 0);
        release(baked);
        shadows(atlas);
        ready = true;
    }

    private static void release(Baked b) { b.yard.free(); b.hall.free(); }

    /** The shadows of the school itself never change, so they are drawn once. */
    private void shadows(int atlas) {
        sunMap = new Gl.Shadow(3072);
        hallMap = new Gl.Shadow(1536);
        light(sunM, SUN, 2, 4, -8, 46);
        light(hallM, HALL_SUN, -7.5f, 7, -10, 20);
        for (int i = 0; i < 2; i++) {
            Gl.Shadow s = i == 0 ? sunMap : hallMap;
            begin(s);
            glUseProgram(shadow);
            matrix(shadow, "uVP", i == 0 ? sunM : hallM);
            uniform(shadow, "uMove", 0, 0, 0); uniform(shadow, "uTime", 0f); uniform(shadow, "uTex", 0);
            glActiveTexture(GL_TEXTURE0);
            glBindTexture(GL_TEXTURE_2D, atlas);
            if (i == 0) for (int k = 0; k < 3; k++) mesh(0, 0, k); else for (int k = -1; k <= 1; k++) { uniform(shadow, "uMove", k * 32, 0, 0); mesh(1, 0, 0); }
        }
    }

    private static void light(Matrix4f m, Vector3f sun, float x, float y, float z, float r) {
        m.identity().ortho(-r, r, -r, r, 1, 260).lookAt(x + sun.x * 130, y + sun.y * 130, z + sun.z * 130, x, y, z, 0, 1, 0);
    }

    private static void begin(Gl.Shadow s) {
        glBindFramebuffer(GL_FRAMEBUFFER, s.fbo);
        glViewport(0, 0, s.size, s.size);
        glEnable(GL_DEPTH_TEST);
        glDepthFunc(GL_LEQUAL);
        glDepthMask(true);
        glEnable(GL_POLYGON_OFFSET_FILL);
        glPolygonOffset(1.5f, 3);
        glClear(GL_DEPTH_BUFFER_BIT);
        glDisable(GL_BLEND);
    }

    private void mesh(int which, int clear, int piece) {
        Baker.Mesh m = which == 0 ? baked.yard : baked.hall;
        int pieces = m.first.length / 2, i = piece + clear * pieces;
        if (m.count[i] == 0) return;
        glBindVertexArray(meshVao[which]);
        quads(m.first[i], m.count[i]);
    }

    private static void quads(int first, int count) {
        for (int n; count > 0; count -= n, first += n) { n = Math.min(count, MAX_INDEX_QUADS); glDrawElementsBaseVertex(GL_TRIANGLES, n * 6, GL_UNSIGNED_INT, 0, first * 4); }
    }

    /* ---------- picture buffers ---------- */

    private void size(int width, int height) {
        // more pixels than this cost a lot and add nothing on a screen
        double k = Math.min(sharpness, Math.sqrt(2560. * 1440 / Math.max(1, (double) width * height)));
        k = Math.min(1, Math.max(.4, k));
        int nw = Math.max(16, (int) Math.round(width * k)), nh = Math.max(16, (int) Math.round(height * k));
        if (nw == w && nh == h && samples == antialias) return;
        dropBuffers();
        w = nw; h = nh; samples = antialias;
        scene = new Gl.Target(w, h, GL_RGBA16F, GL_LINEAR);
        last = new Gl.Target(w, h, GL_RGBA8, GL_LINEAR);
        bloom = new Gl.Target[4];
        for (int i = 0; i < 4; i++) bloom[i] = new Gl.Target(Math.max(2, w >> i + 1), Math.max(2, h >> i + 1), GL_R11F_G11F_B10F, GL_LINEAR);
        int max = Math.min(samples, glGetInteger(GL_MAX_SAMPLES));
        msFbo = glGenFramebuffers();
        glBindFramebuffer(GL_FRAMEBUFFER, msFbo);
        msColour = glGenRenderbuffers();
        glBindRenderbuffer(GL_RENDERBUFFER, msColour);
        glRenderbufferStorageMultisample(GL_RENDERBUFFER, max, GL_RGBA16F, w, h);
        glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_RENDERBUFFER, msColour);
        msDepth = glGenRenderbuffers();
        glBindRenderbuffer(GL_RENDERBUFFER, msDepth);
        glRenderbufferStorageMultisample(GL_RENDERBUFFER, max, GL_DEPTH_COMPONENT24, w, h);
        glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_RENDERBUFFER, msDepth);
        glBindRenderbuffer(GL_RENDERBUFFER, 0);
        Gl.check();
        haveLast = false;
    }

    private void dropBuffers() {
        if (scene == null) return;
        scene.free(); last.free();
        for (Gl.Target b : bloom) b.free();
        glDeleteFramebuffers(msFbo); glDeleteRenderbuffers(msColour); glDeleteRenderbuffers(msDepth);
        scene = null; w = h = 0;
        haveLast = false; fade = 0;
    }

    private void dropMesh() {
        if (baked == null) return;
        baked.yard.free(); baked.hall.free();
        for (int i = 0; i < 2; i++) { glDeleteBuffers(meshVbo[i]); glDeleteVertexArrays(meshVao[i]); }
        if (sunMap != null) { sunMap.free(); hallMap.free(); sunMap = hallMap = null; }
        baked = null; ready = false;
    }

    /** In the world the menu needs no graphics memory. Only the finished school stays (8 MB), so that it is there at once after leaving. */
    public void rest() { try (Gl.Guard g = new Gl.Guard()) { dropBuffers(); if (sunMap != null) { sunMap.free(); hallMap.free(); sunMap = hallMap = null; } } }
    /** The block textures have moved: the school has to be built again. Until then there is only the still picture. */
    public void forget() { try (Gl.Guard g = new Gl.Guard()) { dropMesh(); } live = 0; }
    /** The still picture is only needed while the game starts. */
    public void dropPlate() { if (plate != 0) glDeleteTextures(plate); plate = 0; }

    /** The next pictures blend over from the present one, for changes of place without a trip. */
    public void blend(double seconds) { if (haveLast) { fade = 1; fadeFor = seconds; } }

    /* ---------- one picture ---------- */

    private static final float[] OPEN = new float[21];
    static { for (int f = 0; f < 6; f++) { float[] c = f == 3 ? new float[] {.62f, .74f, .92f} : f == 2 ? new float[] {.62f, .5f, .36f} : f == 5 ? new float[] {.78f, .78f, .8f} : new float[] {.62f, .62f, .64f}; System.arraycopy(c, 0, OPEN, f * 3, 3); } }

    /** Draws the show into the picture buffer that is active, over its whole viewport. atlas: block texture of the game, 0 while it is not there yet. */
    public void draw(Show show, int width, int height, int atlas, float lod, double dt) {
        if (width < 2 || height < 2) return;
        try (Gl.Guard guard = new Gl.Guard()) {
            size(width, height);
            if (atlas != 0) feed(atlas);
            if (atlas != 0 && ready && sunMap == null) shadows(atlas);
            boolean school = ready && atlas != 0, still = !school || live < 1 && plate != 0;
            if (school) live = plate == 0 ? 1 : Math.min(1, live + dt / .5);
            show.view(w, h, projection, vp);
            // everything that moves
            Function<Vector3f, float[]> probe = !school ? p -> OPEN : p -> show.inside ? baked.hallLight.probe(p.x - show.piece * 32 - 32 * Math.floor((p.x - show.piece * 32 + 23) / 32), p.y, p.z) : baked.yardLight.probe(p.x, p.y, p.z);
            if (school && show.inside) probe = p -> p.x > 9 && show.piece == 0 ? baked.yardLight.probe(p.x, p.y, p.z) : baked.hallLight.probe(Calc.mod(p.x + 23, 32) - 23, p.y, p.z);
            actors.clear();
            if (!forPlate) show.actors(actors, probe, school);
            props.clear();
            if (school) show.blocks(props, baked.props, probe);
            fill(actorsVbo, actors);
            fill(propsVbo, props);
            boolean hallSun = show.inside && (show.runnerX() < 8.5 || show.piece > 0);
            Vector3f sun = hallSun ? HALL_SUN : SUN;
            nearLight(show, sun);
            begin(near);
            glUseProgram(shadow);
            matrix(shadow, "uVP", nearM);
            uniform(shadow, "uMove", 0, 0, 0); uniform(shadow, "uTime", 0f); uniform(shadow, "uTex", 0);
            glActiveTexture(GL_TEXTURE0);
            glBindTexture(GL_TEXTURE_2D, skins);
            glBindVertexArray(actorsVao);
            quads(0, actors.quads());
            if (school) { glBindTexture(GL_TEXTURE_2D, atlas); glBindVertexArray(propsVao); quads(0, props.quads()); }
            glDisable(GL_POLYGON_OFFSET_FILL);

            // the picture itself
            glBindFramebuffer(GL_FRAMEBUFFER, msFbo);
            glViewport(0, 0, w, h);
            glDepthMask(true);
            glClearColor(.5f, .7f, .9f, 1);
            glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
            glDisable(GL_DEPTH_TEST);
            if (school) {
                glUseProgram(sky);
                matrix(sky, "uInv", vp.invert(inv));
                uniform(sky, "uEye", show.eye.x + show.piece * 32, show.eye.y, show.eye.z);
                uniform(sky, "uSun", SUN.x, SUN.y, SUN.z);
                uniform(sky, "uTime", (float) (show.clock % 3600));
                screen();
                glEnable(GL_DEPTH_TEST);
                lit(block, show, sun, atlas, lod, school);
                if (show.inside) {
                    sunOf(false);
                    if (show.piece == 0) mesh(0, 0, 1);
                    land(show);
                    sunOf(true);
                    hall(show, 0);
                } else for (int k = 0; k < 3; k++) mesh(0, 0, k);
                sunOf(hallSun);
                glBindVertexArray(propsVao);
                quads(0, props.quads());
            }
            if (still) {
                glDisable(GL_DEPTH_TEST);
                if (school) { glEnable(GL_BLEND); glBlendFunc(GL_CONSTANT_ALPHA, GL_ONE_MINUS_CONSTANT_ALPHA); glBlendColor(0, 0, 0, (float) (1 - Calc.ss(0, 1, live))); }
                if (plate != 0) plate(show);
                if (!school) {
                    // shadow of the runners on the ground of the still picture
                    lit(ground, show, sun, skins, 0, false);
                    glEnable(GL_BLEND);
                    glBlendFunc(GL_DST_COLOR, GL_ZERO);
                    glBindVertexArray(groundVao);
                    quads(0, 1);
                }
                glDisable(GL_BLEND);
                glEnable(GL_DEPTH_TEST);
            }
            lit(block, show, sun, skins, 0, school);
            if (school) sunOf(hallSun);
            glBindVertexArray(actorsVao);
            quads(0, actors.quads());
            if (school) {
                glEnable(GL_BLEND);
                glBlendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE);
                glDepthMask(false);
                lit(block, show, sun, atlas, lod, true);
                uniform(block, "uClear", 1f);
                if (show.inside) { sunOf(false); if (show.piece == 0) mesh(0, 1, 1); sunOf(true); hall(show, 1); } else { mesh(0, 1, 0); mesh(0, 1, 1); }
                glDepthMask(true);
                glDisable(GL_BLEND);
            }
            glDisable(GL_SAMPLE_ALPHA_TO_COVERAGE);
            glDisable(GL_DEPTH_TEST);
            glBindFramebuffer(GL_READ_FRAMEBUFFER, msFbo);
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, scene.fbo);
            glBlitFramebuffer(0, 0, w, h, 0, 0, w, h, GL_COLOR_BUFFER_BIT, GL_NEAREST);
            if (!forPlate) finish(show, guard, width, height, dt);
        }
    }

    private void nearLight(Show show, Vector3f sun) {
        Vector3f c = show.focus();
        float r = 5.5f;
        nearM.identity().ortho(-r, r, -r, r, 1, 60).lookAt(c.x + sun.x * 30, c.y + sun.y * 30, c.z + sun.z * 30, c.x, c.y, c.z, 0, 1, 0);
    }

    private void hall(Show show, int clear) {
        int at = (int) Math.floor((show.eye.x + show.piece * 32 + 23) / 32);
        for (int k = at - 1; k <= Math.min(show.piece, at + 1); k++) { uniform(block, "uMove", k * 32, 0, 0); hallShift(k * 32); mesh(1, clear, 0); }
        uniform(block, "uMove", 0, 0, 0);
        hallShift(0);
    }
    /** The hills behind the hall come again every 128 blocks. */
    private void land(Show show) {
        double away = show.piece * 32.;
        int k = (int) Math.floor((show.eye.x + 64) / 128);
        for (int i = k - 1; i <= k + 1; i++) { uniform(block, "uMove", (float) (i * 128 + away), 0, 0); mesh(0, 0, 2); }
        uniform(block, "uMove", 0, 0, 0);
    }
    private final Matrix4f shifted = new Matrix4f();
    private void hallShift(float x) { matrix(block, "uShadowM", hallM.translate(-x, 0, 0, shifted)); }

    private void sunOf(boolean hall) {
        glActiveTexture(GL_TEXTURE1);
        glBindTexture(GL_TEXTURE_2D, hall ? hallMap.tex : sunMap.tex);
        glActiveTexture(GL_TEXTURE0);
        matrix(block, "uShadowM", hall ? hallM : sunM);
        Vector3f s = hall ? HALL_SUN : SUN;
        uniform(block, "uSun", s.x, s.y, s.z);
        uniform(block, "uTexel", 1f / (hall ? hallMap.size : sunMap.size));
    }

    /** Settings that the lit shaders share. */
    private void lit(int p, Show show, Vector3f sun, int texture, float lod, boolean school) {
        glUseProgram(p);
        glEnable(GL_SAMPLE_ALPHA_TO_COVERAGE);
        if (p == ground) glDisable(GL_SAMPLE_ALPHA_TO_COVERAGE);
        glActiveTexture(GL_TEXTURE2);
        glBindTexture(GL_TEXTURE_2D, near.tex);
        glActiveTexture(GL_TEXTURE1);
        glBindTexture(GL_TEXTURE_2D, school ? sunMap.tex : near.tex);
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, texture);
        matrix(p, "uVP", vp);
        matrix(p, "uShadowM", school ? sunM : nearM);
        matrix(p, "uNearM", nearM);
        uniform(p, "uTex", 0); uniform(p, "uShadow", 1); uniform(p, "uNear", 2);
        uniform(p, "uMove", 0, 0, 0);
        uniform(p, "uTime", (float) (show.clock % 3600));
        uniform(p, "uSun", sun.x, sun.y, sun.z);
        uniform(p, "uSunCol", SUN_COLOUR[0], SUN_COLOUR[1], SUN_COLOUR[2]);
        uniform(p, "uTexel", school ? 1f / sunMap.size : .0013f);
        uniform(p, "uEye", show.eye.x + show.piece * 32, show.eye.y, show.eye.z);
        uniform(p, "uHaze", show.inside ? 0f : .0042f);
        uniform(p, "uClear", 0f);
        uniform(p, "uLod", lod);
        if (p == block) uniform(p, "uCrest", texture == skins ? 1f : 0f);
    }

    /** Half angles of the still picture: 21:9 wide and 5:4 high windows both fit in. */
    public static final double PLATE_WIDE = 2.4, PLATE_HIGH = 1.42;

    private void plate(Show show) {
        double wide = (double) w / h, t = Math.tan(Math.toRadians(show.fov) / 2), base = Math.tan(Math.toRadians(40) / 2);
        double th = wide < 16 / 9. ? t * 16 / 9. / wide : t, tw = th * wide;
        double pw = tw / (base * PLATE_WIDE), ph = th / (base * PLATE_HIGH);
        glUseProgram(plateIn);
        uniform(plateIn, "uTex", 0);
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, plate);
        glUniform4f(glGetUniformLocation(plateIn, "uPart"), (float) (.5 - pw / 2), (float) (.5 - ph / 2), (float) pw, (float) ph);
        screen();
    }

    private void finish(Show show, Gl.Guard guard, int width, int height, double dt) {
        glActiveTexture(GL_TEXTURE0);
        glUseProgram(down);
        uniform(down, "uTex", 0);
        for (int i = 0; i < bloom.length; i++) {
            Gl.Target from = i == 0 ? scene : bloom[i - 1], to = bloom[i];
            into(to);
            glBindTexture(GL_TEXTURE_2D, from.tex);
            glUniform2f(glGetUniformLocation(down, "uStep"), 1f / from.w, 1f / from.h);
            uniform(down, "uFirst", i == 0 ? 1f : 0f);
            screen();
        }
        glUseProgram(up);
        uniform(up, "uTex", 0);
        glEnable(GL_BLEND);
        glBlendFunc(GL_ONE, GL_ONE);
        for (int i = bloom.length - 1; i > 0; i--) {
            into(bloom[i - 1]);
            glBindTexture(GL_TEXTURE_2D, bloom[i].tex);
            glUniform2f(glGetUniformLocation(up, "uStep"), 1f / bloom[i].w, 1f / bloom[i].h);
            screen();
        }
        glDisable(GL_BLEND);
        if (fade > 0) fade = Math.max(0, fade - dt / fadeFor);
        glBindFramebuffer(GL_FRAMEBUFFER, guard.target());
        glViewport(0, 0, width, height);
        glUseProgram(fin);
        glActiveTexture(GL_TEXTURE2);
        glBindTexture(GL_TEXTURE_2D, last.tex);
        glActiveTexture(GL_TEXTURE1);
        glBindTexture(GL_TEXTURE_2D, bloom[0].tex);
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, scene.tex);
        uniform(fin, "uTex", 0); uniform(fin, "uBloom", 1); uniform(fin, "uOld", 2);
        uniform(fin, "uFade", (float) Calc.ss(0, 1, fade)); uniform(fin, "uBright", (float) show.bright);
        glUniform4f(glGetUniformLocation(fin, "uShade"), shadeLeft, shadeWidth, shadeAll, 0);
        screen();
        if (fade <= 0) {
            glBindFramebuffer(GL_READ_FRAMEBUFFER, guard.target());
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, last.fbo);
            glBlitFramebuffer(0, 0, width, height, 0, 0, w, h, GL_COLOR_BUFFER_BIT, GL_LINEAR);
            haveLast = true;
        }
    }

    private boolean forPlate;

    /** For the test bench: makes the still picture of the loading screen, without runners, bottom row first. Needs the live school. */
    public ByteBuffer makePlate(Show show, int width, int height, int atlas) {
        forPlate = true;
        double base = Math.tan(Math.toRadians(40) / 2) * PLATE_HIGH, wide = (double) width / height;
        show.fov = Math.toDegrees(2 * Math.atan(wide < 16 / 9. ? base * wide * 9 / 16 : base));
        draw(show, width, height, atlas, 0, 0);
        forPlate = false;
        Gl.Target t = new Gl.Target(width, height, GL_RGBA8, GL_NEAREST);
        into(t);
        glUseProgram(plateOut);
        uniform(plateOut, "uTex", 0);
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, scene.tex);
        screen();
        ByteBuffer out = MemoryUtil.memAlloc(width * height * 3);
        glPixelStorei(GL_PACK_ALIGNMENT, 1);
        glReadPixels(0, 0, width, height, GL_RGB, GL_UNSIGNED_BYTE, out);
        t.free();
        return out;
    }

    private void into(Gl.Target t) { glBindFramebuffer(GL_FRAMEBUFFER, t.fbo); glViewport(0, 0, t.w, t.h); }
    private void screen() { glBindVertexArray(fullVao); glDrawArrays(GL_TRIANGLES, 0, 3); }

    private static void fill(int vbo, Stream s) {
        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        glBufferData(GL_ARRAY_BUFFER, s.data.duplicate().order(s.data.order()).flip(), GL_STREAM_DRAW);
    }

    private static void uniform(int p, String n, float v) { glUniform1f(glGetUniformLocation(p, n), v); }
    private static void uniform(int p, String n, int v) { glUniform1i(glGetUniformLocation(p, n), v); }
    private static void uniform(int p, String n, float x, float y, float z) { glUniform3f(glGetUniformLocation(p, n), x, y, z); }
    private static void matrix(int p, String n, Matrix4f m) {
        try (MemoryStack s = MemoryStack.stackPush()) { glUniformMatrix4fv(glGetUniformLocation(p, n), false, m.get(s.mallocFloat(16))); }
    }
}
