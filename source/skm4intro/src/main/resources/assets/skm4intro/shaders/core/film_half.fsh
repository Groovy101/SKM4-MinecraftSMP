#version 150

// The picture at half size. Alpha: how blurred it will be here. Sharp things in front don't mix their colour into the soft part.
uniform sampler2D Scene;
uniform sampler2D Far;
uniform vec2 Texel;
uniform vec2 Focus;
uniform float Near;

in vec2 uv;
out vec4 fragColor;

float soft(vec2 at) {
    vec4 f = texture(Far, at);
    if (f.b > 0.5) return Focus.y;
    float d = exp2((f.r * 255.0 + f.g) / 255.0 * 11.0) - 1.0;
    return max(Focus.y * clamp((d - Focus.x * 1.12 - 0.4) / max(d, 0.1) * 1.25, 0.0, 1.0), Near * clamp((Focus.x * 0.85 - d) / Focus.x * 1.6, 0.0, 1.0));
}

void main() {
    vec4 sum = vec4(0.0);
    float weight = 0.0;
    for (int i = 0; i < 4; i++) {
        vec2 at = uv + (vec2(i & 1, i >> 1) - 0.5) * Texel;
        float c = Focus.y > 0.0 ? soft(at) : 0.0, w = c + 0.002;
        sum += vec4(texture(Scene, at).rgb * w, c * 0.25);
        weight += w;
    }
    fragColor = vec4(sum.rgb / weight, sum.a);
}
