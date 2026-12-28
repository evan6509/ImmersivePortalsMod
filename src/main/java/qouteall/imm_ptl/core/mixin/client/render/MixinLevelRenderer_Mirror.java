package qouteall.imm_ptl.core.mixin.client.render;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import qouteall.imm_ptl.core.ducks.IEMirrorRenderingState;
import qouteall.imm_ptl.core.render.MirrorRendering;

@Mixin(LevelRenderer.class)
public abstract class MixinLevelRenderer_Mirror {
    @Shadow
    @Final
    private LevelRenderState levelRenderState;

    @WrapOperation(
        method = "render",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher;prepareFrame(Lnet/minecraft/client/renderer/SubmitNodeStorage;)Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;"
        )
    )
    private FeatureRenderDispatcher.PreparedFrame ip_prepareMirrorFeatures(
        FeatureRenderDispatcher dispatcher,
        SubmitNodeStorage storage,
        Operation<FeatureRenderDispatcher.PreparedFrame> original
    ) {
        boolean oddMirrorView = ((IEMirrorRenderingState) levelRenderState).ip_isOddMirrorView();
        return MirrorRendering.withViewPolicy(oddMirrorView, () -> original.call(dispatcher, storage));
    }
}
