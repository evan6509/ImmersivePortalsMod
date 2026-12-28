package org.immersiveportals.verification.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundLevelEventPacket;
import org.immersiveportals.verification.CrossWorldParticleSmokeCheck;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ClientPacketListener.class)
public abstract class ObserveCrossWorldParticlePacketMixin {
    @WrapMethod(method = "handleLevelEvent")
    private void event(ClientboundLevelEventPacket packet, Operation<Void> original) {
        CrossWorldParticleSmokeCheck.packet(packet, () -> original.call(packet));
    }
}
