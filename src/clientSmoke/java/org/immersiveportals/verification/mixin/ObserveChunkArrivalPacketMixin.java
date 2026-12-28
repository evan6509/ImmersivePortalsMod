package org.immersiveportals.verification.mixin;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import org.immersiveportals.verification.ChunkArrivalReplaySmokeCheck;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ClientPacketListener.class, remap = false)
public abstract class ObserveChunkArrivalPacketMixin {
    @Inject(method = "handleLevelChunkWithLight", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/multiplayer/ClientPacketListener;updateLevelChunk(IILnet/minecraft/network/protocol/game/ClientboundLevelChunkPacketData;)V"))
    private void before(ClientboundLevelChunkWithLightPacket packet, CallbackInfo ci) {
        ChunkArrivalReplaySmokeCheck.beforePacket(((ClientPacketListener)(Object)this).getLevel(), packet);
    }

    @Inject(method = "handleLevelChunkWithLight", at = @At("RETURN"))
    private void after(ClientboundLevelChunkWithLightPacket packet, CallbackInfo ci) {
        ChunkArrivalReplaySmokeCheck.received(((ClientPacketListener)(Object)this).getLevel(), packet);
    }
}
