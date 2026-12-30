package qouteall.imm_ptl.core.render;

import net.minecraft.client.renderer.LightmapRenderStateExtractor;

import java.util.IdentityHashMap;
import java.util.function.Supplier;

/** Limits and shared state for the automatic portal views. */
final class PortalViewLifecycle {
    private static final long IDLE_VIEW_NANOS = 10_000_000_000L;

    private PortalViewLifecycle() {}

    static boolean expired(long lastUse, long now) {
        return now - lastUse > IDLE_VIEW_NANOS;
    }

    static boolean canDescend(int layer, int maxLayer, int drawn, int limit, int remainingRoots) {
        // Each actual layer costs a draw, even when the same portal appears again.
        return layer < maxLayer && drawn < limit - remainingRoots;
    }

    /** Each destination world has one flicker sequence, even with several independent lightmaps. */
    static final class WorldLights<W> {
        private final IdentityHashMap<W, LightmapRenderStateExtractor> extractors = new IdentityHashMap<>();

        LightmapRenderStateExtractor get(W world, Supplier<LightmapRenderStateExtractor> create) {
            return extractors.computeIfAbsent(world, ignored -> create.get());
        }

        void tick() {
            extractors.values().forEach(LightmapRenderStateExtractor::tick);
        }

        void remove(W world) {
            extractors.remove(world);
        }
    }
}
