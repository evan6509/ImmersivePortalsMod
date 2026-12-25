package org.immersiveportals.verification.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Deque;

/** Verification-only access to the real vanilla queue so cleanup drains all queued work. */
@Mixin(ClientLevel.class)
public interface ClientLevelLightQueueAccessor {
    @Accessor("lightUpdateQueue")
    Deque<Runnable> immptl$getLightUpdateQueue();
}
