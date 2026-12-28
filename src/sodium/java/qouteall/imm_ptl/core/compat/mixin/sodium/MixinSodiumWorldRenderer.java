package qouteall.imm_ptl.core.compat.mixin.sodium;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import net.caffeinemc.mods.sodium.client.render.chunk.UniformBufferManager;
import net.caffeinemc.mods.sodium.client.render.chunk.map.ChunkTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.compat.sodium_compatibility.IESodiumWorldRenderer;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Sodium expects one renderer for a world. Here several show the same world at once. */
@Mixin(value = SodiumWorldRenderer.class, remap = false)
public abstract class MixinSodiumWorldRenderer implements IESodiumWorldRenderer {
    /** Renderers that currently show a world. */
    @Unique private static final List<MixinSodiumWorldRenderer> ip_loaded = new ArrayList<>();

    @Shadow private ClientLevel level;
    @Shadow private int renderDistance;
    @Shadow private Vector3d lastCameraPos;
    @Shadow private double lastCameraPitch;
    @Shadow private double lastCameraYaw;
    @Shadow private Matrix4f cullMatrix;
    @Shadow private boolean useTranslucencySorting;
    @Shadow private RenderSectionManager renderSectionManager;
    @Shadow private UniformBufferManager uniformBufferManager;

    @Inject(method = "loadLevel", at = @At("RETURN"))
    private void ip_onLoadLevel(ClientLevel level, CallbackInfo ci) {
        ip_loaded.add(this);
    }

    @Inject(method = "unloadLevel", at = @At("HEAD"))
    private void ip_onUnloadLevel(CallbackInfo ci) {
        ip_loaded.removeIf(renderer -> renderer == this);
    }

    @Unique
    private void ip_forEachOfWorld(Consumer<RenderSectionManager> action) {
        for (MixinSodiumWorldRenderer renderer : ip_loaded) {
            if (renderer.level == level && renderer.renderSectionManager != null) {
                action.accept(renderer.renderSectionManager);
            }
        }
    }

    /** The world has one queue of arrived and removed chunks, which the first reader empties. */
    @WrapOperation(method = "processChunkEvents", at = @At(value = "INVOKE",
        target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/map/ChunkTracker;forEachEvent(Lnet/caffeinemc/mods/sodium/client/render/chunk/map/ChunkTracker$ChunkEventHandler;Lnet/caffeinemc/mods/sodium/client/render/chunk/map/ChunkTracker$ChunkEventHandler;)V"))
    private void ip_shareChunkEvents(
        ChunkTracker tracker, ChunkTracker.ChunkEventHandler load, ChunkTracker.ChunkEventHandler unload,
        Operation<Void> original
    ) {
        original.call(tracker,
            (ChunkTracker.ChunkEventHandler) (x, z) -> ip_forEachOfWorld(manager -> manager.onChunkAdded(x, z)),
            (ChunkTracker.ChunkEventHandler) (x, z) -> ip_forEachOfWorld(manager -> manager.onChunkRemoved(x, z)));
    }

    /** Block and light changes are only reported to the main extractor of a world. */
    @WrapOperation(method = "scheduleRebuildForChunk", at = @At(value = "INVOKE",
        target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/RenderSectionManager;scheduleRebuild(IIIZ)V"))
    private void ip_shareRebuilds(
        RenderSectionManager own, int x, int y, int z, boolean playerChanged, Operation<Void> original
    ) {
        ip_forEachOfWorld(manager -> original.call(manager, x, y, z, playerChanged));
    }

    @Override
    public void ip_swapTerrain(SodiumWorldRenderer otherRenderer) {
        MixinSodiumWorldRenderer other = (MixinSodiumWorldRenderer) (Object) otherRenderer;
        if (level != other.level) throw new IllegalArgumentException("Terrain of different worlds");
        var sections = renderSectionManager;
        renderSectionManager = other.renderSectionManager;
        other.renderSectionManager = sections;
        var uniforms = uniformBufferManager;
        uniformBufferManager = other.uniformBufferManager;
        other.uniformBufferManager = uniforms;
        int distance = renderDistance;
        renderDistance = other.renderDistance;
        other.renderDistance = distance;
        boolean sorting = useTranslucencySorting;
        useTranslucencySorting = other.useTranslucencySorting;
        other.useTranslucencySorting = sorting;
        // The camera for which the sections were last listed and sorted.
        var pos = lastCameraPos;
        lastCameraPos = other.lastCameraPos;
        other.lastCameraPos = pos;
        double pitch = lastCameraPitch, yaw = lastCameraYaw;
        lastCameraPitch = other.lastCameraPitch;
        lastCameraYaw = other.lastCameraYaw;
        other.lastCameraPitch = pitch;
        other.lastCameraYaw = yaw;
        var matrix = cullMatrix;
        cullMatrix = other.cullMatrix;
        other.cullMatrix = matrix;
    }
}
