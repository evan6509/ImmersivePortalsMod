package org.immersiveportals.verification.mixin;

import org.immersiveportals.verification.RedirectedLightSmokeCheck;

import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Verification mod only: delay the real vanilla runnable, never replace its body. */
@Mixin(ClientLevel.class)
public abstract class HoldLightQueueMixin {
    @Inject(method = "queueLightUpdate", at = @At("HEAD"), cancellable = true)
    private void hold(Runnable task, CallbackInfo ci) {
        if (RedirectedLightSmokeCheck.queueInsertionsBeforeFailure == 0) {
            RedirectedLightSmokeCheck.queueInsertionsBeforeFailure = -1;
            throw new IllegalStateException("injected queue insertion failure");
        }
        if (RedirectedLightSmokeCheck.queueInsertionsBeforeFailure > 0) {
            RedirectedLightSmokeCheck.queueInsertionsBeforeFailure--;
        }
        if ((Object) this == RedirectedLightSmokeCheck.heldWorld) {
            RedirectedLightSmokeCheck.heldTasks.add(task);
            ci.cancel();
        }
    }
}
