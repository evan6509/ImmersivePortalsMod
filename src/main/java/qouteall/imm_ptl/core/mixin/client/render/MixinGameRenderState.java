package qouteall.imm_ptl.core.mixin.client.render;

import net.minecraft.client.renderer.state.GameRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.ducks.IEGameRenderState;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;

import java.util.Objects;

@Mixin(GameRenderState.class)
public class MixinGameRenderState implements IEGameRenderState {
    @Shadow
    @Final
    @Mutable
    public LevelRenderState levelRenderState;

    @Override
    public void ip_setLevelRenderState(LevelRenderState state) {
        levelRenderState = Objects.requireNonNull(state);
    }

    @Inject(method = "useShaderTransparency", at = @At("HEAD"), cancellable = true)
    private void onUseShaderTransparency(CallbackInfoReturnable<Boolean> cir) {
        if (WorldRenderInfo.isRendering()) {
            cir.setReturnValue(false);
        }
    }
}
