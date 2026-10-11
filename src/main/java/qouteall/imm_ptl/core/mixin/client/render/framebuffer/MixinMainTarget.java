package qouteall.imm_ptl.core.mixin.client.render.framebuffer;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.pipeline.MainTarget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import qouteall.imm_ptl.core.IPCGlobal;
import qouteall.imm_ptl.core.ducks.IEFrameBuffer;

@Mixin(MainTarget.class)
public abstract class MixinMainTarget {
    @ModifyArg(
        method = "allocateDepthAttachment",
        at = @At(
            value = "INVOKE",
            target = "Lcom/mojang/blaze3d/systems/GpuDevice;createTexture(Ljava/util/function/Supplier;ILcom/mojang/blaze3d/GpuFormat;IIII)Lcom/mojang/blaze3d/textures/GpuTexture;"
        ),
        index = 2
    )
    private GpuFormat ip_getDepthTextureFormat(GpuFormat original) {
        if (!((IEFrameBuffer) this).ip_getIsStencilBufferEnabled()) {
            return original;
        }
        return IPCGlobal.useSeparatedStencilFormat
            ? GpuFormat.D32_FLOAT_S8_UINT : GpuFormat.D24_UNORM_S8_UINT;
    }
}
