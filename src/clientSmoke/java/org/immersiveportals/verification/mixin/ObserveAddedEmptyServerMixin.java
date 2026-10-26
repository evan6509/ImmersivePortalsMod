package org.immersiveportals.verification.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import org.immersiveportals.verification.AddedEmptyReplaySmokeCheck;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import java.util.List;

@Mixin(value = ChunkHolder.class, remap = false)
public abstract class ObserveAddedEmptyServerMixin {
    @Shadow @Final private LevelHeightAccessor levelHeightAccessor;

    @WrapOperation(method = "broadcastChanges", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/server/level/ChunkHolder;broadcast(Ljava/util/List;Lnet/minecraft/network/protocol/Packet;)V"))
    private void ordinaryBroadcast(ChunkHolder holder, List<ServerPlayer> players, Packet<?> packet, Operation<Void> original) {
        AddedEmptyReplaySmokeCheck.serverPacket((Level)levelHeightAccessor, players, packet);
        original.call(holder, players, packet);
    }
}
