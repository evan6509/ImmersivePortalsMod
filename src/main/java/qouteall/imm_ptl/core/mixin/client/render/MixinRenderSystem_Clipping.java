package qouteall.imm_ptl.core.mixin.client.render;

// REMOVED in MC 26.2: RenderSystem.setShader(Supplier<ShaderInstance>)
// no longer exists. The shader lifecycle in the new RenderPipeline/
// ShaderManager API does not provide an equivalent hook. The clipping
// equation uniform approach is not portable to MC 26.2's shader system.
//
// FrontClipping's GL_CLIP_PLANE0 approach (enableClipping/disableClipping/
// setupInnerClipping) still works as it uses raw OpenGL calls.
