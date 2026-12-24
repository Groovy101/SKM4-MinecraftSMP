#version 150

in vec3 Position;

out vec2 uv;

void main() {
    gl_Position = vec4(Position.xy * 2.0 - 1.0, 0.0, 1.0);
    uv = Position.xy;
}
