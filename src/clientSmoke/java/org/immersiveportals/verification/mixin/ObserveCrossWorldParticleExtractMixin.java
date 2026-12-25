package org.immersiveportals.verification.mixin;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.extract.LevelExtractor;
import org.immersiveportals.verification.CrossWorldParticleSmokeCheck;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelExtractor.class)
public abstract class ObserveCrossWorldParticleExtractMixin {
    @Inject(method = "extract", at = @At("RETURN"))
    private void extracted(DeltaTracker delta, Camera camera, float tick, CallbackInfo ci) {
        CrossWorldParticleSmokeCheck.afterExtract(this);
    }
}
