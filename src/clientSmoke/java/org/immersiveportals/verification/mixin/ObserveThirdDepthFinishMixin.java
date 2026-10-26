package org.immersiveportals.verification.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.resource.CrossFrameResourcePool;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.immersiveportals.verification.ThirdDepthFailureSmokeCheck;
import org.spongepowered.asm.mixin.Mixin;

/** Observe each real finalizer; optionally throw only after the grandchild buffer action completes. */
@Mixin(value = {RenderBuffers.class, LevelRenderer.class, CrossFrameResourcePool.class, FogRenderer.class}, remap = false)
public abstract class ObserveThirdDepthFinishMixin {
    @WrapMethod(method = "endFrame")
    private void finish(Operation<Void> original) {
        ThirdDepthFailureSmokeCheck.finish(this, () -> original.call());
    }
}
