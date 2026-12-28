package org.immersiveportals.verification.mixin;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import org.immersiveportals.verification.ChunkSetReplaySmokeCheck;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ClientPacketListener.class, remap = false)
public abstract class ObserveChunkSetPacketMixin {
    @Inject(method = "handleBlockUpdate", at = @At("RETURN"))
    private void received(ClientboundBlockUpdatePacket packet, CallbackInfo ci) {
        ChunkSetReplaySmokeCheck.received(((ClientPacketListener)(Object)this).getLevel(), packet);
    }
    @Inject(method = "handleLevelChunkWithLight", at = @At("RETURN"))
    private void chunk(ClientboundLevelChunkWithLightPacket packet, CallbackInfo ci) {
        ChunkSetReplaySmokeCheck.chunkPacket(((ClientPacketListener)(Object)this).getLevel(), packet);
    }
}
