package org.immersiveportals.verification.mixin;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import org.immersiveportals.verification.ChunkEventReplaySmokeCheck;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ClientPacketListener.class, remap = false)
public abstract class ObserveChunkEventPacketMixin {
    @Inject(method = "handleBlockUpdate", at = @At("RETURN"))
    private void received(ClientboundBlockUpdatePacket packet, CallbackInfo ci) {
        ChunkEventReplaySmokeCheck.received(((ClientPacketListener)(Object)this).getLevel(), packet);
    }
}
