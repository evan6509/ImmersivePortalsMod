package qouteall.imm_ptl.core.portal.custom_portal_gen;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PortalCoordinatesTest {
    private static final BlockPos POSITION = new BlockPos(-28000000, -64, 24000000);

    @Test void bothDirectionsRejectInvalidRatios() {
        for (int bad : new int[]{0, -1, Integer.MIN_VALUE}) {
            assertNull(PortalCoordinates.scale(POSITION, bad, 1));
            assertNull(PortalCoordinates.scale(POSITION, 1, bad));
        }
    }

    @Test void multiplicationDoesNotWrap() {
        assertEquals(POSITION, PortalCoordinates.scale(POSITION, Integer.MAX_VALUE, Integer.MAX_VALUE));
        assertNull(PortalCoordinates.scale(POSITION, 1, Integer.MAX_VALUE));
        assertEquals(POSITION, PortalCoordinates.scale(PortalCoordinates.scale(POSITION, 8, 1), 1, 8));
        assertEquals(new BlockPos(-1, 1, 0), PortalCoordinates.scale(new BlockPos(-9, 9, -7), 8, 1));
    }
}
