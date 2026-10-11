package qouteall.imm_ptl.core.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.render.context_management.RenderStates;

import java.util.ArrayList;
import java.util.List;

@Mixin(DebugScreenOverlay.class)
public class MixinDebugScreenOverlay {
    @WrapOperation(
        method = "extractRenderState",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/DebugScreenOverlay;extractLines(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Ljava/util/List;Z)V"
        )
    )
    private void wrapExtractLines(
        DebugScreenOverlay overlay, GuiGraphicsExtractor graphics,
        List<String> lines, boolean leftAligned, Operation<Void> original
    ) {
        if (!leftAligned) {
            lines = new ArrayList<>(lines);
            List<String> debugText = RenderStates.collectDebugText();
            lines.addAll(IPGlobal.moveDebugTextToTop ? 0 : lines.size(), debugText);
        }
        original.call(overlay, graphics, lines, leftAligned);
    }
    
}
