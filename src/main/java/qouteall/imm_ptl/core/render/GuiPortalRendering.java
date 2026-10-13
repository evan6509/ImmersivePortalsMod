package qouteall.imm_ptl.core.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import org.joml.Vector4f;
import com.mojang.logging.LogUtils;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import org.apache.commons.lang3.Validate;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import qouteall.imm_ptl.core.CHelper;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.IPCGlobal;
import qouteall.imm_ptl.core.ducks.IECamera;
import qouteall.imm_ptl.core.ducks.IEMinecraftClient;
import qouteall.imm_ptl.core.render.context_management.RenderStates;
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
        var oldProjection = RenderStates.basicProjectionMatrix;
        Validate.isTrue(renderingFrameBuffer == null);
        renderingFrameBuffer = framebuffer;
        RenderTarget mcFb = MyGameRenderer.client.gameRenderer.mainRenderTarget();
        Validate.isTrue(mcFb != framebuffer);
        try {
            RenderStates.basicProjectionMatrix = null;
            ((IEMinecraftClient) MyGameRenderer.client).ip_setFrameBuffer(framebuffer);
            RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(
                framebuffer.getColorTexture(), new Vector4f(0, 0, 0, worldRenderInfo.doRenderSky ? 1 : 0),
                framebuffer.getDepthTexture(), 0
            );
            IPCGlobal.renderer.invokeWorldRendering(worldRenderInfo);
        }
        finally {
            ((IEMinecraftClient) MyGameRenderer.client).ip_setFrameBuffer(mcFb);
            renderingFrameBuffer = null;
            RenderStates.basicProjectionMatrix = oldProjection;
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
        
        Validate.isTrue(!renderingTasks.containsKey(renderTarget));
        
        RenderTarget mcFB = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        if (renderTarget.width != mcFB.width || renderTarget.height != mcFB.height) {
            renderTarget.resize(mcFB.width, mcFB.height);
            LOGGER.info("Resized Framebuffer for GUI Portal Rendering");
        }
        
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
