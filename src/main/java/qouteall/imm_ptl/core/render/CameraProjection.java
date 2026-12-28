package qouteall.imm_ptl.core.render;

import org.joml.Matrix4f;
import org.joml.Vector4f;
import net.minecraft.world.phys.Vec3;
import qouteall.q_misc_util.my_util.Plane;

/** Projection math without a game, window or graphics device dependency. */
public final class CameraProjection {
    public static final float ISOMETRIC_NEAR = -2000;
    public static final float ISOMETRIC_FAR = 2000;

    private CameraProjection() {}

    /**
     * Map (NDC x, NDC y, sampled depth, 1) to homogeneous source window depth.
     * A fuse camera already includes the inverse portal rotation and scale, so the
     * same point has identical eye coordinates on both sides. Only the projections
     * differ, including the oblique exit of a nested parent. Fold the device's
     * depth range into the matrix to keep the shader independent of the backend.
     */
    public static Matrix4f fuseDepthTransform(Matrix4f source, Matrix4f destination, boolean zeroToOne) {
        Matrix4f result = new Matrix4f();
        if (!zeroToOne) result.translate(0, 0, 0.5f).scale(1, 1, 0.5f);
        result.mul(source).mul(new Matrix4f(destination).invert());
        if (!zeroToOne) result.translate(0, 0, -1).scale(1, 1, 2);
        return result;
    }

    /** Replace the near plane of a reversed-Z projection, preserving lateral bounds. */
    public static Matrix4f withPortalNearPlane(Matrix4f input, Vector4f plane, boolean zeroToOne) {
        Vector4f farCorner = new Matrix4f(input).invert().transform(new Vector4f(
            plane.x >= 0 ? 1 : -1, plane.y >= 0 ? 1 : -1, zeroToOne ? 0 : -1, 1));
        float denominator = plane.dot(farCorner);
        if (!Float.isFinite(denominator) || denominator <= 1.0e-6f) {
            throw new IllegalArgumentException("Portal exit plane does not intersect the view frustum");
        }
        Vector4f scaled = new Vector4f(plane).mul((zeroToOne ? 1 : 2) / denominator);
        // Reversed near clipping is w-z >= 0. Set row 2 = row 3 - plane,
        // scaled so the opposite far corner retains the device's clear depth.
        return new Matrix4f(input).m02(input.m03() - scaled.x).m12(input.m13() - scaled.y)
            .m22(input.m23() - scaled.z).m32(input.m33() - scaled.w);
    }

    public static Matrix4f isometric(
        float windowWidth, float windowHeight, float viewLength, boolean zeroToOne
    ) {
        float halfHeight = viewLength / 2;
        float halfWidth = halfHeight * Math.max(1, windowWidth) / Math.max(1, windowHeight);
        // Projection.getMatrix reverses zFar/zNear in 26.2: the near plane
        // writes depth 1 and the far plane writes depth 0.
        return new Matrix4f().setOrtho(
            -halfWidth, halfWidth, -halfHeight, halfHeight,
            ISOMETRIC_FAR, ISOMETRIC_NEAR, zeroToOne
        );
    }

    /** Put the destination plane at reversed-Z's near boundary (z = w). */
    public static Matrix4f clipNearPlane(Matrix4f projection, Matrix4f view, Vec3 cameraPos, Plane plane, boolean zeroToOne) {
        if (plane == null) {
            return new Matrix4f(projection);
        }
        Vec3 normal = plane.normal();
        Vector4f equation = new Vector4f((float) normal.x, (float) normal.y, (float) normal.z,
            (float) -normal.dot(plane.pos().subtract(cameraPos)));
        new Matrix4f(view).invert().transpose().transform(equation);
        Vector4f corner = new Vector4f(Math.copySign(1, equation.x), Math.copySign(1, equation.y), zeroToOne ? 0 : -1, 1);
        new Matrix4f(projection).invert().transform(corner);
        float denominator = equation.dot(corner);
        // A nearly edge-on or backwards plane cannot define a useful near plane.
        if (!Float.isFinite(denominator) || denominator <= 1.0e-5f) {
            return new Matrix4f(projection);
        }
        equation.mul((zeroToOne ? 1 : 2) / denominator);
        Matrix4f result = new Matrix4f(projection);
        result.m02(result.m03() - equation.x);
        result.m12(result.m13() - equation.y);
        result.m22(result.m23() - equation.z);
        result.m32(result.m33() - equation.w);
        return result;
    }
}
