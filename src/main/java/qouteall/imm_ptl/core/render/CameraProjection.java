package qouteall.imm_ptl.core.render;

import org.joml.Matrix4f;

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
}
