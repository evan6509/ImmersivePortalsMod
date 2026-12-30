package qouteall.imm_ptl.core.mixin.client.render;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.chunk_loading.PerformanceLevel;
import qouteall.imm_ptl.core.miscellaneous.ClientPerformanceMonitor;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;

@Mixin(Options.class)
public abstract class MixinOptions {
    // Vanilla and Sodium both consult this during terrain discovery. Leave the
    // saved option and all reads outside the scoped destination render alone.
    @ModifyReturnValue(method = "getEffectiveRenderDistance", at = @At("RETURN"))
    private int ip_viewDistance(int original) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || !client.isSameThread() || !WorldRenderInfo.isRendering()) return original;
        return PerformanceLevel.getViewDistance(original, WorldRenderInfo.getTopRenderInfo().renderDistance,
            IPGlobal.enableClientPerformanceAdjustment ? ClientPerformanceMonitor.level : PerformanceLevel.good,
            IPGlobal.reducedPortalRendering);
    }
}
