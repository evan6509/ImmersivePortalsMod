package qouteall.imm_ptl.core.chunk_loading;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import net.minecraft.core.SectionPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.profiling.Profiler;
import net.minecraft.world.entity.Entity;
// TODO: re-implement without DimLib
// import qouteall.dimlib.api.DimensionAPI;
import qouteall.imm_ptl.core.ducks.IEChunkMap;
import qouteall.imm_ptl.core.ducks.IETrackedEntity;
import qouteall.imm_ptl.core.network.PacketRedirection;
import qouteall.imm_ptl.core.portal.Portal;

import java.util.function.LongPredicate;

public class EntitySync {
    
    public static void init() {
        // TODO: re-implement without DimLib
//        DimensionAPI.SERVER_PRE_REMOVE_DIMENSION_EVENT.register(EntitySync::forceRemoveDimension);
    }
    
    /**
     * Replace {@link ChunkMap#tick()}
     * regarding the players in all dimensions
     */
    public static void update(MinecraftServer server) {
        Profiler.get().push("ip_entity_tracking_update");
        
        for (ServerLevel world : server.getAllLevels()) {
            PacketRedirection.withForceRedirect(
                world,
                () -> {
                    ChunkMap chunkMap = world.getChunkSource().chunkMap;
                    Int2ObjectMap<ChunkMap.TrackedEntity> entityTrackerMap =
                        ((IEChunkMap) chunkMap).ip_getEntityTrackerMap();
                    
                    for (ChunkMap.TrackedEntity trackedEntity : entityTrackerMap.values()) {
                        IETrackedEntity ieTrackedEntity = (IETrackedEntity) trackedEntity;
                        ieTrackedEntity.ip_updateEntityTrackingStatus();
                    }
                }
            );
        }
        
        Profiler.get().pop();
    }
    
    public static void tick(MinecraftServer server) {
        Profiler.get().push("ip_entity_tracking_tick");
        
        for (ServerLevel world : server.getAllLevels()) {
            PacketRedirection.withForceRedirect(
                world,
                () -> {
                    ChunkMap chunkMap = world.getChunkSource().chunkMap;
                    Int2ObjectMap<ChunkMap.TrackedEntity> entityTrackerMap =
                        ((IEChunkMap) chunkMap).ip_getEntityTrackerMap();
                    LongPredicate ticking = chunkMap.getDistanceManager()::inEntityTickingRange;
                    for (ChunkMap.TrackedEntity trackedEntity : entityTrackerMap.values()) {
                        sendChanges((IETrackedEntity) trackedEntity, ticking);
                    }
                }
            );
            
            
        }
        
        Profiler.get().pop();
    }
    
    static void sendChanges(IETrackedEntity tracker, LongPredicate ticking) {
        Entity entity = tracker.ip_getEntity();
        SectionPos section = SectionPos.of(entity);
        boolean moved = !section.equals(tracker.ip_getLastSectionPos());
        if (moved) {
            tracker.ip_setLastSectionPos(section);
            tracker.ip_updateEntityTrackingStatus();
        }
        // Portals have a separate full-precision sync path. Their vanilla
        // sendChanges is cancelled and would never clear the forced flags.
        if (entity instanceof Portal) return;
        // Outside simulation this may be the only call for this position.
        // Ask vanilla to advance to a send interval even if metadata is clean.
        if (moved && !ticking.test(entity.chunkPosition().pack())) entity.syncPosition = true;
        if (moved || entity.needsSync || entity.syncPosition || ticking.test(entity.chunkPosition().pack())) {
            tracker.ip_sendChanges();
        }
    }

    private static void forceRemoveDimension(ServerLevel world) {
    
    }
    
}
