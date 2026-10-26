package org.immersiveportals.verification;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.Minecraft;
import com.mojang.blaze3d.systems.RenderSystem;
import qouteall.imm_ptl.core.ducks.IEGameRenderer;
import qouteall.imm_ptl.core.ducks.IEWorldRenderer;
import qouteall.imm_ptl.core.render.SinglePortalView;
import qouteall.imm_ptl.core.render.PortalViewState;
import qouteall.imm_ptl.core.mixin.client.render.IERenderSystem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.portal.Portal;

import javax.imageio.ImageIO;
import java.nio.file.Files;
import java.nio.file.Path;

/** A destination-only color must occupy the opening, never the whole screen. */
public final class PortalViewSmokeCheck {
    private static com.mojang.blaze3d.textures.GpuTextureView savedColor;
    private static com.mojang.blaze3d.textures.GpuTextureView savedDepth;
    private static final java.util.List<PortalViewState> savedViews = new java.util.ArrayList<>();

    public static void runIfEnabled(ClientGameTestContext context, TestSingleplayerContext world, int timeout) {
        if (Boolean.getBoolean("immptl.clientSmoke.portal")) run(context, world, timeout, Level.NETHER, "portal");
        if (Boolean.getBoolean("immptl.clientSmoke.sameDimension")) run(context, world, timeout, Level.OVERWORLD, "same-dimension");
    }

    private static void run(ClientGameTestContext context, TestSingleplayerContext world, int timeout,
                            net.minecraft.resources.ResourceKey<Level> dimension, String label) {
        var fixture = world.getServer().computeOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            Vec3 center = player.position().add(0, player.getEyeHeight(), 4);
            Vec3 destination = new Vec3(0.5, 202, 4.5);
            var nether = server.getLevel(dimension);
            for (int x = -4; x <= 4; x++) {
                for (int y = 198; y <= 206; y++) {
                    // This wall is between the virtual camera and exit plane; it must be clipped.
                    nether.setBlockAndUpdate(new BlockPos(x, y, 2), Blocks.CONCRETE.pick(net.minecraft.world.item.DyeColor.LIME).defaultBlockState());
                    nether.setBlockAndUpdate(new BlockPos(x, y, 9), Blocks.CONCRETE.pick(net.minecraft.world.item.DyeColor.MAGENTA).defaultBlockState());
                    nether.setBlockAndUpdate(new BlockPos(x, y, 7),
                        (Math.abs(x) == 4 || y == 198 || y == 206 ? Blocks.SEA_LANTERN : Blocks.AIR).defaultBlockState());
                    nether.setBlockAndUpdate(new BlockPos(x, y, 8), Blocks.AIR.defaultBlockState());
                    nether.setBlockAndUpdate(new BlockPos(x, y, 6), Blocks.AIR.defaultBlockState());
                    nether.setBlockAndUpdate(new BlockPos(x, y, 10), Blocks.SEA_LANTERN.defaultBlockState());
                }
            }
            Portal portal = new Portal(Portal.ENTITY_TYPE, player.level());
            portal.setPos(center);
            portal.setOrientationAndSize(new Vec3(-1, 0, 0), new Vec3(0, 1, 0), 4, 3);
            portal.setDestinationDimension(dimension);
            portal.setDestination(destination);
            player.level().addFreshEntity(portal);
            return portal.getUUID();
        });
        context.runOnClient(client -> {
            client.options.bobView().set(false);
            client.player.setYRot(0); client.player.yRotO = 0;
            client.player.setXRot(0); client.player.xRotO = 0;
        });
        context.waitFor(client -> client.level.entitiesForRendering().spliterator().getExactSizeIfKnown() != 0
            && java.util.stream.StreamSupport.stream(client.level.entitiesForRendering().spliterator(), false)
                .anyMatch(e -> e.getUUID().equals(fixture)), timeout);
        context.waitFor(client -> ClientWorldLoader.getWorld(dimension)
            .getBlockState(new BlockPos(0, 202, 9)).is(Blocks.CONCRETE.pick(net.minecraft.world.item.DyeColor.MAGENTA)), timeout);
        // Remote terrain needs several upload/discovery frames after chunk arrival.
        context.waitTicks(100);
        if (dimension == Level.OVERWORLD && Boolean.getBoolean("immptl.clientSmoke.nestedOwners")) {
            NestedPostDrawSmokeCheck.run(context, world, fixture, timeout);
        }
        if (dimension == Level.NETHER) CrossWorldNestedSmokeCheck.runIfEnabled(context, world, fixture, timeout);
        if (dimension == Level.NETHER) CrossWorldParticleSmokeCheck.runIfEnabled(context, world, fixture, timeout);
        if (dimension == Level.NETHER) SiblingPortalSmokeCheck.runIfEnabled(context, world, fixture, timeout);
        if (dimension == Level.NETHER) OverlapPortalSmokeCheck.runIfEnabled(context, world, fixture, timeout);
        for (int mode = 0; mode < 3; mode++) {
            final int failureMode = mode;
            context.runOnClient(client -> {
                Portal portal = (Portal) java.util.stream.StreamSupport.stream(client.level.entitiesForRendering().spliterator(), false)
                    .filter(e -> e.getUUID().equals(fixture)).findFirst().orElseThrow();
                Object[] entry = owners(client);
                RuntimeException injected = new RuntimeException("portal draw failure " + failureMode);
                try {
                    SinglePortalView.renderDestination(portal, draw -> {
                        var state = client.gameRenderer.gameRenderState().levelRenderState;
                        var view = PortalViewState.liveViews().stream().filter(v -> v.renderer == client.levelRenderer)
                            .findFirst().orElseThrow(() -> new AssertionError("No independent view owner"));
                        if (client.levelExtractor != view.extractor || state != view.state
                            || readField(view.extractor, "levelRenderState") != state
                            || readField(view.extractor, "levelRenderer") != view.renderer
                            || readField(view.extractor, "level") != client.level
                            || view.buffers != client.gameRenderer.renderBuffers()
                            || readField(view.renderer, "submitNodeStorage") == readField(entry[1], "submitNodeStorage")
                            || view.buffers.stagedVertexBuffer() == readField(client.gameRenderer.featureRenderDispatcher(), "stagedVertexBuffer"))
                            throw new AssertionError("View renderer/extractor/submission owners disagree");
                        if (!savedViews.contains(view)) savedViews.add(view);
                        if (client.level.dimension() != dimension || client.levelRenderer == entry[1]
                            || state == entry[3] || client.gameRenderer.mainRenderTarget() == entry[5]
                            || Math.abs(state.cameraRenderState.pos.y - 202) > 0.01
                            || state.skyRenderState.skybox != client.level.dimensionType().skybox()
                            || !client.level.getBlockState(new BlockPos(0, 202, 9)).is(Blocks.CONCRETE.pick(net.minecraft.world.item.DyeColor.MAGENTA)))
                            throw new AssertionError("Destination extraction/draw did not install independent world/state/target");
                        savedColor = client.gameRenderer.mainRenderTarget().getColorTextureView();
                        savedDepth = client.gameRenderer.mainRenderTarget().getDepthTextureView();
                        if (failureMode == 1) throw injected;
                        draw.run();
                        if (failureMode == 2) throw injected;
                    });
                    if (failureMode != 0) throw new AssertionError("Injected draw failure was swallowed");
                } catch (RuntimeException actual) {
                    if (actual != injected) throw actual;
                }
                Object[] restored = owners(client);
                for (int i = 0; i < entry.length; i++) if (entry[i] != restored[i])
                    throw new AssertionError("Portal draw did not restore owner " + i + " in mode " + failureMode);
            });
            // GPU ring buffers may only be recycled after a submitted frame.
            context.waitTicks(2);
        }
        Path output = Path.of(System.getProperty("immptl.clientSmoke.output"));
        Path frame = context.takeScreenshot(TestScreenshotOptions.of(label + "-view")
            .disableCounterPrefix().withDestinationDir(output).withSize(960, 540));
        try {
            var image = ImageIO.read(frame.toFile());
            int inside = 0, outside = 0;
            for (int y = 0; y < 540; y++) for (int x = 0; x < 960; x++) {
                int rgb = image.getRGB(x, y), r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
                if (r > 55 && b > 45 && r > g * 1.7 && b > g * 1.5) {
                    if (x >= 280 && x < 680 && y >= 120 && y < 420) inside++; else outside++;
                }
            }
            Files.writeString(output.resolve(label + "-view-report.txt"), "dimension=" + dimension.identifier() + "\nstateRestoration=success,beforeDrawFailure,afterDrawFailure\ninsideMagenta=" + inside
                + "\noutsideMagenta=" + outside + "\ncyanSampleBounds=x[280,680),y[120,330)\nframe=" + frame + "\n");
            if (inside < 10000) throw new AssertionError("Portal destination marker missing: " + inside);
            if (outside > 100) throw new AssertionError("Destination marker escaped opening: " + outside);
        } catch (java.io.IOException e) { throw new AssertionError(e); }
        if (dimension == Level.OVERWORLD) {
            // Update existing compiled geometry through ordinary server block/light
            // notifications. A view must not retain its initial terrain snapshot.
            world.getServer().runOnServer(server -> {
                for (int x = -4; x <= 4; x++) for (int y = 198; y <= 206; y++)
                    server.overworld().setBlockAndUpdate(new BlockPos(x, y, 9),
                        Blocks.CONCRETE.pick(net.minecraft.world.item.DyeColor.CYAN).defaultBlockState());
            });
            context.waitFor(client -> client.level.getBlockState(new BlockPos(0, 202, 9))
                .is(Blocks.CONCRETE.pick(net.minecraft.world.item.DyeColor.CYAN)), timeout);
            context.waitTicks(40);
            Path changedFrame = context.takeScreenshot(TestScreenshotOptions.of(label + "-updated")
                .disableCounterPrefix().withDestinationDir(output).withSize(960, 540));
            try {
                var image = ImageIO.read(changedFrame.toFile());
                int cyan = 0, magenta = 0;
                for (int y = 120; y < 420; y++) for (int x = 280; x < 680; x++) {
                    int rgb = image.getRGB(x, y), r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
                    // The combined correction fixture leaves an emerald block in
                    // the foreground below y=330. Sample the unobstructed opening.
                    if (y < 330 && g > 40 && b > 40 && g > r * 1.7 && b > r * 1.5) cyan++;
                    if (r > 55 && b > 45 && r > g * 1.7 && b > g * 1.5) magenta++;
                }
                if (cyan < 10000 || magenta > 100) throw new AssertionError("View retained stale terrain after server update: cyan=" + cyan + ", magenta=" + magenta);
                Files.writeString(output.resolve(label + "-view-report.txt"), "updatedCyan=" + cyan + "\nupdatedMagenta=" + magenta
                    + "\nupdatedFrame=" + changedFrame + "\n", java.nio.file.StandardOpenOption.APPEND);
            } catch (java.io.IOException e) { throw new AssertionError(e); }
            // F3+A/full geometry invalidation must reach retained views as well.
            context.runOnClient(client -> {
                var views = PortalViewState.liveViews();
                Object[] trackers = views.stream().map(v -> readField(v.extractor, "sectionUpdateTracker")).toArray();
                client.levelExtractor.allChanged();
                for (int i = 0; i < views.size(); i++) {
                    if (views.get(i).world == client.level
                        && readField(views.get(i).extractor, "sectionUpdateTracker") == trackers[i])
                        throw new AssertionError("Full geometry invalidation missed the same-dimension view");
                }
            });
            context.waitTicks(40);
            if (Boolean.getBoolean("immptl.clientSmoke.reload")) {
                RendererReloadSmokeCheck.runIfEnabled(context, timeout);
                context.runOnClient(client -> {
                    Object cloudData = readField(client.levelRenderer.cloudRenderer(), "texture");
                    for (var view : savedViews) {
                        if (readField(view.renderer.cloudRenderer(), "texture") != cloudData)
                            throw new AssertionError("Live view missed resource reload");
                    }
                });
            }
            Path retainedFrame = context.takeScreenshot(TestScreenshotOptions.of(label + "-invalidated")
                .disableCounterPrefix().withDestinationDir(output).withSize(960, 540));
            try {
                var image = ImageIO.read(retainedFrame.toFile());
                int cyan = 0, magenta = 0;
                for (int y = 120; y < 420; y++) for (int x = 280; x < 680; x++) {
                    int rgb = image.getRGB(x, y), r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
                    if (y < 330 && g > 40 && b > 40 && g > r * 1.7 && b > r * 1.5) cyan++;
                    if (r > 55 && b > 45 && r > g * 1.7 && b > g * 1.5) magenta++;
                }
                if (cyan < 10000 || magenta > 100)
                    throw new AssertionError("Invalidation/reload lost updated view terrain: cyan=" + cyan + ", magenta=" + magenta);
                Files.writeString(output.resolve(label + "-view-report.txt"), "fullGeometryInvalidation=true\nviewResourceReload="
                    + Boolean.getBoolean("immptl.clientSmoke.reload") + "\nretainedCyan=" + cyan + "\nretainedMagenta=" + magenta
                    + "\nretainedFrame=" + retainedFrame + "\n", java.nio.file.StandardOpenOption.APPEND);
            } catch (java.io.IOException e) { throw new AssertionError(e); }
        }
        world.getServer().runOnServer(server -> server.getLevel(Level.OVERWORLD).getEntity(fixture).discard());
        context.waitFor(client -> java.util.stream.StreamSupport.stream(client.level.entitiesForRendering().spliterator(), false)
            .noneMatch(e -> e.getUUID().equals(fixture)), timeout);
        context.waitTicks(2);
        Path removedFrame = context.takeScreenshot(TestScreenshotOptions.of(label + "-removed")
            .disableCounterPrefix().withDestinationDir(output).withSize(960, 540));
        try {
            var removed = ImageIO.read(removedFrame.toFile());
            int markerPixels = 0, cyanPixels = 0;
            for (int y = 120; y < 420; y++) for (int x = 280; x < 680; x++) {
                int rgb = removed.getRGB(x, y), r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
                if (r > 55 && b > 45 && r > g * 1.7 && b > g * 1.5) markerPixels++;
                if (y < 330 && g > 40 && b > 40 && g > r * 1.7 && b > r * 1.5) cyanPixels++;
            }
            if (markerPixels > 100) throw new AssertionError("Removed portal left a stale destination image");
            if (dimension == Level.OVERWORLD && cyanPixels > 100) throw new AssertionError("Removed portal left the updated destination image");
            Files.writeString(output.resolve(label + "-view-report.txt"), "removedPortalMagenta=" + markerPixels
                + "\nremovedPortalCyan=" + cyanPixels
                + "\nremovedFrame=" + removedFrame + "\n", java.nio.file.StandardOpenOption.APPEND);
        } catch (java.io.IOException e) { throw new AssertionError(e); }
        System.out.println("ImmPtl " + label + " view smoke passed: " + frame);
    }
    public static void assertCleanedUp(ClientGameTestContext context) {
        if (savedColor == null) return;
        context.runOnClient(client -> {
            if (!PortalViewState.liveViews().isEmpty()) throw new AssertionError("View owners survived disconnect");
            for (var view : savedViews) {
                if (readField(view.extractor, "level") != null || view.renderer.viewArea() != null
                    || view.renderer.sectionRenderDispatcher() != null
                    || !((java.util.Map<?, ?>) readField(view.world.getChunkSource(), "viewTracking")).isEmpty())
                    throw new AssertionError("View terrain/extractor retained disconnected world");
            }
            if (!savedColor.isClosed() || !savedColor.texture().isClosed()
                || !savedDepth.isClosed() || !savedDepth.texture().isClosed()
                || client.gameRenderer.mainRenderTarget().getColorTextureView().isClosed())
                throw new AssertionError("Portal target cleanup leaked textures or closed the main target");
        });
        savedColor = null;
        savedDepth = null;
        savedViews.clear();
        System.out.println("ImmPtl portal GPU target cleanup passed");
    }

    static Object[] owners(Minecraft client) {
        return new Object[]{client.level, client.levelRenderer, client.levelExtractor,
            client.gameRenderer.gameRenderState().levelRenderState, client.gameRenderer.mainCamera(),
            client.gameRenderer.mainRenderTarget(), client.gameRenderer.renderBuffers(),
            ((IEGameRenderer) client.gameRenderer).ip_getLightmapTextureManager(),
            RenderSystem.getProjectionMatrixBuffer(), RenderSystem.getShaderFog(), RenderSystem.getGlobalSettingsUniform(),
            RenderSystem.outputColorTextureOverride, RenderSystem.outputDepthTextureOverride,
            IERenderSystem.ip_getModelViewStack(), ((IEWorldRenderer) client.levelRenderer).ip_getFeatureDispatcher(),
            ((IEWorldRenderer) client.levelRenderer).ip_getRenderBuffers(), client.smartCull,
            client.getEntityRenderDispatcher().camera, client.getEntityRenderDispatcher().crosshairPickEntity,
            ((qouteall.imm_ptl.core.ducks.IEBlockEntityRenderDispatcher) client.getBlockEntityRenderDispatcher()).ip_getCameraPos(),
            ((qouteall.imm_ptl.core.ducks.IEParticleManager) client.particleEngine).ip_getWorld(),
            client.hitResult, client.crosshairPickEntity, client.player.noPhysics,
            qouteall.imm_ptl.core.render.context_management.WorldRenderInfo.getRenderingLayer()};
    }

    static Object readField(Object owner, String name) {
        try {
            var field = owner.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(owner);
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }
}
