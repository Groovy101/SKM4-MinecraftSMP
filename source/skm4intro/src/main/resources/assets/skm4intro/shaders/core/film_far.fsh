#version 150

// Keeps how far away everything is, because the game wipes its own depth before the overlay is drawn.
uniform sampler2D Depth;
uniform vec2 Planes;

in vec2 uv;
out vec4 fragColor;

void main() {
    float d = texelFetch(Depth, ivec2(gl_FragCoord.xy), 0).r;
    float far = Planes.y / (d * 2.0 - 1.0 + Planes.x);
    // Up to 2048 blocks on a logarithmic scale, in two channels.
    float k = clamp(log2(1.0 + max(far, 0.0)) / 11.0, 0.0, 1.0) * 255.0;
    fragColor = vec4(min(floor(k), 255.0) / 255.0, fract(k), d >= 0.9999999 ? 1.0 : 0.0, 1.0);
}
