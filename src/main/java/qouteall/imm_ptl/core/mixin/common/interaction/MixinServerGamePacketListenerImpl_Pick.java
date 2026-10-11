package qouteall.imm_ptl.core.mixin.common.interaction;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import qouteall.imm_ptl.core.block_manipulation.BlockManipulationServer;

@Mixin(ServerGamePacketListenerImpl.class)
public class MixinServerGamePacketListenerImpl_Pick {
    @Redirect(
        method = "handlePickItemFromBlock",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;level()Lnet/minecraft/server/level/ServerLevel;"
        )
    )
    private ServerLevel redirectPickWorld(ServerPlayer player) {
        BlockManipulationServer.Context context = BlockManipulationServer.REDIRECT_CONTEXT.get();
        return context == null ? player.level() : context.world();
    }

    @WrapOperation(
        method = "handlePickItemFromBlock",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;isWithinBlockInteractionRange(Lnet/minecraft/core/BlockPos;D)Z"
        )
    )
    private boolean wrapPickReach(
        ServerPlayer player, BlockPos pos, double padding, Operation<Boolean> original
    ) {
        BlockManipulationServer.Context context = BlockManipulationServer.REDIRECT_CONTEXT.get();
        if (context == null) {
            return original.call(player, pos, padding);
        }
        return BlockManipulationServer.canPlayerReach(context.world().dimension(), player, pos);
    }
}
