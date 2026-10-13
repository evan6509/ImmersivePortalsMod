#version 330

uniform sampler2D PortalTexture;
uniform sampler2D PortalDepth;
layout(std140) uniform PortalDraw {
    mat4 PortalMvp;
    vec4 PortalClip;
    mat4 DestinationToSourceClip;
    vec4 PortalMode;
};
in vec4 projectedPosition;
in float clipDistance;
out vec4 fragColor;

void main() {
    if (clipDistance < 0.0) discard;
    vec2 uv = projectedPosition.xy / projectedPosition.w * 0.5 + 0.5;
    vec4 color = texture(PortalTexture, uv);
    if (PortalMode.x > 0.5) {
        float depth = texture(PortalDepth, uv).r;
        if (depth <= 0.0 || color.a <= 0.0) discard;
        float clipDepth = PortalMode.y > 0.5 ? depth : depth * 2.0 - 1.0;
        vec4 sourceClip = DestinationToSourceClip * vec4(uv * 2.0 - 1.0, clipDepth, 1.0);
        float sourceDepth = sourceClip.z / sourceClip.w;
        gl_FragDepth = PortalMode.y > 0.5 ? sourceDepth : sourceDepth * 0.5 + 0.5;
        fragColor = color;
    } else {
        gl_FragDepth = gl_FragCoord.z;
        fragColor = vec4(color.rgb, 1.0);
    }
}
