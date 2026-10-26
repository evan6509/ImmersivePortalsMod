package qouteall.imm_ptl.core.mixin.client.render;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.SectionUpdateTracker;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.core.SectionPos;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.ducks.IEMirrorRenderingState;
import qouteall.imm_ptl.core.render.context_management.PortalRendering;
import net.minecraft.client.multiplayer.ClientLevel;
import qouteall.imm_ptl.core.ducks.IEClientWorld;
import qouteall.imm_ptl.core.render.PortalViewState;
import qouteall.imm_ptl.core.chunk_loading.ImmPtlClientChunkMap;

@Mixin(LevelExtractor.class)
public abstract class MixinLevelExtractor_Mirror {
    @Shadow
    @Final
    private LevelRenderState levelRenderState;

    @Shadow private ClientLevel level;
    @Shadow private SectionUpdateTracker sectionUpdateTracker;
    @Unique private boolean ip_claimedChunkUpdates;

    @WrapOperation(method = "extract", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/multiplayer/ClientChunkCache;flipUpdateTrackingSets()V"))
    private void ip_claimChunkUpdates(ClientChunkCache cache, Operation<Void> original) {
        original.call(cache);
        ip_claimedChunkUpdates = true;
    }

    @WrapMethod(method = "extract")
    private void ip_restoreFailedSectionUpdates(DeltaTracker delta, Camera camera, float tick, Operation<Void> original) {
        ip_claimedChunkUpdates = false;
        try {
            original.call(delta, camera, tick);
        } catch (RuntimeException | Error failure) {
            if (ip_claimedChunkUpdates && level.getChunkSource() instanceof ImmPtlClientChunkMap chunkMap) {
                chunkMap.replayFailedEmptySectionAdditions(
                    (LevelExtractor) (Object) this, levelRenderState.chunkLoadingRenderState.addedEmptySections
                );
                chunkMap.replayFailedChunkArrivals(
                    (LevelExtractor) (Object) this, levelRenderState.chunkLoadingRenderState.addedLoadedChunks
                );
                chunkMap.replayFailedChunkRemovals(
                    (LevelExtractor) (Object) this, levelRenderState.chunkLoadingRenderState.removedLoadedChunks
                );
                chunkMap.replayFailedEmptySectionRemovals(
                    (LevelExtractor) (Object) this, levelRenderState.chunkLoadingRenderState.removedEmptySections
                );
            }
            // Extraction marks these sections clean before render compiles them.
            // A failed view never submits them; retain their rebuild requests for
            // the next extraction, including the original player-change priority.
            if (sectionUpdateTracker != null) {
                for (var update : levelRenderState.sectionUpdateRenderStates) {
                    long section = update.sectionNode();
                    sectionUpdateTracker.setDirty(SectionPos.x(section), SectionPos.y(section), SectionPos.z(section), update.playerChanged());
                }
            }
            throw failure;
        }
    }

    @Inject(method = "setSectionDirty(IIIZ)V", at = @At("RETURN"))
    private void ip_dirtyPortalViews(int x, int y, int z, boolean playerChanged, CallbackInfo ci) {
        // ClientLevel sends block/light notifications to its primary extractor.
        // Forward once from that owner; view extractors must not rebroadcast.
        if (level != null && ((IEClientWorld) level).ip_getLevelExtractor() == (Object) this) {
            PortalViewState.sectionDirty((LevelExtractor) (Object) this, level, x, y, z);
        }
    }

    @Inject(method = "allChanged", at = @At("RETURN"))
    private void ip_invalidatePortalViews(CallbackInfo ci) {
        if (level != null && ((IEClientWorld) level).ip_getLevelExtractor() == (Object) this) {
            PortalViewState.invalidateWorld(level);
        }
    }

    @Inject(
        method = "extract(Lnet/minecraft/client/DeltaTracker;Lnet/minecraft/client/Camera;F)V",
        at = @At("RETURN")
    )
    private void ip_captureMirrorPolicy(CallbackInfo ci) {
        ((IEMirrorRenderingState) levelRenderState).ip_setOddMirrorView(
            PortalRendering.isRenderingOddNumberOfMirrors()
        );
    }
}
