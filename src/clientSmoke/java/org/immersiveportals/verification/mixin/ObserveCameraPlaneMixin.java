package org.immersiveportals.verification.mixin;

import org.immersiveportals.verification.CameraPlaneSmokeCheck;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.render.SinglePortalView;
import java.util.function.Consumer;

@Mixin(value = SinglePortalView.class, remap = false)
public abstract class ObserveCameraPlaneMixin {
    @Inject(method = "extractAndDraw", at = @At("HEAD"))
    private void start(Portal portal, Consumer<Runnable> submission, boolean nested, CallbackInfo ci) {
        CameraPlaneSmokeCheck.observeStart(this, portal, nested);
    }

    @Inject(method = "extractAndDraw", at = @At("RETURN"))
    private void finish(Portal portal, Consumer<Runnable> submission, boolean nested, CallbackInfo ci) {
        CameraPlaneSmokeCheck.observeEnd(this, portal);
    }

    @Inject(method = "drawOpening", at = @At("RETURN"))
    private void composite(CallbackInfo ci) {
        CameraPlaneSmokeCheck.observeComposition(this);
    }
}
