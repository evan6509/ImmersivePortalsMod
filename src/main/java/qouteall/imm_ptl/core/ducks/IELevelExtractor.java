package qouteall.imm_ptl.core.ducks;

import net.minecraft.client.renderer.extract.LevelExtractor;

public interface IELevelExtractor {
    /** Exchanges what this extractor knows about its renderer's terrain with another extractor of the same world. */
    void ip_swapTerrain(LevelExtractor other);
}
