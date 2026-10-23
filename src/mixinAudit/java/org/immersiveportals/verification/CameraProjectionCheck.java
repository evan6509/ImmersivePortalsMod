package org.immersiveportals.verification;

import org.joml.FrustumIntersection;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import qouteall.imm_ptl.core.render.CameraProjection;

/** Pure projection verification; does not initialize Minecraft or a GPU. */
public final class CameraProjectionCheck {
    private static int assertions;

    public static void main(String[] args) {
        float viewLength = 50;
        for (boolean zeroToOne : new boolean[]{false, true}) {
            for (float[] window : new float[][]{{1920, 1080}, {800, 1200}, {1000, 1000}}) {
                Matrix4f projection = CameraProjection.isometric(window[0], window[1], viewLength, zeroToOne);
                float halfHeight = viewLength / 2;
                float halfWidth = halfHeight * window[0] / window[1];
                near(project(projection, 0, 0, -CameraProjection.ISOMETRIC_NEAR).z, 1,
                    "near plane must write the greatest depth");
                near(project(projection, 0, 0, -CameraProjection.ISOMETRIC_FAR).z, zeroToOne ? 0 : -1,
                    "far plane must write the clear depth");
                near(project(projection, 0, 0, 0).z, zeroToOne ? 0.5F : 0,
                    "center depth must follow the device clip range");
                near(project(projection, -halfWidth, 0, 0).x, -1, "left edge");
                near(project(projection, halfWidth, 0, 0).x, 1, "right edge");
                near(project(projection, 0, -halfHeight, 0).y, -1, "bottom edge");
                near(project(projection, 0, halfHeight, 0).y, 1, "top edge");

                // A world-space point obtained from the inverse view must agree
                // with the same view used for drawing and culling, including
                // rotated, scaled and reflected portal views.
                for (Matrix4f view : new Matrix4f[]{
                    new Matrix4f(),
                    new Matrix4f().rotateXYZ(0.37F, -0.81F, 0.12F),
                    new Matrix4f().rotateY(0.65F).scale(-1, 1, 1),
                    new Matrix4f().rotateX(-0.43F).scale(0.5F, 2, 1.25F)
                }) {
                    Matrix4f originalView = new Matrix4f(view);
                    Matrix4f originalProjection = new Matrix4f(projection);
                    Matrix4f combined = new Matrix4f(projection).mul(view);
                    Matrix4f inverseView = new Matrix4f(view).invert();
                    FrustumIntersection frustum = new FrustumIntersection(combined);
                    for (float[] point : new float[][]{
                        {0, 0}, {halfWidth * 0.9F, halfHeight * 0.9F},
                        {-halfWidth * 0.9F, -halfHeight * 0.9F},
                        {halfWidth * 1.1F, 0}, {-halfWidth * 1.1F, 0}, {0, halfHeight * 1.1F}
                    }) {
                        Vector3f world = inverseView.transformPosition(new Vector3f(point[0], point[1], 0));
                        Vector3f clip = combined.transformProject(new Vector3f(world));
                        boolean inDrawView = Math.abs(clip.x) <= 1 && Math.abs(clip.y) <= 1;
                        expect(frustum.testPoint(world.x, world.y, world.z) == inDrawView,
                            "transformed culling must agree with the drawn horizontal/vertical bounds");
                    }
                    expect(view.equals(originalView), "building a view must preserve the cached camera rotation");
                    expect(projection.equals(originalProjection), "building a view must preserve its basic projection");
                }
                Vector3f front = project(projection, 0, 0, -100);
                Vector3f back = project(projection, 0, 0, -1000);
                expect(front.z > back.z, "closer geometry must win a reversed-depth comparison");
            }
            Matrix4f minimized = CameraProjection.isometric(0, 0, viewLength, zeroToOne);
            expect(minimized.isFinite(), "a minimized window must not produce an infinite projection");
        }
        for (boolean zeroToOne : new boolean[]{false, true}) {
            Matrix4f original = new Matrix4f().setPerspective((float) Math.toRadians(70), 16f / 9f, 512, 0.05f, zeroToOne);
            Matrix4f copy = new Matrix4f(original);
            for (float tilt : new float[]{0, 0.2f, -0.3f}) {
                var plane = new org.joml.Vector4f(tilt, 0, -1, -4);
                Matrix4f clipped = CameraProjection.withPortalNearPlane(original, plane, zeroToOne);
                for (float x : new float[]{-1, 0, 1}) {
                    near(project(clipped, x, 0, tilt * x - 4).z, 1, "exit plane must map to reversed near depth");
                    expect(project(clipped, x, 0, tilt * x - 2).z > 1, "geometry before exit must be clipped");
                    float beyond = project(clipped, x, 0, tilt * x - 8).z;
                    expect(beyond < 1 && beyond > (zeroToOne ? 0 : -1), "destination geometry must survive clipping");
                    var before = project(original, x, 0.4f, -8);
                    var after = project(clipped, x, 0.4f, -8);
                    near(before.x, after.x, "near clipping must preserve image x");
                    near(before.y, after.y, "near clipping must preserve image y");
                }
                expect(original.equals(copy), "clipping must not mutate outer projection");
            }
        }
        System.out.println("Camera projection verification passed: " + assertions + " assertions");
    }

    private static Vector3f project(Matrix4f matrix, float x, float y, float z) {
        return matrix.transformProject(new Vector3f(x, y, z));
    }

    private static void near(float actual, float expected, String message) {
        expect(Math.abs(actual - expected) < 1.0E-5F, message + ": " + actual + " != " + expected);
    }

    private static void expect(boolean condition, String message) {
        assertions++;
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
