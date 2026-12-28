package org.immersiveportals.verification;

import net.minecraft.gizmos.Gizmo;
import net.minecraft.gizmos.GizmoCollector;
import net.minecraft.gizmos.GizmoProperties;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.LineGizmo;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import qouteall.imm_ptl.peripheral.wand.WandGizmoRenderer;

import java.util.ArrayList;
import java.util.List;

/** Checks emitted primitives without a Minecraft instance, window or GPU. */
public final class PortalWandGizmoCheck {
    private static final int COLOR = 0x8033ccff;

    public static void main(String[] args) {
        checkWorldCoordinatesAndAttributes();
        checkSeparateLinePairs();
        checkClosedStripAndTransparentSeparators();
        checkOverlayCoordinates();
        checkDegenerateLines();
        System.out.println("Portal wand gizmo checks passed: 5 cases");
    }

    private static void checkWorldCoordinatesAndAttributes() {
        CapturingCollector collector = new CapturingCollector();
        Vec3 camera = new Vec3(29_999_999.125, 128.25, -29_999_999.375);
        Matrix4f pose = new Matrix4f().translation(0.125f, 0.25f, -0.125f);
        try (var collection = Gizmos.withCollector(collector);
             var lines = new WandGizmoRenderer(camera)) {
            lines.addVertex(pose, 0, 0, 0).setColor(COLOR).setLineWidth(1.25f);
            lines.addVertex(pose, 0.25f, 0.5f, 0.125f).setColor(COLOR).setLineWidth(1.25f);
        }
        LineGizmo line = onlyLine(collector);
        requireVec(line.start(), camera.add(0.125, 0.25, -0.125));
        requireVec(line.end(), camera.add(0.375, 0.75, 0));
        require(line.color() == COLOR, "ARGB including translucent alpha changed");
        require(line.width() == 1.25f, "Explicit stroke width changed");
        require(!collector.lines.getFirst().alwaysOnTop, "Normal wire unexpectedly ignores depth");
    }

    private static void checkSeparateLinePairs() {
        CapturingCollector collector = new CapturingCollector();
        try (var collection = Gizmos.withCollector(collector);
             var lines = new WandGizmoRenderer(Vec3.ZERO)) {
            vertex(lines, 0, 0, COLOR);
            vertex(lines, 1, 0, COLOR);
            vertex(lines, 100, 0, COLOR);
            vertex(lines, 101, 0, COLOR);
        }
        require(collector.lines.size() == 2, "Line pairs were joined or final pair was lost");
        requireVec(collector.lines.get(0).line().end(), new Vec3(1, 0, 0));
        requireVec(collector.lines.get(1).line().start(), new Vec3(100, 0, 0));
    }

    private static void checkClosedStripAndTransparentSeparators() {
        CapturingCollector collector = new CapturingCollector();
        try (var collection = Gizmos.withCollector(collector);
             var lines = WandGizmoRenderer.lineStrip(Vec3.ZERO)) {
            vertex(lines, 0, 0, 0);
            vertex(lines, 0, 0, COLOR);
            vertex(lines, 1, 0, COLOR);
            vertex(lines, 1, 1, COLOR);
            vertex(lines, 0, 1, COLOR);
            vertex(lines, 0, 0, COLOR);
            vertex(lines, 0, 0, 0);
            vertex(lines, 100, 0, 0);
            vertex(lines, 100, 0, COLOR);
            vertex(lines, 101, 0, COLOR);
            vertex(lines, 101, 0, 0);
        }
        require(collector.lines.size() == 5, "Strip contains missing edges or separator bridges");
        requireVec(collector.lines.get(3).line().start(), new Vec3(0, 1, 0));
        requireVec(collector.lines.get(3).line().end(), Vec3.ZERO);
        requireVec(collector.lines.get(4).line().start(), new Vec3(100, 0, 0));
        for (CapturedLine captured : collector.lines) {
            require(captured.line().color() == COLOR, "Strip color or alpha changed");
        }
    }

    private static void checkOverlayCoordinates() {
        CapturingCollector collector = new CapturingCollector();
        Vec3 camera = new Vec3(50, 60, 70);
        try (var collection = Gizmos.withCollector(collector);
             var lines = WandGizmoRenderer.overlay(camera)) {
            vertex(lines, 8, 10, COLOR);
            vertex(lines, 12, 10, COLOR);
        }
        LineGizmo line = onlyLine(collector);
        require(collector.lines.getFirst().alwaysOnTop, "Overlay does not request through-block visibility");
        requireVec(line.start(), new Vec3(58, 70, 70));
        requireVec(line.end(), new Vec3(62, 70, 70));
    }

    private static void checkDegenerateLines() {
        CapturingCollector collector = new CapturingCollector();
        try (var collection = Gizmos.withCollector(collector);
             var lines = new WandGizmoRenderer(Vec3.ZERO)) {
            vertex(lines, 1, 2, COLOR);
            vertex(lines, 1, 2, COLOR);
            vertex(lines, 3, 4, 0);
            vertex(lines, 5, 6, 0);
        }
        require(collector.lines.isEmpty(), "Invisible or zero-length line was emitted");
    }

    private static void vertex(WandGizmoRenderer lines, float x, float y, int color) {
        lines.addVertex(x, y, 0).setColor(color);
    }

    private static LineGizmo onlyLine(CapturingCollector collector) {
        require(collector.lines.size() == 1, "Expected one complete line");
        return collector.lines.getFirst().line();
    }

    private static void requireVec(Vec3 actual, Vec3 expected) {
        require(actual.distanceToSqr(expected) < 1.0e-18,
            "Wrong world position: expected " + expected + ", got " + actual);
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    // A local collector avoids SimpleGizmoCollector's game clock and checks the
    // exact native gizmos and properties passed by the adapter.
    private static final class CapturingCollector implements GizmoCollector {
        final List<CapturedLine> lines = new ArrayList<>();

        @Override
        public GizmoProperties add(Gizmo gizmo) {
            require(gizmo instanceof LineGizmo, "Unexpected primitive " + gizmo);
            CapturedLine captured = new CapturedLine((LineGizmo) gizmo);
            lines.add(captured);
            return captured;
        }
    }

    private static final class CapturedLine implements GizmoProperties {
        final LineGizmo line;
        boolean alwaysOnTop;

        CapturedLine(LineGizmo line) {
            this.line = line;
        }

        LineGizmo line() {
            return line;
        }

        @Override
        public GizmoProperties setAlwaysOnTop() {
            alwaysOnTop = true;
            return this;
        }

        @Override
        public GizmoProperties persistForMillis(int millis) {
            throw new AssertionError("Wand geometry must be emitted afresh each frame");
        }

        @Override
        public GizmoProperties fadeOut() {
            throw new AssertionError("Wand animation supplies its own color and geometry");
        }
    }
}
