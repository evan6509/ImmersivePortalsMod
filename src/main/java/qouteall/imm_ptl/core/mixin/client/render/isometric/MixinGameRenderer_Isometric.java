package qouteall.imm_ptl.core.mixin.client.render.isometric;

import net.minecraft.client.renderer.GameRenderer;
import com.mojang.blaze3d.ProjectionType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import qouteall.imm_ptl.core.render.TransformationManager;

@Mixin(GameRenderer.class)
public class MixinGameRenderer_Isometric {
    @ModifyArg(
        method = "renderLevel",
        at = @At(
            value = "INVOKE",
            target = "Lcom/mojang/blaze3d/systems/RenderSystem;setProjectionMatrix(Lcom/mojang/blaze3d/buffers/GpuBufferSlice;Lcom/mojang/blaze3d/ProjectionType;)V",
            ordinal = 0
        ),
        index = 1
    )
    private ProjectionType ip_worldProjectionType(ProjectionType original) {
        return TransformationManager.isIsometricView ? ProjectionType.ORTHOGRAPHIC : original;
    }
}
