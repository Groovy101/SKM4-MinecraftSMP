#version 150

// Light that fans out from the sun: the bright sky around it, dragged away from it. Whatever stands in front throws a shadow into it.
uniform sampler2D Src;
uniform sampler2D Far;
uniform vec2 Sun;
uniform float Aspect;

in vec2 uv;
out vec4 fragColor;

const int TAPS = 40;

void main() {
    vec2 stride = (Sun - uv) * 0.92 / float(TAPS);
    float start = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
    vec2 at = uv + stride * start;
    vec3 sum = vec3(0.0);
    float fade = 1.0, all = 0.0;
    for (int i = 0; i < TAPS; i++) {
        if (at.x >= 0.0 && at.x <= 1.0 && at.y >= 0.0 && at.y <= 1.0) {
            float near = length((at - Sun) * vec2(Aspect, 1.0));
            sum += texture(Src, at).rgb * step(0.5, texture(Far, at).b) * fade * (0.015 + exp(-near * 5.5));
        }
        all += fade;
        fade *= 0.965;
        at += stride;
    }
    fragColor = vec4(sum / all, 1.0);
}
