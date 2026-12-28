package qouteall.imm_ptl.core.render;

import org.joml.Matrix4f;
import org.joml.Vector4f;

/** Both device clip ranges, including the independently derived game fixture. */
public final class PortalOpeningClippingCheck {
    private static int assertions;

    public static void main(String[] args) {
        for (boolean zero : new boolean[]{false, true}) {
            Matrix4f projection = new Matrix4f().setPerspective((float) Math.toRadians(70), 16f / 9, 2048, .05f, zero);
            double halfZ = 4 * Math.sqrt(2);
            Vector4f[] source = new Vector4f[4];
            int i = 0;
            for (double[] zy : new double[][]{{-halfZ, -1}, {halfZ, -1}, {halfZ, 1}, {-halfZ, 1}})
                source[i++] = projection.transform(new Vector4f((float) (zy[0] - 1), (float) zy[1], (float) -zy[0], 1));
            Vector4f[] snapshot = java.util.Arrays.stream(source).map(Vector4f::new).toArray(Vector4f[]::new);
            Vector4f[] polygon = PortalOpeningClipping.clip(source, zero);
            check(polygon.length == 6, "camera-plane fixture must retain a hexagon");
            double fx = 1 / Math.tan(Math.toRadians(35)) * 9 / 16;
            double top = fx - 9.0 / 16, right = fx * (1 - 1 / halfZ), height = 1 / Math.tan(Math.toRadians(35)) / halfZ;
            double[][] expected = {{-1, -1}, {top, -1}, {right, -height}, {right, height}, {top, 1}, {-1, 1}};
            for (double[] point : expected) check(java.util.Arrays.stream(polygon)
                .anyMatch(v -> Math.abs(v.x - point[0]) < 2e-5 && Math.abs(v.y - point[1]) < 2e-5), "derived vertex missing");
            for (Vector4f v : polygon) {
                check(v.isFinite() && v.w == 1, "finite divided coordinates");
                check(Math.abs(v.x) <= 1.00001 && Math.abs(v.y) <= 1.00001
                    && v.z >= (zero ? 0 : -1) - 1e-5 && v.z <= 1.00001, "device clip range");
            }
            for (i = 0; i < source.length; i++) check(source[i].equals(snapshot[i]), "input mutation");
            Vector4f[] behind = {new Vector4f(-1, -1, .05f, -2), new Vector4f(1, -1, .05f, -2),
                new Vector4f(1, 1, .05f, -2), new Vector4f(-1, 1, .05f, -2)};
            check(PortalOpeningClipping.clip(behind, zero).length == 0, "fully behind camera");
            Vector4f[] nearCrossing = {new Vector4f(-.01f, -.01f, 2, 1), new Vector4f(.01f, -.01f, .5f, 1),
                new Vector4f(.01f, .01f, .5f, 1), new Vector4f(-.01f, .01f, 2, 1)};
            var nearClipped = PortalOpeningClipping.clip(nearCrossing, zero);
            check(nearClipped.length == 4, "reversed near crossing");
            check(java.util.Arrays.stream(nearClipped).allMatch(v -> v.z <= 1), "reversed near clipping z<=w");
            Vector4f[] invalid = {new Vector4f(Float.NaN, 0, 0, 1), new Vector4f(1, 0, 0, 1), new Vector4f(0, 1, 0, 1)};
            check(PortalOpeningClipping.clip(invalid, zero).length == 0, "nonfinite input");
        }
        System.out.println("Portal opening clipping passed " + assertions + " assertions (both device clip ranges)");
    }

    private static void check(boolean condition, String message) {
        assertions++;
        if (!condition) throw new AssertionError(message);
    }
}
