package org.immersiveportals.verification.mixin;

import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import org.immersiveportals.verification.PartialTargetAllocationSmokeCheck;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = GpuDevice.class, remap = false)
public abstract class ObservePartialTargetDeviceMixin {
    @Inject(method = "createTexture(Ljava/util/function/Supplier;ILcom/mojang/blaze3d/GpuFormat;IIII)Lcom/mojang/blaze3d/textures/GpuTexture;", at = @At("RETURN"))
    private void textureReturned(CallbackInfoReturnable<GpuTexture> cir) { PartialTargetAllocationSmokeCheck.created(this, cir.getReturnValue()); }

    @Inject(method = "createTextureView(Lcom/mojang/blaze3d/textures/GpuTexture;)Lcom/mojang/blaze3d/textures/GpuTextureView;", at = @At("RETURN"))
    private void viewReturned(CallbackInfoReturnable<GpuTextureView> cir) { PartialTargetAllocationSmokeCheck.created(this, cir.getReturnValue()); }
}
