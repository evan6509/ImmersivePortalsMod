package qouteall.imm_ptl.core.mixin.client.render;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.SectionBufferBuilderPack;
import net.minecraft.client.renderer.SectionBufferBuilderPool;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import qouteall.imm_ptl.core.render.PortalViewState;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;

@Mixin(SectionRenderDispatcher.class)
public class MixinSectionRenderDispatcher {
    /**
     * Terrain can move from a portal view to the renderer of the player's world, so it must not
     * depend on buffers that are closed together with the view. Vanilla's pool is thread-safe
     * and has a buffer for every worker thread, however many dispatchers use it.
     */
    @WrapOperation(method = "<init>", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/RenderBuffers;sectionBufferPool()Lnet/minecraft/client/renderer/SectionBufferBuilderPool;"))
    private SectionBufferBuilderPool ip_sharedBufferPool(RenderBuffers buffers, Operation<SectionBufferBuilderPool> original) {
        return original.call(PortalViewState.terrainBuffers(buffers));
    }

    @WrapOperation(method = "<init>", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/RenderBuffers;fixedBufferPack()Lnet/minecraft/client/renderer/SectionBufferBuilderPack;"))
    private SectionBufferBuilderPack ip_sharedFixedBuffers(RenderBuffers buffers, Operation<SectionBufferBuilderPack> original) {
        return original.call(PortalViewState.terrainBuffers(buffers));
    }

    // Vanilla reserves about 100 MB for uploads and at least 160 MB for each layer. That suits
    // the one dispatcher it creates, but every portal view has its own. More heaps are added
    // on demand, so a view only needs to start smaller.
    @ModifyExpressionValue(method = "<init>", at = @At(value = "CONSTANT", args = "intValue=102760448"))
    private int ip_viewStagingSize(int original) {
        return WorldRenderInfo.isRendering() ? 32 << 20 : original;
    }

    @ModifyExpressionValue(method = "lambda$new$0", at = @At(value = "CONSTANT", args = "intValue=134217728"))
    private int ip_viewVertexHeapSize(int original) {
        return WorldRenderInfo.isRendering() ? 32 << 20 : original;
    }

    @ModifyExpressionValue(method = "lambda$new$0", at = @At(value = "CONSTANT", args = "intValue=33554432"))
    private int ip_viewIndexHeapSize(int original) {
        return WorldRenderInfo.isRendering() ? 8 << 20 : original;
    }
}
