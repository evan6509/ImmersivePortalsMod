package qouteall.imm_ptl.core.compat.sodium_compatibility;

import net.caffeinemc.mods.sodium.client.render.viewport.Viewport;
import net.caffeinemc.mods.sodium.client.render.viewport.frustum.Frustum;
import org.joml.FrustumIntersection;
import qouteall.q_misc_util.my_util.BoxPredicateF;

/**
 * The camera's frustum narrowed to the opening of the portal that a view is seen through.
 * Sodium also reads it on its culling thread, so it holds no state of the current view.
 */
public record OpeningFrustum(Frustum frustum, BoxPredicateF outsideOpening) implements Frustum {
    @Override
    public boolean testAab(float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
        return frustum.testAab(minX, minY, minZ, maxX, maxY, maxZ)
            && !outsideOpening.test(minX, minY, minZ, maxX, maxY, maxZ);
    }

    @Override
    public int intersectAab(float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
        int result = frustum.intersectAab(minX, minY, minZ, maxX, maxY, maxZ);
        if (result != FrustumIntersection.INSIDE && result != FrustumIntersection.INTERSECT) return result;
        // Parts of a box inside the camera's frustum can still be outside the opening.
        return outsideOpening.test(minX, minY, minZ, maxX, maxY, maxZ)
            ? FrustumIntersection.OUTSIDE : FrustumIntersection.INTERSECT;
    }

    @Override
    public boolean testSection(float x, float y, float z) {
        return frustum.testSection(x, y, z) && !isSectionOutside(x, y, z, Viewport.CHUNK_SECTION_PADDED_RADIUS);
    }

    @Override
    public boolean testSectionExpanded(float x, float y, float z, float extend) {
        return frustum.testSectionExpanded(x, y, z, extend)
            && !isSectionOutside(x, y, z, Viewport.CHUNK_SECTION_PADDED_RADIUS + extend);
    }

    private boolean isSectionOutside(float x, float y, float z, float radius) {
        return outsideOpening.test(x - radius, y - radius, z - radius, x + radius, y + radius, z + radius);
    }
}
