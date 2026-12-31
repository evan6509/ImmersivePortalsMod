package qouteall.imm_ptl.core.teleportation;

import com.mojang.logging.LogUtils;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundPlayerRotationPacket;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.util.profiling.Profiler;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import org.apache.commons.lang3.Validate;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import qouteall.imm_ptl.core.IPMcHelper;
import qouteall.imm_ptl.core.IPPerServerInfo;
import qouteall.imm_ptl.core.McHelper;
import qouteall.imm_ptl.core.ScaleUtils;
import qouteall.imm_ptl.core.chunk_loading.ImmPtlChunkTracking;
import qouteall.imm_ptl.core.collision.PortalCollisionHandler;
import qouteall.imm_ptl.core.compat.GravityChangerInterface;
import qouteall.imm_ptl.core.ducks.IEChunkMap;
import qouteall.imm_ptl.core.ducks.IEEntity;
import qouteall.imm_ptl.core.ducks.IEServerPlayNetworkHandler;
import qouteall.imm_ptl.core.ducks.IEServerPlayerEntity;
import qouteall.imm_ptl.core.ducks.IEServerWorld;
import qouteall.imm_ptl.core.ducks.IETrackedEntity;
import qouteall.imm_ptl.core.mc_utils.ServerTaskList;
import qouteall.imm_ptl.core.network.PositionCorrection;
import qouteall.imm_ptl.core.platform_specific.IPConfig;
import qouteall.imm_ptl.core.platform_specific.O_O;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.portal.global_portals.GlobalPortalStorage;
import qouteall.q_misc_util.MiscHelper;
import qouteall.q_misc_util.api.McRemoteProcedureCall;
import qouteall.q_misc_util.my_util.MyTaskList;
import qouteall.q_misc_util.my_util.WithDim;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.stream.Stream;

public class ServerTeleportationManager {
    private static final Logger LOGGER = LogUtils.getLogger();
    
    private final Set<Entity> teleportingEntities = new HashSet<>();
    private final WeakHashMap<Entity, Long> lastTeleportGameTime = new WeakHashMap<>();
    public boolean isFiringMyChangeDimensionEvent = false;
    public final WeakHashMap<ServerPlayer, WithDim<Vec3>> lastPosition = new WeakHashMap<>();
    
    public static ServerTeleportationManager of(MinecraftServer server) {
        return IPPerServerInfo.of(server).teleportationManager;
    }
    
    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            of(server).tick(server);
        });
        
        Portal.SERVER_PORTAL_TICK_SIGNAL.register(
            (portal) -> {
                ServerTeleportationManager serverTeleportationManager = of(portal.level().getServer());
                getEntitiesToTeleport(portal).forEach(entity -> {
                    serverTeleportationManager.startTeleportingRegularEntity(portal, entity);
                });
            }
        );
        
        // FIXME: dimlib removed
//        DimensionAPI.SERVER_PRE_REMOVE_DIMENSION_EVENT.register(
//            world -> of(world.getServer()).evacuatePlayersFromDimension(world)
//        );
    }
    
    public ServerTeleportationManager() {
    
    }
    
    private void tick(MinecraftServer server) {
        teleportingEntities.clear();
        
        manageGlobalPortalTeleportation(server);
    }
    
    public static boolean shouldEntityTeleport(Portal portal, Entity entity) {
        if (entity.level() != portal.level()) {return false;}
        if (portal.isRemoved() || !portal.canTeleportEntity(entity)) {return false;}
        Vec3 lastEyePos = entity.getEyePosition(0);
        Vec3 nextEyePos = entity.getEyePosition(1);
        
        if (entity instanceof Projectile) {
            nextEyePos = nextEyePos.add(McHelper.getWorldVelocity(entity));
        }
        
        boolean movedThroughPortal = portal.isMovedThroughPortal(lastEyePos, nextEyePos);
        return movedThroughPortal;
    }
    
    public void startTeleportingRegularEntity(Portal portal, Entity entity) {
        if (entity instanceof ServerPlayer) {
            return;
        }
        if (entity instanceof Portal) {
            return;
        }
        if (entity.getVehicle() != null || doesEntityClusterContainPlayer(entity)) {
            return;
        }
        if (entity.isRemoved()) {
            return;
        }
        Level destination = portal.getDestDim() == null ? null : portal.getDestinationWorld();
        if (destination == null || !entity.canTeleport(entity.level(), destination)) {
            return;
        }
        if (isJustTeleported(entity, 1)) {
            return;
        }
        //a new born entity may have last tick pos 0 0 0
        if (entity.xo == 0 && entity.yo == 0 && entity.zo == 0) {
            LOGGER.warn("Trying to teleport a fresh new entity {}", entity);
            return;
        }
        
        double motion = McHelper.lastTickPosOf(entity).distanceToSqr(entity.position());
        if (motion > 20) {
            return;
        }
        ServerTaskList.of(portal.level().getServer()).addTask(() -> {
            try {
                teleportRegularEntity(entity, portal);
            }
            catch (Throwable e) {
                LOGGER.error("", e);
            }
            return true;
        });
    }
    
    private static Stream<Entity> getEntitiesToTeleport(Portal portal) {
        return portal.level().getEntitiesOfClass(
            Entity.class,
            portal.getBoundingBox().inflate(2),
            e -> true
        ).stream().filter(
            e -> !(e instanceof Portal)
        ).filter(
            entity -> shouldEntityTeleport(portal, entity)
        );
    }
    
    public void onPlayerTeleportedInClient(
        ServerPlayer player,
        ResourceKey<Level> dimensionBefore,
        Vec3 eyePosBeforeTeleportation,
        UUID portalId
    ) {
        if (player.getRemovalReason() != null) {
            LOGGER.error("Trying to teleport a removed player {}", player);
            return;
        }
        
        Portal portal = findPortal(player.level().getServer(), dimensionBefore, portalId);
        
        if (portal == null) {
            LOGGER.error(
                "Unable to find portal {} in {} to teleport {}",
                portalId, dimensionBefore.identifier(), player
            );
            correctPrediction(player);
            return;
        }
        
        Vec3 oldFeetPos = eyePosBeforeTeleportation.subtract(McHelper.getEyeOffset(player));
        
        String failReason = validatePlayerTeleportationAndGetReason(
            player, dimensionBefore, oldFeetPos, portal
        );
        Vec3 newEyePos = null;
        if (failReason == null) {
            newEyePos = portal.transformPoint(eyePosBeforeTeleportation);
            if (!PositionCorrection.isFinite(newEyePos)) {
                failReason = "non-finite destination position";
            }
        }
        if (failReason == null) {
            if (player.isPassenger()) {
                ServerLevel destination = player.level().getServer().getLevel(portal.getDestDim());
                if (moveTree(player.getRootVehicle(), player, destination, newEyePos, true, portal, player) != null) {
                    return;
                }
                failReason = "could not prepare the mounted transfer";
            }
            else {
                lastTeleportGameTime.put(player, McHelper.getServerGameTime());
                notifyChasersForPlayer(player, portal);
                recordLastPosition(player, dimensionBefore, oldFeetPos);
                teleportPlayer(player, portal.getDestDim(), newEyePos);
                portal.onEntityTeleportedOnServer(player);
                applyPortalAttributes(player, portal);
                return;
            }
        }
        LOGGER.warn("Player {} cannot teleport through {}: {}", player, portal, failReason);
        correctPrediction(player);
    }

    private static void applyPortalAttributes(Entity entity, Portal portal) {
        ScaleUtils.onServerEntityTeleported(entity, portal);
        if (portal.getTeleportChangesGravity()) {
            Direction oldGravity = GravityChangerInterface.invoker.getBaseGravityDirection(entity);
            GravityChangerInterface.invoker.setBaseGravityDirectionServer(
                entity, portal.getTransformedGravityDirection(oldGravity)
            );
        }
    }

    private static void correctPrediction(ServerPlayer player) {
        // An absolute player correction changes the client level. Vanilla deliberately
        // ignores its position while mounted, so also restore the actual mount and seats.
        if (player.isPassenger()) {
            // handleMovePlayer skips rotation while mounted. Restore both angles
            // before the client acknowledges the position with its current pose.
            player.connection.send(new ClientboundPlayerRotationPacket(player.getYRot(), false, player.getXRot(), false));
        }
        player.connection.teleport(PositionMoveRotation.of(player), Set.of());
        player.connection.resetPosition();
        // AttributeMap only sends instantiated attributes. A first prediction
        // can have changed scale on the client while the server still uses defaults.
        ScaleUtils.getScaleAttr(player);
        player.connection.send(new ClientboundUpdateAttributesPacket(
            player.getId(), player.getAttributes().getSyncableAttributes()
        ));
        ImmPtlChunkTracking.immediatelyUpdateForPlayer(player);
        for (Entity vehicle = player.getVehicle(); vehicle != null; vehicle = vehicle.getVehicle()) {
            syncVehicleToRider(vehicle, player, true);
        }
    }

    private static void syncVehicleToRider(Entity vehicle, ServerPlayer rider, boolean repair) {
        IEChunkMap map = (IEChunkMap) ((ServerLevel) vehicle.level()).getChunkSource().chunkMap;
        var tracker = map.ip_getEntityTrackerMap().get(vehicle.getId());
        if (tracker != null) {
            ((IETrackedEntity) tracker).ip_syncRider(rider, repair);
        }
    }

    private @Nullable Portal findPortal(
        MinecraftServer server,
        ResourceKey<Level> dimensionBefore, UUID portalId
    ) {
        ServerLevel originalWorld = server.getLevel(dimensionBefore);
        
        if (originalWorld == null) {
            LOGGER.error("Missing world {} when finding portal", dimensionBefore.identifier());
            return null;
        }
        
        Entity portalEntity = originalWorld.getEntity(portalId);
        if (portalEntity == null) {
            portalEntity = GlobalPortalStorage.get(originalWorld).data
                .stream().filter(
                    p -> p.getUUID().equals(portalId)
                ).findFirst().orElse(null);
        }
        if (portalEntity == null) {
            return null;
        }
        if (portalEntity instanceof Portal) {
            return ((Portal) portalEntity);
        }
        return null;
    }
    
    public void recordLastPosition(ServerPlayer player, ResourceKey<Level> dim, Vec3 pos) {
        lastPosition.put(
            player, new WithDim<>(dim, pos)
        );
    }
    
    /**
     * @return null if valid. if invalid, it's the reason
     */
    private @Nullable String validatePlayerTeleportationAndGetReason(
        ServerPlayer player,
        ResourceKey<Level> dimensionBefore,
        Vec3 posBefore,
        Portal portal
    ) {
        if (!PositionCorrection.isFinite(posBefore)) {
            return "non-finite position in packet";
        }
        
        // cannot teleport if having awaiting teleport
        if (((IEServerPlayNetworkHandler) player.connection).ip_hasAwaitingTeleport()) {
            return "has awaiting teleport";
        }
        
        if (player.level().dimension() != dimensionBefore || portal.level() != player.level()) {
            return "player is not in the dimensionBefore in packet";
        }
        
        if (player.position().distanceToSqr(posBefore) > 16 * 16) {
            return "player is too far from the posBefore in packet";
        }
        
        if (portal.getDistanceToNearestPointInPortal(posBefore) > 20) {
            return "posBefore is too far from portal";
        }
        
        Entity root = player.getRootVehicle();
        if (root != player && !isTeleportDriver(player)) {
            return "another rider controls this transfer";
        }
        ServerLevel destination = portal.getDestDim() == null ? null :
            player.level().getServer().getLevel(portal.getDestDim());
        if (destination == null || portal.isRemoved()) {
            return "missing portal or destination";
        }
        if (!canTransferThroughPortal(root, portal, destination)) {
            return "portal cannot teleport the entire riding tree";
        }
        return null;
    }

    // Only one client may initiate the crossing. Some mounts (e.g. minecarts)
    // have no controlling passenger, so use the first player in seat order there.
    static boolean isTeleportDriver(Player player) {
        Entity root = player.getRootVehicle();
        if (root.getControllingPassenger() instanceof Player controller) {
            return controller == player;
        }
        return root.getSelfAndPassengers().filter(Player.class::isInstance).findFirst().orElse(null) == player;
    }

    private static boolean canTransferThroughPortal(Entity root, Portal portal, ServerLevel destination) {
        return root.getSelfAndPassengers().allMatch(member ->
            member.level() == portal.level() && !member.isRemoved() && portal.canTeleportEntity(member)
                && member.canTeleport(member.level(), destination)
                && (!(member instanceof ServerPlayer rider) || (rider.connection != null &&
                    !((IEServerPlayNetworkHandler) rider.connection).ip_hasAwaitingTeleport()))
        );
    }

    public static boolean canPlayerReachPos(
        ServerPlayer player,
        ResourceKey<Level> dimension,
        Vec3 pos
    ) {
        Vec3 playerPos = player.position();
        if (player.level().dimension() == dimension) {
            if (playerPos.distanceToSqr(pos) < 256) {
                return true;
            }
        }
        return IPMcHelper.getNearbyPortals(player, 20)
            .filter(portal -> portal.getDestDim() == dimension)
            .filter(portal -> portal.canTeleportEntity(player))
            .map(portal -> portal.transformPoint(playerPos))
            .anyMatch(mappedPos -> mappedPos.distanceToSqr(pos) < 256);
    }
    
    public static boolean canPlayerReachBlockEntity(
        ServerPlayer player, BlockEntity blockEntity
    ) {
        Level world = blockEntity.getLevel();
        if (world == null) {
            return false;
        }
        return canPlayerReachPos(
            player, world.dimension(),
            Vec3.atCenterOf(blockEntity.getBlockPos())
        );
    }
    
    public void teleportPlayer(
        ServerPlayer player,
        ResourceKey<Level> dimensionTo,
        Vec3 newEyePos
    ) {
        Validate.isTrue(PositionCorrection.isFinite(newEyePos), "non-finite player teleport position");
        MinecraftServer server = player.level().getServer();
        Profiler.get().push("portal_teleport");
        
        ServerLevel fromWorld = (ServerLevel) player.level();
        ServerLevel toWorld = server.getLevel(dimensionTo);
        Validate.notNull(toWorld, "missing player teleport dimension %s", dimensionTo.identifier());
        
        if (player.isPassenger()) {
            if (moveTree(player.getRootVehicle(), player, toWorld, newEyePos, true, null, player) == null) {
                correctPrediction(player);
            }
            Profiler.get().pop();
            return;
        }
        if (player.level().dimension() == dimensionTo) {
            McHelper.setEyePos(player, newEyePos, newEyePos);
            McHelper.updateBoundingBox(player);
        }
        else {
            changePlayerDimension(player, fromWorld, toWorld, newEyePos);
        }

        // reset the "authentic" player position as the current position
        player.connection.resetPosition();
        
        PortalCollisionHandler.updateCollidingPortalAfterTeleportation(
            player, newEyePos, newEyePos, 1
        );
        
        Profiler.get().pop();
    }
    
    public void forceTeleportPlayer(
        ServerPlayer player, ResourceKey<Level> dimensionTo, Vec3 newPos
    ) {
        forceTeleportPlayer(
            player, dimensionTo, newPos, true
        );
    }
    
    public void forceTeleportPlayer(
        ServerPlayer player, ResourceKey<Level> dimensionTo, Vec3 newPos,
        boolean sendPacket
    ) {
        Validate.isTrue(PositionCorrection.isFinite(newPos), "non-finite forced player teleport position");
        if (IPConfig.getConfig().serverTeleportLogging) {
            LOGGER.info(
                "Force teleporting {} to {} {}",
                player, dimensionTo.identifier(), newPos
            );
        }
        
        ServerLevel fromWorld = (ServerLevel) player.level();
        ServerLevel toWorld = player.level().getServer().getLevel(dimensionTo);
        
        if (toWorld == null) {
            LOGGER.error(
                "Cannot teleport player {} to non-existing dimension {}",
                player, dimensionTo.identifier()
            );
            return;
        }
        
        if (player.isPassenger()) {
            if (moveTree(player.getRootVehicle(), player, toWorld, newPos.add(McHelper.getEyeOffset(player)),
                true, null, sendPacket ? null : player) == null) {
                correctPrediction(player);
            }
            return;
        }
        if (player.level().dimension() == dimensionTo) {
            player.setPos(newPos.x, newPos.y, newPos.z);
        }
        else {
            changePlayerDimension(player, fromWorld, toWorld, newPos.add(McHelper.getEyeOffset(player)));
        }

        if (sendPacket) {
            player.connection.teleport(
                newPos.x,
                newPos.y,
                newPos.z,
                player.getYRot(),
                player.getXRot()
            );
        }
        
        // reset the "authentic" player position as the current position
        player.connection.resetPosition();
        
        Vec3 newEyePos = McHelper.getEyePos(player);
        PortalCollisionHandler.updateCollidingPortalAfterTeleportation(
            player, newEyePos, newEyePos, 1
        );
        
        ImmPtlChunkTracking.immediatelyUpdateForPlayer(player);
    }
    
    /**
     * {@link ServerPlayer#changeDimension}
     */
    private void changePlayerDimension(
        ServerPlayer player,
        ServerLevel fromWorld,
        ServerLevel toWorld,
        Vec3 newEyePos
    ) {
        // avoid the player from untracking all entities when removing from the old world
        // see MixinChunkMap_E
        Vec3 oldPos = player.position();
        teleportingEntities.add(player);
        try {
            fromWorld.removePlayerImmediately(player, Entity.RemovalReason.CHANGED_DIMENSION);
        }
        finally {
            teleportingEntities.remove(player);
        }
        // setPosRaw updates locator connections for live players. Keep the player
        // removed until it belongs to the destination level.
        McHelper.setEyePos(player, newEyePos, newEyePos);
        McHelper.updateBoundingBox(player);
        player.setServerLevel(toWorld);
        ((IEEntity) player).ip_unsetRemoved();
        toWorld.addDuringTeleport(player);

        if (IPConfig.getConfig().serverTeleportLogging) {
            LOGGER.info(
                "{} :: ({} {} {} {})->({} {} {} {})",
                player.getName().getContents(),
                fromWorld.dimension().identifier(),
                oldPos.x(), oldPos.y(), oldPos.z(),
                toWorld.dimension().identifier(),
                (int) player.getX(), (int) player.getY(), (int) player.getZ()
            );
        }
        
        O_O.onPlayerTravelOnServer(
            player,
            fromWorld,
            toWorld
        );
        
        //update advancements
        ((IEServerPlayerEntity) player).portal_worldChanged(fromWorld, oldPos);
    }
    
    private void manageGlobalPortalTeleportation(MinecraftServer server) {
        for (ServerLevel world : server.getAllLevels()) {
            var globals = GlobalPortalStorage.getGlobalPortals(world);
            if (globals.isEmpty()) continue;
            for (Entity entity : world.getAllEntities()) {
                if (entity instanceof ServerPlayer) continue;
                var handler = ((IEEntity) entity).ip_getPortalCollisionHandler();
                if (handler == null || !handler.hasCollisionEntry()) continue;
                Vec3 start = entity.getEyePosition(0);
                Vec3 end = entity.getEyePosition(1);
                if (entity instanceof Projectile) end = end.add(McHelper.getWorldVelocity(entity));
                Portal first = null;
                double distance = Double.POSITIVE_INFINITY;
                for (Portal portal : handler.getCollidingPortals()) {
                    if (portal.isRemoved() || !globals.contains(portal) || !portal.canTeleportEntity(entity)) continue;
                    Vec3 hit = portal.rayTrace(start, end);
                    if (hit != null && start.distanceToSqr(hit) < distance) {
                        distance = start.distanceToSqr(hit);
                        first = portal;
                    }
                }
                if (first != null) startTeleportingRegularEntity(first, entity);
            }
        }
    }

    public boolean isTeleporting(Entity entity) {
        return teleportingEntities.contains(entity);
    }
    
    private void teleportRegularEntity(Entity entity, Portal portal) {
        if (portal.isRemoved() || (portal.getIsGlobal() &&
            !GlobalPortalStorage.getGlobalPortals(portal.level()).contains(portal))) return;
        Validate.isTrue(!(entity instanceof ServerPlayer));
        if (entity.getRemovalReason() != null) {
            LOGGER.error(
                "Trying to teleport an entity that is already removed {} {}",
                entity, portal
            );
            return;
        }
        
        if (entity.level() != portal.level()) {
            LOGGER.error("Cannot teleport {} from {} through {}", entity, entity.level().dimension(), portal);
            return;
        }
        
        if (portal.getDistanceToNearestPointInPortal(entity.getEyePosition()) > 5) {
            LOGGER.error("Entity is too far to teleport {} {}", entity, portal);
            return;
        }
        
        long currGameTime = McHelper.getServerGameTime();
        Long lastTeleportGameTime = this.lastTeleportGameTime.getOrDefault(entity, 0L);
        if (currGameTime - lastTeleportGameTime <= 0) {
            return;
        }
        if (entity.isPassenger() || doesEntityClusterContainPlayer(entity)) {
            return;
        }
        ServerLevel destination = portal.getDestDim() == null ? null :
            entity.level().getServer().getLevel(portal.getDestDim());
        if (destination == null || portal.isRemoved() || !canTransferThroughPortal(entity, portal, destination)) {
            return;
        }
        moveTree(entity, entity, destination, getRegularEntityTeleportedEyePos(entity, portal), true, portal, null);
    }

    private static Vec3 getRegularEntityTeleportedEyePos(Entity entity, Portal portal) {
        // the teleportation is delayed by 1 tick
        // the entity may be behind the portal or in front of the portal at this time
        
        Vec3 eyePosThisTick = McHelper.getEyePos(entity);
        Vec3 eyePosLastTick = McHelper.getLastTickEyePos(entity);
        
        Vec3 deltaMovement = eyePosThisTick.subtract(eyePosLastTick);
        Vec3 deltaMovementDirection = deltaMovement.normalize();
        
        Vec3 collidingPoint = portal.rayTrace(
            eyePosThisTick.subtract(deltaMovementDirection.scale(5)),
            eyePosThisTick.add(deltaMovementDirection)
        );
        
        if (collidingPoint == null) {
            collidingPoint = eyePosLastTick;
        }
        
        Vec3 result = portal.transformPoint(collidingPoint)
            .add(portal.transformLocalVecNonScale(deltaMovementDirection).scale(0.05));
        return result;
    }
    
    public Entity changeEntityDimension(
        Entity entity, ResourceKey<Level> toDimension, Vec3 newEyePos, boolean recreateEntity
    ) {
        Validate.isTrue(PositionCorrection.isFinite(newEyePos), "non-finite entity teleport position");
        ServerLevel destination = entity.level().getServer().getLevel(toDimension);
        if (destination == null) {
            LOGGER.error("Invalid destination {} for {}", toDimension.identifier(), entity);
            return entity;
        }
        Entity moved = moveTree(entity, entity, destination, newEyePos, recreateEntity, null, null);
        return moved == null ? entity : moved;
    }

    private record Transfer(Entity original, Entity target, Vec3 eyePos, Vec3 velocity) {}

    /**
     * Keep the tree intact until every destination, velocity and replacement is known.
     * The anchor is the predicting player for mounted travel, or the root for normal entities.
     */
    private @Nullable Entity moveTree(
        Entity root, Entity anchor, ServerLevel destination, Vec3 newEyePos, boolean recreate,
        @Nullable Portal portal, @Nullable ServerPlayer predicted
    ) {
        ServerLevel source = (ServerLevel) root.level();
        boolean crossing = source != destination;
        PassengerTree<Entity> tree = PassengerTree.capture(root, Entity::getPassengers);
        var entityManager = ((IEServerWorld) destination).ip_getEntityManager();
        if (tree.members().anyMatch(member -> member.isRemoved() || member.level() != source ||
            (crossing && (entityManager.isLoaded(member.getUUID()) || destination.getEntity(member.getId()) != null)))) {
            LOGGER.warn("Invalid or duplicate entity in transfer of {} to {}", root, destination.dimension());
            return null;
        }

        Vec3 anchorEye = McHelper.getEyePos(anchor);
        Vec3 offset = newEyePos.subtract(portal == null ? anchorEye : portal.transformPoint(anchorEye));
        PassengerTree<Transfer> plan;
        try {
            plan = tree.map(member -> {
                Vec3 eye = McHelper.getEyePos(member);
                Vec3 targetEye = member == anchor ? newEyePos :
                    (portal == null ? eye : portal.transformPoint(eye)).add(offset);
                Vec3 velocity = McHelper.getWorldVelocity(member);
                if (portal != null) {
                    velocity = portal.transformVelocityRelativeToPortal(velocity, member, member.position());
                }
                if (!PositionCorrection.isFinite(targetEye) || !PositionCorrection.isFinite(velocity)) {
                    throw new IllegalArgumentException("Non-finite transfer for " + member);
                }
                Entity target = member;
                if (crossing && recreate && !(member instanceof ServerPlayer)) {
                    target = member.getType().create(destination, EntitySpawnReason.DIMENSION_TRAVEL);
                    if (target == null) {
                        throw new IllegalStateException("Cannot recreate " + member);
                    }
                    target.restoreFrom(member);
                    target.setId(member.getId());
                    target.setYHeadRot(member.getYHeadRot());
                    McHelper.setEyePos(target, targetEye, targetEye);
                    McHelper.updateBoundingBox(target);
                    McHelper.setWorldVelocity(target, velocity);
                }
                if (crossing && member.isVehicle() && !((IEEntity) target).ip_canRestorePassengers()) {
                    throw new IllegalStateException("Cannot restore passengers on " + member);
                }
                return new Transfer(member, target, targetEye, velocity);
            });
        }
        catch (RuntimeException failure) {
            LOGGER.warn("Unable to prepare transfer of {}", root, failure);
            return null;
        }

        List<Transfer> members = plan.members().toList();
        if (crossing && recreate && !registerReplacements(destination, members)) {
            return null;
        }
        if (portal != null) {
            for (Transfer member : members) {
                if (member.original instanceof ServerPlayer rider) {
                    notifyChasersForPlayer(rider, portal);
                    recordLastPosition(rider, source.dimension(), rider.position());
                }
            }
        }

        if (crossing) {
            changeTreeDimension(source, destination, plan, members);
        }

        long now = McHelper.getServerGameTime();
        for (Transfer member : members) {
            if (portal != null) {
                applyPortalAttributes(member.target, portal);
                McHelper.setWorldVelocity(member.target, member.velocity);
                // Entity equality uses the numeric ID retained by the replacement.
                // Discard any weak key still pointing at the removed source object.
                if (member.target != member.original) lastTeleportGameTime.remove(member.original);
                lastTeleportGameTime.put(member.target, now);
            }
            McHelper.setEyePos(member.target, member.eyePos, member.eyePos);
            McHelper.updateBoundingBox(member.target);
        }

        // Compute offsets only after every seat, scale and gravity is final.
        // Multi-seat boats change their first attachment when a second rider boards.
        if (anchor instanceof ServerPlayer) {
            for (Entity rider = anchor; rider.isPassenger(); rider = rider.getVehicle()) {
                McHelper.adjustVehicle(rider);
            }
        }
        plan.forEachSeat((vehicle, seat) -> {
            if (seat.target.getVehicle() == vehicle.target) {
                vehicle.target.positionRider(seat.target);
                McHelper.setPosAndLastTickPos(seat.target, seat.target.position(), seat.target.position());
            }
        });

        syncTransferredTree(plan, members, predicted);
        // Commands run on the completed tree. A callback may itself dismount or remove an entity.
        if (portal != null) {
            members.forEach(member -> portal.onEntityTeleportedOnServer(member.target));
        }
        return plan.member().target;
    }

    private void changeTreeDimension(
        ServerLevel source, ServerLevel destination, PassengerTree<Transfer> plan, List<Transfer> members
    ) {
        // Dismount without ServerPlayer's extra source-level position request.
        for (Transfer member : members) {
            if (member.original instanceof ServerPlayer rider) {
                ((IEServerPlayerEntity) rider).ip_stopRidingWithoutTeleportRequest();
            }
            else {
                member.original.removeVehicle();
            }
        }
        for (Transfer member : members) {
            Entity original = member.original;
            if (original instanceof ServerPlayer rider) {
                changePlayerDimension(rider, source, destination, member.eyePos);
            }
            else {
                original.remove(Entity.RemovalReason.CHANGED_DIMENSION);
                if (member.target == original) {
                    ((IEEntity) original).ip_unsetRemoved();
                    ((IEEntity) original).ip_setWorld(destination);
                    McHelper.setEyePos(original, member.eyePos, member.eyePos);
                    McHelper.updateBoundingBox(original);
                    destination.addDuringTeleport(original);
                }
            }
        }
        plan.forEachVehicle((vehicle, seats) -> {
            List<Entity> riders = seats.stream().map(Transfer::target).toList();
            for (Entity rider : riders) {
                if (rider instanceof ServerPlayer player) {
                    ((IEServerPlayerEntity) player).ip_startRidingWithoutTeleportRequest(vehicle.target);
                }
                else {
                    rider.startRiding(vehicle.target, true, false);
                }
                if (rider.getVehicle() != vehicle.target) {
                    LOGGER.error("Failed to restore seat of {} on {}", rider, vehicle.target);
                }
            }
            ((IEEntity) vehicle.target).ip_restorePassengerOrder(riders);
        });
    }

    private static void syncTransferredTree(
        PassengerTree<Transfer> plan, List<Transfer> members, @Nullable ServerPlayer predicted
    ) {
        for (Transfer member : members) {
            if (member.target instanceof ServerPlayer rider) {
                if (rider != predicted || rider.getRootVehicle() != plan.member().target) {
                    rider.connection.teleport(PositionMoveRotation.of(rider), Set.of());
                }
                rider.connection.resetPosition();
                ((IEServerPlayNetworkHandler) rider.connection).ip_resetVehiclePosition();
                Vec3 eye = McHelper.getEyePos(rider);
                PortalCollisionHandler.updateCollidingPortalAfterTeleportation(rider, eye, eye, 1);
                ImmPtlChunkTracking.immediatelyUpdateForPlayer(rider);
            }
        }
        for (Transfer member : members) {
            Entity target = member.target;
            if (!(target instanceof ServerPlayer)) {
                McHelper.sendToTrackers(target, McRemoteProcedureCall.createPacketToSendToClient(
                    "qouteall.imm_ptl.core.teleportation.ClientTeleportationManager.RemoteCallables.updateEntityPos",
                    target.level().dimension(), target.getId(), target.position()
                ));
            }
            if (target instanceof ServerPlayer rider) {
                for (Entity vehicle = rider.getVehicle(); vehicle != null; vehicle = vehicle.getVehicle()) {
                    syncVehicleToRider(vehicle, rider, false);
                }
            }
        }
        // Also send an empty list if a custom mount refused every seat after
        // preflight. A predicting rider may still be mounted on its client.
        plan.forEachVehicle((vehicle, seats) -> {
            Entity target = vehicle.target;
            IEChunkMap map = (IEChunkMap) ((ServerLevel) target.level()).getChunkSource().chunkMap;
            var tracker = map.ip_getEntityTrackerMap().get(target.getId());
            if (tracker != null) {
                tracker.sendToTrackingPlayersFiltered(
                    new ClientboundSetPassengersPacket(target), observer -> !target.hasIndirectPassenger(observer)
                );
            }
        });
    }

    // addDuringTeleport discards addEntity's boolean result. Register fresh copies
    // while the source is still intact so a rejected insertion cannot split a tree.
    private static boolean registerReplacements(ServerLevel destination, List<Transfer> members) {
        List<Entity> attempted = new ArrayList<>();
        try {
            for (Transfer member : members) {
                if (member.target != member.original) {
                    // A level callback can throw after the entity manager accepted it.
                    attempted.add(member.target);
                    if (!destination.addFreshEntity(member.target) || member.target.isRemoved()) {
                        throw new IllegalStateException("Could not register " + member.target);
                    }
                }
            }
            return true;
        }
        catch (RuntimeException failure) {
            for (Entity entity : attempted) {
                if (!entity.isRemoved()) entity.remove(Entity.RemovalReason.CHANGED_DIMENSION);
            }
            LOGGER.warn("Cannot register riding tree in {}", destination.dimension(), failure);
            return false;
        }
    }

    public Entity teleportVehicleAcrossDimensions(Entity entity, ResourceKey<Level> toDimension, Vec3 newEyePos) {
        return changeEntityDimension(entity, toDimension, newEyePos, true);
    }

    private boolean doesEntityClusterContainPlayer(Entity entity) {
        if (entity instanceof Player) {
            return true;
        }
        List<Entity> passengerList = entity.getPassengers();
        if (passengerList.isEmpty()) {
            return false;
        }
        return passengerList.stream().anyMatch(this::doesEntityClusterContainPlayer);
    }
    
    public boolean isJustTeleported(Entity entity, long valveTickTime) {
        long currGameTime = McHelper.getServerGameTime();
        Long lastTeleportGameTime = this.lastTeleportGameTime.getOrDefault(entity, -100000L);
        return currGameTime - lastTeleportGameTime < valveTickTime;
    }
    
    public static Entity teleportEntityGeneral(Entity entity, Vec3 targetPos, ServerLevel targetWorld) {
        if (entity instanceof ServerPlayer serverPlayer) {
            of(serverPlayer.level().getServer()).forceTeleportPlayer(
                serverPlayer, targetWorld.dimension(), targetPos
            );
            return entity;
        }
        else {
            return teleportRegularEntityTo(entity, targetWorld.dimension(), targetPos);
        }
    }
    
    @SuppressWarnings("unchecked")
    public static <E extends Entity> E teleportRegularEntityTo(
        E entity, ResourceKey<Level> targetDim, Vec3 targetPos
    ) {
        Validate.isTrue(PositionCorrection.isFinite(targetPos), "non-finite regular entity teleport position");
        if (entity.level().dimension() == targetDim) {
            entity.setPos(targetPos.x, targetPos.y, targetPos.z);
            entity.setYRot(entity.getYRot());
            entity.setXRot(entity.getXRot());
            entity.setYHeadRot(entity.getYRot());
            return entity;
        }
        
        return (E) of(entity.level().getServer()).changeEntityDimension(
            entity,
            targetDim,
            targetPos.add(McHelper.getEyeOffset(entity)),
            true
        );
    }
    
    // make the mobs chase the player through portal
    // (only works in simple cases)
    private static void notifyChasersForPlayer(
        ServerPlayer player,
        Portal portal
    ) {
        List<Mob> chasers = McHelper.findEntitiesRough(
            Mob.class,
            player.level(),
            player.position(),
            1,
            e -> e.getTarget() == player
        );
        
        for (Mob chaser : chasers) {
            chaser.setTarget(null);
            notifyChaser(player, portal, chaser);
        }
    }
    
    private static void notifyChaser(
        ServerPlayer player,
        Portal portal,
        Mob chaser
    ) {
        Vec3 targetPos = player.position().add(portal.getNormal().scale(-0.1));
        
        UUID chaserId = chaser.getUUID();
        ServerLevel destWorld = ((ServerLevel) portal.getDestinationWorld());
        
        ServerTaskList.of(player.level().getServer()).addTask(MyTaskList.withRetryNumberLimit(
            140,
            () -> {
                if (chaser.isRemoved()) {
                    // the chaser teleported
                    Entity newChaser = destWorld.getEntity(chaserId);
                    if (newChaser instanceof Mob) {
                        ((Mob) newChaser).setTarget(player);
                        return true;
                    }
                    else {
                        return false;
                    }
                }
                
                if (chaser.position().distanceTo(targetPos) < 2) {
                    chaser.getMoveControl().setWantedPosition(
                        targetPos.x, targetPos.y, targetPos.z, 1
                    );
                }
                else {
                    @Nullable
                    Path path = chaser.getNavigation().createPath(
                        BlockPos.containing(targetPos), 0
                    );
                    chaser.getNavigation().moveTo(path, 1);
                }
                return false;
            },
            () -> {}
        ));
    }
    
    private void evacuatePlayersFromDimension(ServerLevel world) {
        // teleportation modifies the player list
        List<ServerPlayer> players = new ArrayList<>(
            MiscHelper.getServer().getPlayerList().getPlayers()
        );
        for (ServerPlayer player : players) {
            if (player.level().dimension() == world.dimension()) {
                ServerLevel overWorld = McHelper.getOverWorldOnServer();
                BlockPos spawnPos = overWorld.getRespawnData().pos();
                
                forceTeleportPlayer(
                    player, Level.OVERWORLD, Vec3.atCenterOf(spawnPos)
                );
                
                player.sendSystemMessage(Component.literal(
                    "Teleported to spawn pos because dimension %s had been removed".formatted(world.dimension().identifier())
                ));
            }
        }
    }
}
