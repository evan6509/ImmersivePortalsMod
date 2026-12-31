package org.immersiveportals.verification;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.render.PortalViewState;
import qouteall.imm_ptl.core.render.SinglePortalView;
import qouteall.q_misc_util.Helper;

import javax.imageio.ImageIO;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Analytic ray/rectangle oracle, independent of the production polygon clipper. */
public final class CameraPlaneSmokeCheck {
    private static final double HALF_Z = 4 * Math.sqrt(2);
    private static UUID portalId;
    private static Vec3 eye;
    private static Object frame;
    private static int starts, draws, compositions;
    private static Map<String, Object> geometry;
    private static final List<PortalViewState> retained = new ArrayList<>();

    private CameraPlaneSmokeCheck() {}

    public static void runIfEnabled(ClientGameTestContext context, TestSingleplayerContext world, int timeout) {
        if (!Boolean.getBoolean("immptl.clientSmoke.cameraPlane")) return;
        Path output = Path.of(System.getProperty("immptl.clientSmoke.output"));
        int limit = context.computeOnClient(c -> IPGlobal.maxPortalLayer);
        int budget = context.computeOnClient(c -> IPGlobal.portalRenderLimit);
        int oldFov = context.computeOnClient(c -> c.options.fov().get());
        boolean oldBob = context.computeOnClient(c -> c.options.bobView().get());
        var changed = new LinkedHashMap<BlockPos, net.minecraft.world.level.block.state.BlockState>();
        starts = draws = compositions = 0; geometry = null; frame = null;
        Throwable primary = null;
        try {
            context.runOnClient(c -> {
                IPGlobal.maxPortalLayer = 1; IPGlobal.portalRenderLimit = 1;
                c.options.fov().set(70); c.options.bobView().set(false);
                c.player.setYRot(0); c.player.yRotO = 0; c.player.setXRot(0); c.player.xRotO = 0;
            });
            context.waitTicks(10);
            portalId = world.getServer().computeOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                eye = player.position().add(0, player.getEyeHeight(), 0);
                var source = server.overworld();
                // The earlier forced-switch fixture leaves this cyan-classified foreground marker.
                var foreground = player.blockPosition().offset(0, 0, 2);
                if (source.getBlockState(foreground).is(Blocks.EMERALD_BLOCK)) {
                    changed.put(foreground, source.getBlockState(foreground));
                    source.setBlockAndUpdate(foreground, Blocks.AIR.defaultBlockState());
                }
                // A full parent diagnostic wall; preserve every overwritten source block.
                int cx = (int) Math.floor(eye.x), cy = (int) Math.floor(eye.y), z = (int) Math.floor(eye.z) + 8;
                for (int x = cx - 16; x <= cx + 16; x++) for (int y = cy - 12; y <= cy + 12; y++) {
                    for (int dz = 0; dz <= 1; dz++) {
                        var pos = new BlockPos(x, y, z + dz);
                        changed.put(pos, source.getBlockState(pos));
                        source.setBlockAndUpdate(pos, dz == 0 ? Blocks.CONCRETE.pick(DyeColor.MAGENTA).defaultBlockState()
                            : Blocks.SEA_LANTERN.defaultBlockState());
                    }
                }
                var destination = server.getLevel(Level.NETHER);
                for (int x = 240; x <= 272; x++) for (int y = 190; y <= 214; y++) {
                    destination.setBlockAndUpdate(new BlockPos(x, y, 8), Blocks.CONCRETE.pick(DyeColor.CYAN).defaultBlockState());
                    destination.setBlockAndUpdate(new BlockPos(x, y, 9), Blocks.SEA_LANTERN.defaultBlockState());
                    // Backing light cannot illuminate an opaque wall's camera-facing side.
                    if (x % 4 == 0 && y % 4 == 2)
                        destination.setBlockAndUpdate(new BlockPos(x, y, 6), Blocks.SEA_LANTERN.defaultBlockState());
                }
                Portal p = new Portal(Portal.ENTITY_TYPE, source);
                p.setPos(eye.add(1, 0, 0));
                p.setOrientationAndSize(new Vec3(-Math.sqrt(.5), 0, Math.sqrt(.5)), new Vec3(0, 1, 0), 16, 2);
                p.setDestinationDimension(Level.NETHER); p.setDestination(new Vec3(257.5, 202, .5));
                if (p.getRotation() != null || p.hasScaling() || !source.addFreshEntity(p))
                    throw new AssertionError("camera-plane server fixture rejected");
                return p.getUUID();
            });
            context.waitFor(c -> find(c) != null && ClientWorldLoader.getWorld(Level.NETHER)
                .getBlockState(new BlockPos(256, 202, 8)).is(Blocks.CONCRETE.pick(DyeColor.CYAN)), timeout);
            context.waitTicks(100);
            context.runOnClient(c -> {
                if (starts == 0 || geometry == null) throw new AssertionError("automatic camera-plane path not observed");
                write(output.resolve("camera-plane-geometry.json"), Helper.gson.toJson(geometry));
            });
            Path visible = capture(context, output, "opening");
            Map<String, Object> counts = recount(visible);
            counts.put("automaticStarts", starts); counts.put("destinationDraws", draws); counts.put("compositions", compositions);
            write(output.resolve("camera-plane-opening-counts.json"), Helper.gson.toJson(counts));
            // The first unchanged-production run must reach this precise game-image assertion.
            if ((int) counts.get("insideCyan") < 10000)
                throw new AssertionError("Partially visible camera-plane opening missing destination cyan: " + counts);
            if ((int) counts.get("outsideCyan") > 100 || (int) counts.get("behindCyan") > 100
                || (int) counts.get("outsideMagenta") < 10000 || (int) counts.get("behindMagenta") < 1000)
                throw new AssertionError("Camera-plane composition escaped analytic polygon or lost parent surround: " + counts);
            if (draws == 0 || compositions == 0) throw new AssertionError("No actual destination draw/composition");
            UUID removedId = portalId;
            world.getServer().runOnServer(s -> s.overworld().getEntity(removedId).discard());
            context.waitFor(c -> find(c) == null, timeout); context.waitTicks(4);
            Map<String, Object> removed = recount(capture(context, output, "removed"));
            write(output.resolve("camera-plane-removed-counts.json"), Helper.gson.toJson(removed));
            if ((int) removed.get("totalCyan") > 100) throw new AssertionError("Removed camera-plane opening retained destination pixels");
            write(output.resolve("camera-plane-report.txt"), "PASS: real server-created translation-only rectangle across w=0\n"
                + "sourcePlane=x+z=1 relative to source eye; halfWidth=8, halfHeight=1\n"
                + "depthLimit=1\nrenderBudget=1\nnormalWatchDelivery=true\nopening=" + counts + "\nremoved=" + removed + "\n");
            System.out.println("ImmPtl camera-plane clipping smoke passed");
        } catch (RuntimeException | Error failure) { primary = failure; throw failure; }
        finally {
            var cleanup = new PortalTraversalSmokeCheck.CleanupFailureCollector();
            UUID id = portalId;
            cleanup.attempt(() -> world.getServer().runOnServer(s -> {
                if (id != null && s.overworld().getEntity(id) != null) s.overworld().getEntity(id).discard();
                changed.forEach((pos, state) -> s.overworld().setBlockAndUpdate(pos, state));
            }));
            cleanup.attempt(() -> context.runOnClient(c -> {
                IPGlobal.maxPortalLayer = limit; IPGlobal.portalRenderLimit = budget;
                c.options.fov().set(oldFov); c.options.bobView().set(oldBob);
                portalId = null;
            }));
            if (primary != null) cleanup.suppressInto(primary); else cleanup.throwIfAny();
        }
    }

    private static Portal find(Minecraft c) {
        for (var entity : c.level.entitiesForRendering()) if (entity.getUUID().equals(portalId)) return (Portal) entity;
        return null;
    }

    public static void observeStart(Object owner, Portal portal, boolean nested) {
        if (!portal.getUUID().equals(portalId)) return;
        var c = Minecraft.getInstance(); var camera = c.gameRenderer.mainCamera();
        if (nested || c.level.dimension() != Level.OVERWORLD || c.player.level() != c.level
            || c.getConnection().getLevel() != c.level || IPGlobal.maxPortalLayer != 1 || IPGlobal.portalRenderLimit != 1
            || camera.position().distanceTo(eye) > 1e-4 || Math.abs(camera.getFov() - 70) > 1e-3
            || camera.yRot() != 0 || camera.xRot() != 0)
            throw new AssertionError("camera-plane source/camera/root budget differs from analytic fixture");
        starts++; frame = owner;
        if (geometry != null) return;
        if (portal.position().distanceTo(eye.add(1, 0, 0)) > 1e-5 || portal.getWidth() != 16 || portal.getHeight() != 2
            || portal.getRotation() != null || portal.hasScaling()) throw new AssertionError("received portal geometry differs from server fixture");
        CameraRenderState state = new CameraRenderState(); camera.extractRenderState(state, 1);
        if (!state.cullFrustum.isVisible(portal.getThinBoundingBox())) throw new AssertionError("fixture culled before clipping");
        double fy = 1 / Math.tan(Math.toRadians(35)), fx = fy * 540 / 960;
        boolean zero = RenderSystem.getDevice().getDeviceInfo().isZZeroToOne();
        double near = .05, far = state.depthFar;
        double a = zero ? -near / (far - near) : -(far + near) / (far - near);
        double b = zero ? far * near / (far - near) : 2 * far * near / (far - near);
        var clips = new ArrayList<List<Double>>(); int positive = 0, nonpositive = 0;
        // Compute the four WORLD vertices from server geometry, separately from getFourVerticesLocal.
        Matrix4f mvp = new Matrix4f(state.projectionMatrix).mul(state.viewRotationMatrix);
        for (int w : new int[]{-1, 1}) for (int h : new int[]{-1, 1}) {
            double z = w * HALF_Z, x = 1 - z, y = h;
            boolean matched = false;
            for (var vertex : portal.getFourVerticesLocal(0))
                if (portal.position().add(vertex).subtract(eye).distanceTo(new Vec3(x, y, z)) < 1e-5) matched = true;
            if (!matched) throw new AssertionError("received portal vertex differs from independent server geometry");
            double[] independent = {-fx * x, fy * y, a * z + b, z};
            Vector4f actual = mvp.transform(new Vector4f((float) x, (float) y, (float) z, 1));
            float[] values = {actual.x, actual.y, actual.z, actual.w};
            for (int i = 0; i < 4; i++) if (Math.abs(values[i] - independent[i]) > 1e-4)
                throw new AssertionError("pinned reversed-Z matrix differs from independent projection at " + i);
            clips.add(List.of(independent[0], independent[1], independent[2], independent[3]));
            if (z > 0) positive++; else nonpositive++;
        }
        if (positive != 2 || nonpositive != 2) throw new AssertionError("rectangle does not straddle w=0");
        geometry = new LinkedHashMap<>(); geometry.put("portal", portalId.toString()); geometry.put("sourceEye", eye.toString());
        geometry.put("destinationEye", portal.transformPoint(eye).toString()); geometry.put("zeroToOne", zero);
        geometry.put("near", near); geometry.put("far", far); geometry.put("fx", fx); geometry.put("fy", fy);
        geometry.put("independentClipVertices", clips); geometry.put("positiveW", positive); geometry.put("nonpositiveW", nonpositive);
        geometry.put("clipPlanes", zero ? List.of("w+x", "w-x", "w+y", "w-y", "z", "w-z")
            : List.of("w+x", "w-x", "w+y", "w-y", "w+z", "w-z"));
        geometry.put("pixelOracle", "pixel-center ray (-ndcX/fx,ndcY/fy,1); t=1/(rayX+1); hit iff t>0,abs(t)<=4sqrt(2),abs(t*rayY)<=1");
    }

    public static void observeEnd(Object owner, Portal portal) {
        if (!portal.getUUID().equals(portalId) || !Boolean.TRUE.equals(PortalViewSmokeCheck.readField(owner, "ready"))) return;
        if (frame != owner || !Boolean.TRUE.equals(PortalViewSmokeCheck.readField(owner, "extractionConsumed")))
            throw new AssertionError("camera-plane destination draw was not consumed");
        // Resolve this draw through the retained pool. Idle frames no longer hold a world reference.
        var pool = (List<?>) PortalViewSmokeCheck.readField(owner, "retainedViews");
        Object lastUse = PortalViewSmokeCheck.readField(owner, "lastUse");
        var view = pool.stream()
            .filter(entry -> portalId.equals(PortalViewSmokeCheck.readField(entry, "owner"))
                && lastUse.equals(PortalViewSmokeCheck.readField(entry, "lastNanos")))
            .map(entry -> (PortalViewState) PortalViewSmokeCheck.readField(entry, "state"))
            .findFirst().orElseThrow(() -> new AssertionError("Missing retained camera-plane draw"));
        var c = Minecraft.getInstance();
        if (view == null || view.world != ClientWorldLoader.getWorld(Level.NETHER) || view.world == c.level || view.renderer == c.levelRenderer || view.extractor == c.levelExtractor
            || PortalViewSmokeCheck.readField(view.extractor, "level") != view.world || !PortalViewState.liveViews().contains(view))
            throw new AssertionError("camera-plane destination did not use real independent world/renderer/extractor");
        if (!retained.contains(view)) retained.add(view);
        draws++;
    }

    public static void observeComposition(Object owner) {
        if (portalId == null || owner != frame) return;
        try {
            var count = SinglePortalView.class.getDeclaredField("automaticViewCount"); count.setAccessible(true);
            if (count.getInt(null) != 1) throw new AssertionError("camera-plane fixture exceeded one root render budget");
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
        compositions++;
    }

    public static void assertCleanedUp(ClientGameTestContext context) {
        if (retained.isEmpty()) return;
        context.runOnClient(c -> {
            if (!PortalViewState.liveViews().isEmpty()) throw new AssertionError("camera-plane views survived disconnect");
            for (var v : retained) if (PortalViewSmokeCheck.readField(v.extractor, "level") != null
                || v.renderer.viewArea() != null || v.renderer.sectionRenderDispatcher() != null)
                throw new AssertionError("camera-plane destination retained disconnected terrain");
            if (c.gameRenderer.mainRenderTarget().getColorTextureView().isClosed()) throw new AssertionError("camera-plane closed main target");
        });
        System.out.println("ImmPtl camera-plane clipping disconnect cleanup passed");
    }

    private static Path capture(ClientGameTestContext context, Path output, String label) {
        return context.takeScreenshot(TestScreenshotOptions.of("camera-plane-" + label)
            .disableCounterPrefix().withDestinationDir(output).withSize(960, 540));
    }

    private static Map<String, Object> recount(Path path) {
        try {
            var image = ImageIO.read(path.toFile());
            if (image.getWidth() != 960 || image.getHeight() != 540) throw new AssertionError("native camera-plane dimensions");
            double fy = 1 / Math.tan(Math.toRadians(35)), fx = fy * 540 / 960;
            int inside = 0, outside = 0, behind = 0, magenta = 0, behindMagenta = 0, expected = 0, expectedBehind = 0;
            for (int y = 0; y < 540; y++) for (int x = 0; x < 960; x++) {
                double rayX = -(2 * (x + .5) / 960 - 1) / fx;
                double rayY = (1 - 2 * (y + .5) / 540) / fy;
                double t = 1 / (1 + rayX);
                boolean rectangle = Math.abs(t) <= HALF_Z && Math.abs(t * rayY) <= 1;
                boolean hit = rectangle && t > 0, dropped = rectangle && t < 0;
                if (hit) expected++; if (dropped) expectedBehind++;
                int rgb = image.getRGB(x, y), r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
                boolean cyan = g > 40 && b > 40 && g > r * 1.7 && b > r * 1.5;
                boolean purple = r > 55 && b > 45 && r > g * 1.7 && b > g * 1.5;
                if (cyan) { if (hit) inside++; else outside++; if (dropped) behind++; }
                if (purple && !hit) magenta++; if (purple && dropped) behindMagenta++;
            }
            var counts = new LinkedHashMap<String, Object>(); counts.put("insideCyan", inside); counts.put("outsideCyan", outside);
            counts.put("behindCyan", behind); counts.put("outsideMagenta", magenta); counts.put("behindMagenta", behindMagenta);
            counts.put("totalCyan", inside + outside); counts.put("expectedVisiblePixels", expected); counts.put("expectedBehindPixels", expectedBehind);
            return counts;
        } catch (java.io.IOException e) { throw new AssertionError(e); }
    }

    private static void write(Path path, String text) {
        try { Files.writeString(path, text + "\n"); } catch (java.io.IOException e) { throw new AssertionError(e); }
    }
}
