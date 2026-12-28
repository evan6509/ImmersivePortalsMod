package qouteall.imm_ptl.core.mixin.client.accessor;

import net.minecraft.client.renderer.CloudRenderer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.Optional;

@Mixin(CloudRenderer.class)
public interface IECloudRenderer_Accessor {
    @Accessor("texture")
    @Nullable CloudRenderer.TextureData ip_getTextureData();

    @Invoker("apply")
    void ip_applyTextureData(
        Optional<CloudRenderer.TextureData> textureData,
        ResourceManager resourceManager,
        ProfilerFiller profiler
    );
}
