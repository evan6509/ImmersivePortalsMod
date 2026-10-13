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
