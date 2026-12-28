package qouteall.imm_ptl.core.mixin.client.render;

import net.minecraft.core.BlockPos;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import qouteall.imm_ptl.core.render.context_management.PortalRendering;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.SectionOcclusionGraph;
import com.mojang.blaze3d.vertex.PoseStack;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.ducks.IEWorldRenderer;
import qouteall.imm_ptl.core.render.CrossPortalEntityRenderer;
import qouteall.imm_ptl.core.render.SinglePortalView;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;
import qouteall.imm_ptl.core.IPCGlobal;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import org.joml.Matrix4f;

import java.util.Objects;

@Mixin(LevelRenderer.class)
public abstract class MixinLevelRenderer implements IEWorldRenderer {
    @Shadow
    @Final
    private EntityRenderDispatcher entityRenderDispatcher;

    @Shadow @Final @Mutable
    private net.minecraft.client.renderer.feature.FeatureRenderDispatcher featureRenderDispatcher;

    @Override
    public net.minecraft.client.renderer.feature.FeatureRenderDispatcher ip_getFeatureDispatcher() {
        return featureRenderDispatcher;
    }

    @Override
    public void ip_setFeatureDispatcher(net.minecraft.client.renderer.feature.FeatureRenderDispatcher dispatcher) {
        featureRenderDispatcher = dispatcher;
    }


    @Shadow
    @Final
    @Mutable
    private RenderBuffers renderBuffers;

    @Shadow
    @Final
    @Mutable
    private ObjectArrayList<SectionRenderDispatcher.RenderSection> visibleSections;

    @Shadow
    @Final
    @Mutable
    private LevelRenderState levelRenderState;

    @Shadow
    @Final
    @Mutable
    private ObjectArrayList<SectionRenderDispatcher.RenderSection> nearbyVisibleSections;

    @Shadow
    @Final
    @Mutable
    private SectionOcclusionGraph sectionOcclusionGraph;

    @Shadow private ViewArea viewArea;
    @Shadow private SectionRenderDispatcher sectionRenderDispatcher;
    @Shadow private BlockPos lastTranslucentSortBlockPos;
    @Shadow private int translucencyResortIterationIndex;

    @Override
    public void ip_swapTerrain(LevelRenderer otherRenderer) {
        // These belong together: the dispatcher reports finished meshes to its graph, and
        // the graph and both lists refer to sections of the view area.
        MixinLevelRenderer other = (MixinLevelRenderer) (Object) otherRenderer;
        var graph = sectionOcclusionGraph;
        sectionOcclusionGraph = other.sectionOcclusionGraph;
        other.sectionOcclusionGraph = graph;
        var area = viewArea;
        viewArea = other.viewArea;
        other.viewArea = area;
        var dispatcher = sectionRenderDispatcher;
        sectionRenderDispatcher = other.sectionRenderDispatcher;
        other.sectionRenderDispatcher = dispatcher;
        var visible = visibleSections;
        visibleSections = other.visibleSections;
        other.visibleSections = visible;
        var nearby = nearbyVisibleSections;
        nearbyVisibleSections = other.nearbyVisibleSections;
        other.nearbyVisibleSections = nearby;
        var sortPos = lastTranslucentSortBlockPos;
        lastTranslucentSortBlockPos = other.lastTranslucentSortBlockPos;
        other.lastTranslucentSortBlockPos = sortPos;
        int sortIndex = translucencyResortIterationIndex;
        translucencyResortIterationIndex = other.translucencyResortIterationIndex;
        other.translucencyResortIterationIndex = sortIndex;
    }

    @ModifyArg(method = "render", index = 0, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/LevelRenderer;repositionCamera(Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V"))
    private CameraRenderState ip_boxViewArea(CameraRenderState camera) {
        return ip_terrainCamera(camera);
    }

    @ModifyArg(method = "render", index = 0, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/SectionOcclusionGraph;update(Lnet/minecraft/client/renderer/state/level/CameraRenderState;ILnet/minecraft/client/renderer/state/level/ChunkLoadingRenderState;)V"))
    private CameraRenderState ip_boxOcclusionGraph(CameraRenderState camera) {
        return ip_terrainCamera(camera);
    }

    // The graph retains the state for an asynchronous traversal. Never mutate
    // the draw camera or depend on the portal stack from that worker.
    @org.spongepowered.asm.mixin.Unique
    private static CameraRenderState ip_terrainCamera(CameraRenderState camera) {
        var center = PortalRendering.boxTerrainCenter();
        if (center == null) return camera;
        var terrain = new CameraRenderState();
        terrain.pos = center;
        terrain.blockPos = BlockPos.containing(center);
        terrain.cullFrustum.set(camera.cullFrustum);
        terrain.isFrustumCaptured = camera.isFrustumCaptured;
        terrain.smartCull = false;
        return terrain;
    }

    @WrapOperation(method = "lambda$addMainPass$0", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;executeSolid()V"))
    private void ip_portalsBeforeTranslucency(FeatureRenderDispatcher.PreparedFrame frame, Operation<Void> original) {
        original.call(frame);
        if (!WorldRenderInfo.isRendering()) {
            // Water, glass and particles in front of a portal must blend over its view.
            SinglePortalView.composite();
        }
        IPCGlobal.renderer.onBeforeTranslucentRendering(new Matrix4f(RenderSystem.getModelViewStack()));
    }

    @Inject(method = "submitEntities", at = @At("RETURN"))
    private void ip_submitEntityProjections(PoseStack stack, LevelRenderState state, SubmitNodeCollector collector, CallbackInfo ci) {
        CrossPortalEntityRenderer.submitEntityProjections(stack, collector);
    }

    @Override
    public void ip_myRenderEntity(
        Entity entity,
        double cameraX,
        double cameraY,
        double cameraZ,
        float partialTick,
        PoseStack matrixStack,
        SubmitNodeCollector collector
    ) {
        EntityRenderState state = entityRenderDispatcher.extractEntity(entity, partialTick);
        entityRenderDispatcher.submit(
            state, levelRenderState.cameraRenderState,
            state.x - cameraX, state.y - cameraY, state.z - cameraZ,
            matrixStack, collector
        );
    }

    @Override
    public RenderBuffers ip_getRenderBuffers() {
        return renderBuffers;
    }

    @Override
    public void ip_setRenderBuffers(RenderBuffers arg) {
        renderBuffers = Objects.requireNonNull(arg);
    }

    @Override
    public void portal_setChunkInfoList(ObjectArrayList<SectionRenderDispatcher.RenderSection> arg) {
        visibleSections = Objects.requireNonNull(arg);
    }

    @Override
    public LevelRenderState ip_getLevelRenderState() {
        return levelRenderState;
    }

    @Override
    public void ip_setLevelRenderState(LevelRenderState state) {
        levelRenderState = Objects.requireNonNull(state);
    }
}
