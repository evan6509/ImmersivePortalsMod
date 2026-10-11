package qouteall.imm_ptl.core.collision;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import qouteall.q_misc_util.my_util.Plane;

import java.util.ArrayList;
import java.util.List;

/**
 * A moving AABB clipped by the same ordered planes as the static active collision box.
 * Plane crossings and projected-corner reorderings divide the motion into affine boxes.
 * Testing all six bounds over one shared time interval avoids both tunnelling and the
 * false positives produced by a single enclosing box or a translated clipped endpoint.
 */
public final class ActiveCollisionSweep {
    private final List<TestSegment> segments;

    public ActiveCollisionSweep(AABB rawStart, Vec3 travel, List<Plane> planes) {
        List<Segment> current = List.of(new Segment(0, 1, rawStart, rawStart.move(travel)));
        for (Plane plane : planes) {
            List<Segment> next = new ArrayList<>();
            for (Segment segment : current) {
                clip(segment, plane, next);
            }
            current = mergeAdjacent(next);
        }
        segments = current.stream().map(segment -> new TestSegment(
            segment.from, segment.to,
            rawStart.move(travel.scale(segment.start)), rawStart.move(travel.scale(segment.end))
        )).toList();
    }

    public int segmentCount() {
        return segments.size();
    }

    private static List<Segment> mergeAdjacent(List<Segment> pieces) {
        List<Segment> result = new ArrayList<>(pieces.size());
        for (Segment piece : pieces) {
            if (!result.isEmpty()) {
                Segment previous = result.getLast();
                if (previous.end == piece.start && previous.to.equals(piece.from)) {
                    Segment combined = new Segment(previous.start, piece.end, previous.from, piece.to);
                    AABB expectedJoin = combined.at((previous.end - combined.start) / (combined.end - combined.start));
                    if (sameBounds(expectedJoin, previous.to)) {
                        result.set(result.size() - 1, combined);
                        continue;
                    }
                }
            }
            result.add(piece);
        }
        return result;
    }

    private static boolean sameBounds(AABB a, AABB b) {
        return Math.abs(a.minX - b.minX) < 1.0E-12 && Math.abs(a.maxX - b.maxX) < 1.0E-12
            && Math.abs(a.minY - b.minY) < 1.0E-12 && Math.abs(a.maxY - b.maxY) < 1.0E-12
            && Math.abs(a.minZ - b.minZ) < 1.0E-12 && Math.abs(a.maxZ - b.maxZ) < 1.0E-12;
    }

    public boolean intersects(AABB target, double inset) {
        return intersects(target, inset, false);
    }

    /**
     * clipBox's rotated-corner approximation can extend outside the raw entity box.
     * Block effects retain vanilla's raw-box exposure as an additional constraint.
     */
    public boolean intersectsWithinRaw(AABB target, double inset) {
        return intersects(target, inset, true);
    }

    private boolean intersects(AABB target, double inset, boolean constrainToRaw) {
        TimeRange time = new TimeRange();
        for (TestSegment segment : segments) {
            time.min = 0;
            time.max = 1;
            if (!overlaps(time, segment.from, segment.to, target, inset)) {
                continue;
            }
            if (constrainToRaw) {
                if (!overlaps(time, segment.rawFrom, segment.rawTo, target, inset)
                    || !overlaps(time, segment.from, segment.to, segment.rawFrom, segment.rawTo, inset)) {
                    continue;
                }
            }
            return true;
        }
        return false;
    }

    private static boolean overlaps(TimeRange time, AABB from, AABB to, AABB target, double inset) {
        return overlaps(time, from, to, target, target, inset);
    }

    private static boolean overlaps(TimeRange time, AABB from, AABB to, AABB otherFrom, AABB otherTo, double inset) {
        return time.positive(from.maxX - otherFrom.minX - inset, to.maxX - otherTo.minX - inset)
            && time.positive(otherFrom.maxX - from.minX - inset, otherTo.maxX - to.minX - inset)
            && time.positive(from.maxY - otherFrom.minY - inset, to.maxY - otherTo.minY - inset)
            && time.positive(otherFrom.maxY - from.minY - inset, otherTo.maxY - to.minY - inset)
            && time.positive(from.maxZ - otherFrom.minZ - inset, to.maxZ - otherTo.minZ - inset)
            && time.positive(otherFrom.maxZ - from.minZ - inset, otherTo.maxZ - to.minZ - inset);
    }

    private static void clip(Segment segment, Plane plane, List<Segment> result) {
        Vec3 normal = plane.normal();
        Vec3 pushedFrom = corner(segment.from, normal, false);
        Vec3 pushedTo = corner(segment.to, normal, false);
        Vec3 fixedFrom = corner(segment.from, normal, true);
        Vec3 fixedTo = corner(segment.to, normal, true);
        double pushedDistanceFrom = plane.getDistanceTo(pushedFrom);
        double pushedDistanceTo = plane.getDistanceTo(pushedTo);
        double fixedDistanceFrom = plane.getDistanceTo(fixedFrom);
        double fixedDistanceTo = plane.getDistanceTo(fixedTo);
        List<Double> cuts = new ArrayList<>(List.of(0.0, 1.0));
        addRoot(cuts, pushedDistanceFrom, pushedDistanceTo);
        addRoot(cuts, fixedDistanceFrom, fixedDistanceTo);
        cuts.sort(Double::compare);
        for (int i = 1; i < cuts.size(); i++) {
            double start = cuts.get(i - 1);
            double end = cuts.get(i);
            if (start == end) {
                continue;
            }
            double midpoint = (start + end) * 0.5;
            if (lerp(pushedDistanceFrom, pushedDistanceTo, midpoint) > 0) {
                result.add(segment.slice(start, end));
            }
            else if (lerp(fixedDistanceFrom, fixedDistanceTo, midpoint) > 0) {
                Vec3 projectedFrom = project(pushedFrom.lerp(pushedTo, start), plane);
                Vec3 projectedTo = project(pushedFrom.lerp(pushedTo, end), plane);
                Vec3 staticFrom = fixedFrom.lerp(fixedTo, start);
                Vec3 staticTo = fixedFrom.lerp(fixedTo, end);
                // AABB(Vec3, Vec3) sorts each coordinate. Projection can cross the
                // fixed corner for rotated planes, creating another affine boundary.
                List<Double> coordinateCuts = new ArrayList<>(List.of(0.0, 1.0));
                addRoot(coordinateCuts, projectedFrom.x - staticFrom.x, projectedTo.x - staticTo.x);
                addRoot(coordinateCuts, projectedFrom.y - staticFrom.y, projectedTo.y - staticTo.y);
                addRoot(coordinateCuts, projectedFrom.z - staticFrom.z, projectedTo.z - staticTo.z);
                coordinateCuts.sort(Double::compare);
                for (int j = 1; j < coordinateCuts.size(); j++) {
                    double a = coordinateCuts.get(j - 1);
                    double b = coordinateCuts.get(j);
                    if (a != b) {
                        result.add(new Segment(
                            lerp(segment.start, segment.end, lerp(start, end, a)),
                            lerp(segment.start, segment.end, lerp(start, end, b)),
                            new AABB(projectedFrom.lerp(projectedTo, a), staticFrom.lerp(staticTo, a)),
                            new AABB(projectedFrom.lerp(projectedTo, b), staticFrom.lerp(staticTo, b))
                        ));
                    }
                }
            }
            // A fully clipped interval contributes no box, even when both motion
            // endpoints are clipped and an intermediate interval remains active.
        }
    }

    private static Vec3 corner(AABB box, Vec3 normal, boolean fixed) {
        return new Vec3(
            (normal.x > 0) == fixed ? box.maxX : box.minX,
            (normal.y > 0) == fixed ? box.maxY : box.minY,
            (normal.z > 0) == fixed ? box.maxZ : box.minZ
        );
    }

    private static Vec3 project(Vec3 corner, Plane plane) {
        double distance = plane.getDistanceTo(corner) / plane.normal().lengthSqr();
        return corner.subtract(plane.normal().scale(distance));
    }

    private static void addRoot(List<Double> cuts, double from, double to) {
        if ((from < 0 && to > 0) || (from > 0 && to < 0)) {
            cuts.add(from / (from - to));
        }
    }

    private static double lerp(double from, double to, double time) {
        return from + (to - from) * time;
    }

    private record Segment(double start, double end, AABB from, AABB to) {
        private Segment slice(double a, double b) {
            return new Segment(lerp(start, end, a), lerp(start, end, b), at(a), at(b));
        }

        private AABB at(double time) {
            return new AABB(
                lerp(from.minX, to.minX, time), lerp(from.minY, to.minY, time), lerp(from.minZ, to.minZ, time),
                lerp(from.maxX, to.maxX, time), lerp(from.maxY, to.maxY, time), lerp(from.maxZ, to.maxZ, time)
            );
        }
    }

    private record TestSegment(AABB from, AABB to, AABB rawFrom, AABB rawTo) {}

    private static final class TimeRange {
        private double min = 0;
        private double max = 1;

        /** Intersect this range with the strict affine inequality value(t) > 0. */
        private boolean positive(double from, double to) {
            if (from <= 0 && to <= 0) {
                return false;
            }
            if (from <= 0) {
                min = Math.max(min, from / (from - to));
            }
            else if (to <= 0) {
                max = Math.min(max, from / (from - to));
            }
            return min < max;
        }
    }
}
