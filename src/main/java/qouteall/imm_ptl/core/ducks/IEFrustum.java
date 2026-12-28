package qouteall.imm_ptl.core.ducks;

import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import qouteall.q_misc_util.my_util.BoxPredicateF;

public interface IEFrustum {
    boolean ip_canDetermineInvisibleWithCamCoord(
        float minX, float minY, float minZ, float maxX, float maxY, float maxZ
    );
    
    /** Tests boxes relative to the camera; null if this frustum is not limited by a portal. */
    @Nullable BoxPredicateF ip_getOutsideOpeningTest();
    
    Vec3 ip_getViewVec3();
}
