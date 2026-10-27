package org.immersiveportals.verification.mixin;

import com.mojang.blaze3d.opengl.GlTexture;
import org.immersiveportals.verification.TargetResizeFailureSmokeCheck;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = GlTexture.class, remap = false)
public abstract class ObserveTargetResizeTextureMixin {
    @Inject(method = "close", at = @At("HEAD"))
    private void closing(CallbackInfo ci) { TargetResizeFailureSmokeCheck.close(this); }

    @Inject(method = "destroyImmediately", at = @At("HEAD"))
    private void destroying(CallbackInfo ci) { TargetResizeFailureSmokeCheck.destroy(this); }
}
