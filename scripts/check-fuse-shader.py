"""Offscreen OpenGL regression. Run with uv run --with moderngl scripts/check-fuse-shader.py."""
from pathlib import Path
from struct import pack, unpack

import moderngl

root = Path(__file__).resolve().parents[1] / "src/main/resources/assets/immersive_portals/shaders/core"
ctx = moderngl.create_standalone_context(backend="egl", require=330)
size = (6, 1)
target = ctx.framebuffer(ctx.texture(size, 4), ctx.depth_texture(size))
target.use()
ctx.enable(moderngl.DEPTH_TEST)
ctx.depth_func = ">="
color = ctx.texture(size, 4, bytes([0, 255, 0, 255]) * 6)
color.use(0)
depth = ctx.depth_texture(size)
depth.compare_func = ""
depth.write(pack("6f", 0, 0.4, 0.8, 0.6, 0.1, 0.9))
depth.use(1)
# Four pixels in the opening. The first holds clear depth, the second is
# behind local geometry after reprojection, the third and fourth are nearer.
vertices = ctx.buffer(pack("18f", *(v for x, y in [
    (-1, -1), (1/3, -1), (1/3, 1), (-1, -1), (1/3, 1), (-1, 1)
] for v in (x, y, 0.8))))


def shader(extension, fuse):
    source = (root / ("portal_composite." + extension)).read_text()
    return source.replace("#version 330", "#version 330\n#define FUSE_VIEW") if fuse else source


def draw(fuse):
    program = ctx.program(vertex_shader=shader("vsh", fuse), fragment_shader=shader("fsh", fuse))
    program["Sampler0"] = 0
    if fuse:
        program["Sampler1"] = 1
        program["Projection"].binding = 0
        # An oblique parent makes the source depth depend on both x and z.
        transform = ctx.buffer(pack("16f", 1, 0, 0.06, 0, 0, 1, 0, 0,
                                    0, 0, 0.5, 0, 0, 0, 0.1, 1))
        transform.bind_to_uniform_block(0)
    target.clear(1, 0, 0, 1, depth=0.35)
    target.clear(1, 0, 0, 1, depth=0, viewport=(0, 0, 1, 1))
    ctx.simple_vertex_array(program, vertices, "Position").render()
    colors = target.read(components=3, alignment=1)
    depths = unpack("6f", target.read(attachment=-1, components=1, dtype="f4"))
    expected = [None, None, 0.49, 0.41, None, None] if fuse else [0.9] * 4 + [None] * 2
    for i, value in enumerate(expected):
        assert colors[3*i:3*i+3] == (b"\xff\0\0" if value is None else b"\0\xff\0"), (i, colors)
        assert abs(depths[i] - ((0 if i == 0 else 0.35) if value is None else value)) < 1e-5, (i, depths)


draw(True)
draw(False)
print("Fuse and ordinary composition passed on", ctx.info["GL_RENDERER"])
