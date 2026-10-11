package qouteall.imm_ptl.core.mixin.client.accessor;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GameRenderer.class)
public interface IEGameRenderer_Accessor {
    @Accessor("fogRenderer")
    FogRenderer ip_getFogRenderer();

    @Accessor("lightmapRenderStateExtractor")
    LightmapRenderStateExtractor ip_getLightmapRenderStateExtractor();

    @Mutable
    @Accessor("mainRenderTarget")
    void ip_setMainRenderTarget(RenderTarget target);

    @Mutable
    @Accessor("renderBuffers")
    void ip_setRenderBuffers(RenderBuffers buffers);
}
