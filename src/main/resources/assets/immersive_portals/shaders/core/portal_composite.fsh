#version 330
uniform sampler2D Sampler0;
#ifdef FUSE_VIEW
uniform sampler2D Sampler1;
layout(std140) uniform Projection {
    mat4 DestinationToSource;
};
in vec2 apertureNdc;
#endif
out vec4 fragColor;

void main() {
    ivec2 pixel = ivec2(gl_FragCoord.xy);
#ifdef FUSE_VIEW
    float depth = texelFetch(Sampler1, pixel, 0).r;
    // Reversed-Z clear pixels carry no destination geometry. Keep the local sky.
    if (!(depth > 0.0)) discard;
    vec4 source = DestinationToSource * vec4(apertureNdc, depth, 1.0);
    if (!(source.z > 0.0 && source.z <= source.w)) discard;
    gl_FragDepth = source.z / source.w;
#endif
    fragColor = vec4(texelFetch(Sampler0, pixel, 0).rgb, 1.0);
}
