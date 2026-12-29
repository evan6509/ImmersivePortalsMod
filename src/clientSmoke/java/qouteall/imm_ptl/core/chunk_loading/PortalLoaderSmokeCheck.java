package qouteall.imm_ptl.core.chunk_loading;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import qouteall.imm_ptl.core.IPPerServerInfo;
import qouteall.imm_ptl.core.ducks.IEChunkMap;
import qouteall.imm_ptl.core.ducks.IETrackedEntity;
import qouteall.imm_ptl.core.network.PacketRedirection;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.q_misc_util.my_util.DQuaternion;

/** Server checks confined to the disposable integrated review fixture. */
public final class PortalLoaderSmokeCheck {
    public static void run(ServerPlayer player) {
        checkNestedStack(player);
        checkEntitySync(player);
        checkConventionalCleanup(player);
    }

    private static void checkNestedStack(ServerPlayer player) {
        Portal outer = new Portal(Portal.ENTITY_TYPE, player.level());
        outer.setPos(10, 64, 20);
        outer.setDestination(new Vec3(1024, 50, -4096));
        Vec3 between = outer.transformPoint(new Vec3(42, 65, 84));
        Portal inner = new Portal(Portal.ENTITY_TYPE, player.level());
        inner.isGlobalPortal = true;
        inner.setPos(0, 0, 0);
        inner.setDestDim(Level.NETHER);
        inner.setDestination(new Vec3(64, 32, 128));
        inner.setRotationTransformationD(new DQuaternion(0, 1, 0, 0));
        inner.setScaling(2);
        ChunkLoader loader = ChunkVisibility.getGeneralPortalIndirectLoader(player, between, inner);
        ChunkPos expected = ChunkPos.containing(BlockPos.containing(64 - 2 * between.x, 0, 128 - 2 * between.z));
        if (loader.dimension() != Level.NETHER || !loader.getCenter().getChunkPos().equals(expected)) {
            throw new AssertionError("nested dimension stack loaded " + loader + " instead of " + expected);
        }
    }

    private static void checkEntitySync(ServerPlayer player) {
        var level = player.level();
        var stand = new ArmorStand(level, player.getX(), player.getY(), player.getZ());
        if (!level.addFreshEntity(stand)) throw new AssertionError("could not register sync probe");
        try {
            var trackers = ((IEChunkMap) level.getChunkSource().chunkMap).ip_getEntityTrackerMap();
            var tracker = (IETrackedEntity) trackers.get(stand.getId());
            var field = ChunkMap.TrackedEntity.class.getDeclaredField("serverEntity");
            field.setAccessible(true);
            var sender = (ServerEntity) field.get(tracker);
            PacketRedirection.withForceRedirect(level, () -> {
                stand.needsSync = true;
                EntitySync.sendChanges(tracker, pos -> false);
                if (stand.needsSync) throw new AssertionError("forced sync ignored outside simulation");
                stand.setPos(stand.position().add(0, 16, 0));
                EntitySync.sendChanges(tracker, pos -> false);
                if (!SectionPos.of(stand).equals(tracker.ip_getLastSectionPos())) {
                    throw new AssertionError("section crossing ignored outside simulation");
                }
                if (!sender.getPositionBase().equals(stand.trackingPosition())) {
                    throw new AssertionError("off-interval movement never reached the position codec");
                }
            });
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError("could not inspect the entity sender", failure);
        } finally {
            stand.discard();
        }
    }

    private static void checkConventionalCleanup(ServerPlayer player) {
        var state = IPPerServerInfo.of(player.level().getServer());
        var previous = state.customPortalGenManager;
        var pos = player.chunkPosition();
        var dimension = player.level().dimension();
        if (!ImmPtlChunkTracking.isPlayerWatchingChunk(player, dimension, pos.x(), pos.z())) {
            throw new AssertionError("expected a previously delivered player chunk");
        }
        try {
            state.customPortalGenManager = null;
            // Run the transformed vanilla-travel hook without replacing the fixture's player.
            var hook = ServerPlayer.class.getDeclaredMethod("onBeforeDimensionTravel", ServerPlayer.class);
            hook.setAccessible(true);
            hook.invoke(null, player);
            if (ImmPtlChunkTracking.isPlayerWatchingChunk(player, dimension, pos.x(), pos.z())) {
                throw new AssertionError("disabling datapack generation preserved stale watches");
            }
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError("conventional travel hook failed", failure);
        } finally {
            state.customPortalGenManager = previous;
            ImmPtlChunkTracking.immediatelyUpdateForPlayer(player);
        }
    }
}
