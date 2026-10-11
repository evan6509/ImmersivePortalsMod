package qouteall.imm_ptl.peripheral.wand;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.gizmos.GizmoProperties;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4fc;
import qouteall.imm_ptl.core.mc_utils.WireRenderingHelper;
import qouteall.imm_ptl.core.portal.animation.UnilateralPortalState;

/** Converts the wand's animated wire geometry into the current frame's gizmos. */
@Environment(EnvType.CLIENT)
public final class WandGizmoRenderer implements VertexConsumer, AutoCloseable {
    private final Vec3 cameraPos;
    private final boolean lineStrip;
    private final boolean alwaysOnTop;
    private Vec3 vertex;
    private int color;
    private float lineWidth = 3.0f;
    private Vec3 previousVertex;
    private int previousColor;
    private float previousLineWidth;

    public WandGizmoRenderer(Vec3 cameraPos) {
        this(cameraPos, false, false);
    }

    private WandGizmoRenderer(Vec3 cameraPos, boolean lineStrip, boolean alwaysOnTop) {
        this.cameraPos = cameraPos;
        this.lineStrip = lineStrip;
        this.alwaysOnTop = alwaysOnTop;
    }

    public static WandGizmoRenderer lineStrip(Vec3 cameraPos) {
        return new WandGizmoRenderer(cameraPos, true, false);
    }

    public static WandGizmoRenderer overlay(Vec3 cameraPos) {
        return new WandGizmoRenderer(cameraPos, false, true);
    }

    public static void renderRectFrameFlow(
        PoseStack matrixStack, Vec3 cameraPos, UnilateralPortalState rect,
        int innerColor, int outerColor
    ) {
        // Keep the frame at its actual world position. Gizmos provide the
        // through-block visibility previously obtained by halving camera depth.
        try (WandGizmoRenderer lines = overlay(cameraPos)) {
            WireRenderingHelper.renderRectLine(
                lines, cameraPos, rect, 10, innerColor, 0.99, 1, matrixStack
            );
            WireRenderingHelper.renderRectLine(
                lines, cameraPos, rect, 10, outerColor, 1.01, -1, matrixStack
            );
        }
    }

    @Override
    public VertexConsumer addVertex(float x, float y, float z) {
        finishVertex();
        vertex = cameraPos.add(x, y, z);
        return this;
    }

    @Override
    public VertexConsumer addVertex(Matrix4fc matrix, float x, float y, float z) {
        finishVertex();
        // The geometry and pose contain camera-relative coordinates. Add the
        // double-precision camera origin only after transformation, avoiding a
        // float conversion of absolute coordinates near the world border.
        vertex = cameraPos.add(
            (double) matrix.m00() * x + (double) matrix.m10() * y + (double) matrix.m20() * z + matrix.m30(),
            (double) matrix.m01() * x + (double) matrix.m11() * y + (double) matrix.m21() * z + matrix.m31(),
            (double) matrix.m02() * x + (double) matrix.m12() * y + (double) matrix.m22() * z + matrix.m32()
        );
        return this;
    }

    @Override
    public VertexConsumer setColor(int red, int green, int blue, int alpha) {
        return setColor(alpha << 24 | red << 16 | green << 8 | blue);
    }

    @Override
    public VertexConsumer setColor(int color) {
        this.color = color;
        return this;
    }

    @Override
    public VertexConsumer setLineWidth(float width) {
        lineWidth = width;
        return this;
    }

    @Override
    public VertexConsumer setNormal(float x, float y, float z) {
        // The gizmo renderer derives each line's direction from its endpoints.
        return this;
    }

    @Override
    public VertexConsumer setUv(float u, float v) {
        return this;
    }

    @Override
    public VertexConsumer setUv1(int u, int v) {
        return this;
    }

    @Override
    public VertexConsumer setUv2(int u, int v) {
        return this;
    }

    private void finishVertex() {
        if (vertex == null) {
            return;
        }

        if (previousVertex != null) {
            // Transparent delimiter vertices in wire strips separate shapes.
            // Drop their connecting segments instead of drawing stray lines.
            if ((previousColor >>> 24) != 0 && (color >>> 24) != 0 &&
                previousVertex.distanceToSqr(vertex) > 0
            ) {
                GizmoProperties properties = Gizmos.line(
                    previousVertex, vertex, color, previousLineWidth
                );
                if (alwaysOnTop) {
                    properties.setAlwaysOnTop();
                }
            }
            if (!lineStrip) {
                previousVertex = null;
                vertex = null;
                return;
            }
        }

        previousVertex = vertex;
        previousColor = color;
        previousLineWidth = lineWidth;
        vertex = null;
    }

    @Override
    public void close() {
        finishVertex();
        previousVertex = null;
    }
}
