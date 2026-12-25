package org.immersiveportals.verification.mixin;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.immersiveportals.verification.TargetResizeFailureSmokeCheck;
import org.spongepowered.asm.mixin.Mixin;
import qouteall.imm_ptl.core.render.SecondaryFrameBuffer;
@Mixin(value = SecondaryFrameBuffer.class, remap = false)
public abstract class ObserveTargetResizePrepareMixin {
    @WrapMethod(method = "prepare(II)V")
    private void prepare(int width, int height, Operation<Void> original) {
        TargetResizeFailureSmokeCheck.prepare((SecondaryFrameBuffer)(Object)this, width, height, () -> original.call(width, height));
    }
}
