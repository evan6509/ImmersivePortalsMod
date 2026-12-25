package org.immersiveportals.verification.mixin;

import com.mojang.blaze3d.opengl.GlTextureView;
import org.immersiveportals.verification.PartialTargetAllocationSmokeCheck;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = GlTextureView.class, remap = false)
public abstract class ObservePartialTargetViewMixin {
    @Inject(method = "close", at = @At("HEAD"))
    private void closing(CallbackInfo ci) { PartialTargetAllocationSmokeCheck.close(this); }
}
