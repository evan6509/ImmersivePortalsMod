package org.immersiveportals.verification;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraft.resources.ResourceKey;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.McHelper;
import qouteall.imm_ptl.core.chunk_loading.ImmPtlChunkTracking;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.teleportation.ClientTeleportationManager;
import qouteall.q_misc_util.my_util.DQuaternion;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Cross a server-created portal; never invoke a force/dimension-switch API. */
public final class PortalTraversalSmokeCheck {
    private static int assertions;
    public static void runIfEnabled(ClientGameTestContext context, TestSingleplayerContext world, int timeout) {
        if (!Boolean.getBoolean("immptl.clientSmoke.traversal")) return;
        assertions = 0;
        var serverPlayer = world.getServer().computeOnServer(server -> server.getPlayerList().getPlayers().getFirst());
        var connection = context.computeOnClient(client -> client.getConnection());
        var player = context.computeOnClient(client -> client.player);
        List<String> lightPacketEvidence = new ArrayList<>();
        for (int leg = 0; leg < 2; leg++) {
            var from = leg == 0 ? Level.OVERWORLD : Level.NETHER;
            var to = leg == 0 ? Level.NETHER : Level.OVERWORLD;
            String tag = "immptl_traversal_verified_" + leg;
            Set<Long> chunksLoadedBeforePortal = context.computeOnClient(client -> {
                var destinationWorld = ClientWorldLoader.getOptionalWorld(to);
                return destinationWorld == null ? Set.of()
                    : loadedChunkKeys(destinationWorld, legDestination(to), 32);
            });
            var fixture = world.getServer().computeOnServer(server -> {
                var p = server.getPlayerList().getPlayers().getFirst();
                expect(p == serverPlayer && p.level().dimension() == from, "server player ownership changed before crossing");
                Vec3 origin = p.position().add(0, p.getEyeHeight(), 2);
                Vec3 destination = legDestination(to);
                // The second leg deliberately exercises a non-identity rotation.
                DQuaternion rotation = from == Level.OVERWORLD ? null
                    : DQuaternion.rotationByDegrees(new Vec3(0, 1, 0), 90);
                Portal portal = new Portal(Portal.ENTITY_TYPE, p.level());
                portal.setPos(origin);
                portal.setOrientationAndSize(new Vec3(-1, 0, 0), new Vec3(0, 1, 0), 4, 4);
                portal.setDestinationDimension(to);
                portal.setDestination(destination);
                portal.setRotationTransformationD(rotation);
                // The controlled crossing ends at origin + (0, 0, 0.25). Compute the expected
                // destination feet position independently of Portal.transformPoint.
                Vec3 crossingEyeOffset = new Vec3(0, 0, 0.25);
                Vec3 mappedOffset = rotation == null ? crossingEyeOffset
                    : new Vec3(crossingEyeOffset.z, crossingEyeOffset.y, -crossingEyeOffset.x);
                Vec3 expectedFeet = destination.add(mappedOffset).subtract(0, p.getEyeHeight(), 0);
                var dest = server.getLevel(to);
                BlockPos floor = BlockPos.containing(destination.subtract(0, p.getEyeHeight() + 1, 0));
                // Stable footing prevents falling while awaiting the connected server.
                for (int x = -2; x <= 2; x++) for (int z = -2; z <= 4; z++)
                    dest.setBlockAndUpdate(floor.offset(x, 0, z), Blocks.STONE.defaultBlockState());
                portal.setCommandsOnTeleported(List.of("tag @s add " + tag));
                p.level().addFreshEntity(portal);
                return new Fixture(portal.getUUID(), origin, p.getUUID(), expectedFeet, rotation, floor);
            });
            context.waitFor(client -> java.util.stream.StreamSupport.stream(client.level.entitiesForRendering().spliterator(), false)
                .anyMatch(e -> e instanceof Portal && e.getUUID().equals(fixture.portal())), timeout);
            BoundaryChunk boundary = null;
            for (int tick = 0; tick < Math.min(timeout, 200); tick++) {
                boundary = world.getServer().computeOnServer(server -> {
                    ServerPlayer watchedPlayer = server.getPlayerList().getPlayer(fixture.player());
                    return findLoadedBoundary(watchedPlayer, to, fixture.floor(), chunksLoadedBeforePortal);
                });
                if (boundary != null) break;
                context.waitTick();
            }
            expect(boundary != null, "portal view did not load a fresh boundary chunk in " + to);
            BoundaryChunk boundaryWatch = boundary;
            expect(!chunksLoadedBeforePortal.contains(ChunkPos.pack(boundaryWatch.x(), boundaryWatch.z())),
                "selected portal boundary chunk was already loaded before the portal view");
            context.waitFor(client -> ClientWorldLoader.getWorld(to).getChunkSource()
                .getChunk(boundaryWatch.x(), boundaryWatch.z(), false) != null, timeout);
            boolean boundaryStillActive = world.getServer().computeOnServer(server ->
                ImmPtlChunkTracking.isPlayerWatchingChunk(
                    server.getPlayerList().getPlayer(fixture.player()), to,
                    boundaryWatch.x(), boundaryWatch.z(), record -> record.isLoadedToPlayer && record.isBoundary
                ));
            expect(boundaryStillActive, "selected watch ceased being a light-update boundary");
            context.runOnClient(client -> expect(client.level.dimension() != to,
                "watch fixture unexpectedly became the active client dimension"));

            if (to == Level.NETHER) {
                BlockPos lightMarker = new BlockPos(boundaryWatch.x() * 16 + 8, 200, boundaryWatch.z() * 16 + 8);
                world.getServer().computeOnServer(server -> {
                    server.getLevel(to).setBlockAndUpdate(lightMarker, Blocks.AIR.defaultBlockState());
                    return null;
                });
                boolean dark = false;
                for (int tick = 0; tick < Math.min(timeout, 200); tick++) {
                    dark = world.getServer().computeOnServer(server -> {
                        var destinationWorld = server.getLevel(to);
                        return destinationWorld.getBlockState(lightMarker).isAir()
                            && destinationWorld.getBrightness(LightLayer.BLOCK, lightMarker) == 0;
                    });
                    if (dark) break;
                    context.waitTick();
                }
                expect(dark, "could not establish a dark Nether boundary fixture");
                context.waitFor(client -> {
                    var destinationWorld = ClientWorldLoader.getWorld(to);
                    return destinationWorld.getBlockState(lightMarker).isAir()
                        && destinationWorld.getBrightness(LightLayer.BLOCK, lightMarker) == 0;
                }, timeout);

                try {
                    beginQuietLightPacketCapture(context, to, boundaryWatch, timeout);
                    world.getServer().computeOnServer(server -> {
                        ServerPlayer watchedPlayer = server.getPlayerList().getPlayer(fixture.player());
                        expect(ImmPtlChunkTracking.isPlayerWatchingChunk(
                            watchedPlayer, to, boundaryWatch.x(), boundaryWatch.z(), record -> record.isLoadedToPlayer && record.isBoundary
                        ), "block-light mutation target is not a boundary watch");
                        server.getLevel(to).setBlockAndUpdate(lightMarker, Blocks.SEA_LANTERN.defaultBlockState());
                        PortalWatchLightPacketObserver.markMutation();
                        return null;
                    });
                    boolean serverLit = false;
                    for (int tick = 0; tick < Math.min(timeout, 200); tick++) {
                        serverLit = world.getServer().computeOnServer(server -> {
                            var destinationWorld = server.getLevel(to);
                            return destinationWorld.getBlockState(lightMarker).is(Blocks.SEA_LANTERN)
                                && destinationWorld.getBrightness(LightLayer.BLOCK, lightMarker) == 15;
                        });
                        if (serverLit) break;
                        context.waitTick();
                    }
                    expect(serverLit, "server did not light the Nether boundary fixture");
                    context.waitFor(client -> PortalWatchLightPacketObserver.sawBlockLightAt(
                        to, boundaryWatch.x(), boundaryWatch.z(), lightMarker, 15
                    ), timeout);
                    context.runOnClient(client -> expect(PortalWatchLightPacketObserver.sawBlockLightAt(
                        to, boundaryWatch.x(), boundaryWatch.z(), lightMarker, 15
                    ), "matching boundary packet did not carry block light 15 at the sea lantern: "
                        + PortalWatchLightPacketObserver.diagnostics(to, boundaryWatch.x(), boundaryWatch.z(), lightMarker)));
                    context.waitFor(client -> {
                        var destinationWorld = ClientWorldLoader.getWorld(to);
                        return destinationWorld.getBlockState(lightMarker).is(Blocks.SEA_LANTERN)
                            && destinationWorld.getBrightness(LightLayer.BLOCK, lightMarker) == 15;
                    }, timeout);
                    context.runOnClient(client -> {
                        var destinationWorld = ClientWorldLoader.getWorld(to);
                        expect(destinationWorld.getBlockState(lightMarker).is(Blocks.SEA_LANTERN),
                            "portal-watch light packet fixture block was not delivered");
                        expect(destinationWorld.getBrightness(LightLayer.BLOCK, lightMarker) == 15,
                            "portal-watch block light did not converge to the server value");
                        expect(PortalWatchLightPacketObserver.sawBlockLightAt(
                            to, boundaryWatch.x(), boundaryWatch.z(), lightMarker, 15
                        ), "no post-mutation packet with block light 15 at the marker was observed");
                    });
                    var packet = PortalWatchLightPacketObserver.snapshot().stream()
                        .filter(observation -> observation.dimension().equals(to)
                            && observation.chunkX() == boundaryWatch.x() && observation.chunkZ() == boundaryWatch.z()
                            && observation.afterMutation() && observation.blockValueAt(lightMarker) == 15)
                        .findFirst().orElseThrow();
                    lightPacketEvidence.add("block-light packet " + to + " boundaryChunk="
                        + boundaryWatch.x() + "," + boundaryWatch.z() + " fresh=true afterMutation="
                        + packet.afterMutation() + " sectionY=" + (lightMarker.getY() >> 4)
                        + " payloadValue=" + packet.blockValueAt(lightMarker) + " sections=" + packet.blockSections());
                }
                finally {
                    PortalWatchLightPacketObserver.end();
                }
            }
            else {
                BlockPos skyRoof = new BlockPos(boundaryWatch.x() * 16 + 8, 220, boundaryWatch.z() * 16 + 8);
                BlockPos skyProbe = skyRoof.below();
                world.getServer().computeOnServer(server -> {
                    server.getLevel(to).setBlockAndUpdate(skyRoof, Blocks.AIR.defaultBlockState());
                    return null;
                });
                int skyBefore = -1;
                for (int tick = 0; tick < Math.min(timeout, 200); tick++) {
                    skyBefore = world.getServer().computeOnServer(server -> {
                        var destinationWorld = server.getLevel(to);
                        return destinationWorld.getBlockState(skyRoof).isAir()
                            ? destinationWorld.getBrightness(LightLayer.SKY, skyProbe) : -1;
                    });
                    if (skyBefore == 15) break;
                    context.waitTick();
                }
                expect(skyBefore == 15, "could not establish open Overworld skylight before roof placement");
                context.waitFor(client -> {
                    var destinationWorld = ClientWorldLoader.getWorld(to);
                    return destinationWorld.getBlockState(skyRoof).isAir()
                        && destinationWorld.getBrightness(LightLayer.SKY, skyProbe) == 15;
                }, timeout);

                try {
                    beginQuietLightPacketCapture(context, to, boundaryWatch, timeout);
                    world.getServer().computeOnServer(server -> {
                        ServerPlayer watchedPlayer = server.getPlayerList().getPlayer(fixture.player());
                        expect(ImmPtlChunkTracking.isPlayerWatchingChunk(
                            watchedPlayer, to, boundaryWatch.x(), boundaryWatch.z(), record -> record.isLoadedToPlayer && record.isBoundary
                        ), "skylight mutation target is not a boundary watch");
                        server.getLevel(to).setBlockAndUpdate(skyRoof, Blocks.STONE.defaultBlockState());
                        PortalWatchLightPacketObserver.markMutation();
                        return null;
                    });
                    int skyAfter = -1;
                    for (int tick = 0; tick < Math.min(timeout, 200); tick++) {
                        skyAfter = world.getServer().computeOnServer(server -> {
                            var destinationWorld = server.getLevel(to);
                            return destinationWorld.getBrightness(LightLayer.SKY, skyProbe);
                        });
                        if (skyAfter < skyBefore) break;
                        context.waitTick();
                    }
                    expect(skyAfter == 14,
                        "server skylight under the opaque boundary fixture expected 14 from 15, got " + skyAfter);
                    final int expectedSky = skyAfter;
                    context.waitFor(client -> PortalWatchLightPacketObserver.sawSkyLightAt(
                        to, boundaryWatch.x(), boundaryWatch.z(), skyProbe, expectedSky
                    ), timeout);
                    context.runOnClient(client -> expect(PortalWatchLightPacketObserver.sawSkyLightAt(
                        to, boundaryWatch.x(), boundaryWatch.z(), skyProbe, expectedSky
                    ), "matching boundary packet did not carry the changed skylight value at the probe: "
                        + PortalWatchLightPacketObserver.diagnostics(to, boundaryWatch.x(), boundaryWatch.z(), skyProbe)));
                    context.waitFor(client -> {
                        var destinationWorld = ClientWorldLoader.getWorld(to);
                        return destinationWorld.getBlockState(skyRoof).is(Blocks.STONE)
                            && destinationWorld.getBrightness(LightLayer.SKY, skyProbe) == expectedSky;
                    }, timeout);
                    context.runOnClient(client -> {
                        var destinationWorld = ClientWorldLoader.getWorld(to);
                        expect(destinationWorld.getBlockState(skyRoof).is(Blocks.STONE),
                            "portal-watch skylight fixture roof block was not delivered");
                        expect(destinationWorld.getBrightness(LightLayer.SKY, skyProbe) == expectedSky,
                            "portal-watch skylight did not converge to the server value");
                        expect(PortalWatchLightPacketObserver.sawSkyLightAt(
                            to, boundaryWatch.x(), boundaryWatch.z(), skyProbe, expectedSky
                        ), "no post-mutation packet with the changed skylight value at the probe was observed");
                    });
                    var packet = PortalWatchLightPacketObserver.snapshot().stream()
                        .filter(observation -> observation.dimension().equals(to)
                            && observation.chunkX() == boundaryWatch.x() && observation.chunkZ() == boundaryWatch.z()
                            && observation.afterMutation() && observation.skyValueAt(skyProbe) == expectedSky)
                        .findFirst().orElseThrow();
                    lightPacketEvidence.add("skylight packet " + to + " boundaryChunk="
                        + boundaryWatch.x() + "," + boundaryWatch.z() + " fresh=true afterMutation="
                        + packet.afterMutation() + " sectionY=" + (skyProbe.getY() >> 4)
                        + " payloadValue=" + packet.skyValueAt(skyProbe)
                        + " serverValue=" + skyBefore + "->" + expectedSky
                        + " sections=" + packet.skySections());
                }
                finally {
                    PortalWatchLightPacketObserver.end();
                }
            }
            context.waitTicks(5);
            context.runOnClient(client -> {
                Vec3 feet = fixture.origin().subtract(0, client.player.getEyeHeight(), 0);
                float partialTick = qouteall.imm_ptl.core.render.context_management.RenderStates.getPartialTick();
                float expectedPitch = client.player.getViewXRot(partialTick);
                float expectedYaw = client.player.getViewYRot(partialTick);
                if (fixture.rotation() != null) {
                    DQuaternion expectedCameraRotation = DQuaternion.getCameraRotation(expectedPitch, expectedYaw)
                        .hamiltonProduct(fixture.rotation().getConjugated());
                    var expectedAngles = DQuaternion.getPitchYawFromRotation(expectedCameraRotation);
                    expectedPitch = expectedAngles.getLeft().floatValue();
                    expectedYaw = expectedAngles.getRight().floatValue();
                }
                // Two real eye-position samples, on opposite sides of the opening.
                // Movement is controlled to exclude keyboard timing and frame-rate variance.
                McHelper.setPosAndLastTickPos(client.player, feet.add(0, 0, -0.25), feet.add(0, 0, -0.25));
                ClientTeleportationManager.manageTeleportation(false);
                McHelper.setPosAndLastTickPos(client.player, feet.add(0, 0, 0.25), feet.add(0, 0, 0.25));
                ClientTeleportationManager.manageTeleportation(false);
                expect(client.level.dimension() == to, "portal crossing did not change the client dimension");
                expect(client.getConnection() == connection && client.player == player
                    && connection.getLevel() == client.level && player.level() == client.level,
                    "portal crossing lost connection/player ownership");
                expect(client.player.position().distanceToSqr(fixture.expectedFeet()) < 0.25,
                    "client arrived at the wrong portal-mapped position: expected "
                        + fixture.expectedFeet() + " got " + client.player.position());
                expect(angleDifference(client.player.getYRot(), expectedYaw) < 0.5,
                    "portal crossing produced the wrong yaw: expected " + expectedYaw + " got " + client.player.getYRot());
                expect(Math.abs(client.player.getXRot() - expectedPitch) < 0.5,
                    "portal crossing produced the wrong pitch: expected " + expectedPitch + " got " + client.player.getXRot());
            });
            boolean arrived = false;
            for (int tick = 0; tick < Math.min(timeout, 200); tick++) {
                arrived = world.getServer().computeOnServer(server -> {
                    var p = server.getPlayerList().getPlayer(fixture.player());
                    return p == serverPlayer && p.level().dimension() == to
                        && p.entityTags().contains(tag)
                        && server.getLevel(from).getEntity(p.getUUID()) == null
                        && server.getLevel(to).getEntity(p.getUUID()) == p;
                });
                if (arrived) break;
                context.waitTick();
            }
            expect(arrived, "server did not accept the portal TeleportPacket and execute the portal callback");
            Vec3 serverPosition = world.getServer().computeOnServer(server ->
                server.getPlayerList().getPlayer(fixture.player()).position());
            expect(serverPosition.distanceToSqr(fixture.expectedFeet()) < 0.25,
                "server arrived at the wrong portal-mapped position: expected "
                    + fixture.expectedFeet() + " got " + serverPosition);
            context.waitTicks(5);
            context.runOnClient(client -> {
                ClientDimensionSwitchSmokeCheck.assertActiveOwners(client, ClientDimensionSwitchSmokeCheck.owners(client));
                expect(client.getConnection() == connection && connection.isAcceptingMessages()
                    && client.player == player && client.level.dimension() == to
                    && connection.getLevel() == client.level && player.level() == client.level,
                    "portal traversal ownership did not survive subsequent connected ticks");
                expect(client.level.getEntity(player.getId()) == player
                    && ClientWorldLoader.getWorld(from).getEntity(player.getId()) == null,
                    "client player entity membership disagrees after traversal");
            });
        }
        try {
            Files.writeString(Path.of(System.getProperty("immptl.clientSmoke.output"), "portal-traversal-report.txt"),
                "PASS: 2 sampled crossings, real TeleportPacket, server portal callback, mapped position/yaw/pitch, entity membership/ownership, real portal-watch block- and sky-light update packets\n"
                    + "assertions=" + assertions + " (plus shared active-owner assertions)\n"
                    + "lightPackets=" + String.join(";", lightPacketEvidence) + "\n"
                    + "scope=integrated connection; translation-only first leg, +90-degree Y-rotation second leg; controlled movement samples; the separate delayed-packet smoke uses explicit sends; block-entity/entity-data traversal and remote multiplayer remain unverified\n");
        } catch (java.io.IOException e) { throw new AssertionError(e); }
        System.out.println("ImmPtl portal traversal smoke passed: 2 crossings, " + assertions + " assertions plus shared active-owner checks");
    }
    private static Vec3 legDestination(ResourceKey<Level> dimension) {
        // Both targets are far from the initial spawn so their portal-view boundary
        // chunks must be selected against an explicit pre-view client-cache snapshot.
        return new Vec3(512.5, 220, 512.5);
    }
    private static Set<Long> loadedChunkKeys(net.minecraft.client.multiplayer.ClientLevel level, Vec3 center, int radius) {
        if (level == null) throw new AssertionError("destination client world does not exist before portal view");
        int centerX = ((int) Math.floor(center.x)) >> 4;
        int centerZ = ((int) Math.floor(center.z)) >> 4;
        Set<Long> result = new HashSet<>();
        for (int x = centerX - radius; x <= centerX + radius; x++) {
            for (int z = centerZ - radius; z <= centerZ + radius; z++) {
                if (level.getChunkSource().getChunk(x, z, false) != null) result.add(ChunkPos.pack(x, z));
            }
        }
        return Set.copyOf(result);
    }
    private static BoundaryChunk findLoadedBoundary(ServerPlayer player, ResourceKey<Level> dimension,
                                                     BlockPos center, Set<Long> previouslyLoaded) {
        if (player == null) return null;
        int centerX = center.getX() >> 4;
        int centerZ = center.getZ() >> 4;
        for (int radius = 0; radius <= 32; radius++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue;
                    int x = centerX + dx;
                    int z = centerZ + dz;
                    if (previouslyLoaded.contains(ChunkPos.pack(x, z))) continue;
                    if (ImmPtlChunkTracking.isPlayerWatchingChunk(
                        player, dimension, x, z, record -> record.isLoadedToPlayer && record.isBoundary
                    )) return new BoundaryChunk(x, z);
                }
            }
        }
        return null;
    }
    private static void beginQuietLightPacketCapture(ClientGameTestContext context, ResourceKey<Level> dimension,
                                                     BoundaryChunk boundary, int timeout) {
        int windows = Math.max(1, Math.min(timeout / 2, 20));
        for (int window = 0; window < windows; window++) {
            PortalWatchLightPacketObserver.begin(dimension, boundary.x(), boundary.z());
            context.waitTicks(2);
            if (PortalWatchLightPacketObserver.snapshot().isEmpty()) return;
        }
        throw new AssertionError("boundary chunk did not become light-packet quiet before the fixture mutation");
    }
    private static float angleDifference(float actual, float expected) {
        float difference = (actual - expected) % 360;
        if (difference > 180) difference -= 360;
        if (difference < -180) difference += 360;
        return Math.abs(difference);
    }
    private static void expect(boolean condition, String message) {
        assertions++;
        if (!condition) throw new AssertionError(message);
    }
    private record Fixture(java.util.UUID portal, Vec3 origin, java.util.UUID player,
                           Vec3 expectedFeet, DQuaternion rotation, BlockPos floor) {}
    private record BoundaryChunk(int x, int z) {}
}
