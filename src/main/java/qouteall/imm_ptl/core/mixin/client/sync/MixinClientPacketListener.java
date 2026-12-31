package qouteall.imm_ptl.core.mixin.client.sync;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.CommonListenerCookie;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.prediction.BlockStatePredictionHandler;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundForgetLevelChunkPacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.ducks.IEClientPlayNetworkHandler;
import qouteall.imm_ptl.core.network.ImmPtlNetworkConfig;
import qouteall.imm_ptl.core.network.CapturedContextTask;
import qouteall.q_misc_util.Helper;
import qouteall.q_misc_util.my_util.CountDownInt;

import java.util.Map;
import java.util.UUID;

@Mixin(ClientPacketListener.class)
public abstract class MixinClientPacketListener implements IEClientPlayNetworkHandler {
    private static CountDownInt LOG_LIMIT = new CountDownInt(20);
    
    @Shadow
    private ClientLevel level;
    
    @Mutable
    @Shadow
    @Final
    private Map<UUID, PlayerInfo> playerInfoMap;
    
    @Shadow
    public abstract void handleSetEntityPassengersPacket(ClientboundSetPassengersPacket entityPassengersSetS2CPacket_1);
    
    @Shadow
    @Final
    private static Logger LOGGER;
    
    @Shadow
    public abstract RegistryAccess.Frozen registryAccess();
    
    @Override
    public void ip_setWorld(ClientLevel world) {
        this.level = world;
    }
    
    @Inject(
        method = "<init>",
        at = @At("RETURN")
    )
    private void onInit(
        Minecraft minecraft, Connection connection, CommonListenerCookie commonListenerCookie, CallbackInfo ci
    ) {
        isReProcessingPassengerPacket = false;
    }
    
    @Inject(
        method = "Lnet/minecraft/client/multiplayer/ClientPacketListener;handleMovePlayer(Lnet/minecraft/network/protocol/game/ClientboundPlayerPositionPacket;)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V",
            shift = At.Shift.AFTER
        )
    )
    private void onProcessingPositionPacket(
        ClientboundPlayerPositionPacket packet,
        CallbackInfo ci
    ) {
        if (!ImmPtlNetworkConfig.doesServerHaveImmPtl()) {
            return;
        }
        
        // Redirected cross-dimension corrections permanently switch the player
        // before invoking this vanilla handler. Same-dimension packets retain
        // vanilla relative position, motion, rotation, and acknowledgment behavior.
        LocalPlayer player = Minecraft.getInstance().player;
        assert player != null;
        Level playerWorld = player.level();
        ResourceKey<Level> packetDim = playerWorld.dimension();
        Vec3 packetPos = packet.change().position();
        
        LOGGER.info(
            "[ImmPtl] Client accepted position packet {} {} {} {}",
            packetDim.identifier(), packetPos.x, packetPos.y, packetPos.z
        );
    }
    
    private boolean isReProcessingPassengerPacket;
    
    @Inject(
        method = "Lnet/minecraft/client/multiplayer/ClientPacketListener;handleSetEntityPassengersPacket(Lnet/minecraft/network/protocol/game/ClientboundSetPassengersPacket;)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V",
            shift = At.Shift.AFTER
        ),
        cancellable = true
    )
    private void onOnEntityPassengersSet(
        ClientboundSetPassengersPacket entityPassengersSetS2CPacket_1,
        CallbackInfo ci
    ) {
        Entity entity_1 = this.level.getEntity(entityPassengersSetS2CPacket_1.getVehicle());
        if (entity_1 == null) {
            if (!isReProcessingPassengerPacket) {
                Helper.log("Re-processed riding packet");
                ClientLevel packetWorld = this.level;
                IPGlobal.CLIENT_TASK_LIST.addTask(() -> {
                    Minecraft client = Minecraft.getInstance();
                    if (client.player == null || client.getConnection() != (Object) this
                        || !ClientWorldLoader.getServerDimensions().contains(packetWorld.dimension())
                        || ClientWorldLoader.getOptionalWorld(packetWorld.dimension()) != packetWorld) {
                        return true;
                    }
                    ClientWorldLoader.withSwitchedWorld(packetWorld, () -> {
                        isReProcessingPassengerPacket = true;
                        try {
                            handleSetEntityPassengersPacket(entityPassengersSetS2CPacket_1);
                        }
                        finally {
                            isReProcessingPassengerPacket = false;
                        }
                    });
                    return true;
                });
                ci.cancel();
            }
        }
    }
    
    // for debug
    @Redirect(
        method = "Lnet/minecraft/client/multiplayer/ClientPacketListener;handleSetEntityData(Lnet/minecraft/network/protocol/game/ClientboundSetEntityDataPacket;)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;getEntity(I)Lnet/minecraft/world/entity/Entity;"
        )
    )
    private Entity redirectGetEntityById(ClientLevel clientWorld, int id) {
        Entity entity = clientWorld.getEntity(id);
        if (entity == null) {
            if (LOG_LIMIT.tryDecrement()) {
                LOGGER.warn("missing entity for data tracking {} {}", clientWorld, id);
            }
        }
        return entity;
    }
    
    // make sure that the game time is synchronized for all dimensions
    @Inject(
        method = "handleSetTime",
        at = @At("RETURN")
    )
    private void onSetTime(ClientboundSetTimePacket packet, CallbackInfo ci) {
        if (ClientWorldLoader.getIsInitialized()) {
            ClientLevel currentWorld = Minecraft.getInstance().level;
            for (ClientLevel clientWorld : ClientWorldLoader.getClientWorlds()) {
                if (clientWorld != currentWorld) {
                    clientWorld.setTimeFromServer(packet.gameTime());
                }
            }
        }
    }
    
    /**
     * Vanilla has a block change acknowledge system.
     * All player actions that involve block change has a sequence number.
     * The server will send acknowledge packet to client every tick to tell that the server acknowledged the action.
     * In the client, each dimension has a {@link BlockStatePredictionHandler}.
     * When the player is performing action, it will start prediction and all client-side block changes will be enqueued with sequence number.
     * When the server send acknowledge packet, the client will apply and dequeue the block changes with sequence number smaller or equal than the acknowledgement sequence number.
     * When the server sends block update, the block state in the queue of block changes will get updated.
     * As ImmPtl has cross-dimensional block interaction, it needs to acknowledge all worlds.
     * In {@link MixinBlockStatePredictionHandler} the sequence number is kept sync across dimensions.
     */
    @Redirect(
        method = "handleBlockChangedAck",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;handleBlockChangedAck(I)V"
        )
    )
    private void redirectHandleBlockChangedAck(ClientLevel instance, int seqNumber) {
        for (ClientLevel clientWorld : ClientWorldLoader.getClientWorlds()) {
            clientWorld.handleBlockChangedAck(seqNumber);
        }
    }
    
    @Inject(
        method = "handleAddEntity",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V",
            shift = At.Shift.AFTER
        ),
        cancellable = true
    )
    private void onHandleAddEntity(ClientboundAddEntityPacket packet, CallbackInfo ci) {
        int entityId = packet.getId();
        
        Entity existingEntity = level.getEntity(entityId);
        
        if (existingEntity != null && !existingEntity.getPassengers().isEmpty()
            && existingEntity.getUUID().equals(packet.getUUID()) && existingEntity.getType() == packet.getType()) {
            // Keep the predicted mount and its seats. Subsequent relative packets
            // use this spawn's base, even when the old level used the same entity id.
            existingEntity.syncPacketPositionCodec(packet.getX(), packet.getY(), packet.getZ());
            ci.cancel();
        }
    }
    
    // Vanilla's deferred lambdas capture the shared listener, whose level can
    // change before execution. Capture the queue owner without copying the
    // light-engine/rebuild/removal algorithms or changing their queue order.
    @WrapOperation(
        method = {"handleLevelChunkWithLight", "handleLightUpdatePacket", "queueLightRemoval"},
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;queueLightUpdate(Ljava/lang/Runnable;)V"
        ),
        require = 3
    )
    private void ip_captureLightUpdateWorld(
        ClientLevel world, Runnable task, Operation<Void> original
    ) {
        original.call(world, CapturedContextTask.wrap(world, () -> level, this::ip_setWorld, task));
    }
    
    // for debugging
    @Inject(
        method = "handleLevelChunkWithLight",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V",
            shift = At.Shift.AFTER
        )
    )
    private void onHandleLevelChunkWithLight(
        ClientboundLevelChunkWithLightPacket packet, CallbackInfo ci
    ) {
        if (IPGlobal.chunkPacketDebug) {
            LOGGER.info("Chunk Load Packet {} {} {}", level.dimension().identifier(), packet.getX(), packet.getZ());
        }
    }
    
    // for debugging
    @Inject(
        method = "handleForgetLevelChunk",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V",
            shift = At.Shift.AFTER
        )
    )
    private void onHandleForgetLevelChunk(
        ClientboundForgetLevelChunkPacket packet, CallbackInfo ci
    ) {
        if (IPGlobal.chunkPacketDebug) {
            LOGGER.info(
                "Chunk Unload Packet {} {} {}",
                level.dimension().identifier(), packet.pos().x(), packet.pos().z()
            );
        }
    }
}
