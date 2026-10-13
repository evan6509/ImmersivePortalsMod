package qouteall.imm_ptl.core.compat.mixin.sodium;

import net.caffeinemc.mods.sodium.client.render.chunk.occlusion.OcclusionCuller;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;

@Mixin(value = OcclusionCuller.class, remap = false)
public class MixinSodiumOcclusionCuller {
    @ModifyVariable(method = "findVisible", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private boolean ip_useOcclusionCulling(boolean original) {
        // A view camera can lie behind its destination's oblique clipping plane.
        return original && !WorldRenderInfo.isRendering();
    }
}
