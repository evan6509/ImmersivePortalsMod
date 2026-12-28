package qouteall.imm_ptl.core.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.resources.Identifier;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Captures the buffered feature culling policy in prepared pipelines, so drawing
 * does not depend on the portal stack still describing the extracted view.
 * Terrain and direct particle pipelines have separate rendering paths.
 */
@Environment(EnvType.CLIENT)
public final class MirrorRendering {
    private static final ThreadLocal<Boolean> CURRENT_VIEW = new ThreadLocal<>();
    private static final Map<RenderPipeline, RenderPipeline> NO_CULL_PIPELINES = new IdentityHashMap<>();
    private static long nextVariantId;

    private MirrorRendering() {}

    public static <T> T withViewPolicy(boolean oddMirrorView, Supplier<T> preparation) {
        Boolean previous = CURRENT_VIEW.get();
        CURRENT_VIEW.set(oddMirrorView);
        try {
            return preparation.get();
        }
        finally {
            if (previous == null) {
                CURRENT_VIEW.remove();
            }
            else {
                CURRENT_VIEW.set(previous);
            }
        }
    }

    public static boolean shouldDisableCull() {
        return Boolean.TRUE.equals(CURRENT_VIEW.get());
    }

    public static RenderPipeline getPipelineForCurrentView(RenderPipeline original) {
        if (!shouldDisableCull() || !original.isCull()) {
            return original;
        }
        synchronized (NO_CULL_PIPELINES) {
            return NO_CULL_PIPELINES.computeIfAbsent(original, MirrorRendering::createNoCullPipeline);
        }
    }

    /** Called alongside GPU pipeline invalidation, rather than world/dimension cleanup. */
    public static void clearCache() {
        synchronized (NO_CULL_PIPELINES) {
            NO_CULL_PIPELINES.clear();
        }
    }

    private static RenderPipeline createNoCullPipeline(RenderPipeline original) {
        Identifier originalLocation = original.getLocation();
        Identifier location = Identifier.fromNamespaceAndPath(
            "immersive_portals", "mirror_no_cull/" + originalLocation.getNamespace() + "/"
                + originalLocation.getPath() + "/" + nextVariantId++
        );
        return new NoCullPipeline(original, location);
    }

    private static final class NoCullPipeline extends RenderPipeline {
        private final boolean usePipelineDrawModeForGui;

        private NoCullPipeline(RenderPipeline original, Identifier location) {
            super(
                location, original.getVertexShader(), original.getFragmentShader(),
                original.getShaderDefines(), original.getBindGroupLayouts(),
                original.getColorTargetStates().clone(), original.getDepthStencilState(),
                original.getPolygonMode(), false, original.getVertexFormatBindings().clone(),
                original.getPrimitiveTopology(), original.getSortKey()
            );
            usePipelineDrawModeForGui = original.usePipelineDrawModeForGui();
        }

        @Override
        public boolean usePipelineDrawModeForGui() {
            return usePipelineDrawModeForGui;
        }
    }
}
