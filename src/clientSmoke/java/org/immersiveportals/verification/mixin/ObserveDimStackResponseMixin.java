package org.immersiveportals.verification.mixin;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.immersiveportals.verification.DimStackRejectionSmokeCheck;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
public abstract class ObserveDimStackResponseMixin {
    @Inject(method = "sendSystemMessage(Lnet/minecraft/network/chat/Component;Z)V", at = @At("HEAD"))
    private void observe(Component message, boolean overlay, CallbackInfo ci) {
        DimStackRejectionSmokeCheck.observeResponse((ServerPlayer) (Object) this, message);
    }
}
