package org.immersiveportals.verification;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.chunk_loading.ImmPtlChunkTracking;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/** Mutates watched server state and crosses using the enclosing real-input traversal. */
public final class PortalWatchDataSmokeCheck {
    private static int assertions;

    private PortalWatchDataSmokeCheck() {}

    public static Session prepareIfEnabled(ClientGameTestContext context, TestSingleplayerContext world,
                                           ResourceKey<Level> from, ResourceKey<Level> to,
                                           BlockPos floor, int timeout) {
        if (!Boolean.getBoolean("immptl.clientSmoke.watchData")) return null;
        assertions = 0;
        String updated = "watch-" + UUID.randomUUID().toString().substring(0, 8);
        String baseline = "before-" + updated;
        Fixture fixture = world.getServer().computeOnServer(server -> {
            var level = server.getLevel(to);
            var player = server.getPlayerList().getPlayers().getFirst();
            BlockPos signPos = floor.offset(1, 1, 4);
            expect(player.level().dimension() == from && from != to,
                "watch data setup requires an inactive destination");
            expect(ImmPtlChunkTracking.isPlayerWatchingChunk(player, to, signPos.getX() >> 4,
                signPos.getZ() >> 4, record -> record.isLoadedToPlayer),
                "watch data target has no loaded portal-watch record");
            BlockState original = level.getBlockState(signPos);
            expect(original.isAir(), "watch data fixture needs an empty disposable sign position");
            var type = BuiltInRegistries.ENTITY_TYPE.getOptional(
                Identifier.fromNamespaceAndPath("minecraft", "armor_stand")).orElseThrow();
            var created = type.create(level, EntitySpawnReason.COMMAND);
            expect(created instanceof ArmorStand, "armor stand factory returned the wrong entity type");
            ArmorStand stand = (ArmorStand) created;
            try {
                level.setBlockAndUpdate(signPos, Blocks.OAK_SIGN.defaultBlockState()
                    .setValue(StandingSignBlock.ROTATION, 8));
                expect(level.getBlockEntity(signPos) instanceof SignBlockEntity,
                    "watch data sign block entity was not created");
                var sign = (SignBlockEntity) level.getBlockEntity(signPos);
                sign.updateText(text -> text.setMessage(0, Component.literal(baseline)), true);
                stand.setPos(floor.getX() - 0.5, floor.getY() + 1, floor.getZ() + 4.5);
                stand.setNoGravity(true);
                stand.setInvulnerable(true);
                stand.setCustomName(Component.literal(baseline));
                stand.setCustomNameVisible(true);
                expect(level.addFreshEntity(stand), "watch data armor stand was not spawned");
                return new Fixture(from, to, signPos, original, stand.getUUID(), stand.getId(), baseline, updated);
            } catch (RuntimeException | Error failure) {
                try { stand.discard(); } catch (RuntimeException | Error cleanup) { failure.addSuppressed(cleanup); }
                try { level.setBlockAndUpdate(signPos, original); }
                catch (RuntimeException | Error cleanup) { failure.addSuppressed(cleanup); }
                throw failure;
            }
        });
        Session session = new Session(context, world, fixture, timeout);
        try {
            context.waitFor(client -> matches(ClientWorldLoader.getWorld(to), fixture, baseline), timeout);
            context.runOnClient(client -> {
                var destination = ClientWorldLoader.getWorld(to);
                expect(client.level.dimension() == from && client.getConnection().getLevel() == client.level,
                    "watch data baseline changed active world ownership");
                expect(matches(destination, fixture, baseline), "initial watched sign/entity state is missing");
                expect(client.level.getEntity(fixture.entityId()) == null,
                    "watch data fixture entity unexpectedly exists in the source world");
                session.sourceBlock = client.level.getBlockState(fixture.signPos());
                session.clientEntity = destination.getEntity(fixture.entityId());
                session.clientSign = destination.getBlockEntity(fixture.signPos());
                PortalWatchDataPacketObserver.begin(to, fixture.signPos(), fixture.entityId(), updated);
            });
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                expect(player.level().dimension() == from
                    && ImmPtlChunkTracking.isPlayerWatchingChunk(player, to, fixture.signPos().getX() >> 4,
                        fixture.signPos().getZ() >> 4, record -> record.isLoadedToPlayer),
                    "watch data mutation lost its inactive-dimension watch");
                var level = server.getLevel(to);
                var sign = (SignBlockEntity) level.getBlockEntity(fixture.signPos());
                expect(sign.updateText(text -> text.setMessage(0, Component.literal(updated)), true),
                    "server sign text did not change");
                level.getEntity(fixture.entityUuid()).setCustomName(Component.literal(updated));
            });
            // Bound the probes, then emit distinct assertions instead of a generic timeout.
            for (int tick = 0; tick < Math.min(timeout, 200); tick++) {
                if (context.computeOnClient(client -> PortalWatchDataPacketObserver.blockEntityPackets > 0
                    && PortalWatchDataPacketObserver.entityDataPackets > 0
                    && matches(ClientWorldLoader.getWorld(to), fixture, updated))) break;
                context.waitTick();
            }
            context.runOnClient(client -> {
                expect(PortalWatchDataPacketObserver.blockEntityPackets > 0,
                    "no post-mutation vanilla block-entity packet reached the inactive portal-watch sign");
                expect(PortalWatchDataPacketObserver.entityDataPackets > 0,
                    "no post-mutation vanilla entity-data packet reached the inactive portal-watch armor stand");
                expect(PortalWatchDataPacketObserver.blockReceiptPlayerDimension == from
                    && PortalWatchDataPacketObserver.entityReceiptPlayerDimension == from,
                    "watch data packets were not handled while the player remained in the source dimension");
                expect(matches(ClientWorldLoader.getWorld(to), fixture, updated),
                    "watched sign/entity did not apply the matching packet payloads");
                expect(client.level.dimension() == from && client.player.level() == client.level
                    && client.getConnection().getLevel() == client.level,
                    "watch data updates changed active player/listener ownership");
                expect(client.level.getBlockState(fixture.signPos()).equals(session.sourceBlock)
                    && client.level.getEntity(fixture.entityId()) == null,
                    "watch data updates contaminated the source dimension");
                expect(ClientWorldLoader.getWorld(to).getEntity(fixture.entityId()) == session.clientEntity
                    && ClientWorldLoader.getWorld(to).getBlockEntity(fixture.signPos()) == session.clientSign,
                    "watch updates replaced the already-received fixture owners");
            });
            return session;
        } catch (RuntimeException | Error failure) {
            try { session.close(); } catch (RuntimeException | Error cleanup) { failure.addSuppressed(cleanup); }
            throw failure;
        } finally {
            PortalWatchDataPacketObserver.end();
        }
    }

    private static boolean matches(Level level, Fixture fixture, String text) {
        var entity = level.getEntity(fixture.entityId());
        return level.getBlockEntity(fixture.signPos()) instanceof SignBlockEntity sign
            && sign.getFrontText().getMessage(0, false).getString().equals(text)
            && entity instanceof ArmorStand && entity.getUUID().equals(fixture.entityUuid())
            && entity.getCustomName() != null && entity.getCustomName().getString().equals(text);
    }

    public static final class Session implements AutoCloseable {
        private final ClientGameTestContext context;
        private final TestSingleplayerContext world;
        private final Fixture fixture;
        private final int timeout;
        private BlockState sourceBlock;
        private Object clientEntity;
        private Object clientSign;
        private Path screenshot;

        private Session(ClientGameTestContext context, TestSingleplayerContext world, Fixture fixture, int timeout) {
            this.context = context; this.world = world; this.fixture = fixture; this.timeout = timeout;
        }

        public void assertAfterCrossing() {
            context.runOnClient(client -> {
                expect(client.level.dimension() == fixture.to() && matches(client.level, fixture, fixture.updated()),
                    "portal crossing lost the previously watched sign/entity update");
                expect(client.level.getEntity(fixture.entityId()) == clientEntity
                    && client.level.getBlockEntity(fixture.signPos()) == clientSign,
                    "portal crossing replaced watched fixture owners");
            });
            world.getServer().runOnServer(server -> expect(matches(server.getLevel(fixture.to()), fixture, fixture.updated()),
                "server sign/entity state changed during crossing"));
            context.getInput().lookAt(0, 15);
            context.waitTicks(2);
            screenshot = context.takeScreenshot(TestScreenshotOptions.of("portal-watch-data-after-crossing")
                .disableCounterPrefix().withDestinationDir(Path.of(System.getProperty("immptl.clientSmoke.output")))
                .withSize(960, 540));
        }

        @Override public void close() {
            PortalWatchDataPacketObserver.end();
            // Independent cleanup attempts: entity failure cannot skip block restoration.
            var cleanup = new PortalTraversalSmokeCheck.CleanupFailureCollector();
            cleanup.attempt(() -> world.getServer().runOnServer(server -> {
                var entity = server.getLevel(fixture.to()).getEntity(fixture.entityUuid());
                if (entity != null) entity.discard();
            }));
            cleanup.attempt(() -> world.getServer().runOnServer(server ->
                server.getLevel(fixture.to()).setBlockAndUpdate(fixture.signPos(), fixture.original())));
            cleanup.attempt(() -> world.getServer().runOnServer(server -> {
                var destination = server.getLevel(fixture.to());
                expect(destination.getEntity(fixture.entityUuid()) == null
                    && destination.getBlockState(fixture.signPos()).equals(fixture.original()),
                    "server watch-data fixture cleanup left an entity or changed block");
            }));
            cleanup.attempt(() -> context.waitFor(client -> {
                var destination = ClientWorldLoader.getOptionalWorld(fixture.to());
                return destination == null || destination.getEntity(fixture.entityId()) == null;
            }, timeout));
            cleanup.attempt(() -> context.waitFor(client -> {
                var destination = ClientWorldLoader.getOptionalWorld(fixture.to());
                return destination == null || destination.getBlockState(fixture.signPos()).equals(fixture.original());
            }, timeout));
            cleanup.throwIfAny();
            System.out.println("ImmPtl watch-data fixture cleanup completed: server state and independent client entity/block checks");
        }

        public void writeReport() {
            try {
                Files.writeString(Path.of(System.getProperty("immptl.clientSmoke.output"), "portal-watch-data-report.txt"),
                    "PASS: real portal-watch sign text and armor stand custom-name updates before/after held-input boat traversal\n"
                        + "assertions=" + assertions + "\nfrom=" + fixture.from() + "\nto=" + fixture.to()
                        + "\nsign=" + fixture.signPos() + "\nentityUUID=" + fixture.entityUuid()
                        + "\nentityId=" + fixture.entityId() + "\nvalue=" + fixture.updated()
                        + "\nblockEntityPackets=" + PortalWatchDataPacketObserver.blockEntityPackets
                        + "\nentityDataPackets=" + PortalWatchDataPacketObserver.entityDataPackets
                        + "\nblockReceiptPlayerDimension=" + PortalWatchDataPacketObserver.blockReceiptPlayerDimension
                        + "\nentityReceiptPlayerDimension=" + PortalWatchDataPacketObserver.entityReceiptPlayerDimension
                        + "\nscreenshot=" + screenshot
                        + "\nblockPayload=" + PortalWatchDataPacketObserver.blockPayload
                        + "\nentityPayload=" + PortalWatchDataPacketObserver.entityPayload
                        + "\nscope=integrated connection; existing loaded portal-watch records, ordinary server mutations and vanilla tracking packets; no explicit packet sends; initial baseline established before capture; target inactive until ordinary held-input crossing; same client fixture objects retained; fixture cleanup verified\n");
            } catch (java.io.IOException failure) { throw new AssertionError(failure); }
            System.out.println("ImmPtl portal-watch data smoke passed: " + assertions + " assertions");
        }
    }

    private static void expect(boolean condition, String message) {
        assertions++;
        if (!condition) throw new AssertionError(message);
    }

    private record Fixture(ResourceKey<Level> from, ResourceKey<Level> to, BlockPos signPos,
                           BlockState original, UUID entityUuid, int entityId, String baseline, String updated) {}
}
