package qouteall.imm_ptl.core.render;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.phys.Vec3;
import qouteall.q_misc_util.my_util.Plane;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

/** Clips emitted model quads while retaining their original camera/depth coordinates. */
public final class ClippedEntityCollector {
    private ClippedEntityCollector() {}

    public static SubmitNodeCollector wrap(SubmitNodeCollector collector, List<Plane> planes, Vec3 camera) {
        if (planes.isEmpty()) return collector;
        List<Plane> relative = planes.stream().map(plane -> new Plane(plane.pos().subtract(camera), plane.normal())).toList();
        return (SubmitNodeCollector) proxy(collector, SubmitNodeCollector.class, relative);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static Object proxy(OrderedSubmitNodeCollector collector, Class<?> type, List<Plane> planes) {
        return Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            if (method.isDefault()) {
                return InvocationHandler.invokeDefault(proxy, method, args);
            }
            if (method.getName().equals("order")) {
                return proxy(((SubmitNodeCollector) collector).order((int) args[0]), OrderedSubmitNodeCollector.class, planes);
            }
            if (method.getName().equals("submitModel") && args.length == 10 && args[3] instanceof RenderType renderType
                && renderType.primitiveTopology() == PrimitiveTopology.QUADS
                // Custom geometry has no native outline/crumbling metadata.
                // Preserve those features until their geometry can be split.
                && (int) args[8] == 0 && args[9] == null) {
                Model model = (Model) args[0];
                Object state = args[1];
                PoseStack stack = (PoseStack) args[2];
                int light = (int) args[4], overlay = (int) args[5], color = (int) args[6];
                TextureAtlasSprite sprite = (TextureAtlasSprite) args[7];
                collector.submitCustomGeometry(stack, renderType, (pose, vertices) -> {
                    ClippingVertices clipped = new ClippingVertices(vertices, planes);
                    VertexConsumer target = sprite == null ? clipped : sprite.wrap(clipped);
                    PoseStack modelStack = new PoseStack();
                    modelStack.last().set(pose);
                    model.setupAnim(state);
                    model.renderToBuffer(modelStack, target, light, overlay, color);
                    clipped.finish();
                });
                return null;
            }
            if (method.getName().equals("submitCustomGeometry") && args[1] instanceof RenderType renderType
                && renderType.primitiveTopology() == PrimitiveTopology.QUADS) {
                var geometry = (SubmitNodeCollector.CustomGeometryRenderer) args[2];
                collector.submitCustomGeometry((PoseStack) args[0], renderType, (pose, vertices) -> {
                    ClippingVertices clipped = new ClippingVertices(vertices, planes);
                    geometry.render(pose, clipped);
                    clipped.finish();
                });
                return null;
            }
            try {
                return method.invoke(collector, args);
            }
            catch (InvocationTargetException e) {
                throw e.getCause();
            }
        });
    }

    private static final class ClippingVertices implements VertexConsumer {
        private final VertexConsumer output;
        private final List<Plane> planes;
        private final List<Vertex> quad = new ArrayList<>(4);
        private Vertex current;

        private ClippingVertices(VertexConsumer output, List<Plane> planes) {
            this.output = output;
            this.planes = planes;
        }

        public void finish() {
            finishVertex();
            if (!quad.isEmpty()) throw new IllegalStateException("Incomplete entity clipping quad");
        }

        private void finishVertex() {
            if (current == null) return;
            quad.add(current);
            current = null;
            if (quad.size() == 4) {
                List<Vertex> polygon = new ArrayList<>(quad);
                for (Plane plane : planes) {
                    List<Vertex> clipped = new ArrayList<>();
                    if (!polygon.isEmpty()) {
                        Vertex previous = polygon.getLast();
                        double previousDistance = plane.getDistanceTo(previous.pos());
                        for (Vertex vertex : polygon) {
                            double distance = plane.getDistanceTo(vertex.pos());
                            if ((distance >= 0) != (previousDistance >= 0)) {
                                clipped.add(previous.lerp(vertex, (float) (previousDistance / (previousDistance - distance))));
                            }
                            if (distance >= 0) clipped.add(vertex);
                            previous = vertex;
                            previousDistance = distance;
                        }
                    }
                    polygon = clipped;
                }
                if (polygon.size() == 4) {
                    polygon.forEach(vertex -> vertex.emit(output));
                }
                else {
                    // Native feature buffers use QUADS; a repeated final vertex
                    // represents each triangle without altering pipeline topology.
                    for (int i = 1; i + 1 < polygon.size(); i++) {
                        polygon.getFirst().emit(output);
                        polygon.get(i).emit(output);
                        polygon.get(i + 1).emit(output);
                        polygon.get(i + 1).emit(output);
                    }
                }
                quad.clear();
            }
        }

        @Override public VertexConsumer addVertex(float x, float y, float z) {
            finishVertex();
            current = new Vertex(); current.x = x; current.y = y; current.z = z;
            return this;
        }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) { current.r = r; current.g = g; current.b = b; current.a = a; return this; }
        @Override public VertexConsumer setColor(int color) { return setColor(color >> 16 & 255, color >> 8 & 255, color & 255, color >>> 24); }
        @Override public VertexConsumer setUv(float u, float v) { current.u = u; current.v = v; return this; }
        @Override public VertexConsumer setUv1(int u, int v) { current.overlayU = u; current.overlayV = v; return this; }
        @Override public VertexConsumer setUv2(int u, int v) { current.lightU = u; current.lightV = v; return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { current.nx = x; current.ny = y; current.nz = z; return this; }
        @Override public VertexConsumer setLineWidth(float width) { current.width = width; return this; }
    }

    private static final class Vertex {
        float x, y, z, u, v, nx, ny, nz, width;
        int r = 255, g = 255, b = 255, a = 255, overlayU, overlayV, lightU, lightV;

        Vec3 pos() { return new Vec3(x, y, z); }

        Vertex lerp(Vertex other, float t) {
            Vertex vtx = new Vertex();
            vtx.x = x + (other.x - x) * t; vtx.y = y + (other.y - y) * t; vtx.z = z + (other.z - z) * t;
            vtx.u = u + (other.u - u) * t; vtx.v = v + (other.v - v) * t;
            vtx.nx = nx + (other.nx - nx) * t; vtx.ny = ny + (other.ny - ny) * t; vtx.nz = nz + (other.nz - nz) * t;
            vtx.r = Math.round(r + (other.r - r) * t); vtx.g = Math.round(g + (other.g - g) * t);
            vtx.b = Math.round(b + (other.b - b) * t); vtx.a = Math.round(a + (other.a - a) * t);
            vtx.lightU = Math.round(lightU + (other.lightU - lightU) * t); vtx.lightV = Math.round(lightV + (other.lightV - lightV) * t);
            vtx.overlayU = overlayU; vtx.overlayV = overlayV;
            vtx.width = width + (other.width - width) * t;
            return vtx;
        }

        void emit(VertexConsumer out) {
            out.addVertex(x, y, z).setColor(r, g, b, a).setUv(u, v).setUv1(overlayU, overlayV)
                .setUv2(lightU, lightV).setNormal(nx, ny, nz).setLineWidth(width);
        }
    }
}
