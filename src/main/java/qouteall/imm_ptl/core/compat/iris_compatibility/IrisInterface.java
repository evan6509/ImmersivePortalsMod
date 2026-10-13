package qouteall.imm_ptl.core.compat.iris_compatibility;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.multiplayer.ClientLevel;
import org.jetbrains.annotations.Nullable;
import qouteall.imm_ptl.core.render.renderer.PortalRenderer;

public class IrisInterface {
    
    public static class Invoker {
        public boolean isIrisPresent() {
            return false;
        }
        
        public boolean isShaders() {
            return false;
        }
        
        public boolean isRenderingShadowMap() {
            return false;
        }
        
        public Object getPipeline(LevelRenderer worldRenderer) {
            return null;
        }
        
        public void setPipeline(LevelRenderer worldRenderer, Object pipeline) {
        }

        public Object beginView(ClientLevel world, LevelRenderer renderer) {
            return null;
        }

        public void endView(Object savedContext) {
        }

        public void closeView(LevelRenderer renderer) {
        }
        
        public void reloadPipelines() {
        }
        
        @Nullable
        public String getShaderpackName() {
            return null;
        }
        
        public void initIris() {
        }
        
        @Nullable
        public PortalRenderer getPortalRenderer() {
            return null;
        }
    }
    
    public static Invoker invoker = new Invoker();
}
