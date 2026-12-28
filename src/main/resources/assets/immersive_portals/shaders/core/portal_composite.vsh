#version 330
in vec3 Position;
#ifdef FUSE_VIEW
out vec2 apertureNdc;
#endif

void main() {
    gl_Position = vec4(Position, 1.0);
#ifdef FUSE_VIEW
    apertureNdc = Position.xy;
#endif
}
