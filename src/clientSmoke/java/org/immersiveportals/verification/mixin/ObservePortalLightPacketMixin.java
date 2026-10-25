package org.immersiveportals.verification.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacket;
import org.immersiveportals.verification.PortalWatchLightPacketObserver;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Test-only observation of real ClientboundLightUpdatePacket handling. */
@Mixin(ClientPacketListener.class)
public abstract class ObservePortalLightPacketMixin {
    @Shadow
    private ClientLevel level;

    @Inject(method = "handleLightUpdatePacket", at = @At("HEAD"))
    private void observePortalLightPacket(ClientboundLightUpdatePacket packet, CallbackInfo ci) {
        PortalWatchLightPacketObserver.observe(level, packet);
    }
}
