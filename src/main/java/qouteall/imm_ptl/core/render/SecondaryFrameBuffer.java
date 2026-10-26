package qouteall.imm_ptl.core.render;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import net.minecraft.client.Minecraft;
import qouteall.q_misc_util.Helper;

//it will always be the same size as the main frame buffer
public class SecondaryFrameBuffer {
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
                        // Construction has not yet transferred this target to fb.
                        // Release attachments already acquired by the partial target.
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
        if (width != fb.width ||
            height != fb.height
        ) {
            fb.resize(width, height);
            Helper.log("Secondary Framebuffer resized");
        }
    }
    
    
}
