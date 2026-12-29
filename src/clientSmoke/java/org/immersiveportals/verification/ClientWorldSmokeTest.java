package org.immersiveportals.verification;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.renderer.Lightmap;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.ducks.IEClientWorld;
import qouteall.imm_ptl.core.ducks.IEGameRenderer;
import qouteall.imm_ptl.core.ducks.IEWorldRenderer;
import qouteall.imm_ptl.core.miscellaneous.IPortalInitialScreen;
import qouteall.imm_ptl.core.render.context_management.RenderStates;
import qouteall.q_misc_util.dimension.DimensionIntId;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Isolated integrated-world verification; excluded from the published mod. */
public final class ClientWorldSmokeTest implements FabricClientGameTest {
    private static final int TIMEOUT = 1200;

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("immptl.clientSmoke.world")) return;
        if (Boolean.getBoolean("immptl.clientSmoke.targetResizeFailure") && !Boolean.getBoolean("immptl.clientSmoke.crossWorldNested")) {
            throw new AssertionError("target resize failure requires ordinary cross-world fixture");
        }
        if (Boolean.getBoolean("immptl.clientSmoke.partialTargetAllocation") && !Boolean.getBoolean("immptl.clientSmoke.crossWorldNested")) {
            throw new AssertionError("partial target allocation requires ordinary cross-world fixture");
        }
        if (Boolean.getBoolean("immptl.clientSmoke.addedEmptyReplay") && !Boolean.getBoolean("immptl.clientSmoke.crossWorldNested")) {
            throw new AssertionError("added-empty replay requires ordinary cross-world fixture");
        }
        if (Boolean.getBoolean("immptl.clientSmoke.chunkRemovalReplay") && !Boolean.getBoolean("immptl.clientSmoke.crossWorldNested")) {
            throw new AssertionError("chunk-removal replay requires the ordinary cross-world nested fixture");
        }
        if (Boolean.getBoolean("immptl.clientSmoke.chunkArrivalReplay") && !Boolean.getBoolean("immptl.clientSmoke.crossWorldNested")) {
            throw new AssertionError("chunk-arrival replay requires the ordinary cross-world nested fixture");
        }
        if (Boolean.getBoolean("immptl.clientSmoke.chunkSetReplay") && !Boolean.getBoolean("immptl.clientSmoke.crossWorldNested")) {
            throw new AssertionError("chunk-set replay requires the ordinary cross-world nested fixture");
        }
        if (Boolean.getBoolean("immptl.clientSmoke.chunkEventReplay") && !Boolean.getBoolean("immptl.clientSmoke.crossWorldNested")) {
            throw new AssertionError("chunk-event replay requires the ordinary cross-world nested fixture");
        }
        if (Boolean.getBoolean("immptl.clientSmoke.crossWorldParticles") && !Boolean.getBoolean("immptl.clientSmoke.portal")) {
            throw new AssertionError("cross-world particle smoke requires client_portal_smoke");
        }
        if (Boolean.getBoolean("immptl.clientSmoke.thirdDepthFailure") && !Boolean.getBoolean("immptl.clientSmoke.deeper")) {
            throw new AssertionError("third-depth failure smoke requires client_deeper_smoke");
        }
        if (Boolean.getBoolean("immptl.clientSmoke.siblings") && !Boolean.getBoolean("immptl.clientSmoke.portal")) {
            throw new AssertionError("sibling smoke requires client_portal_smoke");
        }
        if (Boolean.getBoolean("immptl.clientSmoke.overlap") && !Boolean.getBoolean("immptl.clientSmoke.portal")) {
            throw new AssertionError("overlap smoke requires client_portal_smoke");
        }
        if (Boolean.getBoolean("immptl.clientSmoke.deeper") && !Boolean.getBoolean("immptl.clientSmoke.crossWorldNested")) {
            throw new AssertionError("third aperture smoke requires client_cross_world_nested_smoke");
        }
        if (Boolean.getBoolean("immptl.clientSmoke.crossWorldNested") && !Boolean.getBoolean("immptl.clientSmoke.portal")) {
            throw new AssertionError("cross-world nested smoke requires client_portal_smoke");
        }
        if (Boolean.getBoolean("immptl.clientSmoke.nestedOwners") && !Boolean.getBoolean("immptl.clientSmoke.sameDimension")) {
            throw new AssertionError("nested owner smoke requires client_same_dimension_smoke");
        }
        if (Boolean.getBoolean("immptl.clientSmoke.watchData")
            && !Boolean.getBoolean("immptl.clientSmoke.traversal")) {
            throw new AssertionError("portal-watch data smoke requires client_traversal_smoke");
        }
        context.waitFor(client -> client.isGameLoadFinished() && client.gui.overlay() == null);
        if (context.computeOnClient(client -> client.gui.screen() instanceof IPortalInitialScreen)) {
            for (int page = 0; page < 4; page++) {
                context.clickScreenButton("iportal.initial_screen.i_know");
                context.waitTick();
            }
        }
        context.waitForScreen(TitleScreen.class);
        Path output = Path.of(System.getProperty("immptl.clientSmoke.output",
            FabricLoader.getInstance().getGameDir().resolve("verification").toString()));
        int initialFrame = context.computeOnClient(client -> RenderStates.frameIndex);
        Lightmap mainLightmap = context.computeOnClient(client ->
            ((IEGameRenderer) client.gameRenderer).ip_getLightmapTextureManager());
        Path saveDirectory;
        Path screenshot;
        int renderWait;
        RendererReloadSmokeCheck.Session reloadSession = null;
        SecondaryRenderScopeSmokeCheck.Session renderScopeSession = null;
        ClientDimensionSwitchSmokeCheck.Session teleportSession = null;

        TerrainFrameTimeCheck.runIfEnabled(context, TIMEOUT);
        // The official builder uses a flat preset, seed 1, no structures or mobs,
        // and disabled time/weather progression. It starts an integrated server.
        try (TestSingleplayerContext world = context.worldBuilder()
            .adjustSettings(settings -> settings.setName("ImmPtl World Smoke")).create()) {
            saveDirectory = world.getWorldSave().getSaveDirectory().toAbsolutePath().normalize();
            Path savesRoot = context.computeOnClient(client ->
                client.getLevelSource().getBaseDir().toAbsolutePath().normalize());
            expect(saveDirectory.startsWith(savesRoot), "test save escaped the isolated run's saves directory");
            context.waitFor(client -> client.level != null && client.player != null
                && client.gui.screen() == null && hasPlayerChunks(client), TIMEOUT);

            Marker marker = world.getServer().computeOnServer(server -> {
                expect(server.getPlayerList().getPlayers().size() == 1, "expected one integrated-server player");
                var player = server.getPlayerList().getPlayers().getFirst();
                expect(player.level() == server.getLevel(Level.OVERWORLD), "player did not join the flat overworld");
                ReviewRepairSmokeCheck.runIfEnabled(server, player);
                if (Boolean.getBoolean("immptl.clientSmoke.audit_repairs")) {
                    AuditPeripheralSmokeCheck.run(server, player);
                }
                if (Boolean.getBoolean("immptl.clientSmoke.audit_repairs")
                    || Boolean.getBoolean("immptl.clientSmoke.audit_travel")) {
                    AuditTravelSmokeCheck.runServer(server, player);
                }
                var ids = DimensionIntId.getServerMap(server);
                expect(ids.toIntegerId(Level.OVERWORLD) == 0
                    && ids.toIntegerId(Level.NETHER) == -1 && ids.toIntegerId(Level.END) == 1,
                    "server dimension initialization hook did not establish vanilla IDs");
                Map<ResourceKey<Level>, Integer> dimensions = new HashMap<>();
                Map<ResourceKey<Level>, Integer> seaLevels = new HashMap<>();
                for (var dimension : server.levelKeys()) {
                    dimensions.put(dimension, ids.toIntegerId(dimension));
                    seaLevels.put(dimension, server.getLevel(dimension).getSeaLevel());
                }
                BlockPos pos = player.blockPosition().offset(0, 0, 3);
                expect(player.level().setBlockAndUpdate(pos, Blocks.GOLD_BLOCK.defaultBlockState()),
                    "server marker block was not changed");
                return new Marker(pos, Map.copyOf(dimensions), Map.copyOf(seaLevels), server.getTickCount());
            });

            context.waitFor(client -> client.level != null && hasPlayerChunks(client)
                && client.level.getBlockState(marker.pos()).is(Blocks.GOLD_BLOCK)
                && DimensionIntId.clientRecord != null
                && ClientWorldLoader.getIsInitialized() && RenderStates.frameIndex > initialFrame, TIMEOUT);
            context.runOnClient(client -> {
                var ids = DimensionIntId.getClientMap();
                expect(ClientWorldLoader.seaLevels.equals(marker.seaLevels()), "wrong sea level metadata at login");
                for (var entry : marker.dimensions().entrySet()) {
                    expect(ids.toIntegerId(entry.getKey()) == entry.getValue()
                        && ids.fromIntegerId(entry.getValue()) == entry.getKey(),
                        "login dimension ID sync did not match server mapping: " + entry.getKey());
                }
                assertWorldOwnership(client, mainLightmap);
                ReviewRepairSmokeCheck.runClientIfEnabled(client);
                if (Boolean.getBoolean("immptl.clientSmoke.audit_repairs")
                    || Boolean.getBoolean("immptl.clientSmoke.audit_travel")) {
                    AuditTravelSmokeCheck.runClient(client);
                }
                client.player.setYRot(0);
                client.player.setXRot(25);
                client.player.yRotO = 0;
                client.player.xRotO = 25;
            });

            reloadSession = RendererReloadSmokeCheck.runIfEnabled(context, TIMEOUT);
            renderScopeSession = SecondaryRenderScopeSmokeCheck.runIfEnabled(context, TIMEOUT);

            // ImmPtl's chunk map leaves vanilla Storage.viewCenter unused. The
            // player-centered predicate above verifies download; false here uses
            // the official lighting-queue and rendered-section completion checks.
            renderWait = world.getClientLevel().waitForChunksRender(false, TIMEOUT);
            context.waitTicks(2);
            world.getServer().runOnServer(server ->
                expect(server.getTickCount() > marker.serverTick(), "integrated server did not continue ticking"));
            screenshot = context.takeScreenshot(TestScreenshotOptions.of("client-world")
                .disableCounterPrefix().withDestinationDir(output).withSize(960, 540));
            verifyFrame(screenshot);
            context.runOnClient(client -> {
                assertWorldOwnership(client, mainLightmap);
                expect(client.gui.screen() == null
                    && client.level.getBlockState(marker.pos()).is(Blocks.GOLD_BLOCK),
                    "world or received marker changed during GPU capture");
            });
            teleportSession = ClientDimensionSwitchSmokeCheck.runIfEnabled(context, world, TIMEOUT);
            NormalPlaySmokeCheck.runIfEnabled(context, world, TIMEOUT);
            PortalViewSmokeCheck.runIfEnabled(context, world, TIMEOUT);
            RedirectedLightSmokeCheck.runIfEnabled(context, world, TIMEOUT);
            PortalTraversalSmokeCheck.runIfEnabled(context, world, TIMEOUT);
        }

        // close() waits for the integrated server to stop and returns to TitleScreen.
        context.waitForScreen(TitleScreen.class);
        RendererReloadSmokeCheck.assertCleanedUp(context, reloadSession);
        SecondaryRenderScopeSmokeCheck.assertCleanedUp(context, renderScopeSession);
        ClientDimensionSwitchSmokeCheck.assertCleanedUp(context, teleportSession);
        PortalViewSmokeCheck.assertCleanedUp(context);
        NestedPostDrawSmokeCheck.assertCleanedUp(context);
        CrossWorldNestedSmokeCheck.assertCleanedUp(context);
        CrossWorldParticleSmokeCheck.assertCleanedUp(context);
        ChunkEventReplaySmokeCheck.assertCleanedUp(context);
        ChunkSetReplaySmokeCheck.assertCleanedUp(context);
        ChunkArrivalReplaySmokeCheck.assertCleanedUp(context);
        ChunkRemovalReplaySmokeCheck.assertCleanedUp(context);
        AddedEmptyReplaySmokeCheck.assertCleanedUp(context);
        PartialTargetAllocationSmokeCheck.assertCleanedUp(context);
        TargetResizeFailureSmokeCheck.assertCleanedUp(context);
        ThirdDepthFailureSmokeCheck.assertCleanedUp(context);
        ThirdDepthExtractSmokeCheck.assertCleanedUp(context);
        context.runOnClient(client -> {
            expect(client.level == null && client.player == null && client.getSingleplayerServer() == null,
                "integrated-world disconnect did not finish");
            expect(!ClientWorldLoader.getIsInitialized() && ClientWorldLoader.WORLD_RENDERER_MAP.isEmpty()
                && ClientWorldLoader.RENDER_HELPER_MAP.isEmpty(), "client world/render helper cleanup did not run");
            expect(DimensionIntId.clientRecord == null && ClientWorldLoader.dimIdToDimTypeId == null
                && ClientWorldLoader.seaLevels.isEmpty(),
                "dimension sync state survived disconnect");
            expect(readField(client.levelExtractor, "level") == null,
                "main level extractor retained the disconnected world");
            expect(((IEGameRenderer) client.gameRenderer).ip_getLightmapTextureManager() == mainLightmap
                && !mainLightmap.getTextureView().isClosed() && !mainLightmap.getTextureView().texture().isClosed(),
                "cleanup closed or replaced the borrowed main lightmap");
        });
        Path titleScreenshot = context.takeScreenshot(TestScreenshotOptions.of("client-world-return-title")
            .disableCounterPrefix().withDestinationDir(output).withSize(960, 540));
        verifyFrame(titleScreenshot);
        try {
            Files.writeString(output.resolve("world-report.txt"),
                "PASS: flat integrated world, dimension login sync, server block update, player chunks, "
                    + "render/extractor/state ownership, GPU world frame and disconnect cleanup\n"
                    + "save=" + saveDirectory + "\n"
                    + "screenshot=" + screenshot.toAbsolutePath() + "\n"
                    + "returnTitleScreenshot=" + titleScreenshot.toAbsolutePath() + "\n"
                    + "renderWaitTicks=" + renderWait + "\n"
                    + "resourceReload=" + (reloadSession != null) + "\n"
                    + "reloadWaitTicks=" + (reloadSession == null ? 0 : reloadSession.reloadWaitTicks()) + "\n"
                    + "portalView=" + Boolean.getBoolean("immptl.clientSmoke.portal") + "\n"
                    + "sameDimensionView=" + Boolean.getBoolean("immptl.clientSmoke.sameDimension") + "\n"
                    + "thirdAperture=" + Boolean.getBoolean("immptl.clientSmoke.deeper") + "\n"
                    + "thirdDepthFailure=" + Boolean.getBoolean("immptl.clientSmoke.thirdDepthFailure") + "\n"
                    + "thirdDepthExtract=" + Boolean.getBoolean("immptl.clientSmoke.thirdDepthExtract") + "\n"
                    + "siblingComposition=" + Boolean.getBoolean("immptl.clientSmoke.siblings") + "\n"
                    + "overlapComposition=" + Boolean.getBoolean("immptl.clientSmoke.overlap") + "\n"
                    + "crossWorldNested=" + Boolean.getBoolean("immptl.clientSmoke.crossWorldNested") + "\n"
                    + "crossWorldParticles=" + Boolean.getBoolean("immptl.clientSmoke.crossWorldParticles") + "\n"
                    + "targetResizeFailure=" + Boolean.getBoolean("immptl.clientSmoke.targetResizeFailure") + "\n"
                    + "partialTargetAllocation=" + Boolean.getBoolean("immptl.clientSmoke.partialTargetAllocation") + "\n"
                    + "addedEmptyReplay=" + Boolean.getBoolean("immptl.clientSmoke.addedEmptyReplay") + "\n"
                    + "chunkRemovalReplay=" + Boolean.getBoolean("immptl.clientSmoke.chunkRemovalReplay") + "\n"
                    + "chunkArrivalReplay=" + Boolean.getBoolean("immptl.clientSmoke.chunkArrivalReplay") + "\n"
                    + "chunkSetReplay=" + Boolean.getBoolean("immptl.clientSmoke.chunkSetReplay") + "\n"
                    + "chunkEventReplay=" + Boolean.getBoolean("immptl.clientSmoke.chunkEventReplay") + "\n"
                    + "nestedPostDrawOwners=" + Boolean.getBoolean("immptl.clientSmoke.nestedOwners") + "\n"
                    + "portalTraversal=" + Boolean.getBoolean("immptl.clientSmoke.traversal") + "\n"
                    + "portalWatchData=" + Boolean.getBoolean("immptl.clientSmoke.watchData") + "\n"
                    + "queuedRedirectedLight=" + Boolean.getBoolean("immptl.clientSmoke.light") + "\n"
                    + "forcedDimensionSwitch=" + (teleportSession != null) + "\n"
                    + "secondaryRenderScope=" + (renderScopeSession != null) + "\n"
                    + "pullRequestRepairs=" + Boolean.getBoolean("immptl.clientSmoke.pr_repairs") + "\n"
                    + "auditRepairs=" + Boolean.getBoolean("immptl.clientSmoke.audit_repairs") + "\n"
                    + "scope=world startup/cleanup and selected reload/correction checks; see individual reports for enabled portal view/traversal/lighting checks; remote multiplayer untested\n");
        }
        catch (IOException e) {
            throw new AssertionError("Could not write world smoke report", e);
        }
        System.out.println("ImmPtl integrated world smoke passed: " + screenshot.toAbsolutePath());
    }

    private static boolean hasPlayerChunks(Minecraft client) {
        if (client.level == null || client.player == null) return false;
        var center = client.player.chunkPosition();
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                if (client.level.getChunk(center.x() + dx, center.z() + dz, ChunkStatus.FULL, false) == null) {
                    return false;
                }
            }
        }
        return true;
    }

    private static void assertWorldOwnership(Minecraft client, Lightmap mainLightmap) {
        expect(client.level != null && client.player != null && client.player.level() == client.level,
            "player and Minecraft world ownership disagree");
        expect(ClientWorldLoader.getIsInitialized(), "normal world rendering did not initialize ClientWorldLoader");
        expect(ClientWorldLoader.WORLD_RENDERER_MAP.get(client.level.dimension()) == client.levelRenderer,
            "main dimension renderer ownership disagrees");
        expect(((IEClientWorld) client.level).ip_getLevelExtractor() == client.levelExtractor,
            "client world and Minecraft level extractor disagree");
        LevelRenderState state = ((IEWorldRenderer) client.levelRenderer).ip_getLevelRenderState();
        expect(state == client.gameRenderer.gameRenderState().levelRenderState
            && readField(client.levelExtractor, "levelRenderState") == state,
            "extractor, renderer and game render state disagree");
        expect(readField(client.levelExtractor, "level") == client.level
            && readField(client.levelExtractor, "levelRenderer") == client.levelRenderer,
            "extractor retained a different world or renderer");
        expect(state.cameraRenderState.initialized && client.gameRenderer.mainCamera().entity() == client.player,
            "world camera extraction did not initialize for the local player");
        var helper = ClientWorldLoader.RENDER_HELPER_MAP.get(client.level.dimension());
        expect(helper != null && helper.world == client.level && helper.lightmapTexture == mainLightmap,
            "main render helper did not borrow the active world's lightmap");
    }

    // Test-only inspection of the exact MC 26.2 owner fields; no production accessors.
    private static Object readField(Object owner, String name) {
        try {
            Field field = owner.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(owner);
        }
        catch (ReflectiveOperationException e) {
            throw new AssertionError("Could not inspect 26.2 owner field " + name, e);
        }
    }

    private static void verifyFrame(Path screenshot) {
        try {
            BufferedImage image = ImageIO.read(screenshot.toFile());
            expect(image != null && image.getWidth() == 960 && image.getHeight() == 540,
                "GPU capture did not produce the requested frame");
            Set<Integer> colors = new HashSet<>();
            for (int y = 0; y < image.getHeight() && colors.size() < 16; y += 8) {
                for (int x = 0; x < image.getWidth() && colors.size() < 16; x += 8) {
                    colors.add(image.getRGB(x, y) & 0x00FFFFFF);
                }
            }
            expect(colors.size() >= 16, "captured frame was blank or nearly uniform");
        }
        catch (IOException e) {
            throw new AssertionError("Could not read GPU frame capture", e);
        }
    }

    private static void expect(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private record Marker(BlockPos pos, Map<ResourceKey<Level>, Integer> dimensions,
                          Map<ResourceKey<Level>, Integer> seaLevels, int serverTick) {}
}
