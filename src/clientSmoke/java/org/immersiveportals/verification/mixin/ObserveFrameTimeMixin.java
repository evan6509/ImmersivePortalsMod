package org.immersiveportals.verification.mixin;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.immersiveportals.verification.TerrainFrameTimeCheck;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class ObserveFrameTimeMixin {
    @Inject(method = "extract", at = @At("HEAD"))
    private void frameStarts(DeltaTracker delta, boolean advance, CallbackInfo ci) { TerrainFrameTimeCheck.frameStarts(); }

    @Inject(method = "render", at = @At("RETURN"))
    private void frameEnds(DeltaTracker delta, boolean advance, CallbackInfo ci) { TerrainFrameTimeCheck.frameEnds(); }
}
