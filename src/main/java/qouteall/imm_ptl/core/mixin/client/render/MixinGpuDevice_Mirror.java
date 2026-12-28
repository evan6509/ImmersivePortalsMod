package qouteall.imm_ptl.core.mixin.client.render;

import com.mojang.blaze3d.systems.GpuDevice;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.render.MirrorRendering;

@Mixin(GpuDevice.class)
public abstract class MixinGpuDevice_Mirror {
    @Inject(method = {"clearPipelineCache()V", "close()V"}, at = @At("RETURN"))
    private void ip_invalidateMirrorPipelines(CallbackInfo ci) {
        // Keep variant identities while the backend retains their compiled pipelines.
        MirrorRendering.clearCache();
    }
}
