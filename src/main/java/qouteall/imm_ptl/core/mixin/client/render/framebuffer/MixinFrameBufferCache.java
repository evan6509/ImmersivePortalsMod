package qouteall.imm_ptl.core.mixin.client.render.framebuffer;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.opengl.FrameBufferAttachment;
import com.mojang.blaze3d.opengl.FrameBufferCache;
import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FrameBufferCache.class)
public abstract class MixinFrameBufferCache {
    @Inject(method = "createFbo", at = @At("RETURN"))
    private void ip_attachStencilAspect(
        CallbackInfoReturnable<Integer> cir,
        @Local(argsOnly = true) FrameBufferAttachment depthAttachment
    ) {
        GpuTexture depthTexture;
        if (depthAttachment instanceof GpuTextureView view) {
            depthTexture = view.texture();
        }
        else if (depthAttachment instanceof GpuTexture texture) {
            depthTexture = texture;
        }
        else {
            return;
        }

        GpuFormat format = depthTexture.getFormat();
        if (!format.hasDepthAspect() || !format.hasStencilAspect()) {
            return;
        }

        // Vanilla DSA attaches only the depth aspect, even for packed depth/stencil formats.
        // Keep the cache's attachment ownership and restore the binding for either DSA backend.
        int previousFramebuffer = GlStateManager.getFrameBuffer(GL30.GL_DRAW_FRAMEBUFFER);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, cir.getReturnValue());
        try {
            GlStateManager._glFramebufferTexture2D(
                GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_DEPTH_STENCIL_ATTACHMENT,
                GL11.GL_TEXTURE_2D, depthAttachment.glId(), depthAttachment.fboMipLevel()
            );
        }
        finally {
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, previousFramebuffer);
        }
    }
}
