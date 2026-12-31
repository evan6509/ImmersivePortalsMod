package qouteall.imm_ptl.core.render.renderer;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/** Conservative root ordering before the main camera's depth buffer exists. */
final class PortalVisibility {
    @FunctionalInterface
    interface OpaqueBlock {
        boolean at(int x, int y, int z);
    }

    private final double[] eye;
    private final double nearRadius;

    PortalVisibility(Vec3 camera, Matrix4f mvp) {
        // The projection includes bobbing. Recover the eye and the extent of the
        // reversed-Z near plane in camera-relative world coordinates.
        Matrix4f inverse = new Matrix4f(mvp).invert();
        Vector4f origin = inverse.transform(new Vector4f(0, 0, 1, 0));
        origin.div(origin.w);
        eye = new double[]{camera.x + origin.x, camera.y + origin.y, camera.z + origin.z};
        double radius = 0;
        for (int x = -1; x <= 1; x += 2) for (int y = -1; y <= 1; y += 2) {
            Vector3f corner = inverse.transformProject(new Vector3f(x, y, 1));
            radius = Math.max(radius, corner.distance(origin.x, origin.y, origin.z));
        }
        nearRadius = radius;
    }

    /** Preserve nearest-first within each group. Never discard a view on occlusion evidence alone. */
    static <T> List<T> select(List<T> nearest, int limit, Predicate<T> hasOpening, Predicate<T> covered) {
        if (nearest.size() <= limit) return nearest;
        var selected = new ArrayList<T>(limit);
        var deferred = new ArrayList<T>(limit);
        for (T candidate : nearest) {
            if (!hasOpening.test(candidate)) continue;
            if (covered.test(candidate)) {
                if (deferred.size() < limit) deferred.add(candidate);
            } else {
                selected.add(candidate);
                if (selected.size() == limit) return selected;
            }
        }
        selected.addAll(deferred.subList(0, Math.min(deferred.size(), limit - selected.size())));
        return selected;
    }

    /**
     * Project the entire aperture bounds onto each intervening grid plane. Only a
     * complete rectangle of opaque block faces proves coverage. A center ray (or
     * even a ray to every corner) could miss a visible slit in the middle.
     */
    boolean covered(AABB bounds, OpaqueBlock opaque) {
        if (!Double.isFinite(nearRadius)) return false;
        double[] min = {bounds.minX, bounds.minY, bounds.minZ};
        double[] max = {bounds.maxX, bounds.maxY, bounds.maxZ};
        int[] pos = new int[3];
        // Bound the work for large/global portals. Uncertain coverage gets priority.
        int remaining = 2048;
        for (int axis = 0; axis < 3; axis++) {
            int u = (axis + 1) % 3, v = (axis + 2) % 3;
            double origin = eye[axis];
            int step = min[axis] > origin ? 1 : -1;
            double near = step > 0 ? min[axis] - origin : origin - max[axis];
            double far = step > 0 ? max[axis] - origin : origin - min[axis];
            if (!(near > nearRadius)) continue;
            double face = step > 0 ? Math.floor(origin) + 1 : Math.ceil(origin) - 1;
            for (; step * (face - origin) < near; face += step) {
                double distance = Math.abs(face - origin);
                if (distance <= nearRadius) continue;
                double a = distance / far, b = distance / near;
                int minU = lower(eye[u], min[u], a, b), maxU = upper(eye[u], max[u], a, b);
                int minV = lower(eye[v], min[v], a, b), maxV = upper(eye[v], max[v], a, b);
                pos[axis] = (int) face - (step < 0 ? 1 : 0);
                boolean solid = true;
                for (pos[u] = minU; pos[u] <= maxU && solid; pos[u]++) {
                    for (pos[v] = minV; pos[v] <= maxV; pos[v]++) {
                        if (--remaining < 0) return false;
                        if (!opaque.at(pos[0], pos[1], pos[2])) {
                            solid = false;
                            break;
                        }
                    }
                }
                if (solid) return true;
            }
        }
        return false;
    }

    private static int lower(double origin, double edge, double a, double b) {
        return (int) Math.floor(origin + (edge - origin) * (edge < origin ? b : a));
    }

    private static int upper(double origin, double edge, double a, double b) {
        return (int) Math.floor(origin + (edge - origin) * (edge > origin ? b : a));
    }
}
