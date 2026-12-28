package qouteall.imm_ptl.core.ducks;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

public interface IECamera {
    void ip_copyPortalView(net.minecraft.client.Camera source, Vec3 pos, ClientLevel world);
    /** Turns camera-facing quads towards a transformed view, without changing the cached view matrix. */
    void ip_setBillboardOrientation(org.joml.Quaternionf orientation);
    void ip_resetState(Vec3 pos, ClientLevel currWorld);
    
    void portal_setPos(Vec3 pos);
    
    float ip_getCameraY();
    
    float ip_getLastCameraY();
    
    void ip_setCameraY(float cameraY, float lastCameraY);
    
    void portal_setFocusedEntity(Entity arg);
    
    void ip_setRotation(float yRot, float xRot);
}
