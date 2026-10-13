#version 330

layout(std140) uniform PortalDraw {
    mat4 PortalMvp;
    vec4 PortalClip;
    mat4 DestinationToSourceClip;
    vec4 PortalMode;
};

in vec3 Position;
out vec4 projectedPosition;
out float clipDistance;

void main() {
    gl_Position = PortalMvp * vec4(Position, 1.0);
    projectedPosition = gl_Position;
    clipDistance = dot(PortalClip, vec4(Position, 1.0));
}
