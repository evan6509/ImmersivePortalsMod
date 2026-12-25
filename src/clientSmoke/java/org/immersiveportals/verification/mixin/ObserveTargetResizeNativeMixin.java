package org.immersiveportals.verification.mixin;

import com.mojang.blaze3d.opengl.GlStateManager;
import org.immersiveportals.verification.TargetResizeFailureSmokeCheck;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = GlStateManager.class, remap = false)
public abstract class ObserveTargetResizeNativeMixin {
    @Inject(method = "_deleteTexture", at = @At("RETURN"))
    private static void deletedTexture(int texture, CallbackInfo ci) { TargetResizeFailureSmokeCheck.nativeDelete(texture); }

    @Inject(method = "_glDeleteFramebuffers", at = @At("RETURN"))
    private static void deletedFramebuffer(int fbo, CallbackInfo ci) { TargetResizeFailureSmokeCheck.nativeFboDelete(fbo); }
}
