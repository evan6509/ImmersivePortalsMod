package org.immersiveportals.verification;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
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
            });
            // Separate real GPU frames warm both retained terrain dispatchers.
            for (int warm = 0; warm < 20; warm++) {
                context.runOnClient(client -> drawCase(client, parentId, childId, 0, null, captureFailure, completedCaptures));
                context.waitTicks(2);
            }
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
                    + "\npendingParentExtractionRejected=true"
                    + "\nscope=parent extraction consumed before child; no pending-output isolation or recursive aperture composition claim\n");
            }
            catch (java.io.IOException failure) { throw new AssertionError(failure); }
        }
        catch (RuntimeException | Error failure) { primary = failure; throw failure; }
        finally {
            context.runOnClient(client -> { probing = false; manualDraw = false; });
            try {
                world.getServer().runOnServer(server -> { var child = server.overworld().getEntity(childId); if (child != null) child.discard(); });
                context.waitFor(client -> find(client, childId) == null, timeout);
            }
            catch (RuntimeException | Error cleanup) { if (primary == null) throw cleanup; primary.addSuppressed(cleanup); }
        }
        System.out.println("ImmPtl nested post-draw owner smoke passed");
    }

    private static void drawCase(Minecraft client, UUID parentId, UUID childId, int mode, Path capture,
                                 AtomicReference<Throwable> captureFailure, AtomicInteger completedCaptures) {
        manualDraw = true;
        Object[] entry = PortalViewSmokeCheck.owners(client);
        RuntimeException sentinel = new RuntimeException("nested child failure " + mode);
        try {
            SinglePortalView.renderDestination(find(client, parentId), parentDraw -> {
                if (((IEGameRenderer)client.gameRenderer).ip_getLightmapTextureManager() == entry[7])
                    throw new AssertionError("portal view borrows entry lightmap instead of owning its depth output");
                Object[] pending = PortalViewSmokeCheck.owners(client);
                try {
                    SinglePortalView.renderDestination(find(client, childId), ignored -> {
                        throw new AssertionError("pending parent extraction accepted a child view");
                    });
                    throw new AssertionError("pending parent extraction child was silently skipped");
                }
                catch (IllegalStateException failure) {
                    if (!failure.getMessage().equals("Nested portal extraction requires drawing the parent first")) throw failure;
                }
                restored(pending, PortalViewSmokeCheck.owners(client), "pending parent", mode);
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
