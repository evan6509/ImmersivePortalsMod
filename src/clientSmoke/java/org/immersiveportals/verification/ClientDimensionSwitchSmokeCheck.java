package org.immersiveportals.verification;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.Lightmap;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundChunksBiomesPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.api.PortalAPI;
import qouteall.imm_ptl.core.chunk_loading.ChunkLoader;
import qouteall.imm_ptl.core.chunk_loading.ImmPtlChunkTracking;
import qouteall.imm_ptl.core.ducks.IEClientWorld;
import qouteall.imm_ptl.core.ducks.IEGameRenderer;
import qouteall.imm_ptl.core.ducks.IEWorldRenderer;
import qouteall.imm_ptl.core.network.PacketRedirection;
import qouteall.imm_ptl.core.teleportation.ServerTeleportationManager;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Forced dimension corrections over the real integrated connection; no portal views. */
public final class ClientDimensionSwitchSmokeCheck {
    private ClientDimensionSwitchSmokeCheck() {}

    /** Call on the test thread while the owning singleplayer world remains open. */
    public static Session runIfEnabled(ClientGameTestContext context, TestSingleplayerContext world, int timeout) {
        if (!Boolean.getBoolean("immptl.clientSmoke.teleport")) return null;
        context.waitFor(client -> client.level != null && client.player != null
            && client.level.dimension() == Level.OVERWORLD && client.gui.screen() == null, timeout);
        Owners overworld = context.computeOnClient(client -> {
            Owners owners = owners(client);
            assertActiveOwners(client, owners);
            return owners;
        });
        Preparation preparation = world.getServer().computeOnServer(server -> {
            expect(server.getPlayerList().getPlayers().size() == 1, "dimension smoke requires one server player");
            ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
            expect(player.level().dimension() == Level.OVERWORLD, "server player did not start in the overworld");
            expect(ServerPlayNetworking.canSend(player, PacketRedirection.Payload.TYPE),
                "integrated connection did not negotiate the redirected correction payload");
            Vec3 returnPosition = player.position();
            ServerLevel nether = server.getLevel(Level.NETHER);
            expect(nether != null, "server did not create the Nether");
            Vec3 netherPosition = new Vec3(0.5, 80, 0.5);
            BlockPos netherMarker = preparePlatform(nether, netherPosition, Blocks.GOLD_BLOCK);
            var attachmentFixture = InitialChunkAttachmentSmokeCheck.prepareBeforeFirstSend(nether, netherMarker);
            BlockPos overworldMarker = preparePlatform(player.level(), returnPosition, Blocks.EMERALD_BLOCK);
            return new Preparation(player.getUUID(), returnPosition, netherPosition, overworldMarker, netherMarker,
                attachmentFixture);
        });

        Request netherRequest = request(world, preparation.playerId(), Level.NETHER, preparation.netherPosition());
        int netherWait = awaitArrival(context, world, netherRequest, preparation.netherMarker(), Blocks.GOLD_BLOCK, timeout);
        InitialChunkAttachmentSmokeCheck.awaitInitialValue(context, preparation.attachmentFixture(), Math.min(timeout, 100));
        Owners nether = context.computeOnClient(client -> {
            Owners owners = owners(client);
            assertActiveOwners(client, owners);
            expect(owners.world() != overworld.world() && owners.renderer() != overworld.renderer()
                && owners.extractor() != overworld.extractor() && owners.state() != overworld.state(),
                "physical dimension switch shared the overworld's extraction owners");
            expect(owners.lightmap() != overworld.lightmap(), "Nether borrowed the overworld lightmap");
            expect(owners.world().getSeaLevel() == ClientWorldLoader.seaLevels.get(Level.NETHER),
                "Nether terrain used a different sea level after the switch");
            expect(live(overworld.lightmap()), "switching dimensions closed the inactive overworld lightmap");
            pointAtMarker(client);
            return owners;
        });
        world.getClientLevel().waitForChunksRender(false, timeout);
        context.waitTicks(2);
        Path output = Path.of(System.getProperty("immptl.clientSmoke.output",
            FabricLoader.getInstance().getGameDir().resolve("verification").toString()));
        Path netherScreenshot = capture(context, output, "client-forced-nether");
        context.runOnClient(client -> assertActiveOwners(client, nether));
        int netherAcknowledgedId = acknowledgedId(world, netherRequest);
        checkBiomeResend(context, world, preparation, timeout);

        Request returnRequest = request(world, preparation.playerId(), Level.OVERWORLD, preparation.returnPosition());
        int returnWait = awaitArrival(context, world, returnRequest, preparation.overworldMarker(), Blocks.EMERALD_BLOCK, timeout);
        context.runOnClient(client -> {
            assertActiveOwners(client, overworld);
            expect(live(nether.lightmap()), "returning to the overworld prematurely closed the inactive Nether lightmap");
            pointAtMarker(client);
        });
        world.getClientLevel().waitForChunksRender(false, timeout);
        context.waitTicks(2);
        Path returnScreenshot = capture(context, output, "client-forced-overworld-return");
        context.runOnClient(client -> assertActiveOwners(client, overworld));
        int returnAcknowledgedId = acknowledgedId(world, returnRequest);
        checkBiomeResend(context, world, preparation, timeout);
        Session session = new Session(overworld, nether, netherWait, returnWait,
            netherRequest.id(), netherAcknowledgedId, returnRequest.id(), returnAcknowledgedId,
            netherScreenshot, returnScreenshot);
        try {
            Files.writeString(output.resolve("dimension-switch-report.txt"),
                "PASS: forced Nether/Overworld correction, server acknowledgment, player chunks/markers, "
                    + "renderer/extractor/state/lightmap ownership and GPU captures\n"
                    + "netherRequestId=" + session.netherRequestId() + "\n"
                    + "netherAcknowledgedId=" + session.netherAcknowledgedId() + "\n"
                    + "returnRequestId=" + session.returnRequestId() + "\n"
                    + "returnAcknowledgedId=" + session.returnAcknowledgedId() + "\n"
                    + "netherWaitTicks=" + netherWait + "\nreturnWaitTicks=" + returnWait + "\n"
                    + "initialFabricChunkAttachment=true\n"
                    + "netherScreenshot=" + netherScreenshot.toAbsolutePath() + "\n"
                    + "returnScreenshot=" + returnScreenshot.toAbsolutePath() + "\n"
                    + "scope=forced dimension correction; portal views and portal traversal untested\n");
        }
        catch (IOException e) {
            throw new AssertionError("Could not write dimension switch smoke report", e);
        }
        System.out.println("ImmPtl forced dimension switch smoke passed: " + netherScreenshot.toAbsolutePath());
        return session;
    }

    /** Call only after the owning world has closed and returned to the title. */
    public static void assertCleanedUp(ClientGameTestContext context, Session session) {
        if (session == null) return;
        context.runOnClient(client -> {
            expect(client.level == null && client.player == null && client.getSingleplayerServer() == null,
                "dimension cleanup check ran before disconnect finished");
            expect(!ClientWorldLoader.getIsInitialized() && ClientWorldLoader.WORLD_RENDERER_MAP.isEmpty()
                && ClientWorldLoader.RENDER_HELPER_MAP.isEmpty(), "dimension owners survived disconnect");
            for (Owners saved : new Owners[]{session.overworld(), session.nether()}) {
                expect(readField(saved.extractor(), "level") == null
                    && ((IEClientWorld) saved.world()).ip_getLevelExtractor() == null,
                    "disconnected dimension retained extractor/world ownership");
            }
            expect(!live(session.nether().lightmap()) && session.nether().lightmap().getTextureView().isClosed()
                && session.nether().lightmap().getTextureView().texture().isClosed(),
                "inactive Nether lightmap was not closed at disconnect");
            expect(((IEGameRenderer) client.gameRenderer).ip_getLightmapTextureManager() == session.overworld().lightmap()
                && live(session.overworld().lightmap()), "disconnect closed the restored active overworld lightmap");
        });
        try {
            Files.writeString(session.netherScreenshot().getParent().resolve("dimension-switch-report.txt"),
                "PASS: disconnect cleared both dimension extractors, closed inactive Nether lightmap "
                    + "and preserved restored active overworld lightmap\n", StandardOpenOption.APPEND);
        }
        catch (IOException e) {
            throw new AssertionError("Could not report dimension switch cleanup", e);
        }
        System.out.println("ImmPtl forced dimension lightmap and ownership cleanup passed");
    }

    private static volatile ChunkPos expectedBiomeChunk;
    private static volatile ResourceKey<Level> biomeDestination;

    public static void observeBiomes(ClientLevel world, ClientboundChunksBiomesPacket packet) {
        ChunkPos expected = expectedBiomeChunk;
        if (expected != null && packet.chunkBiomeData().stream().anyMatch(data -> data.pos().equals(expected))) {
            biomeDestination = world.dimension();
        }
    }

    /** Resend the same Nether chunk once locally and once through a remote subscription. */
    private static void checkBiomeResend(ClientGameTestContext context, TestSingleplayerContext world,
                                         Preparation preparation, int timeout) {
        ChunkPos pos = ChunkPos.containing(preparation.netherMarker());
        ChunkLoader loader = new ChunkLoader(Level.NETHER, pos.x(), pos.z(), 1);
        try {
            world.getServer().runOnServer(server -> {
                ServerPlayer viewer = player(server, preparation.playerId());
                PortalAPI.addChunkLoaderForPlayer(viewer, loader);
                ImmPtlChunkTracking.immediatelyUpdateForPlayer(viewer);
            });
            context.waitFor(client -> ClientWorldLoader.getWorld(Level.NETHER)
                .getChunk(pos.x(), pos.z(), ChunkStatus.FULL, false) != null, timeout);
            biomeDestination = null;
            expectedBiomeChunk = pos;
            world.getServer().runOnServer(server -> {
                ServerLevel nether = server.getLevel(Level.NETHER);
                nether.getChunkSource().chunkMap.resendBiomesForChunks(List.of(nether.getChunkAt(preparation.netherMarker())));
            });
            context.waitFor(client -> biomeDestination != null, timeout);
            expect(biomeDestination == Level.NETHER, "biome packet was applied in the wrong dimension");
        } finally {
            expectedBiomeChunk = null;
            biomeDestination = null;
            world.getServer().runOnServer(server ->
                PortalAPI.removeChunkLoaderForPlayer(player(server, preparation.playerId()), loader));
        }
    }

    private static Request request(TestSingleplayerContext world, UUID playerId, ResourceKey<Level> dimension, Vec3 target) {
        return world.getServer().computeOnServer(server -> {
            ServerPlayer player = player(server, playerId);
            expect(readField(player.connection, "awaitingPositionFromClient") == null,
                "new dimension request overlapped an unacknowledged teleport");
            int before = (Integer) readField(player.connection, "awaitingTeleport");
            ServerTeleportationManager.of(server).forceTeleportPlayer(player, dimension, target);
            int id = (Integer) readField(player.connection, "awaitingTeleport");
            Object pending = readField(player.connection, "awaitingPositionFromClient");
            expect(id != before && pending instanceof Vec3 position && position.distanceToSqr(target) < 1.0e-8,
                "forced teleport did not create a vanilla pending correction with the target feet position");
            expect(player.level().dimension() == dimension, "server player did not enter the requested dimension");
            return new Request(playerId, dimension, target, id);
        });
    }

    private static int awaitArrival(ClientGameTestContext context, TestSingleplayerContext world, Request request,
                                   BlockPos marker, Block markerBlock, int timeout) {
        for (int ticks = 0; ticks <= timeout; ticks++) {
            boolean serverReady = world.getServer().computeOnServer(server -> {
                ServerPlayer player = player(server, request.playerId());
                return player.level().dimension() == request.dimension()
                    && readField(player.connection, "awaitingPositionFromClient") == null;
            });
            boolean clientReady = context.computeOnClient(client -> client.level != null && client.player != null
                && client.level.dimension() == request.dimension() && client.player.level() == client.level
                && client.player.getUUID().equals(request.playerId())
                && client.player.position().distanceToSqr(request.target()) < 1
                && client.gui.screen() == null && client.gui.overlay() == null && hasPlayerChunks(client)
                && client.level.getBlockState(marker).is(markerBlock)
                && client.gameRenderer.gameRenderState().levelRenderState.cameraRenderState.initialized);
            if (serverReady && clientReady) return ticks;
            if (ticks < timeout) context.waitTick();
        }
        throw new AssertionError("Timed out awaiting correction acknowledgment, destination chunks and marker in "
            + request.dimension());
    }

    private static int acknowledgedId(TestSingleplayerContext world, Request request) {
        return world.getServer().computeOnServer(server -> {
            ServerPlayer player = player(server, request.playerId());
            expect(player.level().dimension() == request.dimension()
                && readField(player.connection, "awaitingPositionFromClient") == null,
                "server correction was pending again after the destination frame");
            // Vanilla retains this counter after acknowledgment; a legitimate resend can advance it.
            return (Integer) readField(player.connection, "awaitingTeleport");
        });
    }

    private static BlockPos preparePlatform(ServerLevel world, Vec3 feet, Block marker) {
        BlockPos center = BlockPos.containing(feet);
        expect(center.getY() > world.getMinY() && center.getY() + 3 <= world.getMaxY(),
            "safe platform is outside the destination build height");
        for (int dz = -2; dz <= 2; dz++) {
            for (int dx = -2; dx <= 2; dx++) {
                world.setBlockAndUpdate(center.offset(dx, -1, dz), Blocks.STONE.defaultBlockState());
                for (int dy = 0; dy <= 3; dy++) {
                    world.setBlockAndUpdate(center.offset(dx, dy, dz), Blocks.AIR.defaultBlockState());
                }
            }
        }
        BlockPos markerPos = center.offset(0, 0, 2);
        world.setBlockAndUpdate(markerPos, marker.defaultBlockState());
        expect(world.getBlockState(markerPos).is(marker), "destination server marker was not placed");
        return markerPos;
    }

    static Owners owners(Minecraft client) {
        return new Owners(client.level, client.levelRenderer, client.levelExtractor,
            ((IEWorldRenderer) client.levelRenderer).ip_getLevelRenderState(),
            ((IEGameRenderer) client.gameRenderer).ip_getLightmapTextureManager());
    }

    static void assertActiveOwners(Minecraft client, Owners owners) {
        expect(client.level == owners.world() && client.player != null && client.player.level() == owners.world()
            && client.levelRenderer == owners.renderer() && client.levelExtractor == owners.extractor(),
            "physical world/player/renderer/extractor ownership disagrees");
        expect(ClientWorldLoader.WORLD_RENDERER_MAP.get(owners.world().dimension()) == owners.renderer()
            && ((IEClientWorld) owners.world()).ip_getLevelExtractor() == owners.extractor()
            && client.gameRenderer.gameRenderState().levelRenderState == owners.state()
            && ((IEWorldRenderer) owners.renderer()).ip_getLevelRenderState() == owners.state(),
            "dimension maps or GameRenderer lost their extraction owners");
        expect(readField(owners.extractor(), "level") == owners.world()
            && readField(owners.extractor(), "levelRenderer") == owners.renderer()
            && readField(owners.extractor(), "levelRenderState") == owners.state(),
            "extractor owns a different world, renderer or state");
        expect(client.getConnection() != null && client.getConnection().getLevel() == owners.world()
            && readField(client.gameRenderer.mainCamera(), "level") == owners.world()
            && client.gameRenderer.mainCamera().entity() == client.player
            && readField(client.particleEngine, "level") == owners.world(),
            "packet, camera or particle owner was not updated with the physical dimension");
        var helper = ClientWorldLoader.RENDER_HELPER_MAP.get(owners.world().dimension());
        expect(helper != null && helper.world == owners.world() && helper.lightmapTexture == owners.lightmap()
            && ((IEGameRenderer) client.gameRenderer).ip_getLightmapTextureManager() == owners.lightmap()
            && live(owners.lightmap()), "active dimension did not retain a live lightmap manager");
    }

    private static boolean hasPlayerChunks(Minecraft client) {
        var center = client.player.chunkPosition();
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                if (client.level.getChunk(center.x() + dx, center.z() + dz, ChunkStatus.FULL, false) == null) return false;
            }
        }
        return true;
    }

    private static void pointAtMarker(Minecraft client) {
        client.player.setYRot(0);
        client.player.setXRot(25);
        client.player.yRotO = 0;
        client.player.xRotO = 25;
    }

    private static boolean live(Lightmap lightmap) {
        return !lightmap.getTextureView().isClosed() && !lightmap.getTextureView().texture().isClosed();
    }

    private static ServerPlayer player(MinecraftServer server, UUID id) {
        ServerPlayer player = server.getPlayerList().getPlayer(id);
        expect(player != null, "integrated server lost the test player");
        return player;
    }

    private static Path capture(ClientGameTestContext context, Path output, String name) {
        Path result = context.takeScreenshot(TestScreenshotOptions.of(name)
            .disableCounterPrefix().withDestinationDir(output).withSize(960, 540));
        try {
            BufferedImage image = ImageIO.read(result.toFile());
            expect(image != null && image.getWidth() == 960 && image.getHeight() == 540,
                "dimension GPU capture did not produce the requested frame");
            Set<Integer> colors = new HashSet<>();
            for (int y = 0; y < image.getHeight() && colors.size() < 16; y += 8) {
                for (int x = 0; x < image.getWidth() && colors.size() < 16; x += 8) {
                    colors.add(image.getRGB(x, y) & 0x00FFFFFF);
                }
            }
            expect(colors.size() >= 16, "dimension GPU frame was blank or nearly uniform");
            return result;
        }
        catch (IOException e) {
            throw new AssertionError("Could not read dimension GPU frame", e);
        }
    }

    // Read-only test inspection of exact cached 26.2 state fields; no production hooks.
    private static Object readField(Object owner, String name) {
        for (Class<?> type = owner.getClass(); type != null; type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(owner);
            }
            catch (NoSuchFieldException e) {
                // A listener subclass can inherit the vanilla acknowledgment fields.
            }
            catch (ReflectiveOperationException e) {
                throw new AssertionError("Could not inspect MC26.2 field " + name, e);
            }
        }
        throw new AssertionError("Missing MC26.2 field " + name + " on " + owner.getClass().getName());
    }

    private static void expect(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private record Preparation(UUID playerId, Vec3 returnPosition, Vec3 netherPosition,
                               BlockPos overworldMarker, BlockPos netherMarker,
                               InitialChunkAttachmentSmokeCheck.Fixture attachmentFixture) {}
    private record Request(UUID playerId, ResourceKey<Level> dimension, Vec3 target, int id) {}
    public record Owners(ClientLevel world, LevelRenderer renderer, LevelExtractor extractor,
                         LevelRenderState state, Lightmap lightmap) {}
    public record Session(Owners overworld, Owners nether, int netherWaitTicks, int returnWaitTicks,
                          int netherRequestId, int netherAcknowledgedId, int returnRequestId, int returnAcknowledgedId,
                          Path netherScreenshot, Path returnScreenshot) {}
}
