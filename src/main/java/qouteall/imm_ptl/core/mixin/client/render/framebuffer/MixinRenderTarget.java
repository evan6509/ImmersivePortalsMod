package qouteall.imm_ptl.core.mixin.client.render.framebuffer;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.pipeline.RenderTarget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.CHelper;
import qouteall.imm_ptl.core.IPCGlobal;
import qouteall.imm_ptl.core.ducks.IEFrameBuffer;

@Mixin(RenderTarget.class)
public abstract class MixinRenderTarget implements IEFrameBuffer {
    @Unique
    private boolean ip_isStencilBufferEnabled;

    @Shadow
    public int width;
    @Shadow
    public int height;

    @Shadow
    public abstract void resize(int width, int height);

    @ModifyArg(
        method = "createBuffers(II)V",
        at = @At(
            value = "INVOKE",
            target = "Lcom/mojang/blaze3d/systems/GpuDevice;createTexture(Ljava/util/function/Supplier;ILcom/mojang/blaze3d/GpuFormat;IIII)Lcom/mojang/blaze3d/textures/GpuTexture;",
            ordinal = 0
        ),
        index = 2
    )
    private GpuFormat ip_getDepthTextureFormat(GpuFormat original) {
        if (!ip_isStencilBufferEnabled) {
            return original;
        }
        return IPCGlobal.useSeparatedStencilFormat
            ? GpuFormat.D32_FLOAT_S8_UINT : GpuFormat.D24_UNORM_S8_UINT;
    }

    @Inject(
        method = "copyDepthFrom(Lcom/mojang/blaze3d/pipeline/RenderTarget;)V",
        at = @At("RETURN")
    )
    private void onCopiedDepthFrom(RenderTarget framebuffer, CallbackInfo ci) {
        CHelper.checkGlError();
    }

    @Override
    public boolean ip_getIsStencilBufferEnabled() {
        return ip_isStencilBufferEnabled;
    }

    @Override
    public void ip_setIsStencilBufferEnabledAndReload(boolean cond) {
        if (ip_isStencilBufferEnabled != cond) {
            ip_isStencilBufferEnabled = cond;
            resize(width, height);
        }
    }
}
