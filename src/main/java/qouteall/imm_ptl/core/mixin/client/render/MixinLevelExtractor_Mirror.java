package qouteall.imm_ptl.core.mixin.client.render;

import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.ducks.IEMirrorRenderingState;
import qouteall.imm_ptl.core.render.context_management.PortalRendering;

@Mixin(LevelExtractor.class)
public abstract class MixinLevelExtractor_Mirror {
    @Shadow
    @Final
    private LevelRenderState levelRenderState;

    @Inject(
        method = "extract(Lnet/minecraft/client/DeltaTracker;Lnet/minecraft/client/Camera;F)V",
        at = @At("RETURN")
    )
    private void ip_captureMirrorPolicy(CallbackInfo ci) {
        ((IEMirrorRenderingState) levelRenderState).ip_setOddMirrorView(
            PortalRendering.isRenderingOddNumberOfMirrors()
        );
    }
}
