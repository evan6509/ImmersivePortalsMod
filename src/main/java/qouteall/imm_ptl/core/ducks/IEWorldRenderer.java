package qouteall.imm_ptl.core.ducks;

import net.minecraft.client.renderer.LevelRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.world.entity.Entity;

public interface IEWorldRenderer {
    net.minecraft.client.renderer.feature.FeatureRenderDispatcher ip_getFeatureDispatcher();
    void ip_setFeatureDispatcher(net.minecraft.client.renderer.feature.FeatureRenderDispatcher dispatcher);

    void ip_myRenderEntity(
        Entity entity,
        double cameraX,
        double cameraY,
        double cameraZ,
        float partialTick,
        PoseStack matrixStack,
        SubmitNodeCollector vertexConsumerProvider
    );
    
    RenderBuffers ip_getRenderBuffers();
    
    void ip_setRenderBuffers(RenderBuffers arg);
    
    void portal_setChunkInfoList(ObjectArrayList<SectionRenderDispatcher.RenderSection> arg);
    
    /** Exchanges the terrain meshes and visibility graph with another renderer of the same world. */
    void ip_swapTerrain(LevelRenderer other);

    LevelRenderState ip_getLevelRenderState();

    void ip_setLevelRenderState(LevelRenderState state);
}
