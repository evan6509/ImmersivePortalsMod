package qouteall.imm_ptl.core.mixin.client;

import net.minecraft.world.entity.vehicle.minecart.NewMinecartBehavior;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.IPGlobal;

import java.util.List;

@Mixin(NewMinecartBehavior.class)
public class MixinNewMinecartBehavior {
    // Experimental minecarts interpolate queued movement steps instead of using InterpolationHandler.
    @Inject(
        method = "getCartLerpPosition(F)Lnet/minecraft/world/phys/Vec3;",
        at = @At("RETURN"),
        cancellable = true
    )
    private void onGetCartLerpPosition(float partialTicks, CallbackInfoReturnable<Vec3> cir) {
        NewMinecartBehavior behavior = (NewMinecartBehavior) (Object) this;
        if (IPGlobal.allowClientEntityPosInterpolation || !behavior.level().isClientSide()) {
            return;
        }

        List<NewMinecartBehavior.MinecartStep> steps = behavior.lerpSteps.isEmpty() ?
            behavior.currentLerpSteps : behavior.lerpSteps;
        if (!steps.isEmpty()) {
            // Only position snaps; vanilla still interpolates rotation and motion from the queued steps.
            cir.setReturnValue(steps.getLast().position());
        }
    }
}
