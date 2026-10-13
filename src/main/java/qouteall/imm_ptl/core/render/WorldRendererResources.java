package qouteall.imm_ptl.core.render;

import net.fabricmc.fabric.impl.resource.FabricResourceReloader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.CloudRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.profiling.Profiler;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.ducks.IEClientWorld;
import qouteall.imm_ptl.core.mixin.client.accessor.IECloudRenderer_Accessor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/** Keeps reload listeners attached to current renderer owners across dimension changes. */
public final class WorldRendererResources {
    private WorldRendererResources() {
    }

    public static PreparableReloadListener wrapReloadListener(
        Minecraft client, PreparableReloadListener listener
    ) {
        if (listener instanceof LevelExtractor) {
            return new ExtractorReloadListener(client, ((FabricResourceReloader) listener).fabric$getId());
        }
        if (listener instanceof CloudRenderer) {
            return new CloudReloadListener(client, ((FabricResourceReloader) listener).fabric$getId());
        }
        return listener;
    }

    // Fabric identifies vanilla listeners through this interface, preserving their list
    // position and other mods' ordering edges. Copy the exact ID without retaining an owner.
    private record ExtractorReloadListener(Minecraft client, Identifier id)
        implements ResourceManagerReloadListener, FabricResourceReloader {
        @Override
        public Identifier fabric$getId() {
            return id;
        }

        @Override
        public void onResourceManagerReload(ResourceManager resourceManager) {
            for (LevelExtractor extractor : extractors(client)) {
                extractor.onResourceManagerReload(resourceManager);
            }
        }
    }

    private record CloudReloadListener(Minecraft client, Identifier id)
        implements FabricResourceReloader {
        @Override
        public Identifier fabric$getId() {
            return id;
        }

        @Override
        public CompletableFuture<Void> reload(
            SharedState sharedState, Executor preparationExecutor,
            PreparationBarrier barrier, Executor applicationExecutor
        ) {
            CloudRenderer delegate = client.levelRenderer.cloudRenderer();
            // A reload barrier belongs to this one registered proxy. Invoke it only once.
            return delegate.reload(sharedState, preparationExecutor, barrier, applicationExecutor)
                .thenRunAsync(() -> {
                    Optional<CloudRenderer.TextureData> textureData = textureData(delegate);
                    for (LevelRenderer renderer : renderers(client)) {
                        CloudRenderer clouds = renderer.cloudRenderer();
                        if (clouds != delegate) {
                            applyTextureData(clouds, textureData, sharedState.resourceManager());
                        }
                    }
                }, applicationExecutor);
        }
    }

    /** Run after vanilla's reload-completion invalidation, once atlas uploads have finished. */
    public static void onReloadFinished(Minecraft client, LevelExtractor alreadyInvalidated) {
        for (LevelExtractor extractor : extractors(client)) {
            if (extractor != alreadyInvalidated) {
                extractor.allChanged();
            }
        }
    }

    public static void initializeSecondaryClouds(Minecraft client, LevelRenderer renderer) {
        applyTextureData(
            renderer.cloudRenderer(), textureData(client.levelRenderer.cloudRenderer()),
            client.getResourceManager()
        );
    }

    private static Optional<CloudRenderer.TextureData> textureData(CloudRenderer clouds) {
        return Optional.ofNullable(((IECloudRenderer_Accessor) clouds).ip_getTextureData());
    }

    private static void applyTextureData(
        CloudRenderer clouds, Optional<CloudRenderer.TextureData> textureData,
        ResourceManager resourceManager
    ) {
        // Only prepared CPU data is shared. Each renderer retains its GPU buffers.
        ((IECloudRenderer_Accessor) clouds).ip_applyTextureData(
            textureData, resourceManager, Profiler.get()
        );
    }

    private static List<LevelRenderer> renderers(Minecraft client) {
        List<LevelRenderer> result = new ArrayList<>();
        Set<LevelRenderer> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        add(result, seen, client.levelRenderer);
        for (LevelRenderer renderer : ClientWorldLoader.WORLD_RENDERER_MAP.values()) {
            add(result, seen, renderer);
        }
        for (RenderViewResources.View view : RenderViewResources.activeViews()) {
            add(result, seen, view.renderer);
        }
        return result;
    }

    private static List<LevelExtractor> extractors(Minecraft client) {
        List<LevelExtractor> result = new ArrayList<>();
        Set<LevelExtractor> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        add(result, seen, client.levelExtractor);
        if (ClientWorldLoader.getIsInitialized()) {
            for (ClientLevel world : ClientWorldLoader.getClientWorlds()) {
                add(result, seen, ((IEClientWorld) world).ip_getLevelExtractor());
            }
        }
        for (RenderViewResources.View view : RenderViewResources.activeViews()) {
            add(result, seen, view.extractor);
        }
        return result;
    }

    private static <T> void add(List<T> result, Set<T> seen, T value) {
        if (value != null && seen.add(value)) {
            result.add(value);
        }
    }
}
