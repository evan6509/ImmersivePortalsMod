package org.immersiveportals.loopback.mixin;

import com.mojang.authlib.yggdrasil.YggdrasilAuthenticationService;
import net.minecraft.server.Main;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.net.Proxy;

/** Disposable offline server only: do not start Authlib's public-key download. */
@Mixin(Main.class)
public final class OfflineServerAuthenticationMixin {
    @Redirect(method = "main", at = @At(value = "NEW", target = "com/mojang/authlib/yggdrasil/YggdrasilAuthenticationService"))
    private static YggdrasilAuthenticationService offlineAuthentication(Proxy proxy) {
        return YggdrasilAuthenticationService.createOffline(proxy);
    }
}
