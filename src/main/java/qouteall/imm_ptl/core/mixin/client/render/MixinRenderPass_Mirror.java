package qouteall.imm_ptl.core.mixin.client.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderPass;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import qouteall.imm_ptl.core.render.MirrorRendering;
import qouteall.imm_ptl.core.render.context_management.PortalRendering;

@Mixin(RenderPass.class)
public abstract class MixinRenderPass_Mirror {
    @ModifyVariable(method = "setPipeline", at = @At("HEAD"), argsOnly = true)
    private RenderPipeline ip_mirrorDirectDraws(RenderPipeline pipeline) {
        return MirrorRendering.withViewPolicy(PortalRendering.isRenderingOddNumberOfMirrors(),
            () -> MirrorRendering.getPipelineForCurrentView(pipeline));
    }
}
