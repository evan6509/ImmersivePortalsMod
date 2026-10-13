package qouteall.imm_ptl.core.mixin.client.render;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.render.RenderViewResources;

@Mixin(LevelExtractor.class)
public abstract class MixinLevelExtractor_ViewState {
    private RenderViewResources.View ip_view() {
        return RenderViewResources.forExtractor((LevelExtractor) (Object) this);
    }

    @Redirect(method = "extract", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientChunkCache;addedLoadedChunks()Lit/unimi/dsi/fastutil/longs/LongOpenHashSet;"))
    private LongOpenHashSet ip_addedChunks(ClientChunkCache cache) {
        return ip_view() == null ? cache.addedLoadedChunks() : ip_view().addedChunks;
    }

    @Redirect(method = "extract", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientChunkCache;removedLoadedChunks()Lit/unimi/dsi/fastutil/longs/LongOpenHashSet;"))
    private LongOpenHashSet ip_removedChunks(ClientChunkCache cache) {
        return ip_view() == null ? cache.removedLoadedChunks() : ip_view().removedChunks;
    }

    @Redirect(method = "extract", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientChunkCache;addedEmptySections()Lit/unimi/dsi/fastutil/longs/LongOpenHashSet;"))
    private LongOpenHashSet ip_addedEmpty(ClientChunkCache cache) {
        return ip_view() == null ? cache.addedEmptySections() : ip_view().addedEmpty;
    }

    @Redirect(method = "extract", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientChunkCache;removedEmptySections()Lit/unimi/dsi/fastutil/longs/LongOpenHashSet;"))
    private LongOpenHashSet ip_removedEmpty(ClientChunkCache cache) {
        return ip_view() == null ? cache.removedEmptySections() : ip_view().removedEmpty;
    }

    @Redirect(method = "extract", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientChunkCache;flipUpdateTrackingSets()V"))
    private void ip_publishOnce(ClientChunkCache cache) {
        if (ip_view() == null) {
            cache.flipUpdateTrackingSets();
        }
    }

    @Inject(method = "setSectionDirty(III)V", at = @At("RETURN"))
    private void ip_dirtyViews(int x, int y, int z, CallbackInfo ci) {
        RenderViewResources.propagate((LevelExtractor) (Object) this, view -> view.setSectionDirty(x, y, z));
    }

    @Inject(method = "blockChanged", at = @At("RETURN"))
    private void ip_blockViews(BlockPos pos, int flags, CallbackInfo ci) {
        RenderViewResources.propagate((LevelExtractor) (Object) this, view -> view.blockChanged(pos, flags));
    }

    @Inject(method = "allChanged", at = @At("RETURN"))
    private void ip_reloadViews(CallbackInfo ci) {
        RenderViewResources.invalidate((LevelExtractor) (Object) this);
    }
}
