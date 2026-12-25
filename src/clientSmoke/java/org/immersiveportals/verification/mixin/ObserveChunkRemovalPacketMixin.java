package org.immersiveportals.verification.mixin;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundForgetLevelChunkPacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import org.immersiveportals.verification.ChunkRemovalReplaySmokeCheck;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ClientPacketListener.class, remap = false)
public abstract class ObserveChunkRemovalPacketMixin {
    @Inject(method = "handleForgetLevelChunk", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/multiplayer/ClientChunkCache;drop(Lnet/minecraft/world/level/ChunkPos;)V"))
    private void before(ClientboundForgetLevelChunkPacket packet, CallbackInfo ci) {
        ChunkRemovalReplaySmokeCheck.beforePacket(((ClientPacketListener)(Object)this).getLevel(), packet);
    }
    @Inject(method = "handleForgetLevelChunk", at = @At("RETURN"))
    private void after(ClientboundForgetLevelChunkPacket packet, CallbackInfo ci) {
        ChunkRemovalReplaySmokeCheck.received(((ClientPacketListener)(Object)this).getLevel(), packet);
    }
    @Inject(method = "handleLevelChunkWithLight", at = @At("RETURN"))
    private void arrival(ClientboundLevelChunkWithLightPacket packet, CallbackInfo ci) {
        ChunkRemovalReplaySmokeCheck.arrival(((ClientPacketListener)(Object)this).getLevel(), packet);
    }
}
