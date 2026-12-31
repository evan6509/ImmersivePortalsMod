package qouteall.imm_ptl.core.portal.custom_portal_gen;

import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.Nullable;

final class PortalCoordinates {
    private PortalCoordinates() {}

    @Nullable
    static BlockPos scale(BlockPos from, int divisor, int multiplier) {
        if (divisor <= 0 || multiplier <= 0) return null;
        long x = (long) from.getX() * multiplier / divisor;
        long y = (long) from.getY() * multiplier / divisor;
        long z = (long) from.getZ() * multiplier / divisor;
        if ((int) x != x || (int) y != y || (int) z != z) return null;
        return new BlockPos((int) x, (int) y, (int) z);
    }
}
