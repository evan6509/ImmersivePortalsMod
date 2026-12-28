package qouteall.imm_ptl.core.mixin.client.render;

import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import qouteall.imm_ptl.core.ducks.IELevelExtractor;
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
public abstract class MixinLevelExtractor_Mirror implements IELevelExtractor {
    @Shadow
    @Final
    private LevelRenderState levelRenderState;

    @Shadow private ClientLevel level;
    @Shadow private SectionUpdateTracker sectionUpdateTracker;
    @Unique private boolean ip_claimedChunkUpdates;
    @Shadow private double prevCamRotX;
    @Shadow private double prevCamRotY;
    @Shadow private int lastViewDistance;
    @Shadow private boolean shouldInvalidateCompiledGeometry;
    @Shadow private boolean shouldResetLevelRenderData;

    @Override
    public void ip_swapTerrain(LevelExtractor otherExtractor) {
        MixinLevelExtractor_Mirror other = (MixinLevelExtractor_Mirror) (Object) otherExtractor;
        var tracker = sectionUpdateTracker;
        sectionUpdateTracker = other.sectionUpdateTracker;
        other.sectionUpdateTracker = tracker;
        // Each list of visible sections was made for the other camera.
        prevCamRotX = prevCamRotY = other.prevCamRotX = other.prevCamRotY = Double.MIN_VALUE;
        int distance = lastViewDistance;
        lastViewDistance = other.lastViewDistance;
        other.lastViewDistance = distance;
        boolean invalidate = shouldInvalidateCompiledGeometry, reset = shouldResetLevelRenderData;
        shouldInvalidateCompiledGeometry = other.shouldInvalidateCompiledGeometry;
        shouldResetLevelRenderData = other.shouldResetLevelRenderData;
        other.shouldInvalidateCompiledGeometry = invalidate;
        other.shouldResetLevelRenderData = reset;
    }

    @ModifyExpressionValue(method = "extract", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/core/SectionPos;of(Lnet/minecraft/core/Position;)Lnet/minecraft/core/SectionPos;"))
    private SectionPos ip_boxUpdateCenter(SectionPos original) {
        var center = PortalRendering.boxTerrainCenter();
        return center == null ? original : SectionPos.of(center);
    }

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

    /**
     * Vanilla lists the visible sections again when the camera turns. The opening of a portal
     * covers other directions whenever the camera moves, and views change between portals.
     */
    @ModifyExpressionValue(method = "extract", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/SectionOcclusionGraph;consumeFrustumUpdate()Z"))
    private boolean ip_followPortalOpening(boolean original) {
        return original || WorldRenderInfo.isRendering();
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
