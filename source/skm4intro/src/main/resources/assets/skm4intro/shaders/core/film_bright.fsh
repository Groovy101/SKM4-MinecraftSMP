#version 150

// Only what shines. Very bright single points count less, so nothing flickers.
uniform sampler2D Src;
uniform vec2 Texel;

in vec2 uv;
out vec4 fragColor;

void main() {
    vec3 sum = vec3(0.0);
    float weight = 0.0;
    for (int x = -1; x <= 1; x += 2) for (int y = -1; y <= 1; y += 2) {
        vec3 c = texture(Src, uv + vec2(x, y) * Texel).rgb;
        float l = max(c.r, max(c.g, c.b)), w = 1.0 / (1.0 + l);
        float knee = clamp((l - 0.68) / 0.32, 0.0, 1.0);
        sum += c * knee * knee * 1.35 * w;
        weight += w;
    }
    fragColor = vec4(sum / weight, 1.0);
}
