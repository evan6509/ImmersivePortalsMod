package org.immersiveportals.verification.mixin;

import org.immersiveportals.verification.SiblingPortalSmokeCheck;
import org.immersiveportals.verification.OverlapPortalSmokeCheck;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.render.SinglePortalView;

import java.util.function.Consumer;

/** Observe real completed extraction/draw calls; never submit or change their output. */
@Mixin(value = SinglePortalView.class, remap = false)
public abstract class ObserveSiblingDrawMixin {
    @Shadow private boolean extractionConsumed;

    @Inject(method = "extractAndDraw", at = @At("HEAD"))
    private void enter(Portal portal, Consumer<Runnable> submission, boolean nested, CallbackInfo ci) {
        SiblingPortalSmokeCheck.enterDraw(this, portal);
        OverlapPortalSmokeCheck.enterDraw(this, portal);
    }

    @Inject(method = "extractAndDraw", at = @At("RETURN"))
    private void finish(Portal portal, Consumer<Runnable> submission, boolean nested, CallbackInfo ci) {
        SiblingPortalSmokeCheck.finishDraw(this, portal, extractionConsumed);
        OverlapPortalSmokeCheck.finishDraw(this, portal, extractionConsumed);
    }

    @Inject(method = "drawOpening", at = @At("HEAD"))
    private void compose(CallbackInfo ci) {
        SiblingPortalSmokeCheck.composeOpening(this);
        OverlapPortalSmokeCheck.composeOpening(this);
    }
}
