package org.immersiveportals.verification;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.vehicle.boat.Boat;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.chunk_loading.ImmPtlChunkTracking;
import qouteall.imm_ptl.core.portal.Portal;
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

    static final class CleanupFailureCollector {
        private final List<Throwable> failures = new ArrayList<>();

        void attempt(Runnable cleanup) {
            try {
                cleanup.run();
            }
            catch (RuntimeException | Error failure) {
                failures.add(failure);
            }
        }

        void record(Throwable failure) {
            failures.add(failure);
        }

        void append(CleanupFailureCollector other) {
            failures.addAll(other.failures);
        }

        void suppressInto(Throwable primary) {
            for (Throwable failure : failures) {
                if (failure != primary) primary.addSuppressed(failure);
            }
        }

        void throwIfAny() {
            if (failures.isEmpty()) return;
            Throwable first = failures.getFirst();
            for (int index = 1; index < failures.size(); index++) {
                Throwable next = failures.get(index);
                if (next != first) first.addSuppressed(next);
            }
            if (first instanceof RuntimeException runtimeFailure) throw runtimeFailure;
            if (first instanceof Error errorFailure) throw errorFailure;
            throw new AssertionError("cleanup failed", first);
        }
    }

    private static void verifyCleanupFailureCollector() {
        CleanupFailureCollector serverFailures = new CleanupFailureCollector();
        CleanupFailureCollector clientFailures = new CleanupFailureCollector();
        boolean[] laterStageRan = {false};
        serverFailures.attempt(() -> { throw new AssertionError("cleanup collector probe"); });
        clientFailures.attempt(() -> laterStageRan[0] = true);
        serverFailures.append(clientFailures);
        Throwable primary = new AssertionError("primary probe");
        serverFailures.suppressInto(primary);
        expect(laterStageRan[0], "cleanup failure collector skipped a later rollback stage");
        expect(primary.getSuppressed().length == 1
            && "cleanup collector probe".equals(primary.getSuppressed()[0].getMessage()),
            "cleanup failure collector did not preserve the primary and suppressed failures");

        CleanupFailureCollector thrownFailures = new CleanupFailureCollector();
        boolean[] stageAfterThrowRan = {false};
        thrownFailures.attempt(() -> { throw new AssertionError("first cleanup failure"); });
        thrownFailures.attempt(() -> { throw new IllegalStateException("second cleanup failure"); });
        thrownFailures.attempt(() -> stageAfterThrowRan[0] = true);
        Throwable aggregated = null;
        try {
            thrownFailures.throwIfAny();
        }
        catch (RuntimeException | Error failure) {
            aggregated = failure;
        }
        expect(stageAfterThrowRan[0] && aggregated instanceof AssertionError
            && "first cleanup failure".equals(aggregated.getMessage())
            && aggregated.getSuppressed().length == 1
            && "second cleanup failure".equals(aggregated.getSuppressed()[0].getMessage()),
            "cleanup failure collector did not attempt every stage and aggregate failures in order");
    }

    public static void runIfEnabled(ClientGameTestContext context, TestSingleplayerContext world, int timeout) {
        if (!Boolean.getBoolean("immptl.clientSmoke.traversal")) return;
        assertions = 0;
        verifyCleanupFailureCollector();
        var serverPlayer = world.getServer().computeOnServer(server -> server.getPlayerList().getPlayers().getFirst());
        var connection = context.computeOnClient(client -> client.getConnection());
        var player = context.computeOnClient(client -> client.player);
        List<String> lightPacketEvidence = new ArrayList<>();
        List<String> movementEvidence = new ArrayList<>();
        for (int leg = 0; leg < 2; leg++) {
            var from = leg == 0 ? Level.OVERWORLD : Level.NETHER;
            var to = leg == 0 ? Level.NETHER : Level.OVERWORLD;
            boolean vehicleLeg = leg == 0;
            String tag = "immptl_traversal_verified_" + leg;
            Set<Long> chunksLoadedBeforePortal = context.computeOnClient(client -> {
                var destinationWorld = ClientWorldLoader.getOptionalWorld(to);
                return destinationWorld == null ? Set.of()
                    : loadedChunkKeys(destinationWorld, legDestination(to), 32);
            });
            var fixture = world.getServer().computeOnServer(server -> {
                var p = server.getPlayerList().getPlayers().getFirst();
                expect(p == serverPlayer && p.level().dimension() == from, "server player ownership changed before crossing");
                VehicleSnapshot vehicle = vehicleLeg ? spawnBoatForTraversal(p) : null;
                List<BlockRestore> floorBlocks = new ArrayList<>();
                Portal portal = null;
                try {
                    Vec3 origin = p.position().add(0, p.getEyeHeight(), vehicleLeg ? 4 : 2);
                    Vec3 destination = legDestination(to);
                    // The second leg deliberately exercises a non-identity rotation.
                    DQuaternion rotation = from == Level.OVERWORLD ? null
                        : DQuaternion.rotationByDegrees(new Vec3(0, 1, 0), 90);
                    portal = new Portal(Portal.ENTITY_TYPE, p.level());
                    portal.setPos(origin);
                    portal.setOrientationAndSize(new Vec3(-1, 0, 0), new Vec3(0, 1, 0), 4, 4);
                    portal.setDestinationDimension(to);
                    portal.setDestination(destination);
                    portal.setRotationTransformationD(rotation);
                    ServerLevel dest = server.getLevel(to);
                    BlockPos floor = BlockPos.containing(destination.subtract(0, p.getEyeHeight() + 1, 0));
                    // Stable footing gives the transferred boat room to settle before the
                    // test verifies the server-side passenger and entity membership.
                    int halfWidth = vehicleLeg ? 5 : 2;
                    int minZ = vehicleLeg ? -8 : -2;
                    int maxZ = vehicleLeg ? 10 : 4;
                    for (int x = -halfWidth; x <= halfWidth; x++) {
                        for (int z = minZ; z <= maxZ; z++) {
                            BlockPos floorBlock = floor.offset(x, 0, z);
                            floorBlocks.add(new BlockRestore(floorBlock, dest.getBlockState(floorBlock)));
                            dest.setBlockAndUpdate(floorBlock, Blocks.STONE.defaultBlockState());
                        }
                    }
                    portal.setCommandsOnTeleported(List.of("tag @s add " + tag));
                    expect(p.level().addFreshEntity(portal), "server rejected the traversal fixture portal");
                    return new Fixture(portal.getUUID(), origin, p.getUUID(), rotation,
                        floor, vehicle, List.copyOf(floorBlocks));
                }
                catch (RuntimeException | Error failure) {
                    CleanupFailureCollector cleanupFailures = new CleanupFailureCollector();
                    Portal failedPortal = portal;
                    if (failedPortal != null) cleanupFailures.attempt(failedPortal::discard);
                    if (vehicle != null) {
                        cleanupVehicleOnServer(server, p, from, to, vehicle, cleanupFailures);
                    }
                    cleanupFailures.attempt(() -> {
                        ServerLevel destinationWorld = server.getLevel(to);
                        restoreBlockStates(destinationWorld, floorBlocks);
                        if (!blockStatesRestored(destinationWorld, floorBlocks)) {
                            throw new AssertionError("portal setup rollback did not restore destination floor blocks");
                        }
                    });
                    if (failedPortal != null) {
                        cleanupFailures.attempt(() -> {
                            if (server.getLevel(from).getEntity(failedPortal.getUUID()) != null) {
                                throw new AssertionError("portal setup rollback left the portal in its source world");
                            }
                        });
                        cleanupFailures.attempt(() -> {
                            if (server.getLevel(to).getEntity(failedPortal.getUUID()) != null) {
                                throw new AssertionError("portal setup rollback left the portal in its destination world");
                            }
                        });
                    }
                    cleanupFailures.suppressInto(failure);
                    throw failure;
                }
            });
            Throwable legFailure = null;
            PortalWatchDataSmokeCheck.Session watchData = null;
            try {
                context.waitFor(client -> java.util.stream.StreamSupport.stream(client.level.entitiesForRendering().spliterator(), false)
                    .anyMatch(e -> e instanceof Portal && e.getUUID().equals(fixture.portal())), timeout);
            if (fixture.vehicle() != null) {
                context.waitFor(client -> client.player.isPassenger() && client.player.getVehicle() instanceof Boat
                    && client.player.getVehicle().getUUID().equals(fixture.vehicle().uuid()), timeout);
            }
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
            if (vehicleLeg) {
                watchData = PortalWatchDataSmokeCheck.prepareIfEnabled(context, world, from, to, fixture.floor(), timeout);
            }
            context.waitTicks(5);
            context.getInput().lookAt(0, 0);
            context.waitTick();
            ExpectedAngles expectedAngles = expectedArrivalAngles(context, fixture.rotation());
            String movementType = fixture.vehicle() == null ? "on-foot" : "boat-with-passenger";
            movementEvidence.add(movementType + ":" + crossWithTickInput(
                context, to, timeout, fixture.origin(), fixture.portal()));
            Vec3 expectedFeet = expectedArrivalFeet(fixture, to);
            assertClientArrival(context, connection, player, to, expectedFeet, expectedAngles);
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
            expect(serverPosition.distanceToSqr(expectedFeet) < 0.25,
                "server arrived at the wrong portal-mapped position: expected "
                    + expectedFeet + " got " + serverPosition);
            movementEvidence.add("departureFeet=" + PortalTraversalTickObserver.departureFeet
                + " mappedFeet=" + expectedFeet + " immediateArrivalFeet=" + PortalTraversalTickObserver.arrivalFeet
                + " serverArrivalFeet=" + serverPosition);
            if (fixture.vehicle() != null) {
                movementEvidence.add(verifyVehicleTransfer(context, world, fixture, from, to, timeout));
            }
            if (watchData != null) watchData.assertAfterCrossing();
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
            catch (RuntimeException | Error failure) {
                legFailure = failure;
                throw failure;
            }
            finally {
                cleanupTraversalFixture(context, world, fixture, from, to, timeout, legFailure, watchData);
            }
            if (watchData != null) watchData.writeReport();
        }
        try {
            Files.writeString(Path.of(System.getProperty("immptl.clientSmoke.output"), "portal-traversal-report.txt"),
                "PASS: 2 ordinary input-driven crossings (first in boat with passenger, rotated return on foot), real TeleportPacket, server portal callback, mapped position/yaw/pitch, vehicle identity/passenger transfer, entity membership/ownership, real portal-watch block- and sky-light update packets\n"
                    + "assertions=" + assertions + " (plus shared active-owner assertions)\n"
                    + "lightPackets=" + String.join(";", lightPacketEvidence) + "\n"
                    + "movement=" + String.join(";", movementEvidence) + "\n"
                    + "scope=integrated server/client connection; movement is driven by held forward TestInput across actual ticks, with no direct client-player relocation or teleport-manager call to cause either crossing; tick/render observer counts only calls whose Teleportation.portal UUID matches the active fixture portal, but render-mode evidence is not evidence that the teleport hook itself ran during a tick; the first fixture positions a disposable boat before movement; the separate delayed-packet smoke uses explicit sends; watch-data coverage requires its separate flag/report; remote multiplayer remains unverified\n");
        } catch (java.io.IOException e) { throw new AssertionError(e); }
        System.out.println("ImmPtl portal traversal smoke passed: 2 crossings, " + assertions + " assertions plus shared active-owner checks");
    }
    private static String verifyVehicleTransfer(ClientGameTestContext context, TestSingleplayerContext world,
                                               Fixture fixture, ResourceKey<Level> from,
                                               ResourceKey<Level> to, int timeout) {
        VehicleSnapshot vehicle = fixture.vehicle();
        boolean arrived = false;
        for (int tick = 0; tick < Math.min(timeout, 200); tick++) {
            arrived = world.getServer().computeOnServer(server -> {
                ServerPlayer player = server.getPlayerList().getPlayer(fixture.player());
                Entity sourceVehicle = server.getLevel(from).getEntity(vehicle.uuid());
                Entity destinationVehicle = server.getLevel(to).getEntity(vehicle.uuid());
                return player != null && player.level().dimension() == to
                    && destinationVehicle instanceof Boat
                    && destinationVehicle.getId() == vehicle.entityId()
                    && sourceVehicle == null && player.getVehicle() == destinationVehicle
                    && destinationVehicle.getPassengers().contains(player);
            });
            if (arrived) break;
            context.waitTick();
        }
        expect(arrived,
            "server did not transfer the boat entity and player passenger across the portal with stable identity");
        context.waitFor(client -> client.player.isPassenger() && client.player.getVehicle() instanceof Boat
            && client.player.getVehicle().getUUID().equals(vehicle.uuid())
            && client.player.getVehicle().getId() == vehicle.entityId(), timeout);
        context.runOnClient(client -> {
            var clientVehicle = client.player.getVehicle();
            expect(clientVehicle instanceof Boat, "client player lost the boat passenger after portal crossing");
            expect(clientVehicle.getUUID().equals(vehicle.uuid()) && clientVehicle.getId() == vehicle.entityId(),
                "client did not retain vehicle identity across the portal crossing");
            expect(clientVehicle.getPassengers().contains(client.player)
                && client.level.getEntity(vehicle.entityId()) == clientVehicle
                && ClientWorldLoader.getWorld(from).getEntity(vehicle.entityId()) == null,
                "client vehicle membership/passenger state disagrees after portal crossing");
        });
        return "vehicleUUID=" + vehicle.uuid() + " entityId=" + vehicle.entityId()
            + " serverAndClientPassengerTransfer=true";
    }

    private static void cleanupTraversalFixture(ClientGameTestContext context, TestSingleplayerContext world,
                                               Fixture fixture, ResourceKey<Level> from,
                                               ResourceKey<Level> to, int timeout, Throwable primaryFailure,
                                               PortalWatchDataSmokeCheck.Session watchData) {
        CleanupFailureCollector cleanupFailures = new CleanupFailureCollector();
        if (watchData != null) cleanupFailures.attempt(watchData::close);
        try {
            CleanupFailureCollector serverFailures = world.getServer().computeOnServer(server -> {
                CleanupFailureCollector failures = new CleanupFailureCollector();
                ServerPlayer[] player = {null};
                failures.attempt(() -> player[0] = server.getPlayerList().getPlayer(fixture.player()));
                failures.attempt(() -> {
                    Entity portal = server.getLevel(from).getEntity(fixture.portal());
                    if (portal != null) portal.discard();
                });
                failures.attempt(() -> {
                    Entity destinationPortal = server.getLevel(to).getEntity(fixture.portal());
                    if (destinationPortal != null) destinationPortal.discard();
                });
                if (fixture.vehicle() != null) {
                    cleanupVehicleOnServer(server, player[0], from, to, fixture.vehicle(), failures);
                }
                // Keep successful destination footing for the next leg. Setup rollback,
                // unlike final fixture cleanup, restores the original destination floor.
                failures.attempt(() -> {
                    if (server.getLevel(from).getEntity(fixture.portal()) != null) {
                        throw new AssertionError("portal cleanup left the source portal entity");
                    }
                });
                failures.attempt(() -> {
                    if (server.getLevel(to).getEntity(fixture.portal()) != null) {
                        throw new AssertionError("portal cleanup left the destination portal entity");
                    }
                });
                // Reproducible negative control for the actual finalizer, after real
                // server cleanup. It must still reach all five client checks below.
                if (fixture.vehicle() != null
                    && Boolean.getBoolean("immptl.clientSmoke.cleanupFailureControl")) {
                    failures.record(new AssertionError("negative control: injected server cleanup failure"));
                }
                return failures;
            });
            cleanupFailures.append(serverFailures);
        }
        catch (RuntimeException | Error serverCleanupFailure) {
            cleanupFailures.record(serverCleanupFailure);
        }

        int[] completedClientChecks = {0};
        int expectedClientChecks = fixture.vehicle() == null ? 2 : 5;
        if (fixture.vehicle() != null) {
            cleanupFailures.attempt(() -> {
                context.waitFor(client -> client.player == null || !client.player.isPassenger(), timeout);
                completedClientChecks[0]++;
            });
            cleanupFailures.attempt(() -> {
                context.waitFor(client -> {
                    var sourceWorld = ClientWorldLoader.getOptionalWorld(from);
                    return sourceWorld == null
                        || sourceWorld.getEntity(fixture.vehicle().entityId()) == null;
                }, timeout);
                completedClientChecks[0]++;
            });
            cleanupFailures.attempt(() -> {
                context.waitFor(client -> {
                    var destinationWorld = ClientWorldLoader.getOptionalWorld(to);
                    return destinationWorld == null
                        || destinationWorld.getEntity(fixture.vehicle().entityId()) == null;
                }, timeout);
                completedClientChecks[0]++;
            });
        }
        cleanupFailures.attempt(() -> {
            context.waitFor(client -> {
                var sourceWorld = ClientWorldLoader.getOptionalWorld(from);
                return sourceWorld == null || sourceWorld.getEntity(fixture.portal()) == null;
            }, timeout);
            completedClientChecks[0]++;
        });
        cleanupFailures.attempt(() -> {
            context.waitFor(client -> {
                var destinationWorld = ClientWorldLoader.getOptionalWorld(to);
                return destinationWorld == null || destinationWorld.getEntity(fixture.portal()) == null;
            }, timeout);
            completedClientChecks[0]++;
        });
        cleanupFailures.attempt(() -> expect(completedClientChecks[0] == expectedClientChecks,
            "client-side fixture cleanup completed " + completedClientChecks[0]
                + " of " + expectedClientChecks + " independent absence/passenger checks"));
        if (fixture.vehicle() != null
            && Boolean.getBoolean("immptl.clientSmoke.cleanupFailureControl")) {
            System.out.println("negative control client cleanup completed "
                + completedClientChecks[0] + "/" + expectedClientChecks);
        }

        if (primaryFailure != null) cleanupFailures.suppressInto(primaryFailure);
        else cleanupFailures.throwIfAny();
    }

    private static void cleanupVehicleOnServer(net.minecraft.server.MinecraftServer server,
                                               ServerPlayer player, ResourceKey<Level> from,
                                               ResourceKey<Level> to, VehicleSnapshot vehicle,
                                               CleanupFailureCollector failures) {
        failures.attempt(() -> {
            Entity ridden = player == null ? null : player.getVehicle();
            if (isFixtureVehicle(ridden, vehicle)) {
                failures.attempt(player::stopRiding);
                failures.attempt(ridden::discard);
            }
        });
        for (ResourceKey<Level> dimension : List.of(from, to)) {
            failures.attempt(() -> {
                ServerLevel level = server.getLevel(dimension);
                Entity remaining = level.getEntity(vehicle.uuid());
                if (remaining == null) {
                    Entity candidate = level.getEntity(vehicle.entityId());
                    if (isFixtureVehicle(candidate, vehicle)) remaining = candidate;
                }
                if (isFixtureVehicle(remaining, vehicle)) {
                    Entity fixtureEntity = remaining;
                    if (player != null && player.getVehicle() == fixtureEntity) {
                        failures.attempt(player::stopRiding);
                    }
                    failures.attempt(fixtureEntity::discard);
                }
            });
        }
        failures.attempt(() -> {
            ServerLevel source = server.getLevel(from);
            restoreBlockStates(source, vehicle.waterBlocks());
            if (!blockStatesRestored(source, vehicle.waterBlocks())) {
                throw new AssertionError("vehicle cleanup did not restore source water blocks");
            }
        });
        failures.attempt(() -> {
            if (player != null && isFixtureVehicle(player.getVehicle(), vehicle)) {
                throw new AssertionError("vehicle cleanup left the player riding the fixture boat");
            }
        });
        for (ResourceKey<Level> dimension : List.of(from, to)) {
            failures.attempt(() -> {
                ServerLevel level = server.getLevel(dimension);
                Entity byUuid = level.getEntity(vehicle.uuid());
                Entity byId = level.getEntity(vehicle.entityId());
                if (byUuid != null || isFixtureVehicle(byId, vehicle)) {
                    throw new AssertionError("vehicle cleanup left the fixture entity in " + dimension);
                }
            });
        }
    }

    private static boolean isFixtureVehicle(Entity candidate, VehicleSnapshot vehicle) {
        return candidate != null
            && (candidate.getUUID().equals(vehicle.uuid())
                || (candidate instanceof Boat && candidate.getId() == vehicle.entityId()));
    }

    private static void restoreBlockStates(ServerLevel level, List<BlockRestore> blocks) {
        for (int index = blocks.size() - 1; index >= 0; index--) {
            BlockRestore restore = blocks.get(index);
            level.setBlockAndUpdate(restore.position(), restore.state());
        }
    }

    private static boolean blockStatesRestored(ServerLevel level, List<BlockRestore> blocks) {
        return blocks.stream().allMatch(restore ->
            level.getBlockState(restore.position()).equals(restore.state()));
    }

    private static VehicleSnapshot spawnBoatForTraversal(ServerPlayer player) {
        ServerLevel source = (ServerLevel) player.level();
        int baseX = BlockPos.containing(player.position()).getX();
        int baseZ = BlockPos.containing(player.position()).getZ();
        int waterY = BlockPos.containing(player.position()).getY() - 1;
        List<BlockRestore> originalBlocks = new ArrayList<>();
        Boat boat = null;
        try {
            for (int x = baseX - 2; x <= baseX + 2; x++) {
                for (int z = baseZ - 3; z <= baseZ + 12; z++) {
                    BlockPos water = new BlockPos(x, waterY, z);
                    for (BlockPos changed : List.of(water, water.above(), water.above(2))) {
                        originalBlocks.add(new BlockRestore(changed, source.getBlockState(changed)));
                    }
                    source.setBlockAndUpdate(water, Blocks.WATER.defaultBlockState());
                    source.setBlockAndUpdate(water.above(), Blocks.AIR.defaultBlockState());
                    source.setBlockAndUpdate(water.above(2), Blocks.AIR.defaultBlockState());
                }
            }
            Identifier boatKey = Identifier.fromNamespaceAndPath("minecraft", "oak_boat");
            var boatType = BuiltInRegistries.ENTITY_TYPE.getOptional(boatKey).orElse(null);
            if (boatType == null) {
                String candidates = BuiltInRegistries.ENTITY_TYPE.keySet().stream()
                    .filter(id -> id.getPath().contains("boat"))
                    .map(Object::toString).collect(java.util.stream.Collectors.joining(","));
                throw new AssertionError("minecraft:oak_boat entity type is not registered; boat candidates=" + candidates);
            }
            Entity created = boatType.create(source, EntitySpawnReason.COMMAND);
            if (!(created instanceof Boat createdBoat)) {
                throw new AssertionError("minecraft:oak_boat factory created "
                    + (created == null ? "null" : created.getClass().getName()));
            }
            boat = createdBoat;
            boat.setPos(player.getX(), waterY + 1.0, player.getZ());
            boat.setYRot(0);
            expect(source.addFreshEntity(boat), "server rejected the test boat entity");
            if (!player.startRiding(boat, true, false)) {
                throw new AssertionError("server player could not mount the test boat");
            }
            expect(player.getVehicle() == boat && boat.getPassengers().contains(player),
                "server did not establish the test boat passenger relationship");
            return new VehicleSnapshot(boat.getUUID(), boat.getId(), List.copyOf(originalBlocks));
        }
        catch (RuntimeException | Error failure) {
            CleanupFailureCollector cleanupFailures = new CleanupFailureCollector();
            Boat failedBoat = boat;
            if (failedBoat != null) {
                VehicleSnapshot failedVehicle = new VehicleSnapshot(failedBoat.getUUID(), failedBoat.getId(), List.of());
                cleanupFailures.attempt(() -> {
                    if (player.getVehicle() == failedBoat) player.stopRiding();
                });
                cleanupFailures.attempt(failedBoat::discard);
                cleanupFailures.attempt(() -> {
                    if (player.getVehicle() == failedBoat
                        || source.getEntity(failedVehicle.uuid()) != null
                        || isFixtureVehicle(source.getEntity(failedVehicle.entityId()), failedVehicle)) {
                        throw new AssertionError("boat setup rollback left the fixture boat or passenger attached");
                    }
                });
            }
            cleanupFailures.attempt(() -> {
                restoreBlockStates(source, originalBlocks);
                if (!blockStatesRestored(source, originalBlocks)) {
                    throw new AssertionError("boat setup rollback did not restore source water blocks");
                }
            });
            cleanupFailures.suppressInto(failure);
            throw failure;
        }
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
    private static ExpectedAngles expectedArrivalAngles(ClientGameTestContext context, DQuaternion rotation) {
        return context.computeOnClient(client -> {
            float partialTick = qouteall.imm_ptl.core.render.context_management.RenderStates.getPartialTick();
            float pitch = client.player.getViewXRot(partialTick);
            float yaw = client.player.getViewYRot(partialTick);
            if (rotation != null) {
                DQuaternion expectedCameraRotation = DQuaternion.getCameraRotation(pitch, yaw)
                    .hamiltonProduct(rotation.getConjugated());
                var expectedAngles = DQuaternion.getPitchYawFromRotation(expectedCameraRotation);
                pitch = expectedAngles.getLeft().floatValue();
                yaw = expectedAngles.getRight().floatValue();
            }
            return new ExpectedAngles(yaw, pitch);
        });
    }

    /** Simulate ordinary forward input; never move the player or invoke teleportation directly. */
    private static String crossWithTickInput(ClientGameTestContext context, ResourceKey<Level> destination,
                                             int timeout, Vec3 portalCenter, java.util.UUID fixturePortal) {
        TickSample starting = context.computeOnClient(client -> {
            var vehicle = client.player.getVehicle();
            return new TickSample(client.level.dimension(), client.player.position(),
                vehicle == null ? null : vehicle.position(), vehicle != null,
                vehicle == null ? "none" : vehicle.getClass().getSimpleName(), client.player.getYRot());
        });
        ResourceKey<Level> sourceDimension = starting.dimension();
        Vec3 startingPosition = starting.position();
        TickSample lastSample = starting;
        double sourceMaxZ = startingPosition.z;
        int sourceProgressSamples = 0;
        PortalTraversalTickObserver.reset(fixturePortal);
        int ticks = 0;
        boolean sourceForwardProgress = false;
        boolean arrived = false;
        PortalTraversalTickObserver.enabled = true;
        try {
            context.getInput().holdKey(options -> options.keyUp);
            for (int tick = 0; tick < Math.min(timeout, 200); tick++) {
                context.waitTick();
                ticks++;
                TickSample sample = context.computeOnClient(client -> {
                    var vehicle = client.player.getVehicle();
                    return new TickSample(client.level.dimension(), client.player.position(),
                        vehicle == null ? null : vehicle.position(), vehicle != null,
                        vehicle == null ? "none" : vehicle.getClass().getSimpleName(), client.player.getYRot());
                });
                lastSample = sample;
                if (sample.dimension().equals(sourceDimension)) {
                    sourceMaxZ = Math.max(sourceMaxZ, sample.position().z);
                    if (sample.position().z > startingPosition.z + 0.1) {
                        sourceForwardProgress = true;
                        sourceProgressSamples++;
                    }
                }
                if (sample.dimension().equals(destination)) {
                    arrived = true;
                    break;
                }
            }
        }
        finally {
            try {
                context.getInput().releaseKey(options -> options.keyUp);
            }
            finally {
                PortalTraversalTickObserver.enabled = false;
            }
        }
        int tickTeleportations = PortalTraversalTickObserver.tickTeleportations.get();
        int renderTeleportations = PortalTraversalTickObserver.renderTeleportations.get();
        expect(sourceForwardProgress,
            "held forward input did not advance the player in source dimension " + sourceDimension
                + " along +Z before arrival; start=" + startingPosition + " portalZ=" + portalCenter.z);
        expect(arrived, "held forward input did not cross portal within " + ticks + " ticks; lastDimension="
            + lastSample.dimension() + " player=" + lastSample.position() + " vehicle="
            + lastSample.vehiclePosition() + " mounted=" + lastSample.mounted() + " vehicleType="
            + lastSample.vehicleType() + " yaw=" + lastSample.yaw() + " sourceMaxZ=" + sourceMaxZ
            + " portalZ=" + portalCenter.z + " tickPortalTeleports=" + tickTeleportations
            + " renderPortalTeleports=" + renderTeleportations);
        expect(tickTeleportations + renderTeleportations > 0,
            "input-driven crossing did not invoke ClientTeleportationManager (tick="
                + tickTeleportations + ", render=" + renderTeleportations + ")");
        return "fixturePortal=" + fixturePortal + " held=keyUp ticks=" + ticks + " sourceProgressSamples=" + sourceProgressSamples
            + " sourceMaxZ=" + sourceMaxZ + " portalZ=" + portalCenter.z
            + " tickPortalTeleports=" + tickTeleportations + " renderPortalTeleports=" + renderTeleportations;
    }

    private static Vec3 expectedArrivalFeet(Fixture fixture, ResourceKey<Level> destination) {
        // Observe the actual pre-teleport feet: a floating boat can settle vertically
        // between setup and crossing. Do not assume the initial eye height or overshoot.
        Vec3 departure = PortalTraversalTickObserver.departureFeet;
        expect(departure != null && PortalTraversalTickObserver.arrivalFeet != null,
            "portal observer did not capture both sides of the live teleport call");
        Vec3 offset = departure.subtract(fixture.origin());
        Vec3 mapped = fixture.rotation() == null ? offset : new Vec3(offset.z, offset.y, -offset.x);
        Vec3 expected = legDestination(destination).add(mapped);
        expect(PortalTraversalTickObserver.arrivalFeet.distanceToSqr(expected) < 1.0e-8,
            "immediate portal mapping disagrees with independent feet transform: expected "
                + expected + " got " + PortalTraversalTickObserver.arrivalFeet);
        return expected;
    }

    private static void assertClientArrival(ClientGameTestContext context, Object connection, Object player,
                                            ResourceKey<Level> destination, Vec3 expectedFeet, ExpectedAngles angles) {
        context.runOnClient(client -> {
            expect(client.level.dimension() == destination, "portal crossing did not change the client dimension");
            expect(client.getConnection() == connection && client.player == player
                && client.getConnection().getLevel() == client.level && client.player.level() == client.level,
                "portal crossing lost connection/player ownership");
            expect(client.player.position().distanceToSqr(expectedFeet) < 0.25,
                "client arrived at the wrong portal-mapped position: expected "
                    + expectedFeet + " got " + client.player.position());
            expect(angleDifference(client.player.getYRot(), angles.yaw()) < 0.5,
                "portal crossing produced the wrong yaw: expected " + angles.yaw() + " got " + client.player.getYRot());
            expect(Math.abs(client.player.getXRot() - angles.pitch()) < 0.5,
                "portal crossing produced the wrong pitch: expected " + angles.pitch() + " got " + client.player.getXRot());
        });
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
                           DQuaternion rotation, BlockPos floor, VehicleSnapshot vehicle,
                           List<BlockRestore> floorBlocks) {}
    private record VehicleSnapshot(java.util.UUID uuid, int entityId, List<BlockRestore> waterBlocks) {}
    private record BlockRestore(BlockPos position, BlockState state) {}
    private record BoundaryChunk(int x, int z) {}
    private record ExpectedAngles(float yaw, float pitch) {}
    private record TickSample(ResourceKey<Level> dimension, Vec3 position, Vec3 vehiclePosition,
                              boolean mounted, String vehicleType, float yaw) {}
}
