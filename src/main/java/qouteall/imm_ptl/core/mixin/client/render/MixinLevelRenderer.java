package qouteall.imm_ptl.core.mixin.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import qouteall.imm_ptl.core.ducks.IEWorldRenderer;

/**
 * MC 26.2: This mixin was removed from imm_ptl.mixins.json because LevelRenderer
 * was heavily refactored. All method bodies are stubbed out.
 */
@Mixin(value = LevelRenderer.class)
public class MixinLevelRenderer implements IEWorldRenderer {
    
    @Override
    public EntityRenderDispatcher ip_getEntityRenderDispatcher() {
        // TODO: MC 26.2 - removed from config
        return null;
    }
    
    @Override
    public ViewArea ip_getBuiltChunkStorage() {
        // TODO: MC 26.2 - removed from config
        return null;
    }
    
    @Override
    public void ip_myRenderEntity(
        Entity entity,
        double cameraX,
        double cameraY,
        double cameraZ,
        float partialTick,
        PoseStack matrixStack,
        SubmitNodeCollector vertexConsumerProvider
    ) {
        // TODO: MC 26.2 - removed from config
    }
    
    @Override
    public PostChain portal_getTransparencyShader() {
        // TODO: MC 26.2 - removed from config
        return null;
    }
    
    @Override
    public void portal_setTransparencyShader(PostChain arg) {
        // TODO: MC 26.2 - removed from config
    }
    
    @Override
    public RenderBuffers ip_getRenderBuffers() {
        // TODO: MC 26.2 - removed from config
        return null;
    }
    
    @Override
    public void ip_setRenderBuffers(RenderBuffers arg) {
        // TODO: MC 26.2 - removed from config
    }
    
    @Override
    public Frustum portal_getFrustum() {
        // TODO: MC 26.2 - removed from config
        return null;
    }
    
    @Override
    public void portal_setFrustum(Frustum arg) {
        // TODO: MC 26.2 - removed from config
    }
    
    @Override
    public void portal_fullyDispose() {
        // TODO: MC 26.2 - removed from config
    }
    
    @Override
    public void portal_setChunkInfoList(ObjectArrayList<SectionRenderDispatcher.RenderSection> arg) {
        // TODO: MC 26.2 - removed from config
    }
    
    @Override
    public ObjectArrayList<SectionRenderDispatcher.RenderSection> portal_getChunkInfoList() {
        // TODO: MC 26.2 - removed from config
        return null;
    }
}
