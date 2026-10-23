package qouteall.imm_ptl.core.mixin.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import qouteall.imm_ptl.core.ducks.IEWorldRenderer;

import java.util.Objects;

@Mixin(LevelRenderer.class)
public abstract class MixinLevelRenderer implements IEWorldRenderer {
    @Shadow
    @Final
    private EntityRenderDispatcher entityRenderDispatcher;

    @Shadow @Final @Mutable
    private net.minecraft.client.renderer.feature.FeatureRenderDispatcher featureRenderDispatcher;

    @Override
    public net.minecraft.client.renderer.feature.FeatureRenderDispatcher ip_getFeatureDispatcher() {
        return featureRenderDispatcher;
    }

    @Override
    public void ip_setFeatureDispatcher(net.minecraft.client.renderer.feature.FeatureRenderDispatcher dispatcher) {
        featureRenderDispatcher = dispatcher;
    }


    @Shadow
    @Final
    @Mutable
    private RenderBuffers renderBuffers;

    @Shadow
    @Final
    @Mutable
    private ObjectArrayList<SectionRenderDispatcher.RenderSection> visibleSections;

    @Shadow
    @Final
    @Mutable
    private LevelRenderState levelRenderState;

    @Override
    public void ip_myRenderEntity(
        Entity entity,
        double cameraX,
        double cameraY,
        double cameraZ,
        float partialTick,
        PoseStack matrixStack,
        SubmitNodeCollector collector
    ) {
        EntityRenderState state = entityRenderDispatcher.extractEntity(entity, partialTick);
        entityRenderDispatcher.submit(
            state, levelRenderState.cameraRenderState,
            state.x - cameraX, state.y - cameraY, state.z - cameraZ,
            matrixStack, collector
        );
    }

    @Override
    public RenderBuffers ip_getRenderBuffers() {
        return renderBuffers;
    }

    @Override
    public void ip_setRenderBuffers(RenderBuffers arg) {
        renderBuffers = Objects.requireNonNull(arg);
    }

    @Override
    public void portal_setChunkInfoList(ObjectArrayList<SectionRenderDispatcher.RenderSection> arg) {
        visibleSections = Objects.requireNonNull(arg);
    }

    @Override
    public LevelRenderState ip_getLevelRenderState() {
        return levelRenderState;
    }

    @Override
    public void ip_setLevelRenderState(LevelRenderState state) {
        levelRenderState = Objects.requireNonNull(state);
    }
}
