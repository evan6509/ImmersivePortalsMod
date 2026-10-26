package org.immersiveportals.verification;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import java.util.Optional;

/** Observes ordinary vanilla tracking updates; never constructs or sends a packet. */
public final class PortalWatchDataPacketObserver {
    private static volatile Target target;
    public static volatile int blockEntityPackets;
    public static volatile int entityDataPackets;
    public static volatile String blockPayload;
    public static volatile String entityPayload;
    public static volatile ResourceKey<Level> blockReceiptPlayerDimension;
    public static volatile ResourceKey<Level> entityReceiptPlayerDimension;

    private PortalWatchDataPacketObserver() {}

    public static void begin(ResourceKey<Level> dimension, BlockPos position, int entityId, String value) {
        target = null;
        blockEntityPackets = 0;
        entityDataPackets = 0;
        blockPayload = null;
        entityPayload = null;
        blockReceiptPlayerDimension = null;
        entityReceiptPlayerDimension = null;
        target = new Target(dimension, position, entityId, value);
    }

    public static void end() { target = null; }

    public static boolean matches(ClientLevel world, ClientboundBlockEntityDataPacket packet) {
        Target t = target;
        return t != null && world != null && world.dimension() == t.dimension()
            && packet.getPos().equals(t.position()) && packet.getTag().toString().contains(t.value());
    }

    public static boolean matches(ClientLevel world, ClientboundSetEntityDataPacket packet) {
        Target t = target;
        return t != null && world != null && world.dimension() == t.dimension()
            && packet.id() == t.entityId() && packet.packedItems().stream().anyMatch(item ->
                item.value() instanceof Optional<?> optional && optional.orElse(null) instanceof Component name
                    && name.getString().equals(t.value()));
    }

    public static void observe(ClientLevel world, ClientboundBlockEntityDataPacket packet) {
        if (!matches(world, packet)) return;
        blockPayload = packet.getTag().toString();
        blockReceiptPlayerDimension = net.minecraft.client.Minecraft.getInstance().player.level().dimension();
        blockEntityPackets++;
    }

    public static void observe(ClientLevel world, ClientboundSetEntityDataPacket packet) {
        if (!matches(world, packet)) return;
        entityPayload = packet.packedItems().toString();
        entityReceiptPlayerDimension = net.minecraft.client.Minecraft.getInstance().player.level().dimension();
        entityDataPackets++;
    }

    private record Target(ResourceKey<Level> dimension, BlockPos position, int entityId, String value) {}
}
