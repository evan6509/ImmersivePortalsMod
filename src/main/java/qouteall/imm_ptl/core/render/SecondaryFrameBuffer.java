package qouteall.imm_ptl.core.render;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import net.minecraft.client.Minecraft;
import qouteall.q_misc_util.Helper;

//it will always be the same size as the main frame buffer
public class SecondaryFrameBuffer implements AutoCloseable {
    public TextureTarget fb;
    
    public void prepare() {
        RenderTarget mainFrameBuffer = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        int width = mainFrameBuffer.width;
        int height = mainFrameBuffer.height;
        prepare(width, height);
    }
    
    public void prepare(int width, int height) {
        if (fb == null) {
            fb = new TextureTarget(
                "secondary", width, height,
                true,//has depth attachment
                GpuFormat.RGBA8_UNORM
            ) {
                @Override
                public void createBuffers(int width, int height) {
                    try {
                        super.createBuffers(width, height);
                    }
                    catch (RuntimeException | Error failure) {
                        // Both the constructor and resize can fail after adopting a depth pair.
                        try {
                            destroyBuffers();
                        }
                        catch (RuntimeException | Error cleanupFailure) {
                            failure.addSuppressed(cleanupFailure);
                        }
                        throw failure;
                    }
                }
            };
            Helper.log("Secondary Framebuffer init");
        }
        if (width != fb.width || height != fb.height) {
            try {
                fb.resize(width, height);
            }
            catch (RuntimeException | Error failure) {
                // resize destroys the old attachments and can adopt the new dimensions
                // before createBuffers fails. A same-size retry must allocate afresh.
                fb = null;
                throw failure;
            }
            Helper.log("Secondary Framebuffer resized");
        }
    }

    @Override public void close() {
        TextureTarget owned = fb;
        fb = null;
        if (owned != null) owned.destroyBuffers();
    }
}
