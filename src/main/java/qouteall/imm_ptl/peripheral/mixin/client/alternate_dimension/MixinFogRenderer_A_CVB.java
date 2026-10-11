package qouteall.imm_ptl.peripheral.mixin.client.alternate_dimension;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import qouteall.imm_ptl.peripheral.alternate_dimension.AlternateDimensions;

@Mixin(FogRenderer.class)
public class MixinFogRenderer_A_CVB {
    // Keep alternate dimensions bright below the void-darkness threshold.
    @WrapOperation(
        method = "computeFogColor",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;position()Lnet/minecraft/world/phys/Vec3;")
    )
    private Vec3 wrapDarknessPosition(
        Camera camera, Operation<Vec3> original, @Local(argsOnly = true) ClientLevel level
    ) {
        Vec3 pos = original.call(camera);
        return AlternateDimensions.isAlternateDimension(level) ?
            new Vec3(pos.x, Math.max(32.0, pos.y), pos.z) : pos;
    }
}
