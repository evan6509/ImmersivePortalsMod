package org.immersiveportals.verification.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.resource.CrossFrameResourcePool;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.immersiveportals.verification.ThirdDepthExtractSmokeCheck;
import org.spongepowered.asm.mixin.Mixin;

/** Observe each real finalizer during extraction-failure unwinding. */
@Mixin(value = {RenderBuffers.class, LevelRenderer.class, CrossFrameResourcePool.class, FogRenderer.class}, remap = false)
public abstract class ObserveThirdDepthExtractFinishMixin {
    @WrapMethod(method = "endFrame")
    private void finish(Operation<Void> original) {
        ThirdDepthExtractSmokeCheck.finish(this, () -> original.call());
    }
}
