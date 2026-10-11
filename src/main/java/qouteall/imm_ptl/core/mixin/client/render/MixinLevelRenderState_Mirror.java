package qouteall.imm_ptl.core.mixin.client.render;

import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.ducks.IEMirrorRenderingState;

@Mixin(LevelRenderState.class)
public abstract class MixinLevelRenderState_Mirror implements IEMirrorRenderingState {
    @Unique
    private boolean ip_oddMirrorView;

    @Inject(method = "reset()V", at = @At("RETURN"))
    private void ip_clearMirrorPolicy(CallbackInfo ci) {
        ip_oddMirrorView = false;
    }

    @Override
    public boolean ip_isOddMirrorView() {
        return ip_oddMirrorView;
    }

    @Override
    public void ip_setOddMirrorView(boolean oddMirrorView) {
        ip_oddMirrorView = oddMirrorView;
    }
}
