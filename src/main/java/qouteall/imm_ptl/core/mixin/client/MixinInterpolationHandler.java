package qouteall.imm_ptl.core.mixin.client;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.McHelper;
import qouteall.imm_ptl.core.ducks.IEEntity;

@Mixin(InterpolationHandler.class)
public abstract class MixinInterpolationHandler {
    @Shadow
    @Final
    private Entity entity;

    @Shadow
    private Vec3 previousTickPosition;

    @Shadow
    public abstract boolean hasActiveInterpolation();

    // Let vanilla store the target and run its interpolation-start callback before snapping position.
    @Inject(
        method = "interpolateTo(Lnet/minecraft/world/phys/Vec3;FF)V",
        at = @At("RETURN")
    )
    private void onInterpolateTo(Vec3 position, float yaw, float pitch, CallbackInfo ci) {
        if (!entity.level().isClientSide() ||
            !(entity instanceof LivingEntity || entity instanceof AbstractMinecart)) {
            return;
        }

        if (!IPGlobal.allowClientEntityPosInterpolation) {
            entity.setPos(position);
        }
        else if (entity instanceof LivingEntity &&
            ((IEEntity) entity).ip_getCollidingPortal() != null &&
            entity.position().distanceToSqr(position) > 4) {
            // Avoid interpolating a living entity across the gap of a portal in the same dimension.
            McHelper.setPosAndLastTickPos(
                entity, position, position.subtract(McHelper.getWorldVelocity(entity))
            );
            McHelper.updateBoundingBox(entity);
        }
        else {
            return;
        }

        // The handler compensates for movement since this position; a snap must not shift its target.
        if (hasActiveInterpolation()) {
            previousTickPosition = entity.position();
        }
    }
}
