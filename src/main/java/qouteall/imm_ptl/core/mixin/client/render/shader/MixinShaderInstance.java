package qouteall.imm_ptl.core.mixin.client.render.shader;

// REMOVED in MC 26.2: ShaderInstance class was removed from the game.
// The new pipeline uses ShaderManager + RenderPipeline + GlProgram,
// none of which support per-shader custom uniform injection.
// The clipping equation uniform (iportal_ClippingEquation) cannot be
// added via mixin any more. The clipping mechanism in FrontClipping
// continues to work via GL11.glClipPlane(GL_CLIP_PLANE0, ...) directly.
//
// The IEShader duck interface is also obsolete.
