#version 150

uniform sampler2D Sampler0;
uniform vec4 ColorModulator;

in vec4 vertexColor;
in vec2 texCoord0;

out vec4 fragColor;

void main() {
    vec4 s = texture(Sampler0, texCoord0);
    // Drawn fonts have only one channel (red), the game's own pixel letters are white with alpha.
    float cover = s.g + s.b == 0.0 && s.a == 1.0 ? s.r : s.a;
    vec4 c = vertexColor * ColorModulator;
    // Unlike the game's own letters these may be as faint as they like.
    if (cover * c.a < 0.002) discard;
    fragColor = vec4(c.rgb, c.a * cover);
}
