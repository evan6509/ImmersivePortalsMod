package org.immersiveportals.verification.mixin;
import net.minecraft.client.Minecraft;
import org.immersiveportals.verification.TargetResizeFailureSmokeCheck;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(value = Minecraft.class, remap = false)
public abstract class ObserveTargetResizeClientMixin {
    @Inject(method = "framebufferSizeChanged", at = @At("RETURN"))
    private void resized(CallbackInfo ci) { TargetResizeFailureSmokeCheck.clientCallback(); }
}
