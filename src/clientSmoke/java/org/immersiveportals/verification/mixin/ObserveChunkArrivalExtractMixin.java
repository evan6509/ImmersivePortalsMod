package org.immersiveportals.verification.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.extract.LevelExtractor;
import org.immersiveportals.verification.ChunkArrivalReplaySmokeCheck;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = LevelExtractor.class, remap = false)
public abstract class ObserveChunkArrivalExtractMixin {
    @WrapMethod(method = "extract")
    private void extraction(DeltaTracker delta, Camera camera, float tick, Operation<Void> original) {
        ChunkArrivalReplaySmokeCheck.extraction((LevelExtractor)(Object)this, () -> original.call(delta, camera, tick));
    }

    @Inject(method = "extract", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/multiplayer/ClientChunkCache;flipUpdateTrackingSets()V", shift = At.Shift.AFTER))
    private void afterClaim(CallbackInfo ci) {
        ChunkArrivalReplaySmokeCheck.claimed((LevelExtractor)(Object)this);
    }
}
