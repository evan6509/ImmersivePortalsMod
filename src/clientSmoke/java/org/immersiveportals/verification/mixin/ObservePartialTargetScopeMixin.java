package org.immersiveportals.verification.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.immersiveportals.verification.PartialTargetAllocationSmokeCheck;
import org.spongepowered.asm.mixin.Mixin;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.render.SinglePortalView;
import java.util.function.Consumer;

@Mixin(value = SinglePortalView.class, remap = false)
public abstract class ObservePartialTargetScopeMixin {
    @WrapMethod(method = "beforeExtraction")
    private static void automatic(Operation<Void> original) { PartialTargetAllocationSmokeCheck.automatic(() -> original.call()); }

    @WrapMethod(method = "renderDestination")
    private static void scope(Portal portal, Consumer<Runnable> submission, Operation<Void> original) {
        PartialTargetAllocationSmokeCheck.scope(portal.getUUID(), () -> original.call(portal, submission));
    }
}
