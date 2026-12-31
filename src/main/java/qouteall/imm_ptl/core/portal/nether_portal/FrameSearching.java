package qouteall.imm_ptl.core.portal.nether_portal;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.jetbrains.annotations.Nullable;
import qouteall.imm_ptl.core.McHelper;

import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Collectors;

public class FrameSearching {
    
    @FunctionalInterface
    public static interface FrameSearchingFunc<T> {
        T searchAt(FastBlockAccess blockAccess, int x, int y, int z);
    }
    
    
    /** One server tick scans at most four chunk columns. The outer ring is match padding. */
    static final class Search<T> {
        private final FastBlockAccess region;
        private final List<ChunkPos> chunks;
        private int next;

        Search(FastBlockAccess region, BlockPos center, int radius) {
            this.region = region;
            chunks = getChunksFromNearToFar(region, center, radius);
        }

        boolean finished() {
            return next == chunks.size();
        }

        @Nullable T step(Predicate<BlockState> predicate, FrameSearchingFunc<T> match) {
            int start = next;
            next = Math.min(next + 4, chunks.size());
            return searchPortalFrameWithYRange(region, predicate, match, chunks.subList(start, next),
                McHelper.getMinY(region.world()), McHelper.getMaxYExclusive(region.world()));
        }
    }

    /** Compatibility entry point. A failed or cancelled search is never a miss. */
    public static <T> void startSearchingPortalFrameAsync(
        FastBlockAccess region, int regionRadius, BlockPos centerPoint,
        Predicate<BlockState> framePredicate, FrameSearchingFunc<T> matchShape,
        java.util.function.Consumer<T> onFound, Runnable onNotFound
    ) {
        var server = java.util.Objects.requireNonNull(region.world().getServer());
        var search = new Search<T>(region, centerPoint, regionRadius);
        qouteall.imm_ptl.core.mc_utils.ServerTaskList.of(server).addTask(() -> {
            if (!server.isRunning() || server.getLevel(region.world().dimension()) != region.world()) return true;
            T result = search.step(framePredicate, matchShape);
            if (result != null) onFound.accept(result);
            else if (search.finished()) onNotFound.run();
            else return false;
            return true;
        });
    }

    // Return null for not found
    @Nullable
    public static <T> T searchPortalFrame(
        FastBlockAccess region,
        int regionRadius,
        BlockPos centerPoint,
        Predicate<BlockState> framePredicate,
        FrameSearchingFunc<T> matchShape
    ) {
        List<ChunkPos> chunks = getChunksFromNearToFar(
            region, centerPoint, regionRadius
        );
        
        return searchPortalFrameWithYRange(
            region,
            framePredicate, matchShape,
            chunks,
            McHelper.getMinY(region.world()), McHelper.getMaxYExclusive(region.world())
        );
    }
    
    // After removing the usage of stream API, it becomes 100 times faster!!!
    @Nullable
    private static <T> T searchPortalFrameWithYRange(
        FastBlockAccess fastBlockAccess,
        Predicate<BlockState> framePredicate,
        FrameSearchingFunc<T> matchShape,
        List<ChunkPos> chunkPoses,
        int yRangeStart, int yRangeEnd
    ) {
        // avoid using stream api and maintain cache locality
        for (ChunkPos chunkPos : chunkPoses) {
            for (
                int cy = fastBlockAccess.minSectionY();
                cy < fastBlockAccess.maxSectionYExclusive();
                cy++
            ) {
                LevelChunkSection chunkSection = fastBlockAccess.getSection(
                    chunkPos.x(), cy, chunkPos.z()
                );
                if (chunkSection != null && !chunkSection.hasOnlyAir()) {
                    int localYStart = Math.max(0, yRangeStart - cy * 16);
                    int localYEnd = Math.min(16, yRangeEnd - cy * 16);
                    
                    for (int localY = localYStart; localY < localYEnd; localY++) {
                        for (int localZ = 0; localZ < 16; localZ++) {
                            for (int localX = 0; localX < 16; localX++) {
                                BlockState blockState = chunkSection.getBlockState(
                                    localX, localY, localZ
                                );
                                if (framePredicate.test(blockState)) {
                                    int worldX = localX + chunkPos.getMinBlockX();
                                    int worldY = localY + cy * 16;
                                    int worldZ = localZ + chunkPos.getMinBlockZ();
                                    
                                    T result = matchShape.searchAt(
                                        fastBlockAccess, worldX, worldY, worldZ
                                    );
                                    if (result != null) {
                                        return result;
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        
        return null;
    }
    
    private static List<ChunkPos> getChunksFromNearToFar(
        FastBlockAccess region,
        BlockPos centerPoint,
        int regionRadius
    ) {
        
        ChunkPos center = ChunkPos.containing(centerPoint);
        return region.chunkPoses()
            .filter(chunk -> Math.abs(chunk.x() - center.x()) <= regionRadius &&
                Math.abs(chunk.z() - center.z()) <= regionRadius)
            .sorted(Comparator.comparingDouble(
                chunk -> chunk.getWorldPosition().distSqr(centerPoint)
            ))
            .collect(Collectors.toList());
    }
}
