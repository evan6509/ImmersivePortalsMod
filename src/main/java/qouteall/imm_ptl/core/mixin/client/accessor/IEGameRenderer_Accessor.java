package qouteall.imm_ptl.core.mixin.client.accessor;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import com.mojang.blaze3d.platform.Lighting;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.client.DeltaTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(GameRenderer.class)
public interface IEGameRenderer_Accessor {
    @Invoker("extractCamera")
    void ip_extractCamera(DeltaTracker deltaTracker, float worldPartialTick, float cameraPartialTick);

    @Accessor("fogRenderer")
    FogRenderer ip_getFogRenderer();

    @Mutable @Accessor("fogRenderer")
    void ip_setFogRenderer(FogRenderer renderer);

    @Accessor("levelProjectionMatrixBuffer")
    ProjectionMatrixBuffer ip_getLevelProjectionBuffer();

    @Mutable @Accessor("levelProjectionMatrixBuffer")
    void ip_setLevelProjectionBuffer(ProjectionMatrixBuffer buffer);

    @Mutable @Accessor("featureRenderDispatcher")
    void ip_setFeatureRenderDispatcher(FeatureRenderDispatcher dispatcher);

    @Mutable @Accessor("lighting")
    void ip_setLighting(Lighting lighting);

    @Accessor("lightmapRenderStateExtractor")
    LightmapRenderStateExtractor ip_getLightmapRenderStateExtractor();

    @Mutable
    @Accessor("mainRenderTarget")
    void ip_setMainRenderTarget(RenderTarget target);

    @Mutable
    @Accessor("renderBuffers")
    void ip_setRenderBuffers(RenderBuffers buffers);
}
