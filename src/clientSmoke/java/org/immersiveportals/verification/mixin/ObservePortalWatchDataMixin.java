package org.immersiveportals.verification.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import org.immersiveportals.verification.PortalWatchDataPacketObserver;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Verification-only packet observation and opt-in receiver sensitivity controls. */
@Mixin(ClientPacketListener.class)
public abstract class ObservePortalWatchDataMixin {
    @Shadow private ClientLevel level;

    @Inject(method = "handleBlockEntityData", at = @At("HEAD"), cancellable = true)
    private void immptl$blockEntityControl(ClientboundBlockEntityDataPacket packet, CallbackInfo ci) {
        if (Boolean.getBoolean("immptl.clientSmoke.dropWatchBlockEntity")
            && PortalWatchDataPacketObserver.matches(level, packet)) ci.cancel();
    }

    @Inject(method = "handleBlockEntityData", at = @At("TAIL"))
    private void immptl$blockEntityObserved(ClientboundBlockEntityDataPacket packet, CallbackInfo ci) {
        PortalWatchDataPacketObserver.observe(level, packet);
    }

    @Inject(method = "handleSetEntityData", at = @At("HEAD"), cancellable = true)
    private void immptl$entityDataControl(ClientboundSetEntityDataPacket packet, CallbackInfo ci) {
        if (Boolean.getBoolean("immptl.clientSmoke.dropWatchEntityData")
            && PortalWatchDataPacketObserver.matches(level, packet)) ci.cancel();
    }

    @Inject(method = "handleSetEntityData", at = @At("TAIL"))
    private void immptl$entityDataObserved(ClientboundSetEntityDataPacket packet, CallbackInfo ci) {
        PortalWatchDataPacketObserver.observe(level, packet);
    }
}
