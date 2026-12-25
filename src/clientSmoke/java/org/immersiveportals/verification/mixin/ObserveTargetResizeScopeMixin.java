package org.immersiveportals.verification.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.immersiveportals.verification.TargetResizeFailureSmokeCheck;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.render.SinglePortalView;
import java.util.function.Consumer;

@Mixin(value = SinglePortalView.class, remap = false)
public abstract class ObserveTargetResizeScopeMixin {
    @WrapMethod(method = "beforeExtraction")
    private static void automatic(Operation<Void> original) { TargetResizeFailureSmokeCheck.automatic(() -> original.call()); }

    @WrapMethod(method = "renderDestination")
    private static void scope(Portal portal, Consumer<Runnable> submission, Operation<Void> original) {
        TargetResizeFailureSmokeCheck.scope(portal.getUUID(), () -> original.call(portal, submission));
    }
    @Inject(method = "composite", at = @At("RETURN"))
    private static void composed(CallbackInfo ci) { TargetResizeFailureSmokeCheck.composite(); }
}
