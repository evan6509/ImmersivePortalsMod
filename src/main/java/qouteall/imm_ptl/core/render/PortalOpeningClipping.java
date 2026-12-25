package qouteall.imm_ptl.core.render;

import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.List;

/** Clips a perimeter in homogeneous device space, before any perspective divide. */
final class PortalOpeningClipping {
    private PortalOpeningClipping() {}

    static Vector4f[] clip(Vector4f[] perimeter, boolean zeroToOne) {
        List<Vector4f> polygon = new ArrayList<>(List.of(perimeter));
        for (Vector4f vertex : polygon) if (!vertex.isFinite()) return new Vector4f[0];
        for (int plane = 0; plane < 6 && !polygon.isEmpty(); plane++) {
            var retained = new ArrayList<Vector4f>();
            Vector4f previous = polygon.getLast();
            float previousDistance = distance(previous, plane, zeroToOne);
            for (Vector4f current : polygon) {
                float currentDistance = distance(current, plane, zeroToOne);
                if ((previousDistance >= 0) != (currentDistance >= 0)) {
                    float fraction = previousDistance / (previousDistance - currentDistance);
                    retained.add(new Vector4f(previous).lerp(current, fraction));
                }
                if (currentDistance >= 0) retained.add(current);
                previous = current;
                previousDistance = currentDistance;
            }
            polygon = retained;
        }
        if (polygon.size() < 3) return new Vector4f[0];
        for (int i = 0; i < polygon.size(); i++) {
            Vector4f v = polygon.get(i);
            // All six inequalities imply w >= 0; the projective origin has no image.
            if (v.w <= 0) return new Vector4f[0];
            Vector4f divided = new Vector4f(v).div(v.w);
            if (!divided.isFinite()) return new Vector4f[0];
            divided.w = 1;
            polygon.set(i, divided);
        }
        return polygon.toArray(Vector4f[]::new);
    }

    private static float distance(Vector4f v, int plane, boolean zeroToOne) {
        return switch (plane) {
            case 0 -> v.w + v.x;
            case 1 -> v.w - v.x;
            case 2 -> v.w + v.y;
            case 3 -> v.w - v.y;
            case 4 -> zeroToOne ? v.z : v.w + v.z;
            // Reversed-Z: the near boundary is z=w, the far boundary is z=0/-w.
            case 5 -> v.w - v.z;
            default -> throw new AssertionError(plane);
        };
    }
}
