package qouteall.imm_ptl.core.render.context_management;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Lightmap;
import net.minecraft.world.level.Level;
import qouteall.imm_ptl.core.ducks.IEGameRenderer;
import qouteall.q_misc_util.Helper;

public class DimensionRenderHelper {
    private static final Minecraft client = Minecraft.getInstance();
    public final Level world;
    
    public final Lightmap lightmapTexture;

    private boolean ownsLightmap;
    
    public DimensionRenderHelper(Level world) {
        this.world = world;
        
        if (client.level == world) {
            IEGameRenderer gameRenderer = (IEGameRenderer) client.gameRenderer;
            
            lightmapTexture = gameRenderer.ip_getLightmapTextureManager();
            ownsLightmap = false;
        }
        else {
            lightmapTexture = new Lightmap();
            ownsLightmap = true;
            Helper.log("Created lightmap texture for " + world.dimension().identifier());
        }
    }
    
    public void tick() {
        // Lightmap no longer has tick() in MC 26.2
    }

    public void takeLightmapOwnership() {
        // A physical dimension switch leaves the previous manager owned by this helper.
        ownsLightmap = true;
    }
    
    public void cleanUp() {
        // GameRenderer keeps its current manager through world cleanup and closes it at shutdown.
        if (ownsLightmap && lightmapTexture !=
            ((IEGameRenderer) client.gameRenderer).ip_getLightmapTextureManager()) {
            lightmapTexture.close();
            ownsLightmap = false;
        }
    }
    
}
