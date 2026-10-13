package qouteall.imm_ptl.core.render.renderer;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import qouteall.imm_ptl.core.IPCGlobal;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.ducks.IEMinecraftClient;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.render.PortalGpuRenderer;
import qouteall.imm_ptl.core.render.RenderViewResources;
import qouteall.imm_ptl.core.render.context_management.PortalRendering;
import qouteall.imm_ptl.core.render.context_management.RenderStates;

import java.util.ArrayList;
import java.util.List;

/** Sequential per-depth world views, composed with textured portal geometry. */
public class RendererUsingFrameBuffer extends PortalRenderer {
    private final List<TextureTarget> targets = new ArrayList<>();
    private boolean registeredCleanup;

    @Override public void onBeforeTranslucentRendering(Matrix4f modelView) {
        if (PortalRendering.getPortalLayer() < PortalRendering.getMaxPortalLayer()) {
            renderPortals(modelView);
        }
    }
    @Override public void onAfterTranslucentRendering(Matrix4f modelView) {}
    @Override public void onHandRenderingEnded() {}
    @Override public void prepareRendering() {}
    @Override public void finishRendering() {}
    @Override public void renderPortalInEntityRenderer(Portal portal) {}
    @Override public boolean replaceFrameBufferClearing() { return false; }

    @Override
    public void onBeforeHandRendering(Matrix4f modelView) {
        // Composition runs before translucency, preserving glass/water in front.
    }

    protected void renderPortals(Matrix4f modelView) {
        Matrix4f projection = RenderViewResources.projection();
        for (Portal portal : getPortalsToRender(modelView)) {
            if (RenderStates.getRenderedPortalNum() >= IPGlobal.portalRenderLimit) break;
            doRenderPortal(portal, modelView, projection);
        }
    }

    protected void doRenderPortal(Portal portal, Matrix4f modelView) {
        doRenderPortal(portal, modelView, RenderViewResources.projection());
    }

    private void doRenderPortal(Portal portal, Matrix4f modelView, Matrix4f projection) {
        int depth = PortalRendering.getPortalLayer();
        RenderTarget outer = client.gameRenderer.mainRenderTarget();
        TextureTarget target = target(depth, outer.width, outer.height);
        PortalRendering.pushPortalLayer(portal);
        try {
            ((IEMinecraftClient) client).ip_setFrameBuffer(target);
            RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(
                target.getColorTexture(), new Vector4f(0, 0, 0, 1), target.getDepthTexture(), 0
            );
            renderPortalContent(portal);
        }
        finally {
            ((IEMinecraftClient) client).ip_setFrameBuffer(outer);
            PortalRendering.popPortalLayer();
        }
        PortalGpuRenderer.drawPortal(portal, target, modelView, projection);
    }

    private TextureTarget target(int depth, int width, int height) {
        if (!registeredCleanup) {
            // Debug renderer is constructed during IPCGlobal's static field
            // initialization, before its event fields exist.
            IPCGlobal.CLIENT_CLEANUP_EVENT.register(() -> {
                targets.forEach(RenderTarget::destroyBuffers);
                targets.clear();
            });
            registeredCleanup = true;
        }
        while (targets.size() <= depth) {
            targets.add(new TextureTarget("Immersive portal depth " + targets.size(), width, height, true, GpuFormat.RGBA8_UNORM));
        }
        TextureTarget result = targets.get(depth);
        if (result.width != width || result.height != height) {
            result.resize(width, height);
        }
        return result;
    }
}
