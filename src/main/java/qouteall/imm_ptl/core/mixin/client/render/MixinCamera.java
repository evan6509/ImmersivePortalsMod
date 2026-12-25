package qouteall.imm_ptl.core.mixin.client.render;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.Projection;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.ducks.IECamera;
import qouteall.imm_ptl.core.render.CrossPortalEntityRenderer;
import qouteall.imm_ptl.core.render.CameraProjection;
import com.mojang.blaze3d.systems.RenderSystem;
import qouteall.imm_ptl.core.render.TransformationManager;
import qouteall.imm_ptl.core.render.context_management.PortalRendering;
import qouteall.imm_ptl.core.render.context_management.RenderStates;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;

@Mixin(Camera.class)
public abstract class MixinCamera implements IECamera {
//    private static float lastClipSpaceResult = 1;
    
    @Shadow
    private float eyeHeight;
    @Shadow
    private float eyeHeightOld;
    
    @Shadow
    protected abstract void setPosition(Vec3 vec3d_1);
    
    @Shadow
    protected abstract void setRotation(float yRot, float xRot);
    
    @Shadow
    public abstract void setEntity(Entity entity);

    @Shadow
    public abstract void setLevel(ClientLevel level);

    @Shadow @Final private Projection projection;
    @Shadow private boolean initialized;
    @Shadow private float depthFar;
    @Shadow private float fov;
    @Shadow private float hudFov;
    @Shadow private Frustum cullFrustum;

    @Override
    public void ip_copyPortalView(Camera source, Vec3 pos, ClientLevel world) {
        CameraRenderState snapshot = new CameraRenderState();
        source.extractRenderState(snapshot, 1.0f);
        ip_resetState(pos, world);
        portal_setFocusedEntity(source.entity());
        ip_setRotation(source.yRot(), source.xRot());
        initialized = snapshot.initialized;
        depthFar = snapshot.depthFar;
        fov = source.getFov();
        hudFov = snapshot.hudFov;
        var window = net.minecraft.client.Minecraft.getInstance().getWindow();
        projection.setupPerspective(0.05f, depthFar, fov, window.getWidth(), window.getHeight());
        // The stacked portal transformations rotate or mirror the culled area as well.
        cullFrustum = new Frustum(TransformationManager.processTransformation(
            (Camera) (Object) this, getViewRotationMatrix(new Matrix4f())), createProjectionMatrixForCulling());
        cullFrustum.prepare(pos.x, pos.y, pos.z);
        ((Camera) (Object) this).attributeProbe().tick(world, pos);
    }

    @Shadow
    public abstract Matrix4f getViewRotationMatrix(Matrix4f destination);

    @Shadow
    private Matrix4f createProjectionMatrixForCulling() {
        throw new AssertionError();
    }

    @Shadow @Final private org.joml.Quaternionf rotation;
    @Shadow private float xRot;
    @Shadow private float yRot;

    @Override
    public void ip_setBillboardOrientation(org.joml.Quaternionf orientation) {
        // Fill vanilla's matrix cache first; it is derived from the rotation replaced below.
        getViewRotationMatrix(new Matrix4f());
        rotation.set(orientation);
        org.joml.Vector3f forward = rotation.transform(new org.joml.Vector3f(0, 0, -1));
        xRot = (float) Math.toDegrees(-Math.asin(Math.clamp(forward.y, -1f, 1f)));
        yRot = (float) Math.toDegrees(Math.atan2(-forward.x, forward.z));
    }

    @Unique
    private boolean ip_hasAdditionalViewTransform() {
        return WorldRenderInfo.isRendering() || TransformationManager.isAnimationRunning();
    }

    @Unique
    private Matrix4f ip_projectionForView(Matrix4f vanillaProjection) {
        Matrix4f result = TransformationManager.isIsometricView ? TransformationManager.getIsometricProjection()
            : PortalRendering.isRendering() && RenderStates.basicProjectionMatrix != null
            ? new Matrix4f(RenderStates.basicProjectionMatrix) : new Matrix4f(vanillaProjection);
        if (PortalRendering.isRendering()) {
            Camera camera = (Camera) (Object) this;
            Matrix4f view = TransformationManager.processTransformation(camera, getViewRotationMatrix(new Matrix4f()));
            result = CameraProjection.clipNearPlane(result, view, camera.position(), PortalRendering.getActiveClippingPlane(),
                RenderSystem.getDevice().getDeviceInfo().isZZeroToOne());
        }
        return result;
    }

    @WrapOperation(
        method = "update",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/Camera;prepareCullFrustum(Lorg/joml/Matrix4fc;Lorg/joml/Matrix4f;Lnet/minecraft/world/phys/Vec3;)V"
        )
    )
    private void ip_prepareTransformedCullFrustum(
        Camera camera, Matrix4fc viewRotation, Matrix4f cullingProjection,
        Vec3 cameraPos, Operation<Void> original
    ) {
        Matrix4fc transformedView = ip_hasAdditionalViewTransform()
            ? TransformationManager.processTransformation(camera, new Matrix4f(viewRotation))
            : viewRotation;
        // Never change Camera's cached rotation matrix. Extraction must begin
        // with the same unmodified vanilla rotation before applying the transform.
        // The raster near plane deliberately excludes the camera. Vanilla's
        // section traversal expands its frustum to contain the camera cube,
        // which cannot succeed with that plane and shifts the culling origin.
        // Keep its ordinary near plane; the GPU projection clips the geometry.
        Matrix4f projection = TransformationManager.isIsometricView ? TransformationManager.getIsometricProjection() : cullingProjection;
        original.call(camera, transformedView, projection, cameraPos);
    }

    @WrapOperation(
        method = "extractRenderState",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/Projection;getMatrix(Lorg/joml/Matrix4f;)Lorg/joml/Matrix4f;"
        )
    )
    private Matrix4f ip_extractProjection(
        Projection projection, Matrix4f destination, Operation<Matrix4f> original
    ) {
        Matrix4f vanillaProjection = original.call(projection, destination);
        destination.set(ip_projectionForView(vanillaProjection));
        if (!WorldRenderInfo.isRendering() && !((Camera) (Object) this).isPanoramicMode()) {
            // The actual extracted camera projection precedes hurt/bob/nausea.
            RenderStates.basicProjectionMatrix = new Matrix4f(destination);
        }
        return destination;
    }

    @Inject(method = "extractRenderState", at = @At("RETURN"))
    private void ip_extractViewTransform(
        CameraRenderState state, float partialTick, CallbackInfo ci
    ) {
        if (ip_hasAdditionalViewTransform()) {
            state.viewRotationMatrix.set(TransformationManager.processTransformation(
                (Camera) (Object) this, new Matrix4f(state.viewRotationMatrix)
            ));
        }
    }

    @Inject(method = "getViewRotationProjectionMatrix", at = @At("HEAD"), cancellable = true)
    private void ip_projectTransformedView(
        Matrix4f destination, CallbackInfoReturnable<Matrix4f> cir
    ) {
        if (TransformationManager.isIsometricView || ip_hasAdditionalViewTransform()) {
            Camera camera = (Camera) (Object) this;
            Matrix4f view = getViewRotationMatrix(new Matrix4f());
            if (ip_hasAdditionalViewTransform()) {
                view = TransformationManager.processTransformation(camera, view);
            }
            cir.setReturnValue(destination.set(ip_projectionForView(
                projection.getMatrix(new Matrix4f())
            )).mul(view));
        }
    }
    
    @Inject(
        method = "alignWithEntity(F)V",
        at = @At("RETURN")
    )
    private void onUpdateFinished(
        float partialTick, CallbackInfo ci
    ) {
        Camera this_ = (Camera) (Object) this;
        // Camera.update builds its culling frustum after aligning with the entity.
        WorldRenderInfo.adjustCameraPos(this_);
    }
    
    @Inject(
        method = "Lnet/minecraft/client/Camera;getFluidInCamera()Lnet/minecraft/world/level/material/FogType;",
        at = @At("HEAD"),
        cancellable = true
    )
    private void getSubmergedFluidState(CallbackInfoReturnable<FogType> cir) {
        if (PortalRendering.isRendering()) {
            cir.setReturnValue(FogType.NONE);
            cir.cancel();
        }
    }
    
//    @Inject(method = "getMaxZoom", at = @At("HEAD"), cancellable = true)
//    private void onGetMaxZoomHead(float f, CallbackInfoReturnable<Float> cir) {
//        if (PortalRendering.isRendering()) {
//            cir.setReturnValue(lastClipSpaceResult);
//            cir.cancel();
//        }
//    }
//
//    // TODO using global variable to pass may be problematic when multiple camera objects are used
//    @Inject(method = "getMaxZoom", at = @At("RETURN"), cancellable = true)
//    private void onGetMaxZoomReturn(float f, CallbackInfoReturnable<Float> cir) {
//        lastClipSpaceResult = cir.getReturnValue();
//    }
    
    // to let the player be rendered when rendering portal
    @Inject(method = "Lnet/minecraft/client/Camera;isDetached()Z", at = @At("HEAD"), cancellable = true)
    private void onIsThirdPerson(CallbackInfoReturnable<Boolean> cir) {
        if (CrossPortalEntityRenderer.shouldRenderPlayerDefault()) {
            cir.setReturnValue(true);
        }
    }
    
    @Override
    public void ip_resetState(Vec3 pos, ClientLevel currWorld) {
        setPosition(pos);
        setLevel(currWorld);
    }
    
    @Override
    public float ip_getCameraY() {
        return eyeHeight;
    }
    
    @Override
    public float ip_getLastCameraY() {
        return eyeHeightOld;
    }
    
    @Override
    public void ip_setCameraY(float cameraY_, float lastCameraY_) {
        eyeHeight = cameraY_;
        eyeHeightOld = lastCameraY_;
    }
    
    @Override
    public void portal_setPos(Vec3 pos) {
        setPosition(pos);
    }
    
    @Override
    public void portal_setFocusedEntity(Entity arg) {
        setEntity(arg);
    }
    
    @Override
    public void ip_setRotation(float yRot, float xRot) {
        setRotation(yRot, xRot);
    }
}
