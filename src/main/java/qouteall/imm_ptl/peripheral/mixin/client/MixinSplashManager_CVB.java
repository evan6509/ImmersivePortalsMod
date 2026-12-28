package qouteall.imm_ptl.peripheral.mixin.client;

import net.minecraft.client.resources.SplashManager;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

@Mixin(SplashManager.class)
public class MixinSplashManager_CVB {
    @ModifyArg(
        method = "apply(Ljava/util/List;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V",
        at = @At(
            value = "INVOKE",
            target = "Ljava/util/List;copyOf(Ljava/util/Collection;)Ljava/util/List;",
            remap = false
        ),
        index = 0
    )
    private Collection<Component> ip_filterSplashes(
        Collection<Component> original
    ) {
        List<Component> filtered = new ArrayList<>(original.size() + 1);
        Component euclidian = null;
        Component slowPortals = null;
        for (Component splash : original) {
            if (euclidian == null && splash.getString().equals("Euclidian!")) {
                euclidian = splash;
            }
            else if (slowPortals == null && splash.getString().equals("Slow acting portals!")) {
                slowPortals = splash;
            }
            else {
                filtered.add(splash);
            }
        }
        if (euclidian != null) {
            filtered.add(Component.literal("Non-Euclidian!").setStyle(euclidian.getStyle()));
        }
        if (slowPortals != null) {
            filtered.add(Component.literal("Fast acting portals!").setStyle(slowPortals.getStyle()));
            filtered.add(Component.literal("Immersive Portals!").setStyle(slowPortals.getStyle()));
        }
        // Vanilla stores List.copyOf(filtered); neither reload input nor the
        // previously installed immutable splash list is changed in place.
        return filtered;
    }
}
