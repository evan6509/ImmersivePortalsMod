package org.immersiveportals.verification.mixin;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import org.immersiveportals.verification.AddedEmptyReplaySmokeCheck;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ClientPacketListener.class, remap = false)
public abstract class ObserveAddedEmptyPacketMixin {
    @Inject(method = "handleBlockUpdate", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;setServerVerifiedBlockState(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)V"))
    private void before(ClientboundBlockUpdatePacket packet, CallbackInfo ci) {
        AddedEmptyReplaySmokeCheck.beforePacket(((ClientPacketListener)(Object)this).getLevel(), packet);
    }
    @Inject(method = "handleBlockUpdate", at = @At("RETURN"))
    private void received(ClientboundBlockUpdatePacket packet, CallbackInfo ci) {
        AddedEmptyReplaySmokeCheck.received(((ClientPacketListener)(Object)this).getLevel(), packet);
    }
    @Inject(method = "handleLevelChunkWithLight", at = @At("RETURN"))
    private void chunk(ClientboundLevelChunkWithLightPacket packet, CallbackInfo ci) {
        AddedEmptyReplaySmokeCheck.chunkPacket(((ClientPacketListener)(Object)this).getLevel(), packet);
    }
}
