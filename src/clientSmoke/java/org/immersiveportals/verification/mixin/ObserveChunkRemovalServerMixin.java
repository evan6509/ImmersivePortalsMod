package org.immersiveportals.verification.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.immersiveportals.verification.ChunkRemovalReplaySmokeCheck;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import qouteall.imm_ptl.core.chunk_loading.ImmPtlChunkTracking;

@Mixin(value = ImmPtlChunkTracking.class, remap = false)
public abstract class ObserveChunkRemovalServerMixin {
    @WrapOperation(method = "*", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;send(Lnet/minecraft/network/protocol/Packet;)V"))
    private static void sending(ServerGamePacketListenerImpl listener, Packet<?> packet, Operation<Void> original) {
        ChunkRemovalReplaySmokeCheck.serverPacket(listener, packet);
        original.call(listener, packet);
    }
}
