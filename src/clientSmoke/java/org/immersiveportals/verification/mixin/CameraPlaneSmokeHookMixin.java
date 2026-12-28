package org.immersiveportals.verification.mixin;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import org.immersiveportals.verification.CameraPlaneSmokeCheck;
import org.immersiveportals.verification.PortalViewSmokeCheck;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = PortalViewSmokeCheck.class, remap = false)
public abstract class CameraPlaneSmokeHookMixin {
    @Inject(method = "runIfEnabled", at = @At("RETURN"))
    private static void cameraPlane(ClientGameTestContext context, TestSingleplayerContext world, int timeout, CallbackInfo ci) {
        CameraPlaneSmokeCheck.runIfEnabled(context, world, timeout);
    }

    @Inject(method = "assertCleanedUp", at = @At("RETURN"))
    private static void cameraPlaneCleanup(ClientGameTestContext context, CallbackInfo ci) {
        CameraPlaneSmokeCheck.assertCleanedUp(context);
    }
}
