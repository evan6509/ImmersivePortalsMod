package qouteall.imm_ptl.core.render;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.Lightmap;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.util.profiling.Profiler;
import net.minecraft.client.renderer.SectionBufferBuilderPack;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4fStack;
import qouteall.imm_ptl.core.CHelper;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.IPCGlobal;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.block_manipulation.BlockManipulationClient;
import qouteall.imm_ptl.core.compat.iris_compatibility.IrisInterface;
import qouteall.imm_ptl.core.compat.sodium_compatibility.SodiumInterface;
import qouteall.imm_ptl.core.ducks.IEBlockEntityRenderDispatcher;
import qouteall.imm_ptl.core.ducks.IECamera;
import qouteall.imm_ptl.core.ducks.IEClientWorld;
import qouteall.imm_ptl.core.ducks.IEGameRenderState;
import qouteall.imm_ptl.core.ducks.IEGameRenderer;
import qouteall.imm_ptl.core.ducks.IEMinecraftClient;
import qouteall.imm_ptl.core.ducks.IEParticleManager;
import qouteall.imm_ptl.core.ducks.IEWorldRenderer;
import qouteall.imm_ptl.core.miscellaneous.IPVanillaCopy;
import qouteall.imm_ptl.core.mixin.client.render.IERenderSystem;
import qouteall.imm_ptl.core.mixin.client.render.IESectionRenderDispatcher;
import qouteall.imm_ptl.core.mixin.client.accessor.IEGameRenderer_Accessor;
import qouteall.imm_ptl.core.render.context_management.DimensionRenderHelper;
import qouteall.imm_ptl.core.render.context_management.FogRendererContext;
import qouteall.imm_ptl.core.render.context_management.PortalRendering;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;

import java.util.Stack;
import java.util.function.Consumer;

@Environment(EnvType.CLIENT)
public class MyGameRenderer {
    public static final Minecraft client = Minecraft.getInstance();
    
    // portal rendering and outer world rendering uses different buffer builder storages
    private static final Stack<RenderBuffers> secondaryRenderBuffers = new Stack<>();
    private static int usingRenderBuffersObjectNum = 0;
    
    // the vanilla visibility sections discovery code is multithreaded
    // when the player teleports through a portal, on the first frame it will not work normally
    // so use IP's non-multi-threaded algorithm at the first frame
    public static int vanillaTerrainSetupOverride = 0;
    
    public static boolean enablePortalCaveCulling = true;
    
    public static void init() {
        IPCGlobal.CLIENT_CLEANUP_EVENT.register(() -> {
            try (RestorationScope cleanup = new RestorationScope()) {
                while (!secondaryRenderBuffers.isEmpty()) {
                    RenderBuffers buffers = secondaryRenderBuffers.pop();
                    cleanup.restoreWith(buffers::close);
                }
            }
        });
    }
    
    private static RenderBuffers acquireRenderBuffersObject() {
        RenderBuffers result = secondaryRenderBuffers.isEmpty()
            ? new RenderBuffers(0) : secondaryRenderBuffers.pop();
        // Construction can fail; only count buffers that were actually acquired.
        usingRenderBuffersObjectNum++;
        return result;
    }
    
    private static void returnRenderBuffersObject(RenderBuffers renderBuffers) {
        secondaryRenderBuffers.push(renderBuffers);
        usingRenderBuffersObjectNum--;
    }
    
    public static void renderWorldNew(
        WorldRenderInfo worldRenderInfo,
        Consumer<Runnable> invokeWrapper
    ) {
        try (RenderInfoScope ignored = new RenderInfoScope(worldRenderInfo)) {
            switchAndRenderTheWorld(
                worldRenderInfo.world,
                worldRenderInfo.cameraPos,
                worldRenderInfo.cameraPos,
                invokeWrapper,
                worldRenderInfo.renderDistance,
                worldRenderInfo.doRenderHand
            );
        }
    }
    
    private static void switchAndRenderTheWorld(
        ClientLevel newWorld,
        Vec3 thisTickCameraPos,
        Vec3 lastTickCameraPos,
        Consumer<Runnable> invokeWrapper,
        int renderDistance,
        boolean doRenderHand
    ) {
        ResourceKey<Level> newDimension = newWorld.dimension();
        LevelRenderer worldRenderer = ClientWorldLoader.getWorldRenderer(newDimension);
        DimensionRenderHelper helper =
            ClientWorldLoader.getDimensionRenderHelper(newDimension);
        IEGameRenderer ieGameRenderer = (IEGameRenderer) client.gameRenderer;
        IEMinecraftClient ieClient = (IEMinecraftClient) client;
        IEWorldRenderer ieWorldRenderer = (IEWorldRenderer) worldRenderer;
        IEParticleManager ieParticleManager = (IEParticleManager) client.particleEngine;
        var gameRenderState = client.gameRenderer.gameRenderState();
        var entityDispatcher = client.getEntityRenderDispatcher();
        var blockEntityDispatcher = client.getBlockEntityRenderDispatcher();
        var sodiumInvoker = SodiumInterface.invoker;
        var irisInvoker = IrisInterface.invoker;

        // Snapshot before changing any owner. A scope may itself be nested inside
        // another temporary view, so the entry state is not necessarily the player world.
        ClientLevel oldWorld = client.level;
        LevelRenderer oldWorldRenderer = client.levelRenderer;
        LevelExtractor oldLevelExtractor = client.levelExtractor;
        LevelRenderState oldLevelRenderState = gameRenderState.levelRenderState;
        Lightmap oldLightmap = ieGameRenderer.ip_getLightmapTextureManager();
        var player = client.player;
        boolean oldNoClip = player.noPhysics;
        boolean oldSmartCull = client.smartCull;
        HitResult oldCrosshairTarget = client.hitResult;
        var oldCrosshairPickEntity = client.crosshairPickEntity;
        Camera oldCamera = client.gameRenderer.mainCamera();
        ClientLevel oldParticleWorld = ieParticleManager.ip_getWorld();
        Camera oldDispatcherCamera = entityDispatcher.camera;
        var oldDispatcherTarget = entityDispatcher.crosshairPickEntity;
        Vec3 oldBlockEntityCameraPos =
            ((IEBlockEntityRenderDispatcher) blockEntityDispatcher).ip_getCameraPos();
        ObjectArrayList<SectionRenderDispatcher.RenderSection> oldChunkInfoList =
            worldRenderer.visibleSections();
        RenderBuffers oldRenderBuffers = ieWorldRenderer.ip_getRenderBuffers();
        RenderBuffers oldClientRenderBuffers = client.gameRenderer.renderBuffers();
        SectionRenderDispatcher sectionDispatcher = worldRenderer.sectionRenderDispatcher();
        SectionBufferBuilderPack oldFixedBuffers = sectionDispatcher == null ? null :
            ((IESectionRenderDispatcher) sectionDispatcher).ip_getFixedBuffers();
        Matrix4fStack oldModelViewStack = IERenderSystem.ip_getModelViewStack();
        Vec3 oldFogColor = FogRendererContext.getCurrentFogColor();
        Object irisPipeline = irisInvoker.getPipeline(worldRenderer);
        LevelExtractor newLevelExtractor = ((IEClientWorld) newWorld).ip_getLevelExtractor();
        if (newLevelExtractor == null) {
            throw new IllegalStateException("Destination world has no level extractor");
        }
        LevelRenderState newLevelRenderState = ieWorldRenderer.ip_getLevelRenderState();
        Camera newCamera = new Camera();
        IECamera ieNewCamera = (IECamera) newCamera;
        ieNewCamera.ip_resetState(thisTickCameraPos, newWorld);
        ieNewCamera.portal_setFocusedEntity(oldCamera.entity());
        ieNewCamera.ip_setRotation(oldCamera.yRot(), oldCamera.xRot());
        ieNewCamera.ip_setCameraY(
            ((IECamera) oldCamera).ip_getCameraY(),
            ((IECamera) oldCamera).ip_getLastCameraY()
        );
        newCamera.attributeProbe().tick(newWorld, thisTickCameraPos);

        CHelper.checkGlError();
        try (RestorationScope restoration = new RestorationScope()) {
            restoration.restoreWith(() -> client.smartCull = oldSmartCull);
            restoration.restoreWith(() -> entityDispatcher.prepare(
                oldDispatcherCamera, oldDispatcherTarget
            ));
            restoration.restoreWith(() -> blockEntityDispatcher.prepare(oldBlockEntityCameraPos));
            restoration.restoreWith(() -> client.crosshairPickEntity = oldCrosshairPickEntity);
            restoration.restoreWith(() -> client.hitResult = oldCrosshairTarget);
            restoration.restoreWith(() -> ieParticleManager.ip_setWorld(oldParticleWorld));
            restoration.restoreWith(() -> player.noPhysics = oldNoClip);
            restoration.restoreWith(() -> ieGameRenderer.ip_setCamera(oldCamera));
            restoration.restoreWith(() -> ieGameRenderer.ip_setLightmapTextureManager(oldLightmap));
            restoration.restoreWith(() -> ieClient.ip_setWorldRenderer(oldWorldRenderer));
            restoration.restoreWith(() -> client.level = oldWorld);
            restoration.restoreWith(() -> ieClient.ip_setLevelExtractor(oldLevelExtractor));
            restoration.restoreWith(() -> ((IEGameRenderState) gameRenderState)
                .ip_setLevelRenderState(oldLevelRenderState));

            if (!enablePortalCaveCulling || !PortalRendering.shouldEnableSodiumCaveCulling()) {
                client.smartCull = false;
            }
            ieClient.ip_setWorldRenderer(worldRenderer);
            client.level = newWorld;
            ieClient.ip_setLevelExtractor(newLevelExtractor);
            ((IEGameRenderState) gameRenderState).ip_setLevelRenderState(newLevelRenderState);
            ieGameRenderer.ip_setLightmapTextureManager(helper.lightmapTexture);
            player.noPhysics = true;
            ieParticleManager.ip_setWorld(newWorld);
            ieGameRenderer.ip_setCamera(newCamera);
            if (BlockManipulationClient.remotePointedDim == newDimension) {
                client.hitResult = BlockManipulationClient.remoteHitResult;
            }
            if (!PortalRendering.shouldRenderHitResult()) {
                client.hitResult = null;
            }
            entityDispatcher.prepare(newCamera, client.crosshairPickEntity);
            blockEntityDispatcher.prepare(thisTickCameraPos);

            ObjectArrayList<SectionRenderDispatcher.RenderSection> newChunkInfoList =
                VisibleSectionDiscovery.takeList();
            restoration.restoreWith(() -> VisibleSectionDiscovery.returnList(newChunkInfoList));
            restoration.restoreWith(() -> ieWorldRenderer.portal_setChunkInfoList(oldChunkInfoList));
            ieWorldRenderer.portal_setChunkInfoList(newChunkInfoList);

            // A same-dimension push/pop shares one context record, so restore the
            // entry color explicitly as well as balancing the dimension stack.
            restoration.restoreWith(() -> FogRendererContext.restoreFogColor(oldFogColor));
            FogRendererContext.swappingManager.pushSwapping(newDimension);
            restoration.restoreWith(FogRendererContext.swappingManager::popSwapping);

            RenderBuffers newRenderBuffers = IPGlobal.useSecondaryEntityVertexConsumer
                ? acquireRenderBuffersObject() : null;
            if (newRenderBuffers != null) {
                restoration.restoreWith(() -> returnRenderBuffersObject(newRenderBuffers));
            }
            restoration.restoreWith(() -> ieClient.ip_setRenderBuffers(oldClientRenderBuffers));
            restoration.restoreWith(() -> ieWorldRenderer.ip_setRenderBuffers(oldRenderBuffers));
            if (sectionDispatcher != null) {
                restoration.restoreWith(() -> ((IESectionRenderDispatcher) sectionDispatcher)
                    .ip_setFixedBuffers(oldFixedBuffers));
            }
            if (newRenderBuffers != null) {
                ieClient.ip_setRenderBuffers(newRenderBuffers);
                if (sectionDispatcher != null) {
                    ieWorldRenderer.ip_setRenderBuffers(newRenderBuffers);
                    ((IESectionRenderDispatcher) sectionDispatcher)
                        .ip_setFixedBuffers(newRenderBuffers.fixedBufferPack());
                }
                // A cold renderer retains its owned terrain buffers. If its lazy
                // dispatcher is created here, it must not retain a borrowed pool.
            }

            Object newSodiumContext = sodiumInvoker.createNewContext(renderDistance);
            sodiumInvoker.switchContextWithCurrentWorldRenderer(newSodiumContext);
            // This must run while the destination renderer is still installed.
            restoration.restoreWith(() -> sodiumInvoker
                .switchContextWithCurrentWorldRenderer(newSodiumContext));

            restoration.restoreWith(() -> IERenderSystem.ip_setModelViewStack(oldModelViewStack));
            IERenderSystem.ip_setModelViewStack(new Matrix4fStack(16));
            restoration.restoreWith(() -> irisInvoker.setPipeline(worldRenderer, irisPipeline));
            irisInvoker.setPipeline(worldRenderer, null);

            invokeWrapper.accept(() -> {
                try (var zone = Profiler.get().zone("render_portal_content")) {
                    renderExtractedView(newWorld);
                }
            });
        }
        CHelper.checkGlError();
    }

    private static void renderExtractedView(ClientLevel world) {
        RenderViewResources.View view = RenderViewResources.acquire(world, WorldRenderInfo.getRenderingLayer());
        var renderer = client.gameRenderer;
        var ieRenderer = (IEGameRenderer) renderer;
        var ieClient = (IEMinecraftClient) client;
        var gameState = (IEGameRenderState) renderer.gameRenderState();
        var oldRenderer = client.levelRenderer;
        var oldExtractor = client.levelExtractor;
        var oldState = renderer.gameRenderState().levelRenderState;
        var oldBuffers = renderer.renderBuffers();
        var oldCamera = renderer.mainCamera();
        var oldLightmap = ieRenderer.ip_getLightmapTextureManager();
        var oldProjection = RenderViewResources.projection();
        var accessor = (IEGameRenderer_Accessor) renderer;
        var oldFogRenderer = accessor.ip_getFogRenderer();
        var oldProjectionBuffer = accessor.ip_getLevelProjectionBuffer();
        var oldFeatures = renderer.featureRenderDispatcher();
        var oldLighting = renderer.lighting();
        var oldGpuProjection = RenderSystem.getProjectionMatrixBuffer();
        var oldProjectionType = RenderSystem.getProjectionType();
        var oldGpuFog = RenderSystem.getShaderFog();
        var oldGpuLights = RenderSystem.getShaderLights();
        var delta = client.getDeltaTracker();
        try (RestorationScope restore = new RestorationScope()) {
            restore.restoreWith(() -> RenderViewResources.recordProjection(oldProjection));
            restore.restoreWith(() -> RenderSystem.setProjectionMatrix(oldGpuProjection, oldProjectionType));
            restore.restoreWith(() -> RenderSystem.setShaderFog(oldGpuFog));
            restore.restoreWith(() -> RenderSystem.setShaderLights(oldGpuLights));
            restore.restoreWith(() -> accessor.ip_setFogRenderer(oldFogRenderer));
            restore.restoreWith(() -> accessor.ip_setLevelProjectionBuffer(oldProjectionBuffer));
            restore.restoreWith(() -> accessor.ip_setFeatureRenderDispatcher(oldFeatures));
            restore.restoreWith(() -> accessor.ip_setLighting(oldLighting));
            restore.restoreWith(() -> ieRenderer.ip_setLightmapTextureManager(oldLightmap));
            restore.restoreWith(() -> ieRenderer.ip_setCamera(oldCamera));
            restore.restoreWith(() -> ieClient.ip_setRenderBuffers(oldBuffers));
            restore.restoreWith(() -> gameState.ip_setLevelRenderState(oldState));
            restore.restoreWith(() -> ieClient.ip_setLevelExtractor(oldExtractor));
            restore.restoreWith(() -> ieClient.ip_setWorldRenderer(oldRenderer));
            ieClient.ip_setWorldRenderer(view.renderer);
            accessor.ip_setFogRenderer(view.fog);
            accessor.ip_setLevelProjectionBuffer(view.projectionBuffer);
            accessor.ip_setFeatureRenderDispatcher(view.features);
            accessor.ip_setLighting(view.lighting);
            ieClient.ip_setLevelExtractor(view.extractor);
            gameState.ip_setLevelRenderState(view.state);
            ieClient.ip_setRenderBuffers(view.buffers);
            ieRenderer.ip_setCamera(view.camera);
            ieRenderer.ip_setLightmapTextureManager(view.lightmap);
            Object irisContext = IrisInterface.invoker.beginView(world, view.renderer);
            restore.restoreWith(() -> IrisInterface.invoker.endView(irisContext));
            var ieCamera = (IECamera) view.camera;
            ieCamera.ip_resetState(WorldRenderInfo.getCameraPos(), world);
            ieCamera.portal_setFocusedEntity(oldCamera.entity());
            ieCamera.ip_setCameraY(((IECamera) oldCamera).ip_getCameraY(), ((IECamera) oldCamera).ip_getLastCameraY());
            view.camera.update(delta);
            view.camera.attributeProbe().tick(world, view.camera.position());
            float partial = delta.getGameTimeDeltaPartialTick(false);
            ((IEGameRenderer_Accessor) renderer).ip_extractCamera(delta, partial, view.camera.getCameraEntityPartialTicks(delta));
            view.captureChunks();
            view.discoverVisibleSections();
            view.extractor.extract(delta, view.camera, partial);
            view.discoverVisibleSections();
            if (Boolean.getBoolean("immptl.clientSmoke.audit_render") && PortalGpuRenderer.drawCount % 30 == 0) {
                org.slf4j.LoggerFactory.getLogger("PortalGpuAudit").info(
                    "View camera={} visible={} compiled={} dirty={} chunks={} cameraState={} projection={}",
                    view.camera.position(), view.renderer.visibleSections().size(),
                    view.renderer.visibleSections().stream().filter(section -> section.getSectionMesh().hasRenderableLayers()).count(),
                    view.state.sectionUpdateRenderStates.size(), view.addedChunks.size(), view.state.cameraRenderState.pos, view.state.cameraRenderState.projectionMatrix);
            }
            view.lightExtractor.tick();
            view.lightExtractor.extract(view.lightState, partial);
            view.lightmap.render(view.lightState);
            restore.restoreWith(view.buffers::endFrame);
            restore.restoreWith(view.fog::endFrame);
            restore.restoreWith(view.renderer::endFrame);
            renderer.renderLevel(delta);
            RenderViewResources.completedView(new org.joml.Matrix4f(RenderViewResources.projection()).mul(view.state.cameraRenderState.viewRotationMatrix), view.camera.position());
        }
    }

    private static final class RenderInfoScope implements AutoCloseable {
        private RenderInfoScope(WorldRenderInfo info) {
            WorldRenderInfo.pushRenderInfo(info);
        }

        @Override
        public void close() {
            WorldRenderInfo.popRenderInfo();
        }
    }

    /** Restores in reverse order and retains all recovery failures as suppressed exceptions. */
    private static final class RestorationScope implements AutoCloseable {
        private final Stack<Runnable> restorations = new Stack<>();

        private void restoreWith(Runnable action) {
            restorations.push(action);
        }

        @Override
        public void close() {
            Throwable failure = null;
            while (!restorations.isEmpty()) {
                try {
                    restorations.pop().run();
                }
                catch (Throwable t) {
                    if (failure == null) {
                        failure = t;
                    }
                    else if (failure != t) {
                        failure.addSuppressed(t);
                    }
                }
            }
            if (failure instanceof RuntimeException exception) {
                throw exception;
            }
            if (failure instanceof Error error) {
                throw error;
            }
            if (failure != null) {
                throw new AssertionError(failure);
            }
        }
    }

    /**
     * {@link LevelRenderer#renderLevel}
     */
    @IPVanillaCopy
    public static void resetFogState() {
        Camera camera = client.gameRenderer.mainCamera();
        float g = client.options.getEffectiveRenderDistance();
        
        Vec3 cameraPos = camera.position();
        double x = cameraPos.x();
        double y = cameraPos.y();
        
        boolean isFoggy = client.gui.hud.getBossOverlay().shouldCreateWorldFog();
        
//        FogRenderer.setupFog(camera, FogRenderer.FogMode.WORLD.ordinal(), client.getDeltaTracker(), g, client.level);
//        FogRenderer.levelFogColor();
    }
    
    public static void updateFogColor() {
//        TODO: MC 26.2 - FogRenderer.setupColor removed
    }
    
    /**
     * {@link LevelRenderer#renderLevel}
     */
    @IPVanillaCopy
    public static void resetDiffuseLighting() {
//        TODO: MC 26.2 - DimensionEffects removed, Lighting API changed
    }
    
    
}
