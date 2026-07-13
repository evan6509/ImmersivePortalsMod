package qouteall.imm_ptl.core.ducks;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
// TODO: MC 26.2 removed LightTexture; need to update to Lightmap/GpuTextureView
import net.minecraft.client.renderer.Lightmap;

public interface IEGameRenderer {
    void ip_setLightmapTextureManager(Lightmap manager);
    
    boolean ip_getDoRenderHand();
    
    void ip_setCamera(Camera camera);
    
    void ip_setIsRenderingPanorama(boolean cond);
}
