package org.immersiveportals.verification.mixin;

import net.minecraft.client.multiplayer.resolver.AddressCheck;
import net.minecraft.client.multiplayer.resolver.ResolvedServerAddress;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.multiplayer.resolver.ServerNameResolver;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** The loopback test has no reason to fetch Mojang's external server blocklist. */
@Mixin(ServerNameResolver.class)
public final class LoopbackAddressCheckMixin {
    @Redirect(method = "<clinit>", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/multiplayer/resolver/AddressCheck;createFromService()Lnet/minecraft/client/multiplayer/resolver/AddressCheck;"))
    private static AddressCheck loopbackOnly() {
        if (!Boolean.getBoolean("immptl.clientSmoke.loopback")) return AddressCheck.createFromService();
        return new AddressCheck() {
            @Override public boolean isAllowed(ResolvedServerAddress address) {
                return address.getHostIp().equals("127.0.0.1")
                    && address.getPort() == Integer.getInteger("immptl.clientSmoke.loopbackPort");
            }
            @Override public boolean isAllowed(ServerAddress address) {
                return address.getHost().equals("127.0.0.1")
                    && address.getPort() == Integer.getInteger("immptl.clientSmoke.loopbackPort");
            }
        };
    }
}
