package qouteall.imm_ptl.core.chunk_loading;

import net.minecraft.world.level.ChunkPos;
import qouteall.imm_ptl.core.chunk_loading.ImmPtlClientChunkMap.UpdateTracking;

import static qouteall.imm_ptl.core.chunk_loading.PerformanceLevel.*;

public final class PortalTrackingCheck {
    public static void main(String[] args) {
        int[] caps = {32, 7, 2};
        require(ChunkVisibility.globalLoadingDistance(16, 0, 8, good) == 16, "healthy dimension stack");
        require(ChunkVisibility.globalLoadingDistance(16, 0, 8, medium) == 7, "medium dimension stack");
        require(ChunkVisibility.globalLoadingDistance(16, 0, 8, bad) == 2, "overloaded dimension stack");
        require(ChunkVisibility.globalLoadingDistance(12, 64, 8, good) == 8, "distant dimension stack");
        for (PerformanceLevel client : values()) {
            for (PerformanceLevel server : values()) {
                for (double scale : new double[]{1, 2, 3}) {
                    int budget = Math.min(8, caps[client.ordinal()]) * (scale > 2 ? 2 : 1);
                    require(ChunkVisibility.cappedLoadingDistance(32, scale, 8, client, server)
                        == Math.min(budget, caps[server.ordinal()]), "server budget on scaled portal");
                    require(ChunkVisibility.cappedLoadingDistance(0, scale, 8, client, server) == 2, "neighbor ring");
                }
            }
        }
        require(getViewDistance(18, 18, good, false) == 18, "normal terrain");
        require(getViewDistance(18, 18, good, true) == 6, "reduced terrain");
        require(getViewDistance(18, 18, medium, false) == 9, "adaptive terrain");
        require(getViewDistance(18, 9, medium, false) == 9, "nested adaptive distance");
        require(getViewDistance(18, 18, bad, false) == 2, "slow client");
        require(getViewDistance(18, 3, good, true) == 3, "explicit request");

        int interval = ImmPtlChunkTracking.updateInterval;
        for (int start = -interval; start < interval; start++) {
            boolean[] serviced = new boolean[interval];
            for (int tick = start; tick < start + interval; tick++) {
                int phase = ImmPtlChunkTracking.updatePhase(tick);
                require(!serviced[phase], "a player or purge was scheduled twice");
                serviced[phase] = true;
            }
        }

        UpdateTracking primary = new UpdateTracking();
        UpdateTracking view = primary.fork();
        primary.onChunkAdded(2, 3, 0, 1, i -> true);
        view.flip();
        primary.swapPending(view);
        primary.onChunkRemoved(2, 3, 0, 1);
        require(primary.removedLoadedChunks().contains(ChunkPos.pack(2, 3)), "promoted terrain missed unload");
        require(view.removedLoadedChunks().isEmpty() && view.addedLoadedChunks().isEmpty(),
            "demoted terrain retained an unseen chunk");
        System.out.println("Portal loading, terrain distance, update phases and terrain handoff passed");
    }

    private static void require(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
