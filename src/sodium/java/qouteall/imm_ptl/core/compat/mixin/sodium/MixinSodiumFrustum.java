package qouteall.imm_ptl.core.compat.mixin.sodium;

import net.caffeinemc.mods.sodium.client.render.viewport.frustum.Frustum;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import qouteall.imm_ptl.core.compat.sodium_compatibility.OpeningFrustum;
import qouteall.imm_ptl.core.ducks.IEFrustum;

@Mixin(value = net.minecraft.client.renderer.culling.Frustum.class, priority = 1500)
public class MixinSodiumFrustum {
    @ModifyArg(method = "sodium$createViewport", index = 0, at = @At(value = "INVOKE",
        target = "Lnet/caffeinemc/mods/sodium/client/render/viewport/Viewport;<init>(Lnet/caffeinemc/mods/sodium/client/render/viewport/frustum/Frustum;Lorg/joml/Vector3d;)V"))
    private Frustum ip_narrowToOpening(Frustum original) {
        var outsideOpening = ((IEFrustum) this).ip_getOutsideOpeningTest();
        return outsideOpening == null ? original : new OpeningFrustum(original, outsideOpening);
    }
}
