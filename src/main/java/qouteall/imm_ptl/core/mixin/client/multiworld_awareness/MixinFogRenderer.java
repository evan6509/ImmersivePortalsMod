package qouteall.imm_ptl.core.mixin.client.multiworld_awareness;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.render.MyRenderHelper;
import qouteall.imm_ptl.core.render.context_management.FogRendererContext;

@Mixin(value = FogRenderer.class, priority = 1100)
public class MixinFogRenderer {
    @Inject(method = "setupFog", at = @At("RETURN"))
    private void onExtractFog(
        Camera camera, int renderDistance, DeltaTracker delta,
        float worldDarkening, ClientLevel level, CallbackInfoReturnable<FogData> cir
    ) {
        FogData fog = cir.getReturnValue();
        FogRendererContext.captureFogColor(fog);
        // Capture per-view policy before drawing, when the portal context is active.
        fog.environmentalStart = MyRenderHelper.transformFogDistance(fog.environmentalStart);
        fog.environmentalEnd = MyRenderHelper.transformFogDistance(fog.environmentalEnd);
        fog.renderDistanceStart = MyRenderHelper.transformFogDistance(fog.renderDistanceStart);
        fog.renderDistanceEnd = MyRenderHelper.transformFogDistance(fog.renderDistanceEnd);
        fog.skyEnd = MyRenderHelper.transformFogDistance(fog.skyEnd);
        fog.cloudEnd = MyRenderHelper.transformFogDistance(fog.cloudEnd);
    }
}
