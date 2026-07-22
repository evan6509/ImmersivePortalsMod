package qouteall.imm_ptl.core.mixin.client.render;

// REMOVED in MC 26.2: LevelRenderer.renderLevel has been replaced by
// LevelRenderer.render(GraphicsResourceAllocator, DeltaTracker, boolean,
// CameraRenderState, Matrix4fc, GpuBufferSlice, Vector4f, boolean) and
// no longer has the CONSTANT "translucent" injection point that this
// mixin relied on. Iris compat hooks need to be re-implemented using
// the new rendering pipeline (e.g. via FeatureRenderDispatcher or
// RenderPipeline customization).
