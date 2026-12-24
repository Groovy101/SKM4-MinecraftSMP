#version 150

// A soft background like that of a real lens: every point spreads into a small disc, bright points a little more.
uniform sampler2D Src;
uniform vec2 Texel;
uniform float Radius;

in vec2 uv;
out vec4 fragColor;

const int TAPS = 40;

void main() {
    vec4 here = texture(Src, uv);
    vec3 sum = here.rgb * (here.a + 0.001);
    float weight = here.a + 0.001, reach = max(here.a, 0.25) * Radius;
    for (int i = 1; i <= TAPS; i++) {
        float r = sqrt(float(i) / float(TAPS)), a = float(i) * 2.3999632;
        vec4 s = texture(Src, uv + vec2(cos(a), sin(a)) * r * reach * Texel);
        float l = max(s.r, max(s.g, s.b));
        float w = s.a * s.a * (1.0 + 2.5 * l * l * l * l);
        sum += s.rgb * w;
        weight += w;
    }
    fragColor = vec4(sum / weight, 1.0);
}
