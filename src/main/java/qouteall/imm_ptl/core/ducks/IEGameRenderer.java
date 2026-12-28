package qouteall.imm_ptl.core.ducks;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.Lightmap;

public interface IEGameRenderer {
    /** Runs once per Minecraft frame, before camera update and state extraction. */
    void ip_prepareFrame(DeltaTracker deltaTracker, boolean renderWorld);

    Lightmap ip_getLightmapTextureManager();

    void ip_setLightmapTextureManager(Lightmap manager);
    
    /** The hurt, bobbing and nausea movement that renderLevel multiplies into the projection. */
    org.joml.Matrix4f ip_getViewEffects(net.minecraft.client.renderer.state.level.CameraRenderState camera, float worldPartialTicks);

    boolean ip_getDoRenderHand();
    
    void ip_setCamera(Camera camera);
    
    void ip_setIsRenderingPanorama(boolean cond);
}
