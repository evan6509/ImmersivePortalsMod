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
import net.minecraft.client.multiplayer.ClientLevel;
import qouteall.imm_ptl.core.ducks.IEClientWorld;
import qouteall.imm_ptl.core.render.PortalViewState;

@Mixin(LevelExtractor.class)
public abstract class MixinLevelExtractor_Mirror {
    @Shadow
    @Final
    private LevelRenderState levelRenderState;

    @Shadow private ClientLevel level;

    @Inject(method = "setSectionDirty(IIIZ)V", at = @At("RETURN"))
    private void ip_dirtyPortalViews(int x, int y, int z, boolean playerChanged, CallbackInfo ci) {
        // ClientLevel sends block/light notifications to its primary extractor.
        // Forward once from that owner; view extractors must not rebroadcast.
        if (level != null && ((IEClientWorld) level).ip_getLevelExtractor() == (Object) this) {
            PortalViewState.sectionDirty((LevelExtractor) (Object) this, level, x, y, z);
        }
    }

    @Inject(method = "allChanged", at = @At("RETURN"))
    private void ip_invalidatePortalViews(CallbackInfo ci) {
        if (level != null && ((IEClientWorld) level).ip_getLevelExtractor() == (Object) this) {
            PortalViewState.invalidateWorld(level);
        }
    }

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
