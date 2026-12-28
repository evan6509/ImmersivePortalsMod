package org.immersiveportals.verification.mixin;

import org.immersiveportals.verification.AddedEmptyReplaySmokeCheck;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.chunk_loading.ImmPtlClientChunkMap;

@Mixin(value = ImmPtlClientChunkMap.class, remap = false)
public abstract class ObserveAddedEmptyMapMixin {
    @Inject(method = "onSectionEmptinessChanged", at = @At("RETURN"))
    private void changed(int x, int y, int z, boolean empty, CallbackInfo ci) {
        AddedEmptyReplaySmokeCheck.emptiness((ImmPtlClientChunkMap)(Object)this, x, y, z, empty);
    }
}
