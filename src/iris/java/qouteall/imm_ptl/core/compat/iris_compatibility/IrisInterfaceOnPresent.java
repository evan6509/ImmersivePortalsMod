package qouteall.imm_ptl.core.compat.iris_compatibility;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.pipeline.WorldRenderingPipeline;
import net.irisshaders.iris.shadows.ShadowRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import org.jetbrains.annotations.Nullable;
import qouteall.imm_ptl.core.IPCGlobal;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.render.renderer.PortalRenderer;
import qouteall.q_misc_util.Helper;

import java.lang.reflect.Field;

public class IrisInterfaceOnPresent extends IrisInterface.Invoker {
    
    private Field worldRendererPipelineField = Helper.noError(() -> {
        Field field = LevelRenderer.class.getDeclaredField("pipeline");
        field.setAccessible(true);
        return field;
    });
    
    @Override
    public boolean isIrisPresent() {
        return true;
    }
    
    @Override
    public boolean isShaders() {
        return Iris.getCurrentPack().isPresent();
    }
    
    @Override
    public boolean isRenderingShadowMap() {
        return ShadowRenderer.ACTIVE;
    }
    
    @Override
    public Object getPipeline(LevelRenderer worldRenderer) {
        return Helper.noError(() ->
            ((WorldRenderingPipeline) worldRendererPipelineField.get(worldRenderer))
        );
    }
    
    // the pipeline switching is unnecessary when using shaders
    // but still necessary with shaders disabled
    @Override
    public void setPipeline(LevelRenderer worldRenderer, Object pipeline) {
        Helper.noError(() -> {
            worldRendererPipelineField.set(worldRenderer, pipeline);
            return null;
        });
    }
    
    @Override
    public void reloadPipelines() {
        Iris.getPipelineManager().destroyPipeline();
    }
    
    @Nullable
    @Override
    public String getShaderpackName() {
        return Iris.getCurrentPackName();
    }
    
    @Override
    public void initIris() {
        ExperimentalIrisPortalRenderer.init();
    }
    
    @Nullable
    @Override
    public PortalRenderer getPortalRenderer() {
        if (IPCGlobal.experimentalIrisPortalRenderer) {
            return ExperimentalIrisPortalRenderer.instance;
        }
        
        return switch (IPGlobal.renderMode) {
            case normal -> IrisPortalRenderer.instance;
            case compatibility -> IrisCompatibilityPortalRenderer.instance;
            case debug -> IrisCompatibilityPortalRenderer.debugModeInstance;
            case none -> IPCGlobal.rendererDummy;
        };
    }
}
