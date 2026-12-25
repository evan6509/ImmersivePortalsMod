package qouteall.imm_ptl.core.compat.mixin.sodium;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.extract.LevelExtractor;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

// The later priority makes the methods that Sodium adds to this class available.
@Mixin(value = LevelExtractor.class, priority = 1500)
public class MixinSodiumLevelExtractor {
    @Shadow @Final private LevelRenderer levelRenderer;

    /** Sodium uses the game's current renderer, which belongs to another extractor when a view changes its world. */
    @ModifyExpressionValue(method = "checkRenderer", at = @At(value = "FIELD",
        target = "Lnet/minecraft/client/Minecraft;levelRenderer:Lnet/minecraft/client/renderer/LevelRenderer;"))
    private LevelRenderer ip_useOwnRenderer(LevelRenderer current) {
        return levelRenderer;
    }
}
