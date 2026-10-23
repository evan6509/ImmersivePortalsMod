package org.immersiveportals.verification;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.Minecraft;
import com.mojang.blaze3d.systems.RenderSystem;
import qouteall.imm_ptl.core.ducks.IEGameRenderer;
import qouteall.imm_ptl.core.ducks.IEWorldRenderer;
import qouteall.imm_ptl.core.render.SinglePortalView;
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

    public static void runIfEnabled(ClientGameTestContext context, TestSingleplayerContext world, int timeout) {
        if (!Boolean.getBoolean("immptl.clientSmoke.portal")) return;
        var fixture = world.getServer().computeOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            Vec3 center = player.position().add(0, player.getEyeHeight(), 4);
            Vec3 destination = new Vec3(0.5, 202, 4.5);
            var nether = server.getLevel(Level.NETHER);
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
            portal.setDestinationDimension(Level.NETHER);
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
        context.waitFor(client -> ClientWorldLoader.getWorld(Level.NETHER)
            .getBlockState(new BlockPos(0, 202, 9)).is(Blocks.CONCRETE.pick(net.minecraft.world.item.DyeColor.MAGENTA)), timeout);
        // Remote terrain needs several upload/discovery frames after chunk arrival.
        context.waitTicks(100);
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
                        if (client.level.dimension() != Level.NETHER || client.levelRenderer == entry[1]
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
        Path frame = context.takeScreenshot(TestScreenshotOptions.of("portal-view")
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
            Files.writeString(output.resolve("portal-view-report.txt"), "stateRestoration=success,beforeDrawFailure,afterDrawFailure\ninsideMagenta=" + inside
                + "\noutsideMagenta=" + outside + "\nframe=" + frame + "\n");
            if (inside < 10000) throw new AssertionError("Portal destination marker missing: " + inside);
            if (outside > 100) throw new AssertionError("Destination marker escaped opening: " + outside);
        } catch (java.io.IOException e) { throw new AssertionError(e); }
        world.getServer().runOnServer(server -> server.getLevel(Level.OVERWORLD).getEntity(fixture).discard());
        context.waitFor(client -> java.util.stream.StreamSupport.stream(client.level.entitiesForRendering().spliterator(), false)
            .noneMatch(e -> e.getUUID().equals(fixture)), timeout);
        context.waitTicks(2);
        Path removedFrame = context.takeScreenshot(TestScreenshotOptions.of("portal-removed")
            .disableCounterPrefix().withDestinationDir(output).withSize(960, 540));
        try {
            var removed = ImageIO.read(removedFrame.toFile());
            int markerPixels = 0;
            for (int y = 120; y < 420; y++) for (int x = 280; x < 680; x++) {
                int rgb = removed.getRGB(x, y), r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
                if (r > 55 && b > 45 && r > g * 1.7 && b > g * 1.5) markerPixels++;
            }
            if (markerPixels > 100) throw new AssertionError("Removed portal left a stale destination image");
            Files.writeString(output.resolve("portal-view-report.txt"), "removedPortalMagenta=" + markerPixels
                + "\nremovedFrame=" + removedFrame + "\n", java.nio.file.StandardOpenOption.APPEND);
        } catch (java.io.IOException e) { throw new AssertionError(e); }
        System.out.println("ImmPtl portal view smoke passed: " + frame);
    }
    public static void assertCleanedUp(ClientGameTestContext context) {
        if (savedColor == null) return;
        context.runOnClient(client -> {
            if (!savedColor.isClosed() || !savedColor.texture().isClosed()
                || !savedDepth.isClosed() || !savedDepth.texture().isClosed()
                || client.gameRenderer.mainRenderTarget().getColorTextureView().isClosed())
                throw new AssertionError("Portal target cleanup leaked textures or closed the main target");
        });
        savedColor = null;
        savedDepth = null;
        System.out.println("ImmPtl portal GPU target cleanup passed");
    }

    private static Object[] owners(Minecraft client) {
        return new Object[]{client.level, client.levelRenderer, client.levelExtractor,
            client.gameRenderer.gameRenderState().levelRenderState, client.gameRenderer.mainCamera(),
            client.gameRenderer.mainRenderTarget(), client.gameRenderer.renderBuffers(),
            ((IEGameRenderer) client.gameRenderer).ip_getLightmapTextureManager(),
            RenderSystem.getProjectionMatrixBuffer(), RenderSystem.getShaderFog(), RenderSystem.getGlobalSettingsUniform(),
            RenderSystem.outputColorTextureOverride, RenderSystem.outputDepthTextureOverride,
            IERenderSystem.ip_getModelViewStack(), ((IEWorldRenderer) client.levelRenderer).ip_getFeatureDispatcher(),
            ((IEWorldRenderer) client.levelRenderer).ip_getRenderBuffers(), client.smartCull};
    }
}
