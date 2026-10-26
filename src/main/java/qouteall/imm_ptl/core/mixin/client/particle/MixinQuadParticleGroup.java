package qouteall.imm_ptl.core.mixin.client.particle;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.client.Camera;
import net.minecraft.client.particle.QuadParticleGroup;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.state.level.ParticleGroupRenderState;
import qouteall.imm_ptl.core.render.context_management.RenderStates;

@Mixin(QuadParticleGroup.class)
public class MixinQuadParticleGroup {
    @Shadow @Final @Mutable private QuadParticleRenderState particleTypeRenderState;

    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void ip_ownExtractedOutput(Frustum frustum, Camera camera, float partialTick,
                                     CallbackInfoReturnable<ParticleGroupRenderState> cir) {
        // ParticlesRenderState.reset clears the returned object. A later view
        // must never append to or clear an earlier view's pending particle data.
        particleTypeRenderState = new QuadParticleRenderState();
    }

    @WrapWithCondition(
        method = "extractRenderState",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/particle/SingleQuadParticle;extract(Lnet/minecraft/client/renderer/state/level/QuadParticleRenderState;Lnet/minecraft/client/Camera;F)V"
        )
    )
    private boolean ip_extractVisibleParticle(
        SingleQuadParticle particle, QuadParticleRenderState renderState,
        Camera camera, float partialTick
    ) {
        return RenderStates.shouldRenderParticle(particle);
    }
}
