package org.immersiveportals.verification.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.pipeline.RenderTarget;
import org.immersiveportals.verification.PartialTargetAllocationSmokeCheck;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = RenderTarget.class, remap = false)
public abstract class ObservePartialTargetAllocationMixin {
    @WrapMethod(method = "createBuffers")
    private void allocation(int width, int height, Operation<Void> original) {
        PartialTargetAllocationSmokeCheck.allocation((RenderTarget)(Object)this, () -> original.call(width, height));
    }

    @Inject(method = "createBuffers", at = @At(value = "FIELD", target = "Lcom/mojang/blaze3d/pipeline/RenderTarget;depthTextureView:Lcom/mojang/blaze3d/textures/GpuTextureView;",
        opcode = 181, shift = At.Shift.AFTER))
    private void acquiredDepthPair(CallbackInfo ci) { PartialTargetAllocationSmokeCheck.afterDepthPair((RenderTarget)(Object)this); }
}
