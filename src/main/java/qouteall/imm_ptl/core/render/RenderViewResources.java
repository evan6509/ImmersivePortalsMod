package qouteall.imm_ptl.core.render;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Camera;
import com.mojang.blaze3d.platform.Lighting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.Lightmap;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.client.renderer.state.LightmapRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.joml.Matrix4f;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.IPCGlobal;
import qouteall.imm_ptl.core.compat.iris_compatibility.IrisInterface;
import qouteall.imm_ptl.core.chunk_loading.ImmPtlClientChunkMap;
import qouteall.imm_ptl.core.ducks.IEClientWorld;
import qouteall.imm_ptl.core.ducks.IEMinecraftClient;
import qouteall.imm_ptl.core.ducks.IEWorldRenderer;
import qouteall.imm_ptl.core.mixin.client.accessor.IEGameRenderer_Accessor;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Independent extraction/terrain owners at each active rendering depth. */
public final class RenderViewResources {
    private static final Map<ClientLevel, List<View>> VIEWS = new IdentityHashMap<>();
    private static final Map<LevelExtractor, View> EXTRACTORS = new IdentityHashMap<>();
    private static Matrix4f drawProjection = new Matrix4f();
    private static Matrix4f lastViewMvp = new Matrix4f();
    private static net.minecraft.world.phys.Vec3 lastViewCamera = net.minecraft.world.phys.Vec3.ZERO;

    private RenderViewResources() {}

    public static void init() {
        IPCGlobal.CLIENT_CLEANUP_EVENT.register(RenderViewResources::closeAll);
        ClientWorldLoader.CLIENT_DIMENSION_DYNAMIC_REMOVE_EVENT.register(dimension -> {
            List<ClientLevel> removed = VIEWS.keySet().stream()
                .filter(world -> world.dimension() == dimension).toList();
            for (ClientLevel world : removed) {
                closeViews(VIEWS.remove(world));
            }
        });
    }

    public static View acquire(ClientLevel world, int depth) {
        List<View> views = VIEWS.computeIfAbsent(world, ignored -> new ArrayList<>());
        while (views.size() <= depth) {
            views.add(null);
        }
        View view = views.get(depth);
        if (view == null) {
            view = new View(world);
            views.set(depth, view);
            EXTRACTORS.put(view.extractor, view);
        }
        return view;
    }

    public static View forExtractor(LevelExtractor extractor) {
        return EXTRACTORS.get(extractor);
    }

    public static void recordProjection(Matrix4f projection) {
        drawProjection = new Matrix4f(projection);
    }

    public static Matrix4f projection() {
        return new Matrix4f(drawProjection);
    }

    public static void completedView(Matrix4f mvp, net.minecraft.world.phys.Vec3 camera) {
        lastViewMvp = new Matrix4f(mvp);
        lastViewCamera = camera;
    }

    public static Matrix4f lastViewMvp() { return new Matrix4f(lastViewMvp); }
    public static net.minecraft.world.phys.Vec3 lastViewCamera() { return lastViewCamera; }

    public static void propagate(LevelExtractor source, Consumer<LevelExtractor> update) {
        if (EXTRACTORS.containsKey(source)) {
            return;
        }
        for (var entry : VIEWS.entrySet()) {
            if (((IEClientWorld) entry.getKey()).ip_getLevelExtractor() == source) {
                for (View view : entry.getValue()) {
                    if (view != null) {
                        update.accept(view.extractor);
                    }
                }
            }
        }
    }

    public static void invalidate(LevelExtractor source) {
        propagate(source, extractor -> {
            View view = EXTRACTORS.get(extractor);
            view.loaded.clear();
            view.empty.clear();
            extractor.onResourceManagerReload(Minecraft.getInstance().getResourceManager());
            extractor.allChanged();
        });
    }

    public static int cachedViewCount() {
        return EXTRACTORS.size();
    }

    public static List<View> activeViews() {
        return List.copyOf(EXTRACTORS.values());
    }

    public static void resize(int width, int height) {
        for (View view : EXTRACTORS.values()) {
            view.renderer.resize(width, height);
        }
    }

    private static void closeAll() {
        for (List<View> views : VIEWS.values()) {
            closeViews(views);
        }
        VIEWS.clear();
        EXTRACTORS.clear();
        PortalGpuRenderer.close();
    }

    private static void closeViews(List<View> views) {
        for (View view : views) {
            if (view != null) {
                EXTRACTORS.remove(view.extractor);
                Throwable failure = view.closeResources(null);
                if (failure instanceof RuntimeException exception) throw exception;
                if (failure instanceof Error error) throw error;
                if (failure != null) throw new IllegalStateException("Closing portal view", failure);
            }
        }
    }

    public static final class View {
        public final ClientLevel world;
        public LevelRenderer renderer;
        public final LevelRenderState state = new LevelRenderState();
        public LevelExtractor extractor;
        public RenderBuffers buffers;
        public final Camera camera = new Camera();
        public Lightmap lightmap;
        public FogRenderer fog;
        public ProjectionMatrixBuffer projectionBuffer;
        public FeatureRenderDispatcher features;
        public Lighting lighting;
        public LightmapRenderStateExtractor lightExtractor;
        public final LightmapRenderState lightState = new LightmapRenderState();
        private final LongOpenHashSet loaded = new LongOpenHashSet();
        private final LongOpenHashSet empty = new LongOpenHashSet();
        public LongOpenHashSet addedChunks = new LongOpenHashSet();
        public LongOpenHashSet removedChunks = new LongOpenHashSet();
        public LongOpenHashSet addedEmpty = new LongOpenHashSet();
        public LongOpenHashSet removedEmpty = new LongOpenHashSet();

        private View(ClientLevel world) {
            this.world = world;
            Minecraft client = Minecraft.getInstance();
            try {
                buffers = new RenderBuffers(0);
                lightmap = new Lightmap();
                fog = new FogRenderer();
                projectionBuffer = new ProjectionMatrixBuffer("Portal view projection");
                lighting = new Lighting();
                lighting.updateLevel(world.dimensionType().cardinalLightType());
                features = new FeatureRenderDispatcher(buffers, client.getModelManager(), client.getAtlasManager(), client.font, client.gameRenderer.gameRenderState());
                RenderBuffers oldBuffers = client.gameRenderer.renderBuffers();
                var oldFeatures = client.gameRenderer.featureRenderDispatcher();
                try {
                    ((IEMinecraftClient) client).ip_setRenderBuffers(buffers);
                    ((IEGameRenderer_Accessor) client.gameRenderer).ip_setFeatureRenderDispatcher(features);
                    renderer = new LevelRenderer(
                        client.getEntityRenderDispatcher(), client.getBlockEntityRenderDispatcher(),
                        client.getModelManager(), client.getTextureManager(), client.getAtlasManager(),
                        client.getShaderManager(), client.gameRenderer,
                        client.getWindow().getWidth(), client.getWindow().getHeight()
                    );
                }
                finally {
                    ((IEMinecraftClient) client).ip_setRenderBuffers(oldBuffers);
                    ((IEGameRenderer_Accessor) client.gameRenderer).ip_setFeatureRenderDispatcher(oldFeatures);
                }
                ((IEWorldRenderer) renderer).ip_setLevelRenderState(state);
                WorldRendererResources.initializeSecondaryClouds(client, renderer);
                extractor = new LevelExtractor(client, state, renderer);
                extractor.setLevel(world);
                extractor.onResourceManagerReload(client.getResourceManager());
                lightExtractor = new LightmapRenderStateExtractor(client.gameRenderer, client);
            }
            catch (Throwable failure) {
                closeResources(failure);
                throw failure;
            }
        }

        private Throwable closeResources(Throwable failure) {
            List<AutoCloseable> resources = new ArrayList<>();
            if (renderer != null) {
                resources.add(() -> IrisInterface.invoker.closeView(renderer));
                resources.add(renderer);
            }
            if (lightmap != null) resources.add(lightmap);
            if (fog != null) resources.add(fog);
            if (projectionBuffer != null) resources.add(projectionBuffer);
            if (features != null) resources.add(features);
            if (lighting != null) resources.add(lighting);
            if (buffers != null) {
                resources.add(buffers.fixedBufferPack());
                resources.add(buffers);
            }
            for (AutoCloseable resource : resources) {
                try {
                    resource.close();
                }
                catch (Throwable closeFailure) {
                    if (failure == null) failure = closeFailure;
                    else if (closeFailure != failure) failure.addSuppressed(closeFailure);
                }
            }
            return failure;
        }

        /** Never consume the physical world's double-buffered handoff a second time. */
        public void captureChunks() {
            LongOpenHashSet currentLoaded = new LongOpenHashSet();
            LongOpenHashSet currentEmpty = new LongOpenHashSet();
            for (LevelChunk chunk : ((ImmPtlClientChunkMap) world.getChunkSource()).getCopiedChunkList()) {
                currentLoaded.add(chunk.getPos().pack());
                for (int i = 0; i < chunk.getSections().length; i++) {
                    if (chunk.getSections()[i].hasOnlyAir()) {
                        currentEmpty.add(SectionPos.asLong(chunk.getPos().x(), chunk.getMinSectionY() + i, chunk.getPos().z()));
                    }
                }
            }
            addedChunks = difference(currentLoaded, loaded);
            removedChunks = difference(loaded, currentLoaded);
            addedEmpty = difference(currentEmpty, empty);
            removedEmpty = difference(empty, currentEmpty);
            loaded.clear();
            loaded.addAll(currentLoaded);
            empty.clear();
            empty.addAll(currentEmpty);
        }

        public void discoverVisibleSections() {
            if (renderer.viewArea() == null) {
                return;
            }
            var visible = renderer.visibleSections();
            visible.clear();
            var frustum = camera.getCullFrustum();
            var area = renderer.viewArea();
            var center = area.getCameraSectionPos();
            int radius = area.getViewDistance();
            BlockPos.MutableBlockPos origin = new BlockPos.MutableBlockPos();
            for (int x = center.x() - radius; x <= center.x() + radius; x++) {
                for (int z = center.z() - radius; z <= center.z() + radius; z++) {
                    if (!world.getChunkSource().hasChunk(x, z)) continue;
                    for (int y = world.getMinSectionY(); y <= world.getMaxSectionY(); y++) {
                        var section = area.getRenderSectionAt(origin.set(x << 4, y << 4, z << 4));
                        if (section != null && frustum.isVisible(section.getBoundingBox())) {
                            visible.add(section);
                        }
                    }
                }
            }
        }

        private static LongOpenHashSet difference(LongOpenHashSet left, LongOpenHashSet right) {
            LongOpenHashSet result = new LongOpenHashSet(left);
            result.removeAll(right);
            return result;
        }
    }
}
