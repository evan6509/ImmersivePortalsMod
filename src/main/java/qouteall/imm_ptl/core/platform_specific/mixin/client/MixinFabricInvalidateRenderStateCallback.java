package qouteall.imm_ptl.core.platform_specific.mixin.client;

import net.fabricmc.fabric.api.client.rendering.v1.InvalidateRenderStateCallback;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.ClientWorldLoader;

@Pseudo
@Mixin(value = InvalidateRenderStateCallback.class, remap = false)
public interface MixinFabricInvalidateRenderStateCallback {
    @Inject(
        method = "lambda$static$0",
        at = @At("RETURN"),
        cancellable = true
    )
    private static void onCreateInvoker(
        InvalidateRenderStateCallback[] event,
        CallbackInfoReturnable<InvalidateRenderStateCallback> cir
    ) {
        InvalidateRenderStateCallback original = cir.getReturnValue();
        // The factory runs when listeners change. Guard each later dispatch,
        // so creating a remote world cannot invalidate the active world's state.
        cir.setReturnValue(() -> {
            if (!ClientWorldLoader.getIsCreatingClientWorld()) {
                original.onInvalidate();
            }
        });
    }
}
