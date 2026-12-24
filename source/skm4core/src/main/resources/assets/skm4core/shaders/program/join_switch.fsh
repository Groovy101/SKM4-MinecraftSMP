#version 150

// The join entrance look, in the SKM4 school colours: shadows in maroon (#4A1210), mids in gold (#F2B01E), highlights in
// cream (#FFF6DC). Also colour fringes towards the edges, grain, darker corners,
// and a bright pulse when the camera lands. Desat 1 = full look, 0 = the normal picture.
uniform sampler2D DiffuseSampler;
uniform float Desat;
uniform float Flash;
uniform float Time;

in vec2 texCoord;
out vec4 fragColor;

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453);
}

void main() {
    vec2 d = texCoord - 0.5;
    float r = length(d * vec2(1.25, 1.0));
    // Colour fringe: red and blue pulled apart, more towards the edges.
    vec2 shift = d * (0.006 + 0.012 * r) * Desat;
    vec3 rgb = vec3(texture(DiffuseSampler, texCoord + shift).r,
                    texture(DiffuseSampler, texCoord).g,
                    texture(DiffuseSampler, texCoord - shift).b);
    float luma = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
    // Hard contrast, then a maroon - gold - cream ramp by brightness, keeping a little of the real colour.
    float l = clamp((luma - 0.45) * 1.3 + 0.45, 0.0, 1.0);
    vec3 maroon = vec3(0.290, 0.071, 0.063), gold = vec3(0.949, 0.690, 0.118), cream = vec3(1.0, 0.965, 0.863);
    vec3 grade = l < 0.55 ? mix(maroon * 0.55, gold * 0.8, smoothstep(0.0, 0.55, l))
                          : mix(gold * 0.8, cream, smoothstep(0.55, 1.0, l));
    grade = mix(grade, rgb * vec3(1.05, 0.95, 0.8), 0.2);
    rgb = mix(rgb, grade, Desat);
    // Grain.
    float n = hash(texCoord * 731.0 + fract(Time * 7.13)) - 0.5;
    rgb += n * 0.07 * Desat;
    // Darker corners.
    rgb *= 1.0 - Desat * 0.55 * smoothstep(0.28, 0.8, r);
    rgb = mix(rgb, cream, Flash * 0.85);
    fragColor = vec4(clamp(rgb, 0.0, 1.0), 1.0);
}
