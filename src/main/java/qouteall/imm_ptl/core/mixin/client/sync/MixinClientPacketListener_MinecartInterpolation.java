package qouteall.imm_ptl.core.mixin.client.sync;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundMoveMinecartPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.entity.vehicle.minecart.NewMinecartBehavior;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.IPGlobal;

@Mixin(ClientPacketListener.class)
public class MixinClientPacketListener_MinecartInterpolation {
    @Shadow
    private ClientLevel level;

    @Inject(
        method = "handleMinecartAlongTrack(Lnet/minecraft/network/protocol/game/ClientboundMoveMinecartPacket;)V",
        at = @At("RETURN")
    )
    private void onHandleMinecartAlongTrack(ClientboundMoveMinecartPacket packet, CallbackInfo ci) {
        if (IPGlobal.allowClientEntityPosInterpolation || packet.lerpSteps().isEmpty()) {
            return;
        }

        Entity entity = packet.getEntity(level);
        if (entity instanceof AbstractMinecart minecart &&
            minecart.getBehavior() instanceof NewMinecartBehavior) {
            // Snap after vanilla queues the steps, preserving its rotation and motion updates.
            minecart.setPos(packet.lerpSteps().getLast().position());
        }
    }
}
