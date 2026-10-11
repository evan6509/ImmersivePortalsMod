package qouteall.imm_ptl.core.mixin.common.collision;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Projectile.class)
public abstract class MixinProjectile extends MixinEntity {
    
    // make it recognize the owner in another dimension
    @Redirect(
        method = "getOwner",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/entity/EntityReference;getEntity(Lnet/minecraft/world/entity/EntityReference;Lnet/minecraft/world/level/Level;)Lnet/minecraft/world/entity/Entity;"
        )
    )
    private Entity redirectGetEntityFromUuid(
        EntityReference<Entity> owner, Level level
    ) {
        if (owner == null) {
            return null;
        }
        if (!(level instanceof ServerLevel serverLevel)) {
            return EntityReference.getEntity(owner, level);
        }
        // Resolve persisted UUIDs across dimensions while retaining the current
        // reference cache and vanilla removed-entity/type checks.
        return owner.getEntity(uuid -> {
            Entity localOwner = serverLevel.getEntity(uuid);
            if (localOwner != null) {
                return localOwner;
            }
            for (ServerLevel world : serverLevel.getServer().getAllLevels()) {
                Entity remoteOwner = world.getEntity(uuid);
                if (remoteOwner != null) {
                    return remoteOwner;
                }
            }
            return null;
        }, Entity.class);
    }
    
//    @Shadow
//    public abstract void onHit(HitResult hitResult);
//
//    @Inject(method = "Lnet/minecraft/world/entity/projectile/Projectile;onHit(Lnet/minecraft/world/phys/HitResult;)V", at = @At(value = "HEAD"), cancellable = true)
//    protected void onHit(HitResult hitResult, CallbackInfo ci) {
//        Entity this_ = (Entity) (Object) this;
//        if (hitResult instanceof BlockHitResult) {
//            Block hittingBlock = this_.level().getBlockState(((BlockHitResult) hitResult).getBlockPos()).getBlock();
//            if (hitResult.getType() == HitResult.Type.BLOCK &&
//                hittingBlock == PortalPlaceholderBlock.instance
//            ) {
//                ci.cancel();
//            }
//        }
//    }
//
    
}
