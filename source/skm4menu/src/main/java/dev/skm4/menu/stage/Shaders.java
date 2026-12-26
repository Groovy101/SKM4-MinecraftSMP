package dev.skm4.menu.stage;

/** The look: warm low sun with soft shadows, blue light from the sky, light thrown back by the walls, glowing lanterns, a little haze. */
final class Shaders {
    private Shaders() {}

    static final String FULL_V = "in vec2 aPos; out vec2 vUv; void main() { vUv = aPos * .5 + .5; gl_Position = vec4(aPos, 0., 1.); }";

    static final String BLOCK_V = """
        in vec3 aPos; in vec2 aUv; in vec4 aNor; in vec4 aTint; in vec4 aAmb; in vec4 aLamp;
        uniform mat4 uVP; uniform vec3 uMove; uniform float uTime;
        out vec3 vP; centroid out vec2 vUv; out vec2 vStep; out vec3 vN; out vec4 vTint; out vec4 vAmb; out vec4 vLamp;
        void main() {
          vec3 p = aPos + uMove;
          float s = aNor.w, w = uTime * 1.6 + p.x * .55 + p.z * .4 + p.y * .3;
          p.x += s * (sin(w) * .11 + sin(w * 2.3 + 1.3) * .04); p.z += s * cos(w * .8) * .06;
          vP = p; vUv = vStep = aUv; vN = aNor.xyz; vTint = aTint; vAmb = aAmb; vLamp = aLamp;
          gl_Position = uVP * vec4(p, 1.);
        }""";

    static final String SHADOW_F = """
        in vec3 vP; centroid in vec2 vUv; in vec3 vN; in vec4 vTint; in vec4 vAmb; in vec4 vLamp;
        uniform sampler2D uTex; out vec4 o;
        void main() { if (texture(uTex, vUv).a < .4) discard; o = vec4(1.); }""";

    private static final String SKY = """
        float h21(vec2 p) { p = fract(p * vec2(123.34, 345.45)); p += dot(p, p + 34.345); return fract(p.x * p.y); }
        float cloudCell(vec2 c) { vec2 b = floor(c / 5.), f = fract(c / 5.); f = f * f * (3. - 2. * f);
          float n = mix(mix(h21(b), h21(b + vec2(1, 0)), f.x), mix(h21(b + vec2(0, 1)), h21(b + 1.), f.x), f.y); return step(.64, n * .84 + h21(c) * .16); }
        vec3 skyColour(vec3 d, vec3 sun) {
          float up = max(d.y, 0.); vec3 c = mix(vec3(.93, .93, .9), vec3(.16, .42, .92), pow(up, .55));
          c = mix(c, vec3(1.05, .86, .66), .35 * exp(-up * 7.)); float s = max(dot(d, sun), 0.);
          return c + vec3(1., .75, .42) * (pow(s, 24.) * .35 + pow(s, 900.) * 4.); }
        vec3 clouds(vec3 c, vec3 eye, vec3 d, float time) {
          if (d.y < .02) return c;
          for (int i = 5; i >= 0; i--) { float h = 74. + float(i) * .9; vec2 p = eye.xz + d.xz * (h - eye.y) / d.y; float far = length(p - eye.xz);
            float a = cloudCell(floor((p + vec2(time * 1.1, 0.)) / 11.)) * smoothstep(620., 180., far) * .55;
            c = mix(c, mix(vec3(.78, .84, .95), vec3(1.25, 1.2, 1.12), float(i) / 5.), a); }
          return c; }
        """;

    static final String SKY_F = "in vec2 vUv; uniform mat4 uInv; uniform vec3 uEye; uniform vec3 uSun; uniform float uTime; out vec4 o;\n" + SKY + """
        void main() { vec4 f = uInv * vec4(vUv * 2. - 1., 1., 1.); vec3 d = normalize(f.xyz / f.w - uEye); o = vec4(clouds(skyColour(d, uSun), uEye, d, uTime), 1.); }""";

    private static final String LIGHT = """
        uniform sampler2DShadow uShadow; uniform sampler2DShadow uNear; uniform mat4 uShadowM; uniform mat4 uNearM; uniform vec3 uSun; uniform vec3 uSunCol; uniform float uTexel;
        float tap(sampler2DShadow m, vec3 q, float r, vec2 cs) { float s = 0.;
          for (int i = 0; i < 9; i++) { vec2 k = vec2(float(i % 3) - 1., float(i / 3) - 1.) * r; k = vec2(k.x * cs.x - k.y * cs.y, k.x * cs.y + k.y * cs.x); s += texture(m, vec3(q.xy + k, q.z)); } return s / 9.; }
        float sunlight(vec3 p, vec3 n) {
          float a = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(.06711056, .00583715)))) * 6.2832; vec2 cs = vec2(cos(a), sin(a));
          vec3 q = (uShadowM * vec4(p + n * .055, 1.)).xyz * .5 + .5; float s = 1.;
          if (all(greaterThan(q, vec3(0.))) && all(lessThan(q, vec3(1.)))) s = tap(uShadow, vec3(q.xy, q.z - .0004), uTexel * 1.3, cs);
          q = (uNearM * vec4(p + n * .03, 1.)).xyz * .5 + .5;
          if (all(greaterThan(q, vec3(0.))) && all(lessThan(q, vec3(1.)))) s = min(s, tap(uNear, vec3(q.xy, q.z - .0012), .0013, cs));
          return s; }
        """;

    static final String BLOCK_F = "in vec3 vP; centroid in vec2 vUv; in vec2 vStep; in vec3 vN; in vec4 vTint; in vec4 vAmb; in vec4 vLamp;\nuniform sampler2D uTex; uniform vec3 uEye; uniform float uHaze; uniform float uClear; uniform float uLod; uniform float uCrest; out vec4 o;\n" + LIGHT + """
        void main() {
          // vUv is moved into the covered part of the pixel at an edge, so its steps are wrong there: a too small picture was read, and white dots showed between the blocks
          float finer = exp2(uLod); vec4 t = textureGrad(uTex, vUv, dFdx(vStep) * finer, dFdy(vStep) * finer);
          // the crest is a drawing, not pixel art: average the part of it that one screen pixel covers
          if (uCrest > .5 && vUv.x < .5 && vUv.y > .25 && vUv.y < .75) {
            vec2 dx = dFdx(vUv) / 4., dy = dFdy(vUv) / 4.; t = vec4(0.);
            for (int i = 0; i < 16; i++) { vec4 q = texture(uTex, vUv + dx * (float(i & 3) - 1.5) + dy * (float(i >> 2) - 1.5)); t += vec4(q.rgb * q.a, q.a); }
            t = vec4(t.rgb / max(t.a, .001), t.a / 16.);
          }
          float a = t.a;
          if (uClear < .5) { a = clamp((a - .5) / clamp(fwidth(a), .0001, 1.) + .5, 0., 1.); if (a < .05) discard; }
          vec3 alb = pow(t.rgb * vTint.rgb, vec3(2.2)); vec3 n = normalize(vN); if (!gl_FrontFacing && vLamp.a < .5 && dot(n, uEye - vP) < 0.) n = -n;
          vec3 amb = vAmb.rgb * vAmb.rgb * 2. * vAmb.a, lamp = vLamp.rgb * vLamp.rgb * 2.;
          float ndl = dot(n, uSun), leaf = vLamp.a, s = (ndl > 0. || leaf > .5) ? sunlight(vP, n) : 0.;
          vec3 c = alb * (amb + uSunCol * max(ndl, 0.) * s + lamp + uSunCol * leaf * s * .28);
          float bright = smoothstep(.45, .85, dot(t.rgb, vec3(.35, .5, .15)));
          c = mix(c, alb * 5., vTint.a * (vTint.a > .5 ? bright : 1.));
          float d = distance(vP, uEye); c = mix(c, vec3(.88, .86, .84), (1. - exp(-max(d - 24., 0.) * uHaze)) * .85);
          if (uClear > .5) { vec3 v = normalize(uEye - vP); float f = pow(1. - abs(dot(n, v)), 3.); a = clamp(a * .45 + f * .5, 0., .9); c = mix(c * 1.2, vec3(.75, .88, 1.), f * .6); }
          o = vec4(c, a);
        }""";

    /** In front of the still picture: only the shadow of the runners on the flat ground. */
    static final String GROUND_F = "in vec3 vP; centroid in vec2 vUv; in vec3 vN; in vec4 vTint; in vec4 vAmb; in vec4 vLamp;\nuniform sampler2D uTex; out vec4 o;\n" + LIGHT + """
        void main() { float s = sunlight(vP, vec3(0., 1., 0.)); o = vec4(mix(vec3(.30, .36, .44), vec3(1.), s), 1.); }""";

    /** The still picture is stored with the brightness curve of a photo, up to four times white. */
    static final String PLATE_F = "in vec2 vUv; uniform sampler2D uTex; uniform vec4 uPart; out vec4 o; void main() { vec3 c = texture(uTex, uPart.xy + vec2(vUv.x, 1. - vUv.y) * uPart.zw).rgb; o = vec4(pow(c, vec3(2.4)) * 4., 1.); }";
    static final String PLATE_OUT_F = "in vec2 vUv; uniform sampler2D uTex; out vec4 o; void main() { vec3 c = texture(uTex, vUv).rgb; float n = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(.06711056, .00583715)))) - .5; o = vec4(pow(clamp(c / 4., 0., 1.), vec3(1. / 2.4)) + n / 255., 1.); }";

    static final String DOWN_F = """
        in vec2 vUv; uniform sampler2D uTex; uniform vec2 uStep; uniform float uFirst; out vec4 o;
        vec3 t(vec2 d) { vec3 c = min(texture(uTex, vUv + d * uStep).rgb, vec3(12.)); if (uFirst > .5) { float l = max(c.r, max(c.g, c.b)); c *= smoothstep(2.1, 4.5, l); } return c; }
        void main() { o = vec4(t(vec2(0.)) * .25 + (t(vec2(-1., -1.)) + t(vec2(1., -1.)) + t(vec2(-1., 1.)) + t(vec2(1., 1.))) * .125 + (t(vec2(2., 0.)) + t(vec2(-2., 0.)) + t(vec2(0., 2.)) + t(vec2(0., -2.))) * .0625, 1.); }""";
    static final String UP_F = """
        in vec2 vUv; uniform sampler2D uTex; uniform vec2 uStep; out vec4 o;
        vec3 t(float x, float y) { return texture(uTex, vUv + vec2(x, y) * uStep).rgb; }
        void main() { o = vec4((t(0., 0.) * 4. + (t(1., 0.) + t(-1., 0.) + t(0., 1.) + t(0., -1.)) * 2. + t(1., 1.) + t(-1., 1.) + t(1., -1.) + t(-1., -1.)) / 16., 1.); }""";

    static final String FINAL_F = """
        in vec2 vUv; uniform sampler2D uTex; uniform sampler2D uBloom; uniform sampler2D uOld; uniform float uFade; uniform vec4 uShade; uniform float uAspect; uniform float uBright; out vec4 o;
        vec3 film(vec3 x) { x *= .6; return clamp((x * (2.51 * x + .03)) / (x * (2.43 * x + .59) + .14), 0., 1.); }
        void main() {
          vec3 c = texture(uTex, vUv).rgb + texture(uBloom, vUv).rgb * .3;
          vec2 q = vUv - .5; c *= 1. - .42 * dot(q, q);
          c = pow(film(c * uBright), vec3(1. / 2.2)); float l = dot(c, vec3(.3, .55, .15)); c = mix(vec3(l), c, 1.14);
          // a soft darker side behind the buttons, and an even one behind boards
          c *= mix(vec3(1), vec3(.30, .42, .72), uShade.x * smoothstep(uShade.y, uShade.y * .35, vUv.x)); c *= 1. - uShade.z;
          c = mix(c, texture(uOld, vUv).rgb, uFade);
          float n = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(.06711056, .00583715)))) - .5; o = vec4(c + n / 255., 1.);
        }""";
    static final String COPY_F = "in vec2 vUv; uniform sampler2D uTex; out vec4 o; void main() { o = vec4(texture(uTex, vUv).rgb, 1.); }";
}
