package org.immersiveportals.verification;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import qouteall.imm_ptl.core.collision.CollisionHelper;

import java.util.List;

/** Plain-JVM shape checks; this does not create a Minecraft client or server. */
public final class GravityCollisionMathCheck {
    public static void main(String[] arguments) {
        AABB box = new AABB(0, 0, 0, 1, 1, 1);
        int assertions = 0;
        for (Direction gravity : Direction.values()) {
            // DOWN delegates to the vanilla mixin invoker and is covered in the integrated fixture.
            if (gravity == Direction.DOWN) continue;
            Vec3 freeMove = new Vec3(0.4, -0.3, 0.2);
            expect(CollisionHelper.collideWithShapes(freeMove, box, List.of(), gravity).equals(freeMove),
                "free movement changed under " + gravity);
            assertions++;
            if (gravity.getAxis() == Direction.Axis.X) {
                Vec3 result = CollisionHelper.collideWithShapes(new Vec3(1, 1, 0), box,
                    List.of(Shapes.create(new AABB(1.5, 1.5, 0, 2.5, 2.5, 1))), gravity);
                expect(result.distanceToSqr(new Vec3(1, 0.5, 0)) < 1.0E-20,
                    "X gravity resolved the horizontal Y axis before the gravity axis: " + result);
                assertions++;
            }
            else if (gravity.getAxis() == Direction.Axis.Z) {
                Vec3 result = CollisionHelper.collideWithShapes(new Vec3(0, 1, 1), box,
                    List.of(Shapes.create(new AABB(0, 1.5, 1.5, 1, 2.5, 2.5))), gravity);
                expect(result.distanceToSqr(new Vec3(0, 0.5, 1)) < 1.0E-20,
                    "Z gravity resolved the horizontal Y axis before the gravity axis: " + result);
                assertions++;
            }
            else {
                Vec3 result = CollisionHelper.collideWithShapes(new Vec3(1, 1, 0), box,
                    List.of(Shapes.create(new AABB(1.5, 1.5, 0, 2.5, 2.5, 1))), gravity);
                expect(result.distanceToSqr(new Vec3(0.5, 1, 0)) < 1.0E-20,
                    "upward gravity stopped resolving its Y axis first: " + result);
                assertions++;
            }
        }
        System.out.println("Gravity collision math verification passed: " + assertions + " assertions");
    }

    private static void expect(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
