package qouteall.imm_ptl.core.mixin.common.collision;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import qouteall.imm_ptl.core.ducks.IEEntity;

@SuppressWarnings("resource")
@Mixin(Player.class)
public abstract class MixinPlayer_Collision {
    
    @WrapOperation(
        method = "canPlayerFitWithinBlocksAndEntitiesWhen",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;noCollision(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Z")
    )
    private boolean ip_checkActivePoseCollision(Level level, Entity player, AABB box, Operation<Boolean> original) {
        IEEntity extension = (IEEntity) player;
        if (!extension.ip_isCollidingWithPortal()) {
            return original.call(level, player, box);
        }
        // Keep the pose box produced by vanilla and other mods, including
        // GravityChanger's directional dimensions, then clip its active region.
        AABB activeCollisionBox = extension.ip_getActiveCollisionBox(box);
        if (activeCollisionBox == null) {
            return true;
        }
        return original.call(level, player, activeCollisionBox);
    }
}
