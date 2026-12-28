package org.immersiveportals.verification.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.extract.LevelExtractor;
import org.immersiveportals.verification.ThirdDepthExtractSmokeCheck;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Executes production extraction, then interrupts a precisely observed internal phase. */
@Mixin(value = LevelExtractor.class, remap = false)
public abstract class ObserveThirdDepthExtractMixin {
    @WrapMethod(method = "extract")
    private void extraction(DeltaTracker delta, Camera camera, float tick, Operation<Void> original) {
        ThirdDepthExtractSmokeCheck.extraction(this, () -> original.call(delta, camera, tick));
    }

    @Inject(method = "extract", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/particle/ParticleEngine;extract(Lnet/minecraft/client/renderer/state/level/ParticlesRenderState;Lnet/minecraft/client/renderer/culling/Frustum;Lnet/minecraft/client/Camera;F)V",
        shift = At.Shift.AFTER))
    private void afterActualParticles(CallbackInfo ci) {
        ThirdDepthExtractSmokeCheck.afterParticles(this);
    }
}
