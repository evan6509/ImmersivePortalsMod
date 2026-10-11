package qouteall.imm_ptl.peripheral.mixin.client.portal_wand;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.debug.DebugRenderer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.peripheral.wand.PortalWandItem;

@Mixin(DebugRenderer.class)
public class MixinDebugRenderer {
    // let's put portal wand marking render into debug renderer
    @Inject(
        method = "emitGizmos(Lnet/minecraft/client/renderer/culling/Frustum;DDDF)V",
        at = @At("RETURN")
    )
    private void onRender(
        Frustum frustum,
        double camX, double camY, double camZ,
        float partialTick,
        CallbackInfo ci
    ) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        
        ItemStack itemStack = player.getMainHandItem();
        
        if (itemStack.getItem() == PortalWandItem.instance) {
            PortalWandItem.clientRender(itemStack, camX, camY, camZ);
        }
    }
    
}
