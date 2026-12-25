package qouteall.imm_ptl.core.render.renderer;

import org.joml.Matrix4f;
import qouteall.imm_ptl.core.portal.Portal;

/**
 * Portal views are extracted into offscreen targets and composed by
 * {@link qouteall.imm_ptl.core.render.SinglePortalView}. No legacy stencil or
 * framebuffer state is installed on the main target.
 */
public class RendererUsingFrameBuffer extends PortalRenderer {
    @Override public void onBeforeTranslucentRendering(Matrix4f modelView) {}
    @Override public void onAfterTranslucentRendering(Matrix4f modelView) {}
    @Override public void onHandRenderingEnded() {}
    @Override public void prepareRendering() {}
    @Override public void finishRendering() {}
    @Override public void renderPortalInEntityRenderer(Portal portal) {}
    @Override public boolean replaceFrameBufferClearing() { return false; }
}
