package org.immersiveportals.verification.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.immersiveportals.verification.ThirdDepthExtractSmokeCheck;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.render.SinglePortalView;
import qouteall.imm_ptl.core.render.context_management.PortalRendering;

import java.util.function.Consumer;

/** Test-only boundary catches the expected throw after production has unwound all depths. */
@Mixin(value = SinglePortalView.class, remap = false)
public abstract class ObserveThirdDepthExtractScopeMixin {
    @WrapMethod(method = "beforeExtraction")
    private static void automaticRoot(Operation<Void> original) {
        ThirdDepthExtractSmokeCheck.automaticRoot(() -> original.call());
    }

    @WrapMethod(method = "renderDestination")
    private static void scope(Portal portal, Consumer<Runnable> submission, Operation<Void> original) {
        ThirdDepthExtractSmokeCheck.scope(portal, () -> original.call(portal, submission));
    }

    @Inject(method = "drawWithChildren", at = @At(value = "INVOKE", target = "Ljava/lang/Runnable;run()V", shift = At.Shift.AFTER))
    private static void afterActualDraw(Runnable draw, CallbackInfo ci) {
        ThirdDepthExtractSmokeCheck.afterDraw(PortalRendering.isRendering() ? PortalRendering.getRenderingPortal() : null);
    }
}
