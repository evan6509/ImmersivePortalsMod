package qouteall.imm_ptl.core.mixin.client.render;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.SectionBufferBuilderPack;
import net.minecraft.client.renderer.SectionBufferBuilderPool;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.TracingExecutor;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.render.PortalViewState;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

@Mixin(SectionRenderDispatcher.class)
public abstract class MixinSectionRenderDispatcher {
    /** Dispatchers with a queued task that found no free buffer in the shared pool. */
    @Unique private static final Queue<Runnable> ip_waitingForBuffer = new ConcurrentLinkedQueue<>();

    @Shadow @Final private SectionBufferBuilderPool bufferPool;
    @Shadow @Final private TracingExecutor executor;

    @Shadow protected abstract void runTask();

    /**
     * Vanilla puts the task back and lets the dispatcher's next finished task continue with it.
     * All buffers may be in use by other dispatchers though, whose tasks only continue their own queue.
     */
    @Inject(method = "runTask", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
        target = "Lnet/minecraft/client/renderer/chunk/SectionTaskDynamicQueue;add(Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher$RenderSection$SectionTask;)V"))
    private void ip_waitForBuffer(CallbackInfo ci) {
        ip_waitingForBuffer.add(() -> executor.execute(this::runTask));
        // The last buffer may have been released before this dispatcher was listed.
        if (bufferPool.getFreeBufferCount() > 0) ip_continueWaiting();
    }

    @Inject(method = "runTask", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
        target = "Lnet/minecraft/client/renderer/SectionBufferBuilderPool;release(Lnet/minecraft/client/renderer/SectionBufferBuilderPack;)V"))
    private void ip_bufferReleased(CallbackInfo ci) {
        ip_continueWaiting();
    }

    @Unique
    private static void ip_continueWaiting() {
        // One that is still without a buffer lists itself again.
        for (int i = ip_waitingForBuffer.size(); i > 0; i--) {
            Runnable waiting = ip_waitingForBuffer.poll();
            if (waiting == null) return;
            waiting.run();
        }
    }

    /**
     * Terrain can move from a portal view to the renderer of the player's world, so it must not
     * depend on buffers that are closed together with the view. Vanilla's pool is thread-safe.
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
