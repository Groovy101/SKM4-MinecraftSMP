package dev.skm4.menu.stage;

import org.lwjgl.opengl.GL32C;
import org.lwjgl.opengl.GL33C;
import org.lwjgl.opengl.GL;

import java.nio.ByteBuffer;

import static org.lwjgl.opengl.GL32C.*;

/** Thin helpers over OpenGL 3.2. */
public final class Gl {
    private Gl() {}

    static int program(String vs, String fs, String... attributes) {
        int p = glCreateProgram(), a = shader(GL_VERTEX_SHADER, vs), b = shader(GL_FRAGMENT_SHADER, fs);
        glAttachShader(p, a);
        glAttachShader(p, b);
        for (int i = 0; i < attributes.length; i++) glBindAttribLocation(p, i, attributes[i]);
        glBindFragDataLocation(p, 0, "o");
        glLinkProgram(p);
        String log = glGetProgramInfoLog(p);
        glDeleteShader(a);
        glDeleteShader(b);
        if (glGetProgrami(p, GL_LINK_STATUS) == 0) throw new IllegalStateException("menu shader does not link: " + log);
        return p;
    }

    private static int shader(int type, String source) {
        int s = glCreateShader(type);
        glShaderSource(s, "#version 150\n" + source);
        glCompileShader(s);
        if (glGetShaderi(s, GL_COMPILE_STATUS) == 0) throw new IllegalStateException("menu shader does not compile: " + glGetShaderInfoLog(s));
        return s;
    }

    static int texture(int format, int w, int h, int layout, int type, ByteBuffer data, int filter) {
        int t = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, t);
        glPixelStorei(GL_UNPACK_ALIGNMENT, 1);
        glTexImage2D(GL_TEXTURE_2D, 0, format, w, h, 0, layout, type, data);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, filter);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, filter);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAX_LEVEL, 0);
        return t;
    }

    /** A picture that can be drawn into. */
    static final class Target {
        final int fbo, tex, w, h;
        Target(int w, int h, int format, int filter) {
            this.w = w; this.h = h;
            tex = texture(format, w, h, GL_RGBA, GL_FLOAT, null, filter);
            fbo = glGenFramebuffers();
            glBindFramebuffer(GL_FRAMEBUFFER, fbo);
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, tex, 0);
            check();
        }
        void free() { glDeleteFramebuffers(fbo); glDeleteTextures(tex); }
    }

    static void check() {
        int s = glCheckFramebufferStatus(GL_FRAMEBUFFER);
        if (s != GL_FRAMEBUFFER_COMPLETE) throw new IllegalStateException("menu picture buffer not usable: " + Integer.toHexString(s));
    }

    /** Shadow map: depth only, compared by the graphics card. */
    static final class Shadow {
        final int fbo, tex, size;
        Shadow(int size) {
            this.size = size;
            tex = texture(GL_DEPTH_COMPONENT24, size, size, GL_DEPTH_COMPONENT, GL_FLOAT, null, GL_LINEAR);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_COMPARE_MODE, GL_COMPARE_REF_TO_TEXTURE);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_COMPARE_FUNC, GL_LEQUAL);
            fbo = glGenFramebuffers();
            glBindFramebuffer(GL_FRAMEBUFFER, fbo);
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_TEXTURE_2D, tex, 0);
            glDrawBuffer(GL_NONE);
            glReadBuffer(GL_NONE);
            check();
        }
        void free() { glDeleteFramebuffers(fbo); glDeleteTextures(tex); }
    }

    /** Remembers everything that the stage changes and puts it back, because the game keeps its own copy of these settings. */
    static final class Guard implements AutoCloseable {
        private static final int[] SWITCH = {GL_BLEND, GL_DEPTH_TEST, GL_CULL_FACE, GL_SCISSOR_TEST, GL_POLYGON_OFFSET_FILL, GL_STENCIL_TEST, GL_COLOR_LOGIC_OP, GL_SAMPLE_ALPHA_TO_COVERAGE, GL_FRAMEBUFFER_SRGB};
        private static final int UNITS = 6;
        private final boolean[] on = new boolean[SWITCH.length];
        private final int[] view = new int[4], tex = new int[UNITS], sampler = new int[UNITS], bool = new int[4], unpack = new int[4];
        private final float[] clear = new float[4], offset = new float[2];
        private final int program, vao, buffer, draw, read, unit, srcRgb, dstRgb, srcA, dstA, eqRgb, eqA, depthFunc, pixelBuffer, polygon;
        private final boolean depthMask, samplers = GL.getCapabilities().OpenGL33 || GL.getCapabilities().GL_ARB_sampler_objects;

        Guard() {
            for (int i = 0; i < on.length; i++) on[i] = glIsEnabled(SWITCH[i]);
            program = glGetInteger(GL_CURRENT_PROGRAM);
            vao = glGetInteger(GL_VERTEX_ARRAY_BINDING);
            buffer = glGetInteger(GL_ARRAY_BUFFER_BINDING);
            draw = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
            read = glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
            unit = glGetInteger(GL_ACTIVE_TEXTURE);
            srcRgb = glGetInteger(GL_BLEND_SRC_RGB); dstRgb = glGetInteger(GL_BLEND_DST_RGB); srcA = glGetInteger(GL_BLEND_SRC_ALPHA); dstA = glGetInteger(GL_BLEND_DST_ALPHA);
            eqRgb = glGetInteger(GL_BLEND_EQUATION_RGB); eqA = glGetInteger(GL_BLEND_EQUATION_ALPHA);
            depthFunc = glGetInteger(GL_DEPTH_FUNC);
            depthMask = glGetBoolean(GL_DEPTH_WRITEMASK);
            pixelBuffer = glGetInteger(GL_PIXEL_UNPACK_BUFFER_BINDING);
            polygon = glGetInteger(GL_POLYGON_MODE);
            glGetIntegerv(GL_VIEWPORT, view);
            glGetIntegerv(GL_COLOR_WRITEMASK, bool);
            glGetFloatv(GL_COLOR_CLEAR_VALUE, clear);
            offset[0] = glGetFloat(GL_POLYGON_OFFSET_FACTOR); offset[1] = glGetFloat(GL_POLYGON_OFFSET_UNITS);
            unpack[0] = glGetInteger(GL_UNPACK_ALIGNMENT); unpack[1] = glGetInteger(GL_UNPACK_ROW_LENGTH); unpack[2] = glGetInteger(GL_UNPACK_SKIP_PIXELS); unpack[3] = glGetInteger(GL_UNPACK_SKIP_ROWS);
            for (int i = 0; i < UNITS; i++) {
                glActiveTexture(GL_TEXTURE0 + i);
                tex[i] = glGetInteger(GL_TEXTURE_BINDING_2D);
                if (samplers) { sampler[i] = glGetInteger(GL33C.GL_SAMPLER_BINDING); if (sampler[i] != 0) GL33C.glBindSampler(i, 0); }
            }
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER, 0);
            glPixelStorei(GL_UNPACK_ROW_LENGTH, 0); glPixelStorei(GL_UNPACK_SKIP_PIXELS, 0); glPixelStorei(GL_UNPACK_SKIP_ROWS, 0);
            for (int s : SWITCH) glDisable(s);
            glColorMask(true, true, true, true);
            glBlendEquation(GL_FUNC_ADD);
            if (polygon != GL_FILL) glPolygonMode(GL_FRONT_AND_BACK, GL_FILL);
        }

        int target() { return draw; }

        @Override public void close() {
            for (int i = 0; i < UNITS; i++) {
                glActiveTexture(GL_TEXTURE0 + i);
                glBindTexture(GL_TEXTURE_2D, tex[i]);
                if (samplers && sampler[i] != 0) GL33C.glBindSampler(i, sampler[i]);
            }
            glActiveTexture(unit);
            glUseProgram(program);
            glBindVertexArray(vao);
            glBindBuffer(GL_ARRAY_BUFFER, buffer);
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER, pixelBuffer);
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, draw);
            glBindFramebuffer(GL_READ_FRAMEBUFFER, read);
            glBlendFuncSeparate(srcRgb, dstRgb, srcA, dstA);
            glBlendEquationSeparate(eqRgb, eqA);
            glDepthFunc(depthFunc);
            glDepthMask(depthMask);
            glColorMask(bool[0] != 0, bool[1] != 0, bool[2] != 0, bool[3] != 0);
            glClearColor(clear[0], clear[1], clear[2], clear[3]);
            glPolygonOffset(offset[0], offset[1]);
            if (polygon != GL_FILL) glPolygonMode(GL_FRONT_AND_BACK, polygon);
            glPixelStorei(GL_UNPACK_ALIGNMENT, unpack[0]); glPixelStorei(GL_UNPACK_ROW_LENGTH, unpack[1]); glPixelStorei(GL_UNPACK_SKIP_PIXELS, unpack[2]); glPixelStorei(GL_UNPACK_SKIP_ROWS, unpack[3]);
            glViewport(view[0], view[1], view[2], view[3]);
            for (int i = 0; i < on.length; i++) if (on[i]) glEnable(SWITCH[i]); else glDisable(SWITCH[i]);
        }
    }
}
