package org.immersiveportals.verification.mixin;

import org.immersiveportals.verification.PortalTraversalTickObserver;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.teleportation.ClientTeleportationManager;
import qouteall.imm_ptl.core.teleportation.TeleportationUtil;

/** Verification-only observer for the actual client portal-teleport call path. */
@Mixin(ClientTeleportationManager.class)
public abstract class ObserveClientTeleportationModeMixin {
    @Inject(method = "teleportPlayer", at = @At("HEAD"))
    private static void immptl$observeTeleportMode(
        TeleportationUtil.Teleportation teleportation, float partialTicks, CallbackInfo ci
    ) {
        var portal = teleportation.portal();
        PortalTraversalTickObserver.record(ClientTeleportationManager.isTicking,
            portal == null ? null : portal.getUUID());
        PortalTraversalTickObserver.recordPosition(portal == null ? null : portal.getUUID(),
            net.minecraft.client.Minecraft.getInstance().player.position(), false);
    }

    @Inject(method = "teleportPlayer", at = @At("RETURN"))
    private static void immptl$observeArrivalPosition(
        TeleportationUtil.Teleportation teleportation, float partialTicks, CallbackInfo ci
    ) {
        var portal = teleportation.portal();
        PortalTraversalTickObserver.recordPosition(portal == null ? null : portal.getUUID(),
            net.minecraft.client.Minecraft.getInstance().player.position(), true);
    }
}
