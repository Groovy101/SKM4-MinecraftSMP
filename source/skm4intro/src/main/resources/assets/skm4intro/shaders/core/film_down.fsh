#version 150

uniform sampler2D Src;
uniform vec2 Texel;

in vec2 uv;
out vec4 fragColor;

void main() {
    vec3 c = texture(Src, uv).rgb * 4.0;
    for (int x = -1; x <= 1; x += 2) for (int y = -1; y <= 1; y += 2) c += texture(Src, uv + vec2(x, y) * Texel).rgb;
    fragColor = vec4(c / 8.0, 1.0);
}
