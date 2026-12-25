package qouteall.imm_ptl.core.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.logging.LogUtils;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import org.apache.commons.lang3.Validate;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.IPCGlobal;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;

import java.util.HashMap;

@Environment(EnvType.CLIENT)
public class GuiPortalRendering {
    private static final Logger LOGGER = LogUtils.getLogger();
    
    @Nullable
    private static RenderTarget renderingFrameBuffer = null;
    
    @Nullable
    public static RenderTarget getRenderingFrameBuffer() {
        return renderingFrameBuffer;
    }
    
    public static boolean isRendering() {
        return getRenderingFrameBuffer() != null;
    }
    
    private static void renderWorldIntoFrameBuffer(
        WorldRenderInfo worldRenderInfo,
        RenderTarget framebuffer
    ) {
        Validate.isTrue(renderingFrameBuffer == null);
        Validate.isTrue(MyGameRenderer.client.gameRenderer.mainRenderTarget() != framebuffer);
        renderingFrameBuffer = framebuffer;
        try {
            SinglePortalView.renderView(worldRenderInfo, framebuffer, framebuffer);
        }
        finally {
            renderingFrameBuffer = null;
        }
    }
    
    private static final HashMap<RenderTarget, WorldRenderInfo> renderingTasks = new HashMap<>();
    
    public static void submitNextFrameRendering(
        WorldRenderInfo worldRenderInfo,
        RenderTarget renderTarget
    ) {
        if (!ClientWorldLoader.getIsInitialized()) {
            LOGGER.error("Trying to submit world rendering task before client world is initialized", new Throwable());
            return;
        }
        
        RenderTarget mcFB = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        if (renderTarget.width != mcFB.width || renderTarget.height != mcFB.height) {
            renderTarget.resize(mcFB.width, mcFB.height);
            LOGGER.info("Resized Framebuffer for GUI Portal Rendering");
        }
        
        // The GUI can be extracted again before anything is drawn. The latest request counts.
        renderingTasks.put(renderTarget, worldRenderInfo);
    }
    
    // Not API
    public static void _onGameRenderEnd() {
        try {
            renderingTasks.forEach((frameBuffer, worldRendering) -> renderWorldIntoFrameBuffer(worldRendering, frameBuffer));
        }
        finally {
            renderingTasks.clear();
        }
    }
    
    // not API
    public static void _init() {
        IPCGlobal.CLIENT_CLEANUP_EVENT.register(renderingTasks::clear);
    }
}
