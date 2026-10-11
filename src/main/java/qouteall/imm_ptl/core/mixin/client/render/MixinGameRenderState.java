package qouteall.imm_ptl.core.mixin.client.render;

import net.minecraft.client.renderer.state.GameRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;

@Mixin(GameRenderState.class)
public class MixinGameRenderState {
    @Inject(method = "useShaderTransparency", at = @At("HEAD"), cancellable = true)
    private void onUseShaderTransparency(CallbackInfoReturnable<Boolean> cir) {
        if (WorldRenderInfo.isRendering()) {
            cir.setReturnValue(false);
        }
    }
}
