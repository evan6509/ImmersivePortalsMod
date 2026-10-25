package org.immersiveportals.verification;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.McHelper;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.teleportation.ClientTeleportationManager;
import qouteall.q_misc_util.my_util.DQuaternion;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Cross a server-created portal; never invoke a force/dimension-switch API. */
public final class PortalTraversalSmokeCheck {
    private static int assertions;
    public static void runIfEnabled(ClientGameTestContext context, TestSingleplayerContext world, int timeout) {
        if (!Boolean.getBoolean("immptl.clientSmoke.traversal")) return;
        assertions = 0;
        var serverPlayer = world.getServer().computeOnServer(server -> server.getPlayerList().getPlayers().getFirst());
        var connection = context.computeOnClient(client -> client.getConnection());
        var player = context.computeOnClient(client -> client.player);
        for (int leg = 0; leg < 2; leg++) {
            var from = leg == 0 ? Level.OVERWORLD : Level.NETHER;
            var to = leg == 0 ? Level.NETHER : Level.OVERWORLD;
            String tag = "immptl_traversal_verified_" + leg;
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
                // Stable footing prevents falling while awaiting the connected server.
                var dest = server.getLevel(to);
                var floor = net.minecraft.core.BlockPos.containing(destination.subtract(0, p.getEyeHeight() + 1, 0));
                for (int x = -2; x <= 2; x++) for (int z = -2; z <= 4; z++)
                    dest.setBlockAndUpdate(floor.offset(x, 0, z), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
                portal.setCommandsOnTeleported(List.of("tag @s add " + tag));
                p.level().addFreshEntity(portal);
                return new Fixture(portal.getUUID(), origin, p.getUUID(), expectedFeet, rotation);
            });
            context.waitFor(client -> java.util.stream.StreamSupport.stream(client.level.entitiesForRendering().spliterator(), false)
                .anyMatch(e -> e instanceof Portal && e.getUUID().equals(fixture.portal())), timeout);
            context.waitFor(client -> ClientWorldLoader.getWorld(to)
                .getChunkSource().getChunk(0, 0, false) != null, timeout);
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
                "PASS: 2 sampled crossings, real TeleportPacket, server portal callback, server/client mapped position, yaw/pitch transformation, dimension entity membership, same connected client player/listener\n"
                    + "assertions=" + assertions + " (plus shared active-owner assertions)\n"
                    + "scope=integrated connection; translation-only first leg, +90-degree Y-rotation second leg; controlled movement samples; remote multiplayer untested\n");
        } catch (java.io.IOException e) { throw new AssertionError(e); }
        System.out.println("ImmPtl portal traversal smoke passed: 2 crossings, " + assertions + " assertions plus shared active-owner checks");
    }
    private static Vec3 legDestination(net.minecraft.resources.ResourceKey<Level> dimension) {
        return dimension == Level.NETHER ? new Vec3(0.5, 220, 0.5) : new Vec3(0.5, -58, 0.5);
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
                           Vec3 expectedFeet, DQuaternion rotation) {}
}
