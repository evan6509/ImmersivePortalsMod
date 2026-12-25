package org.immersiveportals.verification.mixin;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.ParticlesRenderState;
import org.immersiveportals.verification.CrossWorldParticleSmokeCheck;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ParticlesRenderState.class)
public abstract class ObserveCrossWorldParticleSubmitMixin {
    @Inject(method = "submit", at = @At("HEAD"))
    private void submit(SubmitNodeCollector collector, CameraRenderState camera, CallbackInfo ci) {
        CrossWorldParticleSmokeCheck.submit((ParticlesRenderState) (Object) this);
    }
}
