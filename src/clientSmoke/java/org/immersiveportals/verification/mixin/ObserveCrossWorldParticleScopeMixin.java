package org.immersiveportals.verification.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.immersiveportals.verification.CrossWorldParticleSmokeCheck;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.render.SinglePortalView;
import java.util.function.Consumer;

@Mixin(value = SinglePortalView.class, remap = false)
public abstract class ObserveCrossWorldParticleScopeMixin {
    @WrapMethod(method = "beforeExtraction")
    private static void automatic(Operation<Void> original) {
        CrossWorldParticleSmokeCheck.automatic(() -> original.call());
    }
    @WrapMethod(method = "renderDestination")
    private static void scope(Portal portal, Consumer<Runnable> submission, Operation<Void> original) {
        CrossWorldParticleSmokeCheck.scope(portal, () -> original.call(portal, submission));
    }
    @Inject(method = "drawWithChildren", at = @At(value = "INVOKE", target = "Ljava/lang/Runnable;run()V", shift = At.Shift.AFTER))
    private static void drawn(Portal portal, Runnable draw, CallbackInfo ci) { CrossWorldParticleSmokeCheck.afterDraw(); }
    @Inject(method = "drawOpening", at = @At("HEAD"))
    private void beforeOpening(CallbackInfo ci) { CrossWorldParticleSmokeCheck.opening(false); }
    @Inject(method = "drawOpening", at = @At("RETURN"))
    private void afterOpening(CallbackInfo ci) { CrossWorldParticleSmokeCheck.opening(true); }
    @Inject(method = "composite", at = @At("RETURN"))
    private static void composed(CallbackInfo ci) { CrossWorldParticleSmokeCheck.composite(); }
}
