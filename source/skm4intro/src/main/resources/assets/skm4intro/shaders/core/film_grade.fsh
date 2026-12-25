#version 150

// Puts everything together: soft background, glow, sunbeams, then colour, contrast, dark corners and a breath of film grain.
uniform sampler2D Scene;
uniform sampler2D Far;
uniform sampler2D Soft;
uniform sampler2D Bloom;
uniform sampler2D Rays;
uniform vec2 Texel;
uniform vec2 Focus;
uniform float Near;
uniform vec4 Mix;
uniform float Warmth;
uniform float Light;
uniform float Vignette;
uniform float Time;
uniform float Aspect;

in vec2 uv;
out vec4 fragColor;

float hash(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

vec3 tent(sampler2D s, vec2 texel) {
    vec3 c = texture(s, uv).rgb * 4.0;
    for (int i = -1; i <= 1; i += 2) {
        c += (texture(s, uv + vec2(i, 0) * texel).rgb + texture(s, uv + vec2(0, i) * texel).rgb) * 2.0;
        c += texture(s, uv + vec2(i, i) * texel).rgb + texture(s, uv + vec2(i, -i) * texel).rgb;
    }
    return c / 16.0;
}

float luma(vec3 c) { return dot(c, vec3(0.2126, 0.7152, 0.0722)); }

void main() {
    vec3 c = texelFetch(Scene, ivec2(gl_FragCoord.xy), 0).rgb;
    if (Focus.y > 0.0) {
        vec4 f = texelFetch(Far, ivec2(gl_FragCoord.xy), 0);
        float d = exp2((f.r * 255.0 + f.g) / 255.0 * 11.0) - 1.0;
        float k = f.b > 0.5 ? 1.0 : clamp((d - Focus.x * 1.12 - 0.4) / max(d, 0.1) * 1.25, 0.0, 1.0);
        float soft = smoothstep(0.03, 0.3, k * Focus.y);
        if (Near > 0.0) {
            float n = clamp((Focus.x * 0.85 - d) / Focus.x * 1.6, 0.0, 1.0);
            // Behind the edge of something soft in front.
            float edge = f.b > 0.5 || d > Focus.x * 0.85 ? smoothstep(0.12, 0.6, texture(Soft, uv).a) * smoothstep(3.0, 6.0, Focus.x) : 0.0;
            soft = max(soft, max(smoothstep(0.03, 0.3, n), edge));
        }
        c = mix(c, tent(Soft, Texel * 2.0), soft);
    }
    if (Mix.y > 0.0) c += tent(Rays, Texel * 4.0) * Mix.y * vec3(1.0, 0.9, 0.72) * (1.0 - 0.8 * c);
    if (Mix.x > 0.0) c += tent(Bloom, Texel * 4.0) * Mix.x * (1.0 - 0.75 * min(c, vec3(1.0)));

    c *= Light;
    float l = luma(c), warm = max(Warmth, 0.0), cool = max(-Warmth, 0.0);
    // A blue sky stays blue, however golden the light is.
    warm *= 1.0 - 0.65 * clamp((c.b - c.r) * 4.0, 0.0, 1.0);
    // Gold in the light and a little teal in the shade; or moonlight, which takes colour away.
    c *= mix(vec3(1.0), vec3(1.10, 1.015, 0.86), warm);
    c += warm * vec3(-0.012, 0.004, 0.022) * (1.0 - smoothstep(0.0, 0.45, l));
    c = mix(c, vec3(l) * vec3(0.72, 0.92, 1.28), cool * 0.55);
    c *= mix(vec3(1.0), vec3(0.88, 0.97, 1.12), cool);
    c = max(mix(vec3(luma(c)), c, 1.07 + 0.05 * warm), 0.0);
    // Gentle film contrast: deeper darks, and highlights that run out softly instead of burning.
    vec3 s = min(c, vec3(1.0));
    c = mix(c, s * s * (3.0 - 2.0 * s) + max(c - 1.0, 0.0), 0.20);
    vec3 over = max(c - 0.82, 0.0);
    c = min(c, vec3(0.82)) + 0.18 * (1.0 - exp(-over / 0.18 * 1.6));
    c = mix(vec3(0.010, 0.009, 0.013), vec3(1.0), c);

    vec2 q = (uv - 0.5) * vec2(mix(Aspect / 1.78, 1.0, 0.65), 1.18) * 2.0;
    float edge = smoothstep(0.35, 1.75, length(q));
    // Bright sky gets less of it, or it would look like dirt.
    c *= 1.0 - Vignette * edge * (0.95 - 0.4 * clamp(luma(c), 0.0, 1.0));

    vec2 g = gl_FragCoord.xy + vec2(mod(Time * 61.0, 211.0), mod(Time * 97.0, 173.0));
    float grain = hash(floor(g)) + hash(floor(g) + 57.0) - 1.0;
    c += grain * Mix.z * (0.35 + 0.65 * (1.0 - abs(2.0 * luma(c) - 1.0)));
    c += (hash(gl_FragCoord.xy + 0.5) - 0.5) / 255.0;
    fragColor = vec4(c, 1.0);
}
