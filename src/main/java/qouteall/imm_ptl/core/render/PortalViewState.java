package qouteall.imm_ptl.core.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.Lightmap;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.chunk_loading.ImmPtlClientChunkMap;
import qouteall.imm_ptl.core.compat.sodium_compatibility.SodiumInterface;
import qouteall.imm_ptl.core.ducks.IELevelExtractor;
import qouteall.imm_ptl.core.ducks.IEWorldRenderer;

import java.util.ArrayList;
import java.util.List;

/** An extraction/draw owner, independent even when two views use the same world. */
public final class PortalViewState implements AutoCloseable {
    private static final List<PortalViewState> live = new ArrayList<>();
    private static final PortalViewLifecycle.WorldLights<ClientLevel> worldLights = new PortalViewLifecycle.WorldLights<>();
    static {
        IPGlobal.POST_CLIENT_TICK_EVENT.register(worldLights::tick);
    }
    /** The game's own section buffers, which live as long as the game. */
    private static RenderBuffers terrainBuffers;
    public final ClientLevel world;
    public final LevelRenderState state = new LevelRenderState();
    public final RenderBuffers buffers = new RenderBuffers(0);
    public final Lightmap lightmap = new Lightmap();
    final LightmapRenderStateExtractor lightExtractor;
    public final LevelRenderer renderer;
    public final LevelExtractor extractor;
    private final FeatureRenderDispatcher features;

    public PortalViewState(ClientLevel world) {
        this.world = world;
        Minecraft client = Minecraft.getInstance();
        // The first view is created while the game renderer still has its own buffers.
        if (terrainBuffers == null) terrainBuffers = client.gameRenderer.renderBuffers();
        features = new FeatureRenderDispatcher(buffers, client.getModelManager(), client.getAtlasManager(),
            client.font, client.gameRenderer.gameRenderState());
        renderer = new LevelRenderer(client.getEntityRenderDispatcher(), client.getBlockEntityRenderDispatcher(),
            client.getModelManager(), client.getTextureManager(), client.getAtlasManager(), client.getShaderManager(),
            client.gameRenderer, client.getWindow().getWidth(), client.getWindow().getHeight());
        // LevelRenderer captures these in its constructor. Bind the whole triple
        // before constructing the extractor or lazily creating terrain dispatchers.
        var duck = (IEWorldRenderer) renderer;
        duck.ip_setLevelRenderState(state);
        duck.ip_setRenderBuffers(buffers);
        duck.ip_setFeatureDispatcher(features);
        WorldRendererResources.initializeSecondaryClouds(client, renderer);
        extractor = new LevelExtractor(client, state, renderer);
        extractor.setLevel(world);
        ((ImmPtlClientChunkMap) world.getChunkSource()).registerView(extractor);
        lightExtractor = worldLights.get(world, () -> new LightmapRenderStateExtractor(client.gameRenderer, client));
        live.add(this);
    }

    public static RenderBuffers terrainBuffers(RenderBuffers current) {
        return live.isEmpty() ? current : terrainBuffers;
    }

    /**
     * Exchanges terrain with the main renderer of this world. After the player walks through a
     * portal, the main camera continues where this view was, with everything already compiled.
     */
    public void swapTerrain(LevelRenderer mainRenderer, LevelExtractor mainExtractor) {
        ((IEWorldRenderer) renderer).ip_swapTerrain(mainRenderer);
        SodiumInterface.invoker.swapTerrain(renderer, mainRenderer);
        ((IELevelExtractor) extractor).ip_swapTerrain(mainExtractor);
        ((ImmPtlClientChunkMap) world.getChunkSource()).swapPendingUpdates(extractor, mainExtractor);
    }

    public static List<PortalViewState> liveViews() {
        return List.copyOf(live);
    }

    public static void sectionDirty(LevelExtractor source, ClientLevel world, int x, int y, int z) {
        // Sodium's renderers inform each other.
        if (SodiumInterface.invoker.isSodiumPresent()) return;
        for (PortalViewState view : live) {
            if (view.world == world && view.extractor != source) view.extractor.setSectionDirty(x, y, z);
        }
    }

    public static void invalidateWorld(ClientLevel world) {
        for (PortalViewState view : live) {
            if (view.world == world) view.extractor.allChanged();
        }
    }

    @Override
    public void close() {
        if (!live.remove(this)) return;
        if (live.stream().noneMatch(view -> view.world == world)) worldLights.remove(world);
        ((ImmPtlClientChunkMap) world.getChunkSource()).unregisterView(extractor);
        var dispatcher = renderer.entityRenderDispatcher();
        var camera = dispatcher.camera;
        var target = dispatcher.crosshairPickEntity;
        // setLevel(null) resets a shared dispatcher; retain the entry camera.
        extractor.setLevel(null);
        dispatcher.prepare(camera, target);
        try (var cleanup = new MyGameRenderer.RestorationScope()) {
            cleanup.restoreWith(buffers::close);
            cleanup.restoreWith(buffers.fixedBufferPack()::close);
            cleanup.restoreWith(lightmap::close);
            cleanup.restoreWith(features::close);
            cleanup.restoreWith(renderer::close);
            qouteall.imm_ptl.core.compat.iris_compatibility.IrisInterface.invoker.closeView(renderer);
        }
    }
}
