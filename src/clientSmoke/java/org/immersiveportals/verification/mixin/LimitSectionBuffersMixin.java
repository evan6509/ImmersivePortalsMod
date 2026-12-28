package org.immersiveportals.verification.mixin;

import net.minecraft.client.renderer.SectionBufferBuilderPool;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** With few buffers, the dispatchers of the main view and of the portal views have to wait for each other. */
@Mixin(SectionBufferBuilderPool.class)
public abstract class LimitSectionBuffersMixin {
    @ModifyVariable(method = "allocate", at = @At("HEAD"), argsOnly = true)
    private static int limit(int workers) { return Integer.getInteger("immptl.clientSmoke.sectionBuffers", workers); }
}
