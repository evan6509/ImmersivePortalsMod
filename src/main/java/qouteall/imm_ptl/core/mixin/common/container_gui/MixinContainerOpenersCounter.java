package qouteall.imm_ptl.core.mixin.common.container_gui;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ContainerUser;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.ContainerOpenersCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

@Mixin(ContainerOpenersCounter.class)
public abstract class MixinContainerOpenersCounter {
    @Shadow
    public abstract boolean isOwnContainer(Player player);
    
    // Keep vanilla's non-player container users and include players viewing through portals.
    @Inject(method = "getEntitiesWithContainerOpen", at = @At("RETURN"), cancellable = true)
    private void includeRemotePlayers(
        Level level, BlockPos pos, CallbackInfoReturnable<List<ContainerUser>> cir
    ) {
        MinecraftServer server = level.getServer();
        if (server == null) {
            return;
        }

        List<ContainerUser> list = new ArrayList<>(cir.getReturnValue());
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!player.isSpectator() && isOwnContainer(player) && !list.contains(player)) {
                list.add(player);
            }
        }
        
        cir.setReturnValue(list);
    }
}
