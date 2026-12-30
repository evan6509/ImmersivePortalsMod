package qouteall.imm_ptl.core.render.renderer;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/** Exercises root selection before any destination is allocated. No world or GPU needed. */
public final class PortalVisibilityCheck {
    public static void main(String[] args) {
        for (boolean zeroToOne : new boolean[]{false, true}) {
            Matrix4f projection = new Matrix4f().setPerspective((float) Math.toRadians(70), 16f / 9, 2048, .05f, zeroToOne);
            var visibility = new PortalVisibility(new Vec3(.5, .5, .5), projection);
            var roots = new ArrayList<AABB>();
            for (int i = 0; i < 8; i++) roots.add(new AABB(-1, -1, -8 - i, 2, 2, -8 - i));
            var ninth = new AABB(12, -1, -16, 14, 2, -16);
            roots.add(ninth);
            PortalVisibility.OpaqueBlock wall = (x, y, z) -> z == -5 && Math.abs(x) <= 1 && Math.abs(y) <= 1;
            Predicate<AABB> hidden = box -> visibility.covered(box, wall);
            for (int i = 0; i < 8; i++) require(hidden.test(roots.get(i)), "near portal escaped the wall");
            require(!hidden.test(ninth), "far opening at the side of the wall was covered");
            List<AABB> crowded = PortalVisibility.select(roots, 8, box -> true, hidden);
            require(crowded.size() == 8 && crowded.getFirst() == ninth, "eight hidden roots starved a visible ninth");
            require(crowded.subList(1, 8).equals(roots.subList(0, 7)), "deferred roots lost nearest-first order");
            require(PortalVisibility.select(roots, 1, box -> true, hidden).equals(List.of(ninth)), "single draw budget");
            require(PortalVisibility.select(roots, 8, box -> true, box -> visibility.covered(box, (x,y,z) -> false))
                .equals(roots.subList(0, 8)), "wall removal did not restore the closest eight immediately");
            require(PortalVisibility.select(roots, 1, box -> box == ninth, box -> false).equals(List.of(ninth)),
                "fully clipped openings exhausted the budget");

            var wide = new AABB(-4, -4, -8, 5, 5, -8);
            require(!visibility.covered(wide, (x,y,z) -> z == -5 && x != 1), "missed off-center slit");
            require(!visibility.covered(wide, (x,y,z) -> z == -5 && x < 2), "missed visible edge");
            require(!visibility.covered(wide, (x,y,z) -> z == -10), "wall behind the aperture");
            require(!visibility.covered(wide, (x,y,z) -> z == 0), "eye inside a block");
            require(visibility.covered(new AABB(8,-1,-2,9,1,1), (x,y,z) -> x == 3), "positive X wall");
            require(visibility.covered(new AABB(-2,8,-2,2,10,1), (x,y,z) -> y == 3), "ceiling");
            require(visibility.covered(new AABB(-2,-10,-2,2,-8,1), (x,y,z) -> y == -4), "floor");

            var slender = new AABB(.49, .49, -8, .51, .51, -8);
            PortalVisibility.OpaqueBlock column = (x,y,z) -> x == 0 && y == 0 && z == -5;
            require(visibility.covered(slender, column), "centered opening");
            var shifted = new PortalVisibility(new Vec3(.5, .5, .5), new Matrix4f(projection).translate(-1.8f, 0, 0));
            require(!shifted.covered(slender, column), "translated eye kept stale center coverage");
        }
        System.out.println("Portal visibility checks passed for both clip ranges");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
