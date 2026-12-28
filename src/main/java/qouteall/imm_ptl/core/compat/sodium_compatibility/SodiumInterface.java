package qouteall.imm_ptl.core.compat.sodium_compatibility;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;

@Environment(EnvType.CLIENT)
public class SodiumInterface {
    
    /** Does nothing without Sodium. The implementation is in the sodium source set. */
    public static class Invoker {
        public boolean isSodiumPresent() {
            return false;
        }
        
        /** Exchanges the terrain of two renderers of the same world. */
        public void swapTerrain(LevelRenderer a, LevelRenderer b) {
        }
        
        public void onClientChunkLoaded(ClientLevel world, int chunkX, int chunkZ) {
        }
        
        public void onClientChunkUnloaded(ClientLevel world, int chunkX, int chunkZ) {
        }
    }
    
    public static Invoker invoker = new Invoker();
}
