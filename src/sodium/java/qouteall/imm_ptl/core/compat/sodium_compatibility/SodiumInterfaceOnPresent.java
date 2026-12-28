package qouteall.imm_ptl.core.compat.sodium_compatibility;

import net.caffeinemc.mods.sodium.client.render.chunk.map.ChunkStatus;
import net.caffeinemc.mods.sodium.client.render.chunk.map.ChunkTrackerHolder;
import net.caffeinemc.mods.sodium.client.world.LevelRendererExtension;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;

/** Every level renderer, also that of a portal view, owns a Sodium renderer. */
public final class SodiumInterfaceOnPresent extends SodiumInterface.Invoker {
    @Override
    public boolean isSodiumPresent() {
        return true;
    }

    @Override
    public void swapTerrain(LevelRenderer a, LevelRenderer b) {
        ((IESodiumWorldRenderer) ((LevelRendererExtension) a).sodium$getWorldRenderer())
            .ip_swapTerrain(((LevelRendererExtension) b).sodium$getWorldRenderer());
    }

    // Sodium reports these from the vanilla chunk cache, which the mod replaces.
    @Override
    public void onClientChunkLoaded(ClientLevel world, int x, int z) {
        ChunkTrackerHolder.get(world).onChunkStatusAdded(x, z, ChunkStatus.FLAG_HAS_BLOCK_DATA);
    }

    @Override
    public void onClientChunkUnloaded(ClientLevel world, int x, int z) {
        ChunkTrackerHolder.get(world).onChunkStatusRemoved(x, z, ChunkStatus.FLAG_HAS_BLOCK_DATA);
    }
}
