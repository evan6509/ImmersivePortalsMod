package qouteall.imm_ptl.core.chunk_loading;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.McHelper;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.portal.global_portals.GlobalPortalStorage;
import qouteall.q_misc_util.my_util.LimitedLogger;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Predicate;

public class ChunkVisibility {
    private static final LimitedLogger limitedLogger = new LimitedLogger(10);
    
    private static final int portalLoadingRange = 48;
    public static final int secondaryPortalLoadingRange = 16;
    
    public static ChunkLoader playerDirectLoader(ServerPlayer player) {
        return new ChunkLoader(
            new DimensionalChunkPos(
                player.level().dimension(),
                player.chunkPosition()
            ),
            McHelper.getPlayerLoadDistance(player)
        );
    }
    
    private static int getDirectLoadingDistance(int renderDistance, double distanceToPortal) {
        if (distanceToPortal < 5) {
            return renderDistance;
        }
        if (distanceToPortal < 15) {
            return (renderDistance * 2) / 3;
        }
        return renderDistance / 3;
    }
    
    private static int getCappedLoadingDistance(
        Portal portal, ServerPlayer player, int targetLoadingDistance
    ) {
        PerformanceLevel performanceLevel =
            ImmPtlChunkTracking.getPlayerInfo(player).performanceLevel;
        return cappedLoadingDistance(targetLoadingDistance, portal.getScale(), IPGlobal.indirectLoadingRadiusCap,
            performanceLevel, ServerPerformanceMonitor.getLevel());
    }

    static int cappedLoadingDistance(int target, double scale, int configured, PerformanceLevel client, PerformanceLevel server) {
        int cap = Math.min(PerformanceLevel.getIndirectLoadingRadiusCap(client), configured);
        // Scaled portals can request more terrain, within the server's work budget.
        if (scale > 2) cap *= 2;
        cap = Math.min(cap, PerformanceLevel.getIndirectLoadingRadiusCap(server));
        // The client draws a chunk only when all chunks around it are loaded. With a radius of 1
        // only the destination's own chunk would show, and a portal near its edge shows a gap.
        return Math.min(Math.max(2, target), cap);
    }
    
    public static List<Portal> getNearbyPortals(
        ServerLevel world, Vec3 pos, Predicate<Portal> predicate,
        int radiusChunks, int radiusChunksForGlobalPortals
    ) {
        List<Portal> result = McHelper.findEntitiesRough(
            Portal.class,
            world,
            pos,
            radiusChunks,
            predicate
        );
        
        for (Portal globalPortal : GlobalPortalStorage.getGlobalPortals(world)) {
            double distance = globalPortal.getDistanceToNearestPointInPortal(pos);
            if (distance < radiusChunksForGlobalPortals * 16) {
                result.add(globalPortal);
            }
        }
        
        if (result.size() > 100) {
            limitedLogger.err("too many portal nearby " + world + pos);
            
            Optional<Portal> nearest =
                result.stream().min(Comparator.comparingDouble(p -> p.getDistanceToNearestPointInPortal(pos)));
            
            return List.of(nearest.get());
        }
        
        return result;
    }
    
    private static ChunkLoader getGeneralDirectPortalLoader(
        ServerPlayer player, Portal portal
    ) {
        if (portal.getIsGlobal()) {
            int renderDistance = globalLoadingDistance(
                McHelper.getPlayerLoadDistance(player), portal.getDistanceToNearestPointInPortal(player.position()),
                IPGlobal.indirectLoadingRadiusCap, ServerPerformanceMonitor.getLevel()
            );
            
            return new ChunkLoader(
                new DimensionalChunkPos(
                    portal.getDestDim(),
                    ChunkPos.containing(BlockPos.containing(
                        portal.transformPoint(player.position())
                    ))
                ),
                renderDistance
            );
        }
        else {
            int loadDistance = McHelper.getPlayerLoadDistance(player);
            double distance = portal.getDistanceToNearestPointInPortal(player.position());
            
            // load more for up scaling portal
            if (portal.getScaling() > 2 && distance < 5) {
                loadDistance = (int) ((portal.getDestAreaRadiusEstimation() * 1.4) / 16);
            }
            
            return new ChunkLoader(
                new DimensionalChunkPos(
                    portal.getDestDim(),
                    ChunkPos.containing(BlockPos.containing(portal.getDestPos()))
                ),
                getCappedLoadingDistance(
                    portal, player,
                    getDirectLoadingDistance(loadDistance, distance)
                )
            );
        }
    }
    
    static int globalLoadingDistance(int playerDistance, double distance, int configured, PerformanceLevel server) {
        // Dimension stacks may use twice the configured radius when the server has capacity.
        int budget = Math.min(configured * 2, PerformanceLevel.getIndirectLoadingRadiusCap(server));
        return Math.min(budget, Math.max(2, playerDistance - Math.floorDiv((int) distance, 16)));
    }

    static ChunkLoader getGeneralPortalIndirectLoader(
        ServerPlayer player,
        Vec3 transformedPos,
        Portal portal
    ) {
        int loadDistance = McHelper.getPlayerLoadDistance(player);
        
        if (portal.getIsGlobal()) {
            int renderDistance = Math.min(
                IPGlobal.indirectLoadingRadiusCap,
                loadDistance / 3
            );
            return new ChunkLoader(
                new DimensionalChunkPos(
                    portal.getDestDim(),
                    ChunkPos.containing(BlockPos.containing(portal.transformPoint(transformedPos)))
                ),
                renderDistance
            );
        }
        else {
            return new ChunkLoader(
                new DimensionalChunkPos(
                    portal.getDestDim(),
                    ChunkPos.containing(BlockPos.containing(portal.getDestPos()))
                ),
                getCappedLoadingDistance(
                    portal, player, loadDistance / 4
                )
            );
        }
    }
    
    //includes:
    //1.player direct loader
    //2.loaders from the portals that are directly visible
    //3.loaders from the portals that are indirectly visible through portals
    public static void foreachBaseChunkLoaders(
        ServerPlayer player, Consumer<ChunkLoader> func
    ) {
        PerformanceLevel perfLevel = ImmPtlChunkTracking.getPlayerInfo(player).performanceLevel;
        int visiblePortalRangeChunks = PerformanceLevel.getVisiblePortalRangeChunks(perfLevel);
        int indirectVisiblePortalRangeChunks = PerformanceLevel.getIndirectVisiblePortalRangeChunks(perfLevel);
        
        ChunkLoader playerDirectLoader = playerDirectLoader(player);
    
        func.accept(playerDirectLoader);
    
        List<Portal> nearbyPortals = getNearbyPortals(
            ((ServerLevel) player.level()),
            player.position(),
            portal -> portal.broadcastToPlayer(player),
            visiblePortalRangeChunks, 256
        );
        
        for (Portal portal : nearbyPortals) {
            Level destinationWorld = portal.getDestinationWorld();
    
            if (destinationWorld == null) {
                continue;
            }
    
            Vec3 transformedPlayerPos = portal.transformPoint(player.position());
            
            func.accept(getGeneralDirectPortalLoader(player, portal));
    
            if (!isShrinkLoading()) {
                List<Portal> indirectNearbyPortals = getNearbyPortals(
                    ((ServerLevel) destinationWorld),
                    transformedPlayerPos,
                    p -> p.broadcastToPlayer(player),
                    indirectVisiblePortalRangeChunks, 32
                );
    
                for (Portal innerPortal : indirectNearbyPortals) {
                    func.accept(getGeneralPortalIndirectLoader(
                        player, transformedPlayerPos, innerPortal
                    ));
                }
            }
        }
    }
    
    public static boolean isShrinkLoading() {
        return ServerPerformanceMonitor.getLevel() != PerformanceLevel.good;
    }
    
}
