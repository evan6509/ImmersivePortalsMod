package qouteall.imm_ptl.core.mixin.client.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import qouteall.imm_ptl.core.render.MirrorRendering;

@Mixin(RenderType.class)
public abstract class MixinRenderType_Mirror {
    @ModifyArg(
        method = "prepare()Lnet/minecraft/client/renderer/rendertype/PreparedRenderType;",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/rendertype/PreparedRenderType;<init>(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/client/renderer/rendertype/OutputTarget;Lcom/mojang/blaze3d/buffers/GpuBufferSlice;Lcom/mojang/blaze3d/systems/ScissorState;Ljava/util/List;)V"
        ),
        index = 0
    )
    private RenderPipeline ip_captureMirrorPipeline(RenderPipeline original) {
        return MirrorRendering.getPipelineForCurrentView(original);
    }
}
