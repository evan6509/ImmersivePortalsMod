package qouteall.imm_ptl.core.mixin.client.render;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.Lightmap;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;
import net.minecraft.util.profiling.Profiler;
import net.minecraft.world.effect.MobEffects;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.IPCGlobal;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.ducks.IEGameRenderer;
import qouteall.imm_ptl.core.miscellaneous.IPVanillaCopy;
import qouteall.imm_ptl.core.portal.animation.ClientPortalAnimationManagement;
import qouteall.imm_ptl.core.portal.animation.StableClientTimer;
import qouteall.imm_ptl.core.render.CrossPortalViewRendering;
import qouteall.imm_ptl.core.render.GuiPortalRendering;
import qouteall.imm_ptl.core.render.MyRenderHelper;
import qouteall.imm_ptl.core.render.SinglePortalView;
import qouteall.imm_ptl.core.render.context_management.RenderStates;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;
import qouteall.imm_ptl.core.render.renderer.PortalRenderer;
import qouteall.imm_ptl.core.teleportation.ClientTeleportationManager;

@Mixin(GameRenderer.class)
public abstract class MixinGameRenderer implements IEGameRenderer {
    @Shadow
    @Final
    @Mutable
    private Lightmap lightmap;
    @Shadow
    @Final
    @Mutable
    private Camera mainCamera;
    
    @Shadow
    @Final
    private Minecraft minecraft;
    
    @Inject(method = "extract", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LightmapRenderStateExtractor;extract(Lnet/minecraft/client/renderer/state/LightmapRenderState;F)V"))
    private void ip_extractPortal(DeltaTracker delta, boolean advance, CallbackInfo ci) {
        SinglePortalView.beforeExtraction();
    }

    @Shadow
    private void bobHurt(CameraRenderState camera, PoseStack poseStack) {
        throw new AssertionError();
    }

    @Shadow
    private void bobView(CameraRenderState camera, PoseStack poseStack) {
        throw new AssertionError();
    }

    @Shadow
    private float spinningEffectTime;

    @Shadow
    private float spinningEffectSpeed;

    /** {@link GameRenderer#renderLevel} */
    @IPVanillaCopy
    @Override
    public Matrix4f ip_getViewEffects(CameraRenderState camera, float worldPartialTicks) {
        var options = ((GameRenderer) (Object) this).gameRenderState().optionsRenderState;
        PoseStack bobStack = new PoseStack();
        bobHurt(camera, bobStack);
        if (options.bobView) {
            bobView(camera, bobStack);
        }
        Matrix4f result = new Matrix4f(bobStack.last().pose());
        float portalIntensity = Mth.lerp(
            worldPartialTicks, minecraft.player.oPortalEffectIntensity, minecraft.player.portalEffectIntensity);
        float nauseaIntensity = minecraft.player.getEffectBlendFactor(MobEffects.NAUSEA, worldPartialTicks);
        float intensity = Math.max(portalIntensity, nauseaIntensity)
            * (options.screenEffectScale * options.screenEffectScale);
        if (intensity > 0) {
            float skew = 5 / (intensity * intensity + 5) - intensity * 0.04f;
            skew *= skew;
            Vector3f axis = new Vector3f(0, Mth.SQRT_OF_TWO / 2, Mth.SQRT_OF_TWO / 2);
            float angle = (spinningEffectTime + worldPartialTicks * spinningEffectSpeed) * (float) (Math.PI / 180);
            result.rotate(angle, axis);
            result.scale(1 / skew, 1, 1);
            result.rotate(-angle, axis);
        }
        return result;
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void ip_closePortalView(CallbackInfo ci) {
        SinglePortalView.cleanUp();
    }

    @Override
    public void ip_prepareFrame(DeltaTracker deltaTracker, boolean renderWorldIn) {
        Profiler.get().push("ip_pre_total_render");
        IPGlobal.PRE_TOTAL_RENDER_TASK_LIST.processTasks();
        Profiler.get().pop();
        if (minecraft.level == null || !renderWorldIn || !minecraft.isGameLoadFinished()) {
            return;
        }
        Profiler.get().push("ip_pre_render");
        // Note do not use delta tick. use partial tick.
        float partialTick = deltaTracker.getGameTimeDeltaPartialTick(true);
        RenderStates.updatePreRenderInfo(partialTick);
        StableClientTimer.update(
            minecraft.level.getGameTime(), partialTick
        );
        ClientPortalAnimationManagement.update(); // must update before teleportation
        ClientTeleportationManager.manageTeleportation(false);
        IPGlobal.PRE_GAME_RENDER_EVENT.invoker().run();
        if (IPCGlobal.earlyRemoteUpload) {
            MyRenderHelper.earlyRemoteUpload();
        }
        Profiler.get().pop();
        
        RenderStates.frameIndex++;
    }
    
    //before rendering world (not triggered when rendering portal)
    @Inject(
        method = "render",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;)V"
        )
    )
    private void onBeforeRenderingCenter(
        DeltaTracker deltaTracker, boolean bl, CallbackInfo ci
    ) {
        PortalRenderer.switchToCorrectRenderer();
        
        IPCGlobal.renderer.prepareRendering();
    }
    
    //after rendering world (not triggered when rendering portal)
    @Inject(
        method = "render",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;)V",
            shift = At.Shift.AFTER
        )
    )
    private void onAfterRenderingCenter(
        DeltaTracker deltaTracker, boolean bl, CallbackInfo ci
    ) {
        IPCGlobal.renderer.finishRendering();
        
        RenderStates.onTotalRenderEnd();
        
        GuiPortalRendering._onGameRenderEnd();
        
        if (IPCGlobal.lateClientLightUpdate) {
            Profiler.get().push("ip_late_update_light");
            MyRenderHelper.lateUpdateLight();
            Profiler.get().pop();
        }
    }
    
    //special rendering in third person view
    @Redirect(
        method = "render",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;)V"
        )
    )
    private void redirectRenderingWorld(
        GameRenderer gameRenderer, DeltaTracker deltaTracker
    ) {
        if (CrossPortalViewRendering.renderCrossPortalView()) {
            return;
        }
        
        gameRenderer.renderLevel(deltaTracker);
    }
    
    @Inject(method = "renderLevel", at = @At("TAIL"))
    private void onRenderCenterEnded(
        DeltaTracker deltaTracker, CallbackInfo ci
    ) {
        IPCGlobal.renderer.onHandRenderingEnded();
    }
    
    @WrapOperation(
        method = "renderLevel",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;render(Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;Lnet/minecraft/client/DeltaTracker;ZLnet/minecraft/client/renderer/state/level/CameraRenderState;Lorg/joml/Matrix4fc;Lcom/mojang/blaze3d/buffers/GpuBufferSlice;Lorg/joml/Vector4f;Z)V"
        )
    )
    private void wrapRenderLevel(
        LevelRenderer instance, GraphicsResourceAllocator allocator, DeltaTracker deltaTracker,
        boolean renderBlockOutline, CameraRenderState camera, Matrix4fc modelView,
        GpuBufferSlice fog, Vector4f fogColor, boolean renderSky, Operation<Void> original
    ) {
        original.call(
            instance, allocator, deltaTracker, renderBlockOutline, camera, modelView,
            fog, fogColor, renderSky && (!WorldRenderInfo.isRendering() || WorldRenderInfo.getTopRenderInfo().doRenderSky)
        );
        
        IPCGlobal.renderer.onBeforeHandRendering(new Matrix4f(modelView));
    }

    @WrapWithCondition(method = "renderLevel", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/CommandEncoder;clearDepthTexture(Lcom/mojang/blaze3d/textures/GpuTexture;D)V"))
    private boolean ip_keepPortalDepth(CommandEncoder encoder, GpuTexture texture, double depth) {
        return !WorldRenderInfo.isRendering() || WorldRenderInfo.getTopRenderInfo().doRenderHand;
    }

    @WrapWithCondition(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ScreenEffectRenderer;submit(ZZFLnet/minecraft/client/renderer/SubmitNodeCollector;Z)V"))
    private boolean ip_noScreenEffectsInPortal(ScreenEffectRenderer effects, boolean firstPerson, boolean sleeping, float partial, SubmitNodeCollector collector, boolean hidden) {
        return !WorldRenderInfo.isRendering();
    }
    
    //resize all world renderers when resizing window
    @Inject(method = "Lnet/minecraft/client/renderer/GameRenderer;resize(II)V", at = @At("RETURN"))
    private void onOnResized(int int_1, int int_2, CallbackInfo ci) {
        for (var view : qouteall.imm_ptl.core.render.PortalViewState.liveViews()) {
            view.renderer.resize(int_1, int_2);
        }
        if (ClientWorldLoader.getIsInitialized()) {
            ClientWorldLoader.WORLD_RENDERER_MAP.values().stream()
                .filter(
                    worldRenderer -> worldRenderer != minecraft.levelRenderer
                )
                .forEach(
                    worldRenderer -> worldRenderer.resize(int_1, int_2)
                );
        }
    }
    
    @Unique
    private boolean ip_renderingHand;

    @WrapOperation(
        method = "renderLevel",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;renderItemInHand(Lnet/minecraft/client/renderer/state/level/CameraRenderState;FLorg/joml/Matrix4fc;)V"
        )
    )
    private void ip_renderHand(
        GameRenderer renderer, CameraRenderState camera, float partialTick,
        Matrix4fc modelView, Operation<Void> original
    ) {
        if (!ip_getDoRenderHand()) {
            return;
        }
        boolean previous = ip_renderingHand;
        ip_renderingHand = true;
        try {
            original.call(renderer, camera, partialTick, modelView);
        }
        finally {
            ip_renderingHand = previous;
        }
    }

    @Inject(method = "bobView", at = @At("HEAD"), cancellable = true)
    private void ip_checkViewBobbing(
        CameraRenderState camera, PoseStack poseStack, CallbackInfo ci
    ) {
        if (!WorldRenderInfo.isViewBobbingEnabled()) {
            ci.cancel();
        }
    }
    
    // not using ModifyArgs because ModifyArgs seems broken on Forge
    @ModifyArg(
        method = "bobView",
        at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V"),
        index = 0
    )
    private float modifyBobViewTranslateX(float f) {
        if (ip_renderingHand) {
            return f;
        }
        else {
            return (float) (f * RenderStates.getViewBobbingOffsetMultiplier());
        }
    }
    
    @ModifyArg(
        method = "bobView",
        at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V"),
        index = 1
    )
    private float modifyBobViewTranslateY(float f) {
        if (ip_renderingHand) {
            return f;
        }
        else {
            return (float) (f * RenderStates.getViewBobbingOffsetMultiplier());
        }
    }
    
    @ModifyArg(
        method = "bobView",
        at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V"),
        index = 2
    )
    private float modifyBobViewTranslateZ(float f) {
        if (ip_renderingHand) {
            return f;
        }
        else {
            return (float) (f * RenderStates.getViewBobbingOffsetMultiplier());
        }
    }
    @Override
    public Lightmap ip_getLightmapTextureManager() {
        return lightmap;
    }

    @Override
    public void ip_setLightmapTextureManager(Lightmap manager) {
        lightmap = manager;
    }
    
    @Override
    public boolean ip_getDoRenderHand() {
        return !WorldRenderInfo.isRendering() || WorldRenderInfo.getTopRenderInfo().doRenderHand;
    }
    
    @Override
    public void ip_setCamera(Camera camera_) {
        mainCamera = camera_;
    }
    
    @Override
    public void ip_setIsRenderingPanorama(boolean cond) {
        if (cond) {
            mainCamera.enablePanoramicMode();
        }
        else {
            mainCamera.disablePanoramicMode();
        }
    }
    
}
