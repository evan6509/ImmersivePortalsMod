package qouteall.imm_ptl.core.mixin.client.multiworld_awareness;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.BiomeAmbientSoundsHandler;
import net.minecraft.util.RandomSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BiomeAmbientSoundsHandler.class)
public class MixinBiomeAmbientSoundPlayer {
    @Mutable
    @Shadow
    @Final
    private RandomSource random;
    
    @Shadow
    @Final
    private LocalPlayer player;
    
    // Vanilla samples ambient attributes from the current level. Keep its cached random source in that level too.
    @Inject(method = "Lnet/minecraft/client/resources/sounds/BiomeAmbientSoundsHandler;tick()V", at = @At("HEAD"))
    private void onTick(CallbackInfo ci) {
        random = player.level().getRandom();
    }
}
