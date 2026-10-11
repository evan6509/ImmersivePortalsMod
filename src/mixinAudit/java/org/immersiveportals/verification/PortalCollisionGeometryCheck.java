package org.immersiveportals.verification;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import qouteall.imm_ptl.core.collision.ActiveCollisionSweep;
import qouteall.q_misc_util.my_util.Plane;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Pure geometry verification: no game, world, registry or mod initialization. */
public final class PortalCollisionGeometryCheck {
    private static int assertions;

    public static void main(String[] args) {
        Plane front = new Plane(Vec3.ZERO, new Vec3(1, 0, 0));
        Plane back = new Plane(new Vec3(1, 0, 0), new Vec3(-1, 0, 0));
        AABB raw = new AABB(-0.5, 0, 0, 0.5, 1, 1);
        ActiveCollisionSweep shrinking = new ActiveCollisionSweep(raw, new Vec3(-2, 0, 0), List.of(front));
        expect(shrinking.intersectsWithinRaw(new AABB(0.2, 0.2, 0.2, 0.3, 0.8, 0.8), 1.0E-7),
            "active start must survive a null endpoint");
        expect(!shrinking.intersectsWithinRaw(new AABB(-1, 0, 0, 0, 1, 1), 0),
            "full cube behind portal must not apply effects");

        ActiveCollisionSweep intermediate = new ActiveCollisionSweep(
            new AABB(-1.1, 0, 0, -0.9, 1, 1), new Vec3(3, 0, 0), List.of(front, back)
        );
        expect(intermediate.intersectsWithinRaw(new AABB(0.4, 0.2, 0.2, 0.6, 0.8, 0.8), 1.0E-7),
            "two null endpoints can have an active intermediate interval");
        expect(!intermediate.intersectsWithinRaw(new AABB(1.1, 0, 0, 2, 1, 1), 0),
            "second portal must also clip the sweep");
        ActiveCollisionSweep absent = new ActiveCollisionSweep(
            new AABB(-2, 0, 0, -1, 1, 1), Vec3.ZERO, List.of(front)
        );
        expect(!absent.intersectsWithinRaw(new AABB(-2, 0, 0, -1, 1, 1), 0),
            "fully clipped stationary box must have no effects");

        ActiveCollisionSweep diagonal = new ActiveCollisionSweep(
            new AABB(-0.1, -0.1, 0, 0.1, 0.1, 1), new Vec3(10, 10, 0), List.of()
        );
        expect(!diagonal.intersectsWithinRaw(new AABB(8, 1, 0, 9, 2, 1), 1.0E-7),
            "each axis must intersect at the same time, not merely inside the sweep envelope");

        Plane rotated = new Plane(new Vec3(7.5, 0, 0), new Vec3(1, 1, 0));
        AABB wide = new AABB(0, 0, 0, 10, 1, 1);
        AABB overshoot = new AABB(4, 2, 0.2, 5, 3, 0.8);
        ActiveCollisionSweep rotatedStatic = new ActiveCollisionSweep(wide, Vec3.ZERO, List.of(rotated));
        expect(rotatedStatic.intersects(overshoot, 0), "preserve rotated clipBox corner reordering");
        expect(!rotatedStatic.intersectsWithinRaw(overshoot, 0), "effects must retain vanilla raw exposure");
        ActiveCollisionSweep rotatedMoving = new ActiveCollisionSweep(wide, new Vec3(7.5, 0, 0), List.of(rotated));
        expect(rotatedMoving.intersectsWithinRaw(new AABB(8, 0.4, 0.2, 9, 0.6, 0.8), 1.0E-7),
            "projected coordinate crossing must not lose the later active interval");

        AABB thinOverlap = new AABB(0.1, 0.5 - 5.0E-6, 0.1, 0.9, 1.5, 0.9);
        ActiveCollisionSweep partial = new ActiveCollisionSweep(thinOverlap, Vec3.ZERO, List.of(front));
        expect(partial.intersectsWithinRaw(new AABB(0, 0, 0, 1, 0.5, 1), 1.0E-7),
            "partial block narrow phase must use raw box, not traversal deflation");
        Plane thinPlane = new Plane(new Vec3(1 - 5.0E-6, 0, 0), new Vec3(1, 0, 0));
        ActiveCollisionSweep thinActive = new ActiveCollisionSweep(new AABB(0, 0, 0, 1, 1, 1), Vec3.ZERO, List.of(thinPlane));
        expect(thinActive.intersectsWithinRaw(new AABB(1 - 4.0E-6, 0.2, 0.2, 1, 0.8, 0.8), 1.0E-7),
            "cell filter must retain raw active sliver even when deflated box is fully clipped");
        ActiveCollisionSweep fluid = new ActiveCollisionSweep(
            new AABB(10.1, 64.2, 20.1, 10.9, 65.2, 20.9), Vec3.ZERO,
            List.of(new Plane(new Vec3(10, 0, 0), new Vec3(1, 0, 0)))
        );
        expect(fluid.intersectsWithinRaw(new AABB(10, 64, 20, 11, 64.3, 21), 1.0E-7),
            "fluid shape is already world positioned and preserves its height");
        expect(!fluid.intersectsWithinRaw(new AABB(10, 64, 20, 11, 64.1, 21), 1.0E-7),
            "full-cell replacement would invent a fluid hit above the fluid surface");

        Random random = new Random(262);
        int maxPieces = 0;
        int activeProbes = 0;
        for (int sample = 0; sample < 400; sample++) {
            AABB start = new AABB(-2, -2, -2, 2, 2, 2);
            Vec3 travel = new Vec3(8, 8, 8);
            List<Plane> planes = new ArrayList<>();
            // Six portals, each with three orthogonal rotated box faces. The
            // endpoint remains active, so this cannot pass by clipping everything.
            for (int portalIndex = 0; portalIndex < 6; portalIndex++) {
                float xAngle = (random.nextFloat() * 2 - 1) * 0.12F;
                float yAngle = (random.nextFloat() * 2 - 1) * 0.12F;
                float zAngle = (random.nextFloat() * 2 - 1) * 0.12F;
                for (Vec3 axis : List.of(new Vec3(1, 0, 0), new Vec3(0, 1, 0), new Vec3(0, 0, 1))) {
                    Vec3 normal = axis.xRot(xAngle).yRot(yAngle).zRot(zAngle);
                    planes.add(new Plane(normal.scale(1 + random.nextDouble()), normal));
                    ActiveCollisionSweep prefix = new ActiveCollisionSweep(start, travel, planes);
                    maxPieces = Math.max(maxPieces, prefix.segmentCount());
                    expect(prefix.segmentCount() < 4096, "maximum-plane prefixes must stay practical");
                }
            }
            ActiveCollisionSweep sweep = new ActiveCollisionSweep(start, travel, planes);
            maxPieces = Math.max(maxPieces, sweep.segmentCount());
            expect(sweep.segmentCount() > 0, "maximum-plane stress must retain an active interval");
            expect(sweep.segmentCount() < 4096, "representative maximum-plane sweep must stay practical");
            int sampleProbes = 0;
            for (int timeIndex = 0; timeIndex < 64; timeIndex++) {
                double time = (timeIndex + 0.5) / 64;
                AABB rawAtTime = start.move(travel.scale(time));
                AABB clipped = clipStatically(rawAtTime, planes);
                if (clipped == null) {
                    continue;
                }
                AABB common = intersection(rawAtTime, clipped);
                if (common == null || common.getXsize() < 1.0E-4 || common.getYsize() < 1.0E-4 || common.getZsize() < 1.0E-4) {
                    continue;
                }
                AABB probe = new AABB(common.getCenter().add(-1.0E-5, -1.0E-5, -1.0E-5),
                    common.getCenter().add(1.0E-5, 1.0E-5, 1.0E-5));
                expect(sweep.intersectsWithinRaw(probe, 1.0E-7), "sampled static active point must remain in exact sweep");
                sampleProbes++;
            }
            expect(sampleProbes > 0, "every structured stress case must exercise an active static probe");
            activeProbes += sampleProbes;
        }
        // Independent vanilla sweep comparison also covers the unclipped helper math.
        for (int sample = 0; sample < 1000; sample++) {
            AABB start = randomBox(random);
            Vec3 travel = randomVector(random, 8);
            AABB probe = randomBox(random);
            boolean expected = start.collidedAlongVector(travel, List.of(probe));
            boolean actual = new ActiveCollisionSweep(start, travel, List.of()).intersectsWithinRaw(probe, 1.0E-7);
            expect(expected == actual, "unclipped helper must agree with vanilla swept AABB narrow phase");
        }
        System.out.println("Portal collision geometry passed: " + assertions + " assertions; active stress probes=" + activeProbes
            + "; maximum observed affine pieces=" + maxPieces);
    }

    private static AABB randomBox(Random random) {
        Vec3 min = randomVector(random, 5);
        return new AABB(min, min.add(random.nextDouble() * 3 + 0.1, random.nextDouble() * 3 + 0.1, random.nextDouble() * 3 + 0.1));
    }

    private static Vec3 randomVector(Random random, double radius) {
        return new Vec3((random.nextDouble() * 2 - 1) * radius,
            (random.nextDouble() * 2 - 1) * radius, (random.nextDouble() * 2 - 1) * radius);
    }

    /** Independent static oracle matching CollisionHelper.clipBox without initializing mod classes. */
    private static AABB clipStatically(AABB box, List<Plane> planes) {
        for (Plane plane : planes) {
            Vec3 normal = plane.normal();
            Vec3 pushed = new Vec3(normal.x > 0 ? box.minX : box.maxX,
                normal.y > 0 ? box.minY : box.maxY, normal.z > 0 ? box.minZ : box.maxZ);
            Vec3 fixed = new Vec3(normal.x > 0 ? box.maxX : box.minX,
                normal.y > 0 ? box.maxY : box.minY, normal.z > 0 ? box.maxZ : box.minZ);
            double push = plane.pos().subtract(pushed).dot(normal) / normal.lengthSqr();
            if (push < 0) {
                continue;
            }
            if (fixed.subtract(plane.pos()).dot(normal) <= 0) {
                return null;
            }
            box = new AABB(pushed.add(normal.scale(push)), fixed);
        }
        return box;
    }

    private static AABB intersection(AABB a, AABB b) {
        double minX = Math.max(a.minX, b.minX), minY = Math.max(a.minY, b.minY), minZ = Math.max(a.minZ, b.minZ);
        double maxX = Math.min(a.maxX, b.maxX), maxY = Math.min(a.maxY, b.maxY), maxZ = Math.min(a.maxZ, b.maxZ);
        return minX < maxX && minY < maxY && minZ < maxZ ? new AABB(minX, minY, minZ, maxX, maxY, maxZ) : null;
    }

    private static void expect(boolean condition, String message) {
        assertions++;
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
