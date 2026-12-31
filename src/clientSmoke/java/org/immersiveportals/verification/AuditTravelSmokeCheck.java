package org.immersiveportals.verification;

import io.netty.buffer.Unpooled;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.ServerPlayerConnection;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.entity.EntitySection;
import net.minecraft.world.level.entity.EntitySectionStorage;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.McHelper;
import qouteall.imm_ptl.core.ScaleUtils;
import qouteall.imm_ptl.core.block_manipulation.BlockManipulationServer;
import qouteall.imm_ptl.core.chunk_loading.ImmPtlChunkTracking;
import qouteall.imm_ptl.core.compat.GravityChangerInterface;
import qouteall.imm_ptl.core.ducks.IEChunkMap;
import qouteall.imm_ptl.core.ducks.IEServerPlayerEntity;
import qouteall.imm_ptl.core.ducks.IEEntity;
import qouteall.imm_ptl.core.network.ImmPtlNetworking;
import qouteall.imm_ptl.core.network.PacketRedirection;
import qouteall.imm_ptl.core.teleportation.ServerTeleportationManager;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.q_misc_util.my_util.DQuaternion;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Disposable integrated-world regressions for the travel/network audit repairs. */
public final class AuditTravelSmokeCheck {
    private AuditTravelSmokeCheck() {}

    public static void runServer(MinecraftServer server, ServerPlayer player) {
        check("mounted and finite teleport validation", () -> checkMountedValidation(server, player));
        check("vehicle seat inverse", () -> checkVehicleInverse(player));
        if (GravityChangerInterface.invoker.isGravityChangerPresent()) {
            check("loaded GravityChanger collision capture", () -> checkGravityCollisionCapture(player));
        }
        check("private entity visibility", () -> checkVisibility(player));
        check("delayed remote mining", () -> checkDelayedMining(server, player));
        check("source vehicle unpairing", () -> checkVehicleUnpairing(server, player));
        check("rotated recursive passenger teleport", () -> checkRecursiveTeleport(server, player, 1));
        check("scaled recursive passenger teleport", () -> checkRecursiveTeleport(server, player, 2));
        check("fractional passenger scaling", () -> checkRecursiveTeleport(server, player, 1.5));
        System.out.println("ImmPtl audit travel server smoke passed: finite/mounted validation, seat offset, "
            + "private visibility, delayed remote mining and rotated recursive passenger teleport");
    }

    private static void checkMountedValidation(MinecraftServer server, ServerPlayer player) {
        expect(!player.isPassenger(), "mounted validation fixture requires an unmounted player");
        var manager = ServerTeleportationManager.of(server);
        AuditPortal portal = portal(player.level(), player.getEyePosition(), player.getEyePosition().add(0, 0, 4));
        var vehicle = new ArmorStand(player.level(), player.getX(), player.getY(), player.getZ());
        var playerHelper = (IEServerPlayerEntity) player;
        var originalPose = player.getPose();
        Field awaiting = field(player.connection.getClass(), "awaitingPositionFromClient");
        Object originalAwaiting = get(awaiting, player.connection);
        Method validator = method(ServerTeleportationManager.class, "validatePlayerTeleportationAndGetReason",
            ServerPlayer.class, net.minecraft.resources.ResourceKey.class, Vec3.class, Portal.class);
        try {
            set(awaiting, player.connection, null);
            playerHelper.ip_startRidingWithoutTeleportRequest(vehicle);
            expect(invoke(validator, manager, player, player.level().dimension(), player.position(), portal) == null,
                "a legitimate mounted teleport was rejected");
            var sibling = new ArmorStand(player.level(), player.getX(), player.getY(), player.getZ());
            var nested = new ArmorStand(player.level(), player.getX(), player.getY(), player.getZ());
            expect(sibling.startRiding(vehicle, true, false) && nested.startRiding(sibling, true, false),
                "could not prepare a second seat with a nested passenger");
            for (Entity denied : List.of(vehicle, sibling, nested)) {
                portal.denied = denied;
                expect(invoke(validator, manager, player, player.level().dimension(), player.position(), portal) != null,
                    "mounted player bypassed another member's portal veto: " + denied);
                expect(vehicle.getPassengers().equals(List.of(player, sibling)) && nested.getVehicle() == sibling,
                    "a denied crossing changed the seat order");
            }
            portal.denied = null;
            portal.specificPlayerId = player.getUUID();
            expect(invoke(validator, manager, player, player.level().dimension(), player.position(), portal) != null,
                "player-only portal allowed the player's ineligible vehicle");
            portal.specificPlayerId = UUID.randomUUID();
            expect(invoke(validator, manager, player, player.level().dimension(), player.position(), portal) != null,
                "mounted player bypassed portal access permission");
            portal.specificPlayerId = null;
            expect(invoke(validator, manager, player, Level.NETHER, player.position(), portal) != null,
                "mounted player bypassed source dimension validation");
            expect(invoke(validator, manager, player, player.level().dimension(), player.position().add(1000, 0, 0), portal) != null,
                "mounted player bypassed position distance validation");
            expect(invoke(validator, manager, player, player.level().dimension(), new Vec3(Double.NaN, 0, 0), portal) != null,
                "non-finite teleport position passed server validation");
            set(awaiting, player.connection, player.position());
            expect(invoke(validator, manager, player, player.level().dimension(), player.position(), portal) != null,
                "mounted player bypassed pending teleport validation");
            FriendlyByteBuf bytes = new FriendlyByteBuf(Unpooled.buffer());
            try {
                new ImmPtlNetworking.TeleportPacket(0, new Vec3(Double.POSITIVE_INFINITY, 0, 0), portal.getUUID()).write(bytes);
                boolean rejected = false;
                try {
                    ImmPtlNetworking.TeleportPacket.read(bytes);
                }
                catch (IllegalArgumentException expected) {
                    rejected = true;
                }
                expect(rejected, "teleport codec accepted an infinite coordinate");
            }
            finally {
                bytes.release();
            }
        }
        finally {
            playerHelper.ip_stopRidingWithoutTeleportRequest();
            player.setPose(originalPose);
            set(awaiting, player.connection, originalAwaiting);
        }
    }

    private static void checkVehicleInverse(ServerPlayer player) {
        if (GravityChangerInterface.invoker.isGravityChangerPresent()) {
            for (Direction direction : Direction.values()) {
                checkVehicleInverse(player, direction);
            }
            System.out.println("ImmPtl loaded GravityChanger seat inverse smoke passed: all six mount gravity directions");
        }
        else {
            checkVehicleInverse(player, Direction.DOWN);
        }
    }

    private static void checkVehicleInverse(ServerPlayer player, Direction direction) {
        Entity horse = EntityTypes.HORSE.create(player.level(), EntitySpawnReason.COMMAND);
        expect(horse != null, "could not create the seat-offset fixture");
        Vec3 originalPosition = player.position();
        Vec3 originalLastPosition = McHelper.lastTickPosOf(player);
        var originalPose = player.getPose();
        var helper = (IEServerPlayerEntity) player;
        try {
            horse.setPos(originalPosition);
            GravityChangerInterface.invoker.setBaseGravityDirectionServer(horse, direction);
            expect(GravityChangerInterface.invoker.getGravityDirection(horse) == direction,
                "real GravityChanger did not set fixture mount gravity to " + direction);
            helper.ip_startRidingWithoutTeleportRequest(horse);
            Vec3 target = player.position();
            expect(horse.getPassengerRidingPosition(player).distanceToSqr(horse.position()) > 0.01,
                "seat-offset fixture has no mount attachment offset");
            McHelper.adjustVehicle(player);
            horse.positionRider(player);
            expect(player.position().distanceToSqr(target) < 1.0E-12,
                "the next mount positioning tick moved the teleported rider away from its target");
        }
        finally {
            helper.ip_stopRidingWithoutTeleportRequest();
            player.setPose(originalPose);
            McHelper.setPosAndLastTickPos(player, originalPosition, originalLastPosition);
        }
    }

    private static void checkVisibility(ServerPlayer player) {
        Portal portal = portal(player.level(), player.getEyePosition(), player.getEyePosition().add(0, 0, 4));
        var record = new ImmPtlChunkTracking.PlayerWatchRecord(player, player.level().dimension(),
            player.chunkPosition().pack(), 0, 0, true, false);
        Method predicate = null;
        for (Method candidate : ChunkMap.TrackedEntity.class.getDeclaredMethods()) {
            if (candidate.getName().contains("recWatches")) {
                predicate = candidate;
                predicate.setAccessible(true);
                break;
            }
        }
        expect(predicate != null, "transformed entity tracking visibility predicate was not found");
        portal.specificPlayerId = UUID.randomUUID();
        expect(Boolean.FALSE.equals(invoke(predicate, null, portal, 1024, record, player)),
            "private portal was tracked by a non-owner");
        portal.specificPlayerId = player.getUUID();
        expect(Boolean.TRUE.equals(invoke(predicate, null, portal, 1024, record, player)),
            "private portal was hidden from its owner");
    }

    private static void checkGravityCollisionCapture(ServerPlayer player) {
        Field attempted = field(Entity.class, "gravitychanger$lastMoveDelta");
        Field collided = field(Entity.class, "gravitychanger$lastMoveMovement");
        Vec3 position = new Vec3(player.getX() + 24, 80, player.getZ());
        player.level().getChunkAt(BlockPos.containing(position));
        boolean previousServerCollision = IPGlobal.enableServerCollision;
        boolean previousPortalCollision = IPGlobal.crossPortalCollision;
        try {
            IPGlobal.enableServerCollision = true;
            IPGlobal.crossPortalCollision = true;
            for (Direction gravity : Direction.values()) {
                Entity entity = EntityTypes.PIG.create(player.level(), EntitySpawnReason.COMMAND);
                expect(entity != null, "could not create GravityChanger collision fixture");
                GravityChangerInterface.invoker.setBaseGravityDirectionServer(entity, gravity);
                McHelper.setPosAndLastTickPos(entity, position, position);
                Vec3 movement = new Vec3(0.13, -0.17, 0.19);
                Vec3 before = entity.position();
                entity.move(MoverType.SELF, movement);
                expect(((Vec3) get(attempted, entity)).distanceToSqr(movement) < 1.0E-20,
                    "normal collision bypassed GravityChanger movement capture under " + gravity);
                expect(((Vec3) get(collided, entity)).distanceToSqr(entity.position().subtract(before)) < 1.0E-20,
                    "normal collision captured the wrong clipped movement under " + gravity);

                // A direct notification exercises Entity.move's custom portal result without a tick.
                // Its source plane is behind the fixture; no destination world is involved.
                Portal portal = portal(player.level(), position.add(0, 0, -8), position.add(0, 0, -8));
                portal.setCrossPortalCollisionEnabled(false);
                ((IEEntity) entity).ip_notifyCollidingWithPortal(portal);
                expect(((IEEntity) entity).ip_isCollidingWithPortal(), "collision fixture did not retain its portal entry");
                movement = new Vec3(-0.23, 0.11, -0.07);
                before = entity.position();
                entity.move(MoverType.SELF, movement);
                expect(((Vec3) get(attempted, entity)).distanceToSqr(movement) < 1.0E-20,
                    "portal collision left stale intended movement under " + gravity);
                expect(((Vec3) get(collided, entity)).distanceToSqr(entity.position().subtract(before)) < 1.0E-20,
                    "portal collision left stale clipped movement under " + gravity);
            }
        }
        finally {
            IPGlobal.enableServerCollision = previousServerCollision;
            IPGlobal.crossPortalCollision = previousPortalCollision;
        }
        System.out.println("ImmPtl loaded GravityChanger collision capture smoke passed: normal and portal paths, six directions");
    }

    private static void checkDelayedMining(MinecraftServer server, ServerPlayer player) {
        ServerLevel local = player.level();
        ServerLevel remote = server.getLevel(Level.NETHER);
        expect(remote != null, "delayed mining fixture requires the Nether");
        int sharedY = Math.max(local.getMinY(), remote.getMinY()) + 8;
        expect(sharedY <= Math.min(local.getMaxY(), remote.getMaxY()),
            "delayed mining dimensions have no shared fixture build height");
        BlockPos pos = new BlockPos(player.getBlockX() + 1, sharedY, player.getBlockZ());
        var oldLocal = local.getBlockState(pos);
        var oldRemote = remote.getBlockState(pos);
        GameType originalMode = player.gameMode.getGameModeForPlayer();
        Field gameTicks = field(player.gameMode.getClass(), "gameTicks");
        Object originalGameTicks = get(gameTicks, player.gameMode);
        try {
            player.setGameMode(GameType.SURVIVAL);
            expect(local.setBlock(pos, Blocks.GOLD_BLOCK.defaultBlockState(), 2),
                "could not place the local mining coordinate marker");
            expect(remote.setBlock(pos, Blocks.OBSIDIAN.defaultBlockState(), 2),
                "could not place the remote delayed mining target");
            BlockManipulationServer.withRedirect(new BlockManipulationServer.Context(remote, null), () -> {
                player.gameMode.handleBlockBreakAction(pos, ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK,
                    Direction.UP, remote.getMaxY(), 0);
                player.gameMode.handleBlockBreakAction(pos, ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK,
                    Direction.UP, remote.getMaxY(), 0);
            });
            Field delayed = field(player.gameMode.getClass(), "hasDelayedDestroy");
            expect(Boolean.TRUE.equals(get(delayed, player.gameMode)), "fixture did not enter delayed remote destruction");
            for (int tick = 0; tick < 20000 && Boolean.TRUE.equals(get(delayed, player.gameMode)); tick++) {
                player.gameMode.tick();
            }
            expect(remote.getBlockState(pos).isAir(), "delayed mining did not destroy the remote target");
            expect(local.getBlockState(pos).is(Blocks.GOLD_BLOCK), "delayed mining destroyed the local coordinate instead");
            expect(BlockManipulationServer.REDIRECT_CONTEXT.get() == null && PacketRedirection.getForceRedirectDimension() == null,
                "delayed mining leaked the remote world or packet context");
        }
        finally {
            local.setBlock(pos, oldLocal, 2);
            remote.setBlock(pos, oldRemote, 2);
            player.setGameMode(originalMode);
            set(gameTicks, player.gameMode, originalGameTicks);
            set(field(player.gameMode.getClass(), "hasDelayedDestroy"), player.gameMode, false);
            set(field(player.gameMode.getClass(), "isDestroyingBlock"), player.gameMode, false);
            player.gameMode.tick();
        }
    }

    @SuppressWarnings("unchecked")
    private static void checkVehicleUnpairing(MinecraftServer server, ServerPlayer player) {
        ServerLevel source = player.level();
        ServerLevel destination = server.getLevel(Level.NETHER);
        expect(destination != null, "vehicle unpairing requires the Nether");
        Vec3 target = new Vec3(128.5, 80, 128.5);
        destination.getChunkAt(BlockPos.containing(target));
        List<ServerPlayer> removals = new ArrayList<>();
        Entity vehicle = new ArmorStand(source, player.getX(), player.getY(), player.getZ()) {
            @Override
            public void stopSeenByPlayer(ServerPlayer observer) {
                expect(level() == source, "vehicle removal used the destination level");
                removals.add(observer);
                super.stopSeenByPlayer(observer);
            }
        };
        try {
            expect(source.addFreshEntity(vehicle), "could not add tracked vehicle");
            var trackers = ((IEChunkMap) source.getChunkSource().chunkMap).ip_getEntityTrackerMap();
            var tracker = trackers.get(vehicle.getId());
            expect(tracker != null, "vehicle beside the player did not get a tracker");
            // Deterministically establish a source observer even before chunk watches settle.
            Set<ServerPlayerConnection> seen = (Set<ServerPlayerConnection>) get(
                field(ChunkMap.TrackedEntity.class, "seenBy"), tracker
            );
            if (seen.add(player.connection)) {
                ((ServerEntity) get(field(ChunkMap.TrackedEntity.class, "serverEntity"), tracker)).addPairing(player);
            }
            var manager = ServerTeleportationManager.of(server);
            Entity moved = manager.teleportVehicleAcrossDimensions(vehicle, destination.dimension(), target);
            expect(moved != vehicle && moved.level() == destination && !trackers.containsKey(vehicle.getId()),
                "source tracker survived vehicle transfer");
            expect(removals.equals(List.of(player)), "source observer did not receive exactly one unpairing");
            expect(!manager.isTeleporting(moved), "replacement inherited source removal suppression by numeric ID");
        }
        finally {
            Entity moved = registeredEntity(destination, vehicle.getUUID());
            if (moved != null) moved.discard();
            if (!vehicle.isRemoved()) vehicle.discard();
        }
    }

    private static void checkRecursiveTeleport(MinecraftServer server, ServerPlayer player, double scale) {
        ServerLevel source = player.level();
        ServerLevel destination = server.getLevel(Level.NETHER);
        expect(destination != null, "recursive teleport fixture requires the Nether");
        Vec3 origin = player.getEyePosition().add(32, 4, 0);
        Vec3 target = new Vec3(128.5, 80, 128.5);
        destination.getChunkAt(BlockPos.containing(target));
        AuditPortal portal = portal(source, origin, target);
        portal.setDestinationDimension(destination.dimension());
        portal.setRotation(DQuaternion.rotationByDegrees(new Vec3(0, 1, 0), 180));
        portal.setScaling(scale);
        portal.setTeleportChangesScale(true);
        Entity root = new ArmorStand(source, origin.x, origin.y, origin.z);
        Entity child = EntityTypes.PIG.create(source, EntitySpawnReason.COMMAND);
        Entity sibling = EntityTypes.CHICKEN.create(source, EntitySpawnReason.COMMAND);
        Entity grandchild = new ArmorStand(source, origin.x, origin.y, origin.z);
        expect(child != null && sibling != null, "could not create the passenger tree fixture");
        List<Entity> oldTree = List.of(root, child, sibling, grandchild);
        Entity movedRoot = null;
        try {
            for (Entity member : oldTree) {
                McHelper.setEyePos(member, origin.add(0, 0, -0.2), origin.add(0, 0, 0.2));
                member.setDeltaMovement(0, 0, -0.2);
                expect(source.addFreshEntity(member), "could not add passenger fixture entity");
            }
            expect(child.startRiding(root, true, false) && sibling.startRiding(root, true, false)
                && grandchild.startRiding(child, true, false), "could not assemble the nested passenger fixture");
            System.out.println("ImmPtl passenger fixture before transfer: gameTime=" + McHelper.getServerGameTime()
                + ", root=" + describe(root));
            Method teleport = method(ServerTeleportationManager.class, "teleportRegularEntity", Entity.class, Portal.class);
            var manager = ServerTeleportationManager.of(server);
            portal.denied = grandchild;
            invoke(teleport, manager, root, portal);
            expect(!root.isRemoved() && grandchild.getVehicle() == child && portal.callbacks.isEmpty(),
                "regular entity crossed despite a nested rider veto");
            portal.denied = null;
            Entity duplicate = new ArmorStand(destination, target.x, target.y, target.z);
            duplicate.setUUID(grandchild.getUUID());
            expect(destination.addFreshEntity(duplicate), "could not add a hidden UUID conflict");
            try {
                invoke(teleport, manager, root, portal);
                expect(registeredEntity(destination, grandchild.getUUID()) == duplicate,
                    "failed transfer replaced an existing destination entity");
                expect(root.getPassengers().equals(List.of(child, sibling)) && grandchild.getVehicle() == child
                    && oldTree.stream().allMatch(member -> !member.isRemoved() && member.getDeltaMovement().z < 0
                        && !manager.isJustTeleported(member, 1)) && portal.callbacks.isEmpty(),
                    "late preparation failure changed seats, velocity, cooldown or callbacks");
            }
            finally {
                duplicate.discard();
            }
            invoke(teleport, manager, root, portal);
            // FULL chunks at an unobserved destination need not publish their
            // entities in the visible lookup yet. Verify actual registration,
            // including hidden sections, without changing visibility/tickets.
            movedRoot = registeredEntity(destination, root.getUUID());
            String transferred = oldTree.stream().map(old -> old.getUUID() + "="
                + describe(registeredEntity(destination, old.getUUID()))).toList().toString();
            System.out.println("ImmPtl passenger fixture after transfer: " + transferred);
            expect(movedRoot != null && movedRoot != root && movedRoot.getSelfAndPassengers().count() == 4,
                "portal transfer lost part of the passenger tree: " + transferred);
            expect(movedRoot.getPassengers().stream().map(Entity::getUUID).toList()
                .equals(List.of(child.getUUID(), sibling.getUUID())), "portal transfer changed direct seat order");
            expect(portal.callbacks.equals(List.of(root.getUUID(), child.getUUID(), grandchild.getUUID(), sibling.getUUID())),
                "portal callbacks did not run once per member in seat order: " + portal.callbacks);
            for (Entity moved : movedRoot.getSelfAndPassengers().toList()) {
                expect(manager.isJustTeleported(moved, 1), "missing rider cooldown");
                expect(moved.getDeltaMovement().z > 0, "passenger velocity was not rotated");
                expect(Math.abs(ScaleUtils.getIPortalScaling(moved) - scale) < 1.0E-6,
                    "rider or mount was not scaled exactly once");
            }
            Entity movedChild = registeredEntity(destination, child.getUUID());
            Entity movedGrandchild = registeredEntity(destination, grandchild.getUUID());
            expect(movedChild != null && movedGrandchild != null && movedGrandchild.getVehicle() == movedChild,
                "portal transfer did not restore the nested riding relationship");
            expect(McHelper.getEyePos(movedRoot).subtract(target).dot(portal.getContentDirection()) > 0,
                "rotated portal placed the entity behind the exit surface");
            expect(movedRoot.getDeltaMovement().z > 0, "rotated portal did not transform outgoing velocity");
            for (Entity old : oldTree) {
                expect(old.isRemoved() && registeredEntity(source, old.getUUID()) == null,
                    "old passenger entity remained in the source world: " + describe(old));
            }
        }
        finally {
            for (Entity old : oldTree) {
                Entity moved = registeredEntity(destination, old.getUUID());
                if (moved != null) moved.discard();
                if (!old.isRemoved()) old.discard();
            }
        }
    }

    public static void runClient(Minecraft client) {
        var originalWorld = client.level;
        var listener = client.getConnection();
        expect(originalWorld != null && listener != null, "passenger retry fixture requires an active client world");
        var remote = ClientWorldLoader.getWorld(Level.NETHER);
        Entity vehicle = new ArmorStand(remote, 128, 80, 128);
        Entity passenger = EntityTypes.CHICKEN.create(remote, EntitySpawnReason.COMMAND);
        // 26.2 clients receive entity IDs from the server; local construction leaves them unset.
        vehicle.setId(-910_001);
        passenger.setId(-910_002);
        expect(passenger != null && passenger.startRiding(vehicle, true, false), "could not assemble client riding fixture");
        var packet = new ClientboundSetPassengersPacket(vehicle);
        passenger.stopRiding();
        try {
            ClientWorldLoader.withSwitchedWorld(remote, () -> listener.handleSetEntityPassengersPacket(packet));
            remote.addEntity(vehicle);
            remote.addEntity(passenger);
            IPGlobal.CLIENT_TASK_LIST.processTasks();
            expect(passenger.getVehicle() == vehicle, "redirected passenger retry ran in the main world");
            expect(client.level == originalWorld && listener.getLevel() == originalWorld,
                "passenger retry did not restore the active client world");
        }
        finally {
            remote.removeEntity(passenger.getId(), Entity.RemovalReason.DISCARDED);
            remote.removeEntity(vehicle.getId(), Entity.RemovalReason.DISCARDED);
        }
        System.out.println("ImmPtl audit passenger retry smoke passed: remote ownership captured and active world restored");
    }

    private static final class AuditPortal extends Portal {
        private Entity denied;
        private final List<UUID> callbacks = new ArrayList<>();

        private AuditPortal(ServerLevel level) {
            super(Portal.ENTITY_TYPE, level);
        }

        @Override
        public boolean canTeleportEntity(Entity entity) {
            return entity != denied && super.canTeleportEntity(entity);
        }

        @Override
        public void onEntityTeleportedOnServer(Entity entity) {
            callbacks.add(entity.getUUID());
        }
    }

    private static AuditPortal portal(ServerLevel level, Vec3 origin, Vec3 destination) {
        AuditPortal portal = new AuditPortal(level);
        portal.setOriginPos(origin);
        portal.setDestinationDimension(level.dimension());
        portal.setDestination(destination);
        portal.setOrientationAndSize(new Vec3(1, 0, 0), new Vec3(0, 1, 0), 4, 4);
        return portal;
    }

    @SuppressWarnings("unchecked")
    private static Entity registeredEntity(ServerLevel level, UUID id) {
        Object manager = get(field(level.getClass(), "entityManager"), level);
        EntitySectionStorage<Entity> storage = (EntitySectionStorage<Entity>) get(
            field(manager.getClass(), "sectionStorage"), manager
        );
        for (long chunk : storage.getAllChunksWithExistingSections().toLongArray()) {
            Entity match = storage.getExistingSectionsInChunk(chunk).flatMap(EntitySection::getEntities)
                .filter(entity -> entity.getUUID().equals(id)).findFirst().orElse(null);
            if (match != null) return match;
        }
        return null;
    }

    private static String describe(Entity entity) {
        if (entity == null) return "<missing>";
        return entity.getType() + "/" + entity.getUUID() + " in " + entity.level().dimension().identifier()
            + " removed=" + entity.isRemoved() + " vehicle="
            + (entity.getVehicle() == null ? "none" : entity.getVehicle().getUUID())
            + " passengers=" + entity.getPassengers().stream().map(Entity::getUUID).toList();
    }

    private static Field field(Class<?> type, String name) {
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            try {
                Field field = current.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            }
            catch (NoSuchFieldException ignored) {}
        }
        throw new AssertionError("Could not find field " + name);
    }

    private static Object get(Field field, Object owner) {
        try {
            return field.get(owner);
        }
        catch (IllegalAccessException e) {
            throw new AssertionError("Could not read fixture state", e);
        }
    }

    private static void set(Field field, Object owner, Object value) {
        try {
            field.set(owner, value);
        }
        catch (IllegalAccessException e) {
            throw new AssertionError("Could not restore fixture state", e);
        }
    }

    private static Method method(Class<?> type, String name, Class<?>... arguments) {
        try {
            Method method = type.getDeclaredMethod(name, arguments);
            method.setAccessible(true);
            return method;
        }
        catch (ReflectiveOperationException e) {
            throw new AssertionError("Could not find regression method " + name, e);
        }
    }

    private static Object invoke(Method method, Object owner, Object... arguments) {
        try {
            return method.invoke(owner, arguments);
        }
        catch (ReflectiveOperationException e) {
            throw new AssertionError("Could not execute regression method " + method.getName(), e);
        }
    }

    private static void expect(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static void check(String phase, Runnable test) {
        System.out.println("ImmPtl audit travel smoke starting: " + phase);
        try {
            test.run();
        }
        catch (RuntimeException | Error failure) {
            System.err.println("ImmPtl audit travel smoke failed: " + phase);
            failure.printStackTrace();
            throw failure;
        }
        System.out.println("ImmPtl audit travel smoke passed: " + phase);
    }
}
