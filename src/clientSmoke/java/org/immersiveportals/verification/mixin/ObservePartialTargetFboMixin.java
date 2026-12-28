package org.immersiveportals.verification.mixin;

import com.mojang.blaze3d.opengl.DirectStateAccess;
import com.mojang.blaze3d.opengl.FrameBufferAttachment;
import com.mojang.blaze3d.opengl.FrameBufferCache;
import org.immersiveportals.verification.PartialTargetAllocationSmokeCheck;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.util.List;

@Mixin(value = FrameBufferCache.class, remap = false)
public abstract class ObservePartialTargetFboMixin {
    @Inject(method = "createFbo", at = @At("RETURN"))
    private void created(FrameBufferCache.CacheKey key, DirectStateAccess dsa, List<FrameBufferAttachment> colors, FrameBufferAttachment depth, CallbackInfoReturnable<Integer> cir) {
        PartialTargetAllocationSmokeCheck.fboCreated(key, cir.getReturnValue());
    }

    @Inject(method = "destroyFbo", at = @At("HEAD"))
    private void destroyed(FrameBufferCache.CacheKey key, CallbackInfo ci) { PartialTargetAllocationSmokeCheck.fboDestroyed(key); }
}
