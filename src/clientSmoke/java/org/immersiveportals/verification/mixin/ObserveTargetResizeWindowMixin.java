package org.immersiveportals.verification.mixin;
import com.mojang.blaze3d.platform.Window;
import org.immersiveportals.verification.TargetResizeFailureSmokeCheck;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(value = Window.class, remap = false)
public abstract class ObserveTargetResizeWindowMixin {
    @Inject(method = "onFramebufferResize", at = @At("HEAD"))
    private void before(long handle, int width, int height, CallbackInfo ci) { TargetResizeFailureSmokeCheck.windowCallback(handle, width, height, false); }
    @Inject(method = "onFramebufferResize", at = @At("RETURN"))
    private void after(long handle, int width, int height, CallbackInfo ci) { TargetResizeFailureSmokeCheck.windowCallback(handle, width, height, true); }
}
