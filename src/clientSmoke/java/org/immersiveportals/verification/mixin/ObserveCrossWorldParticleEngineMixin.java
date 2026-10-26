package org.immersiveportals.verification.mixin;

import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.particles.ParticleOptions;
import org.immersiveportals.verification.CrossWorldParticleSmokeCheck;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ParticleEngine.class)
public abstract class ObserveCrossWorldParticleEngineMixin {
    @Inject(method = "createParticle", at = @At("RETURN"))
    private void created(ParticleOptions options, double x, double y, double z, double xa, double ya, double za,
                         CallbackInfoReturnable<Particle> cir) {
        CrossWorldParticleSmokeCheck.created(options, x, y, z, cir.getReturnValue());
    }
}
