package org.immersiveportals.verification.mixin;

import net.minecraft.client.Camera;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import org.immersiveportals.verification.CrossWorldParticleSmokeCheck;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SingleQuadParticle.class)
public abstract class ObserveCrossWorldParticleQuadMixin {
    @Inject(method = "extract", at = @At("RETURN"))
    private void extracted(QuadParticleRenderState group, Camera camera, float tick, CallbackInfo ci) {
        CrossWorldParticleSmokeCheck.extracted((Particle) (Object) this, group);
    }
}
