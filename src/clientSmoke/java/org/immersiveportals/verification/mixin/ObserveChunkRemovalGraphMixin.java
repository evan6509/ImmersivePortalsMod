package org.immersiveportals.verification.mixin;

import net.minecraft.client.renderer.SectionOcclusionGraph;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.ChunkLoadingRenderState;
import org.immersiveportals.verification.ChunkRemovalReplaySmokeCheck;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = SectionOcclusionGraph.class, remap = false)
public abstract class ObserveChunkRemovalGraphMixin {
    @Inject(method = "update", at = @At("RETURN"))
    private void updated(CameraRenderState camera, int fov, ChunkLoadingRenderState state, CallbackInfo ci) {
        ChunkRemovalReplaySmokeCheck.graphUpdated((SectionOcclusionGraph)(Object)this, state);
    }
}
