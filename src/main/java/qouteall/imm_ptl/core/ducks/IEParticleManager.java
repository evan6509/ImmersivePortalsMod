package qouteall.imm_ptl.core.ducks;

import net.minecraft.client.multiplayer.ClientLevel;

public interface IEParticleManager {
    ClientLevel ip_getWorld();

    void ip_setWorld(ClientLevel world);
}
