package org.immersiveportals.verification;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import qouteall.imm_ptl.core.ducks.IEWorldRenderer;
import qouteall.imm_ptl.core.ducks.IEGameRenderer;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.render.PortalViewState;
import qouteall.imm_ptl.core.render.SinglePortalView;
import qouteall.imm_ptl.core.render.renderer.PortalRenderer;

import javax.imageio.ImageIO;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicInteger;

/** Actual nested offscreen draws after consuming the parent extraction; no recursive composition claim. */
final class NestedPostDrawSmokeCheck {
    private static boolean predicateInstalled;
    private static boolean probing;
    private static boolean manualDraw;
    private static final List<PortalViewState> views = new ArrayList<>();
    private static final List<RenderTarget> targets = new ArrayList<>();
    private static final List<com.mojang.blaze3d.textures.GpuTextureView> gpuViews = new ArrayList<>();

    static void run(ClientGameTestContext context, TestSingleplayerContext world, UUID parentId, int timeout) {
        Path output = Path.of(System.getProperty("immptl.clientSmoke.output"));
        UUID childId = world.getServer().computeOnServer(server -> {
            var level = server.overworld();
            for (int x = 28; x <= 36; x++) for (int y = 198; y <= 206; y++) {
                level.setBlockAndUpdate(new BlockPos(x, y, 13), Blocks.CONCRETE.pick(DyeColor.BLUE).defaultBlockState());
                level.setBlockAndUpdate(new BlockPos(x, y, 14), Blocks.SEA_LANTERN.defaultBlockState());
            }
            Portal child = new Portal(Portal.ENTITY_TYPE, level);
            child.setPos(new Vec3(0.5, 202, 8.5));
            child.setOrientationAndSize(new Vec3(-1, 0, 0), new Vec3(0, 1, 0), 2, 2);
            child.setDestinationDimension(level.dimension());
            child.setDestination(new Vec3(32.5, 202, 8.5));
            if (!level.addFreshEntity(child)) throw new AssertionError("nested fixture portal rejected");
            return child.getUUID();
        });
        Throwable primary = null;
        try {
            context.waitFor(client -> find(client, childId) != null
                && client.level.getBlockState(new BlockPos(32, 202, 13)).is(Blocks.CONCRETE.pick(DyeColor.BLUE)), timeout);
            AtomicReference<Throwable> captureFailure = new AtomicReference<>();
            AtomicInteger completedCaptures = new AtomicInteger();
            context.runOnClient(client -> {
                if (!predicateInstalled) {
                    PortalRenderer.PORTAL_RENDERING_PREDICATE.register(portal -> !probing || manualDraw);
                    predicateInstalled = true;
                }
                probing = true;
                PendingOutputSmokeCheck.install(client);
            });
            context.waitTicks(2);
            // Separate real GPU frames warm both retained terrain dispatchers.
            for (int warm = 0; warm < 20; warm++) {
                context.runOnClient(client -> drawCase(client, parentId, childId, 0, null, captureFailure, completedCaptures));
                context.waitTicks(2);
            }
            context.runOnClient(PendingOutputSmokeCheck::checkParticleOutput);
            context.runOnClient(client -> {
                manualDraw = true;
                try { PendingOutputSmokeCheck.checkExtractionFailures(client, parentId, childId); }
                finally { manualDraw = false; }
            });
            context.waitTicks(2);
            for (int mode = 0; mode < 3; mode++) {
                int selected = mode;
                context.runOnClient(client -> drawCase(client, parentId, childId, selected,
                    selected == 0 ? output : null, captureFailure, completedCaptures));
                context.waitTicks(2);
            }
            context.waitFor(client -> captureFailure.get() != null || completedCaptures.get() == 3, timeout);
            if (captureFailure.get() != null) throw new AssertionError("nested GPU capture failed", captureFailure.get());
            try {
                byte[] before = Files.readAllBytes(output.resolve("nested-parent-before.png"));
                byte[] after = Files.readAllBytes(output.resolve("nested-parent-after.png"));
                if (!MessageDigest.isEqual(before, after)) throw new AssertionError("child draw overwrote parent GPU target");
                var image = ImageIO.read(output.resolve("nested-child.png").toFile());
                int blue = 0;
                for (int y = 0; y < image.getHeight(); y++) for (int x = 0; x < image.getWidth(); x++) {
                    int rgb = image.getRGB(x,y), r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
                    if (b > 40 && b > r * 1.5 && b > g * 1.5) blue++;
                }
                if (blue < 10000) throw new AssertionError("nested child terrain did not draw: blue=" + blue);
                Files.writeString(output.resolve("nested-post-draw-report.txt"), "PASS: two active same-world depths with independent owners/targets and actual GPU draws\n"
                    + "cases=success,beforeChildDrawFailure,afterChildDrawFailure\nentryValuesPerRestoration=25\n"
                    + "parentPreparedFrameHeldOpenDuringChild=true\nparentTargetByteIdentical=true\nchildBluePixels=" + blue
                    + "\npendingParentParticlesAndChunkSetsPreserved=true"
                    + "\nscope=pending and post-draw child output isolation; composition has a separate GPU regression\n");
            }
            catch (java.io.IOException failure) { throw new AssertionError(failure); }
            checkComposition(context, world, childId, output, timeout);
        }
        catch (RuntimeException | Error failure) { primary = failure; throw failure; }
        finally {
            context.runOnClient(client -> { probing = false; manualDraw = false; PendingOutputSmokeCheck.remove(); });
            try {
                world.getServer().runOnServer(server -> { var child = server.overworld().getEntity(childId); if (child != null) child.discard(); });
                context.waitFor(client -> find(client, childId) == null, timeout);
            }
            catch (RuntimeException | Error cleanup) { if (primary == null) throw cleanup; primary.addSuppressed(cleanup); }
        }
        System.out.println("ImmPtl nested post-draw owner smoke passed");
    }

    private static void checkComposition(ClientGameTestContext context, TestSingleplayerContext world,
                                         UUID childId, Path output, int timeout) {
        // This foreground block belongs to the parent's virtual world and must
        // occlude part of the child opening using the parent's clipped depth.
        world.getServer().runOnServer(server -> server.overworld().setBlockAndUpdate(new BlockPos(0, 202, 7), Blocks.GOLD_BLOCK.defaultBlockState()));
        context.runOnClient(client -> { probing = false; manualDraw = false; });
        context.waitTicks(40);
        Path image = context.takeScreenshot(TestScreenshotOptions.of("nested-aperture").disableCounterPrefix().withDestinationDir(output).withSize(960, 540));
        int blue = countBlue(image);
        if (blue < 1000) throw new AssertionError("child aperture missing from actual parent image: blue=" + blue);
        int limit = qouteall.imm_ptl.core.IPGlobal.maxPortalLayer;
        int budget = qouteall.imm_ptl.core.IPGlobal.portalRenderLimit;
        int depthBlue;
        int budgetBlue;
        try {
            context.runOnClient(client -> qouteall.imm_ptl.core.IPGlobal.maxPortalLayer = 1);
            context.waitTicks(4);
            Path capped = context.takeScreenshot(TestScreenshotOptions.of("nested-depth-capped").disableCounterPrefix().withDestinationDir(output).withSize(960, 540));
            depthBlue = countBlue(capped);
            if (depthBlue > 100) throw new AssertionError("nested depth cap retained child image");
            context.runOnClient(client -> { qouteall.imm_ptl.core.IPGlobal.maxPortalLayer = limit; qouteall.imm_ptl.core.IPGlobal.portalRenderLimit = 1; });
            context.waitTicks(4);
            Path cappedBudget = context.takeScreenshot(TestScreenshotOptions.of("nested-budget-capped").disableCounterPrefix().withDestinationDir(output).withSize(960, 540));
            budgetBlue = countBlue(cappedBudget);
            if (budgetBlue > 100) throw new AssertionError("nested render budget retained child image");
        }
        finally { context.runOnClient(client -> { qouteall.imm_ptl.core.IPGlobal.maxPortalLayer = limit; qouteall.imm_ptl.core.IPGlobal.portalRenderLimit = budget; }); }
        world.getServer().runOnServer(server -> server.overworld().getEntity(childId).discard());
        context.waitFor(client -> find(client, childId) == null, timeout);
        context.waitTicks(4);
        Path removed = context.takeScreenshot(TestScreenshotOptions.of("nested-child-removed").disableCounterPrefix().withDestinationDir(output).withSize(960, 540));
        int removedBlue = countBlue(removed);
        if (removedBlue > 100) throw new AssertionError("removed nested aperture retained child image");
        world.getServer().runOnServer(server -> server.overworld().setBlockAndUpdate(new BlockPos(0, 202, 7), Blocks.AIR.defaultBlockState()));
        context.waitTicks(4);
        try { Files.writeString(output.resolve("nested-composition-report.txt"), "PASS: actual child aperture composed after parent draw\nchildBluePixels=" + blue
            + "\ndepthCapBlue=" + depthBlue + "\nbudgetCapBlue=" + budgetBlue + "\nremovedChildBlue=" + removedBlue
            + "\nblueTolerance=100 (crosshair pixels)\nparentOccluderSample=x[450,510),y[211,270)\n"
            + "scope=two same-world translation-only rectangular apertures; no arbitrary-depth/cross-world/rotation claim\n"); }
        catch (java.io.IOException failure) { throw new AssertionError(failure); }
        System.out.println("ImmPtl nested aperture composition smoke passed");
    }

    private static int countBlue(Path path) {
        try {
            var image = ImageIO.read(path.toFile()); int blue = 0, magenta = 0, gold = 0;
            for (int y = 0; y < image.getHeight(); y++) for (int x = 0; x < image.getWidth(); x++) {
                int rgb = image.getRGB(x,y), r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
                if (b > 40 && b > r * 1.5 && b > g * 1.5) {
                    if (x < 400 || x >= 560 || y < 190 || y >= 350) throw new AssertionError("child color escaped inner opening: " + x + "," + y);
                    blue++;
                }
                if (x >= 280 && x < 680 && y >= 120 && y < 420) {
                    if (r > 55 && b > 45 && r > g * 1.7 && b > g * 1.5) magenta++;
                    if (x >= 450 && x < 510 && y >= 211 && y < 270 && r > 80 && g > 65 && b < g * 0.7) gold++;
                }
            }
            if (magenta < 10000 || gold < 500) throw new AssertionError("nested parent surround/occluder missing: magenta=" + magenta + ",gold=" + gold);
            return blue;
        }
        catch (java.io.IOException failure) { throw new AssertionError(failure); }
    }

    private static void drawCase(Minecraft client, UUID parentId, UUID childId, int mode, Path capture,
                                 AtomicReference<Throwable> captureFailure, AtomicInteger completedCaptures) {
        manualDraw = true;
        Object[] entry = PortalViewSmokeCheck.owners(client);
        RuntimeException sentinel = new RuntimeException("nested child failure " + mode);
        try {
            // Publish a real nonempty chunk transition to both view subscribers.
            client.level.getChunkSource().onSectionEmptinessChanged(0, 12, 0, false);
            SinglePortalView.renderDestination(find(client, parentId), parentDraw -> {
                if (((IEGameRenderer)client.gameRenderer).ip_getLightmapTextureManager() == entry[7])
                    throw new AssertionError("portal view borrows entry lightmap instead of owning its depth output");
                PendingOutputSmokeCheck.checkPending(client, childId, mode, sentinel);
                parentDraw.run(); // No pending parent particle/feature output is left unconsumed.
                Object[] parent = PortalViewSmokeCheck.owners(client);
                var parentView = activeView(client);
                RenderTarget parentTarget = client.gameRenderer.mainRenderTarget();
                if (capture != null) capture(parentTarget, capture.resolve("nested-parent-before.png"), captureFailure, completedCaptures);
                // The child's real renderer must not nest on this prepared-frame owner.
                try (var prepared = ((IEWorldRenderer)client.levelRenderer).ip_getFeatureDispatcher().prepareFrame(new SubmitNodeStorage())) {
                    try {
                        SinglePortalView.renderDestination(find(client, childId), childDraw -> {
                            var childView = activeView(client);
                            if (childView == parentView || childView.state == parentView.state
                                || childView.extractor == parentView.extractor || childView.renderer == parentView.renderer
                                || childView.buffers == parentView.buffers || client.gameRenderer.mainRenderTarget() == parentTarget
                                || childView.lightmap == parentView.lightmap
                                || ((IEWorldRenderer)childView.renderer).ip_getFeatureDispatcher()
                                    == ((IEWorldRenderer)parentView.renderer).ip_getFeatureDispatcher())
                                throw new AssertionError("nested depth reuses parent view renderer/extractor/state/target");
                            remember(childView, client.gameRenderer.mainRenderTarget());
                            if (mode == 1) throw sentinel;
                            childDraw.run();
                            if (capture != null) capture(client.gameRenderer.mainRenderTarget(), capture.resolve("nested-child.png"), captureFailure, completedCaptures);
                            if (mode == 2) throw sentinel;
                        });
                    }
                    finally { restored(parent, PortalViewSmokeCheck.owners(client), "parent", mode); }
                }
                if (capture != null) capture(parentTarget, capture.resolve("nested-parent-after.png"), captureFailure, completedCaptures);
                remember(parentView, parentTarget);
            });
            if (mode != 0) throw new AssertionError("nested sentinel swallowed");
        }
        catch (RuntimeException failure) { if (failure != sentinel) throw failure; }
        finally {
            manualDraw = false;
            restored(entry, PortalViewSmokeCheck.owners(client), "outer", mode);
        }
    }

    private static void restored(Object[] expected, Object[] actual, String level, int mode) {
        for (int index = 0; index < expected.length; index++) if (expected[index] != actual[index])
            throw new AssertionError("nested " + level + " owner " + index + " not restored in mode " + mode);
    }
    private static PortalViewState activeView(Minecraft client) {
        return PortalViewState.liveViews().stream().filter(view -> view.renderer == client.levelRenderer).findFirst().orElseThrow();
    }
    private static Portal find(Minecraft client, UUID id) {
        for (var entity : client.level.entitiesForRendering()) if (entity instanceof Portal portal && entity.getUUID().equals(id)) return portal;
        return null;
    }
    private static void remember(PortalViewState view, RenderTarget target) {
        if (!views.contains(view)) views.add(view);
        if (!targets.contains(target)) targets.add(target);
        for (var gpuView : List.of(target.getColorTextureView(), target.getDepthTextureView(), view.lightmap.getTextureView())) {
            if (!gpuViews.contains(gpuView)) gpuViews.add(gpuView);
        }
    }
    private static void capture(RenderTarget target, Path path, AtomicReference<Throwable> failure, AtomicInteger completedCaptures) {
        Screenshot.takeScreenshot(target, image -> {
            try (image) { image.writeToFile(path); }
            catch (Throwable error) { failure.compareAndSet(null,error); return; }
            completedCaptures.incrementAndGet();
        });
    }
    static void assertCleanedUp(ClientGameTestContext context) {
        if (views.isEmpty()) return;
        context.runOnClient(client -> {
            if (!PortalViewState.liveViews().isEmpty()) throw new AssertionError("nested view owners leaked");
            for (var view : views) if (PortalViewSmokeCheck.readField(view.extractor,"level") != null
                || view.renderer.viewArea() != null || view.renderer.sectionRenderDispatcher() != null)
                throw new AssertionError("nested terrain/extractor retained disconnected world");
            for (var target : targets) if (target.getColorTexture() != null || target.getDepthTexture() != null)
                throw new AssertionError("nested GPU target survived disconnect");
            for (var gpuView : gpuViews) if (!gpuView.isClosed() || !gpuView.texture().isClosed())
                throw new AssertionError("nested color/depth/lightmap texture or view leaked");
        });
        views.clear(); targets.clear(); gpuViews.clear();
        System.out.println("ImmPtl nested post-draw cleanup passed");
    }
}
