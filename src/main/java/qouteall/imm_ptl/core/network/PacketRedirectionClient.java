package qouteall.imm_ptl.core.network;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.PacketListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketUtils;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.thread.BlockableEventLoop;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.PositionMoveRotation;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.IPCGlobal;
import qouteall.imm_ptl.core.mixin.client.sync.MixinMinecraft_RedirectedPacket;
import qouteall.imm_ptl.core.render.FrontClipping;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;
import qouteall.imm_ptl.core.teleportation.ClientTeleportationManager;
import qouteall.q_misc_util.Helper;
import qouteall.q_misc_util.dimension.DimensionIntId;
import qouteall.q_misc_util.my_util.LimitedLogger;

@Environment(EnvType.CLIENT)
public class PacketRedirectionClient {
    
    public static final Minecraft client = Minecraft.getInstance();
    private static final LimitedLogger limitedLogger = new LimitedLogger(100);

    private record PendingPositionCorrection(
        int dimensionIntId, ClientboundPlayerPositionPacket packet,
        ClientGamePacketListener handler
    ) {}

    // Accessed only on the client thread. A correction changes the player's
    // actual dimension, so it must wait until any temporary view has finished.
    private static final DeferredPacketQueue<PendingPositionCorrection> pendingPositionCorrections = new DeferredPacketQueue<>();
    private static boolean positionCorrectionTaskQueued;

    public static void initClient() {
        // Fabric advertises registered receivers, not just payload codecs. The
        // packet mixin handles redirects before Fabric to retain bundle ordering;
        // cancellation there prevents this fallback from handling them twice.
        ClientPlayNetworking.registerGlobalReceiver(
            PacketRedirection.Payload.TYPE,
            (payload, context) -> payload.handle(context.player().connection)
        );
        IPCGlobal.CLIENT_CLEANUP_EVENT.register(() -> {
            pendingPositionCorrections.clear();
            positionCorrectionTaskQueued = false;
        });
    }
    
    /**
     * This ensures that when it calls client.execute(...)
     * the task will be executed with redirected dimension.
     * {@link MixinMinecraft_RedirectedPacket}
     * This is also used in networking threads.
     */
    public static final ThreadLocal<ResourceKey<Level>> clientTaskRedirection =
        ThreadLocal.withInitial(() -> null);
    
    public static boolean getIsProcessingRedirectedMessage() {
        return clientTaskRedirection.get() != null;
    }
    
    /**
     * This is intended to be called in networking thread.
     * The dimension id is passed as integer,
     * because the dimension id map is only stable in client thread
     * (reading dimension id map in networking thread is not guaranteed to work).
     */
    public static void handleRedirectedPacket(
        int dimensionIntId,
        Packet<ClientGamePacketListener> packet,
        ClientGamePacketListener handler
    ) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.isSameThread()) {
            if (packet instanceof ClientboundPlayerPositionPacket correction) {
                pendingPositionCorrections.add(new PendingPositionCorrection(
                    dimensionIntId, correction, handler
                ));
                if (!pendingPositionCorrections.isDraining() && !drainPositionCorrections()
                    && !positionCorrectionTaskQueued) {
                    positionCorrectionTaskQueued = true;
                    IPGlobal.CLIENT_TASK_LIST.addTask(() -> {
                        try {
                            boolean completed = drainPositionCorrections();
                            if (completed) {
                                positionCorrectionTaskQueued = false;
                            }
                            return completed;
                        }
                        catch (RuntimeException | Error e) {
                            positionCorrectionTaskQueued = false;
                            throw e;
                        }
                    });
                }
                return;
            }
            ResourceKey<Level> dimension = DimensionIntId.getClientMap()
                .fromIntegerId(dimensionIntId);
            handleInWorld(dimension, packet, handler);
        }
        else {
            minecraft.execute(() -> {
                handleRedirectedPacket(
                    dimensionIntId, packet, handler
                );
            });
        }
    }

    private static boolean drainPositionCorrections() {
        if (!client.isSameThread()) {
            throw new IllegalStateException("Position corrections must run on the client thread");
        }
        return pendingPositionCorrections.drain(PacketRedirectionClient::preparePositionCorrectionOrDiscard);
    }

    private static Runnable preparePositionCorrectionOrDiscard(PendingPositionCorrection correction) {
        try {
            return preparePositionCorrection(correction);
        }
        catch (RuntimeException e) {
            return () -> limitedLogger.invoke(() -> {
                Helper.err("Discarded position correction " + correction.packet().id() +
                    " in dimension " + correction.dimensionIntId() + " because preparation failed");
                e.printStackTrace();
            });
        }
    }

    // Null means the active view/map is not ready. An empty runnable discards
    // invalid input. A valid application is dequeued before executing so an
    // exception cannot replay a partially applied permanent dimension change.
    private static Runnable preparePositionCorrection(PendingPositionCorrection correction) {
        LocalPlayer player = client.player;
        if (player == null || client.level == null || player.isRemoved()
            || correction.handler() != client.getConnection()
            || correction.handler() != player.connection
            || !correction.handler().isAcceptingMessages()) {
            return () -> limitedLogger.err("Discarded position correction for an inactive client listener");
        }
        if (getIsProcessingRedirectedMessage() || ClientWorldLoader.getIsWorldSwitched()
            || WorldRenderInfo.isRendering() || FrontClipping.isClippingEnabled
            || client.level != player.level() || DimensionIntId.clientRecord == null) {
            return null;
        }
        ResourceKey<Level> dimension = DimensionIntId.getClientMap()
            .fromIntegerIdNullable(correction.dimensionIntId());
        if (dimension == null || !ClientWorldLoader.getServerDimensions().contains(dimension)
            || !PositionCorrection.isFinite(correction.packet().change())
            || !PositionCorrection.isFinite(PositionMoveRotation.of(player))) {
            return () -> limitedLogger.err("Discarded invalid dimension or position correction");
        }
        if (dimension == player.level().dimension()) {
            // Keep vanilla's same-dimension relative handling and old-position update.
            return () -> handleInWorld(dimension, correction.packet(), correction.handler());
        }
        ClientboundPlayerPositionPacket absolute;
        try {
            absolute = PositionCorrection.makeAbsolute(PositionMoveRotation.of(player), correction.packet());
        }
        catch (IllegalArgumentException e) {
            return () -> limitedLogger.err("Discarded non-finite resolved position correction");
        }
        var dimensionTypes = ClientWorldLoader.dimIdToDimTypeId;
        if (dimensionTypes == null) {
            return null;
        }
        var dimensionTypeKey = dimensionTypes.get(dimension);
        if (dimensionTypeKey == null || player.connection.registryAccess()
            .lookup(Registries.DIMENSION_TYPE)
            .filter(registry -> registry.containsKey(dimensionTypeKey)).isEmpty()) {
            return () -> limitedLogger.err("Discarded position correction for an invalid dimension type");
        }
        ClientLevel destination = ClientWorldLoader.getOptionalWorld(dimension);
        if (destination == null) {
            return () -> limitedLogger.err("Discarded position correction for an unavailable client dimension");
        }
        return () -> {
            // This is a permanent switch, outside temporary packet redirection.
            // Resolve relatives first so vanilla cannot apply the offsets twice.
            ClientTeleportationManager.forceTeleportPlayer(dimension, absolute.change().position());
            absolute.handle(correction.handler());
        };
    }

    private static void handleInWorld(
        ResourceKey<Level> dimension, Packet<ClientGamePacketListener> packet,
        ClientGamePacketListener handler
    ) {
        ResourceKey<Level> oldTaskRedirection = clientTaskRedirection.get();
        clientTaskRedirection.set(dimension);
        try {
            ClientWorldLoader.withSwitchedWorldFailSoft(dimension, () -> packet.handle(handler));
        }
        finally {
            clientTaskRedirection.set(oldTaskRedirection);
        }
    }
    
    /**
     * For vanilla packets, in {@link PacketUtils#ensureRunningOnSameThread(Packet, PacketListener, BlockableEventLoop)}
     * it will resubmit the task,
     * and the task will be redirected in {@link MixinMinecraft_RedirectedPacket},
     * except for the bundle packet {@link net.minecraft.client.multiplayer.ClientPacketListener#handleBundlePacket(ClientboundBundlePacket)}.
     * <p>
     * For mod packets ({@link ClientboundCustomPayloadPacket}),
     * the mod will also handle the packet using {@link Minecraft#execute(Runnable)} (If not, that mod has the bug)
     */
    @Deprecated
    public static void old_handleRedirectedPacket(
        ResourceKey<Level> dimension,
        Packet<ClientGamePacketListener> packet,
        ClientGamePacketListener handler
    ) {
        ResourceKey<Level> oldTaskRedirection = clientTaskRedirection.get();
        clientTaskRedirection.set(dimension);
        
        try {
            if (Minecraft.getInstance().isSameThread()) {
                // typically for the invocation inside bundle packet handling
                ClientWorldLoader.withSwitchedWorldFailSoft(
                    dimension,
                    () -> {
                        packet.handle(handler);
                    }
                );
            }
            else {
                // normal packet handling
                packet.handle(handler);
            }
        }
        finally {
            clientTaskRedirection.set(oldTaskRedirection);
        }
    }
}
