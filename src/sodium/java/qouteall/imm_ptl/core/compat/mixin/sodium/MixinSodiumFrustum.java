package qouteall.imm_ptl.core.compat.mixin.sodium;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.caffeinemc.mods.sodium.client.render.viewport.Viewport;
import net.caffeinemc.mods.sodium.client.render.viewport.frustum.Frustum;
import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import qouteall.imm_ptl.core.compat.sodium_compatibility.OpeningFrustum;
import qouteall.imm_ptl.core.ducks.IEFrustum;
import qouteall.imm_ptl.core.render.context_management.PortalRendering;

@Mixin(value = net.minecraft.client.renderer.culling.Frustum.class, priority = 1500)
public class MixinSodiumFrustum {
    @WrapOperation(method = "sodium$createViewport", at = @At(value = "NEW",
        target = "net/caffeinemc/mods/sodium/client/render/viewport/Viewport"))
    private Viewport ip_portalViewport(Frustum frustum, Vector3d eye, Operation<Viewport> original) {
        var outside = ((IEFrustum) this).ip_getOutsideOpeningTest();
        var center = PortalRendering.boxTerrainCenter();
        if (center == null) {
            return original.call(outside == null ? frustum : new OpeningFrustum(frustum, outside, 0, 0, 0), eye);
        }
        // Sodium searches relative to its viewport, but its frustum still
        // expects positions relative to the actual (possibly very distant) eye.
        return original.call(new OpeningFrustum(frustum, outside,
            (float) (center.x - eye.x), (float) (center.y - eye.y), (float) (center.z - eye.z)),
            new Vector3d(center.x, center.y, center.z));
    }
}
