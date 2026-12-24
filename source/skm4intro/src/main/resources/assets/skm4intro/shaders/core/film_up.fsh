#version 150

uniform sampler2D Src;
uniform vec2 Texel;
uniform float Amount;

in vec2 uv;
out vec4 fragColor;

void main() {
    vec3 c = texture(Src, uv).rgb * 4.0;
    for (int i = -1; i <= 1; i += 2) {
        c += (texture(Src, uv + vec2(i, 0) * Texel).rgb + texture(Src, uv + vec2(0, i) * Texel).rgb) * 2.0;
        c += texture(Src, uv + vec2(i, i) * Texel).rgb + texture(Src, uv + vec2(i, -i) * Texel).rgb;
    }
    fragColor = vec4(c / 16.0 * Amount, 1.0);
}
