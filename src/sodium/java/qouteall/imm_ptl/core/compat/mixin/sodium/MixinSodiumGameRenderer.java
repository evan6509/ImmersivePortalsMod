package qouteall.imm_ptl.core.compat.mixin.sodium;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.caffeinemc.mods.sodium.client.util.FogParameters;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.GameRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;

/** Sodium takes these from the main camera's pass. A portal view has its own. */
@Mixin(value = GameRenderer.class, priority = 1500)
public abstract class MixinSodiumGameRenderer {
    @Shadow public abstract GameRenderState gameRenderState();

    @ModifyReturnValue(method = "sodium$getProjectionMatrix", at = @At("RETURN"))
    private Matrix4fc ip_useViewProjection(Matrix4fc original) {
        return WorldRenderInfo.isRendering() ? ip_viewCamera().projectionMatrix : original;
    }

    @ModifyReturnValue(method = "sodium$getFogParameters", at = @At("RETURN"))
    private FogParameters ip_useViewFog(FogParameters original) {
        if (!WorldRenderInfo.isRendering()) return original;
        var fog = ip_viewCamera().fogData;
        return new FogParameters(fog.color.x, fog.color.y, fog.color.z, fog.color.w,
            fog.environmentalStart, fog.environmentalEnd, fog.renderDistanceStart, fog.renderDistanceEnd);
    }

    private CameraRenderState ip_viewCamera() {
        return gameRenderState().levelRenderState.cameraRenderState;
    }
}
