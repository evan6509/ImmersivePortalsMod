package org.immersiveportals.verification;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import qouteall.imm_ptl.core.IPModMain;
import qouteall.imm_ptl.core.portal.BreakableMirror;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.portal.PortalExtension;
import qouteall.imm_ptl.core.portal.PortalState;
import qouteall.imm_ptl.core.portal.animation.AnimationContext;
import qouteall.imm_ptl.core.portal.animation.AnimationResult;
import qouteall.imm_ptl.core.portal.animation.DeltaUnilateralPortalState;
import qouteall.imm_ptl.core.portal.animation.PortalAnimationDriver;
import qouteall.imm_ptl.core.portal.global_portals.WorldWrappingPortal;
import qouteall.imm_ptl.core.portal.nether_portal.GeneralBreakablePortal;
import qouteall.imm_ptl.core.portal.shape.BoxPortalShape;
import qouteall.q_misc_util.Helper;
import qouteall.q_misc_util.my_util.DQuaternion;
import qouteall.q_misc_util.my_util.IntBox;

import java.util.List;
import java.util.UUID;

/** Actual entity and ValueInput checks on the integrated server, without spawning test entities. */
public final class PortalStateSmokeCheck {
    private static int assertions;

    public static void run(ServerLevel level) {
        assertions = 0;
        checkEntityTracking();
        checkPlayerRestriction(level);
        checkTeleportCommands(level);
        checkWrappingPrimitives(level);
        checkRotation(level);
        checkLegacyMirror(level);
        checkOverlayRotation(level);
        checkBounds(level);
        System.out.println("Portal state smoke checks passed: " + assertions + " assertions");
    }

    private static void checkEntityTracking() {
        IPModMain.registerEntityTypes((id, type) -> {
            int blocks = SectionPos.sectionToBlockCoord(type.clientTrackingRange());
            require(blocks == 96, id + " should track at 96 blocks, got " + blocks);
            require(type.updateInterval() == 20, id + " should update every 20 ticks");
        });
    }

    private static void checkPlayerRestriction(ServerLevel level) {
        Portal source = initialized(new Portal(Portal.ENTITY_TYPE, level));
        UUID legacyId = UUID.fromString("8af83c31-a4ef-42fb-9e50-8365bab71f02");
        CompoundTag legacy = source.writePortalDataToNbt();
        Helper.putUuid(legacy, "specificPlayer", legacyId);
        Portal restored = initialized(new Portal(Portal.ENTITY_TYPE, level));
        restored.readPortalDataFromNbt(legacy);
        require(legacyId.equals(restored.specificPlayerId), "legacy UUID longs must preserve player restriction");
        var player = level.getServer().getPlayerList().getPlayers().getFirst();
        require(!restored.canTeleportEntity(player), "legacy player restriction must reject a different player");
        Entity otherEntity = new ArmorStand(level, 10, 64, 20);
        require(otherEntity != null && !restored.canTeleportEntity(otherEntity),
            "legacy player restriction must reject a non-player entity");

        CompoundTag migrated = restored.writePortalDataToNbt();
        require(legacyId.toString().equals(migrated.getStringOr("specificPlayer", "")),
            "saving a legacy restriction must migrate it to the current UUID string");
        require(!migrated.contains("specificPlayerMost") && !migrated.contains("specificPlayerLeast"),
            "new saves must use the current UUID format");
        Portal roundTrip = initialized(new Portal(Portal.ENTITY_TYPE, level));
        roundTrip.readPortalDataFromNbt(migrated);
        require(legacyId.equals(roundTrip.specificPlayerId), "migrated UUID must survive a second load");

        UUID currentId = player.getUUID();
        legacy.putString("specificPlayer", currentId.toString());
        restored.readPortalDataFromNbt(legacy);
        require(currentId.equals(restored.specificPlayerId), "current UUID string must take precedence over legacy longs");
        require(restored.canTeleportEntity(player), "the matching player must retain portal access");
        legacy.remove("specificPlayer");
        Helper.putUuid(legacy, "specificPlayer", new UUID(0, 0));
        restored.readPortalDataFromNbt(legacy);
        require(new UUID(0, 0).equals(restored.specificPlayerId), "legacy NIL UUID must remain an entity-only restriction");
        legacy.remove("specificPlayerMost");
        legacy.remove("specificPlayerLeast");
        restored.readPortalDataFromNbt(legacy);
        require(restored.specificPlayerId == null, "a portal without restriction tags must remain unrestricted");
    }

    private static void checkTeleportCommands(ServerLevel level) {
        Portal portal = initialized(new Portal(Portal.ENTITY_TYPE, level));
        var commands = List.of("say first", "say second");
        portal.setCommandsOnTeleported(commands);
        CompoundTag saved = portal.writePortalDataToNbt();
        portal.setCommandsOnTeleported(null);
        portal.readPortalDataFromNbt(saved);
        require(commands.equals(portal.getCommandsOnTeleported()), "teleport commands must load in order");
        portal.getCommandsOnTeleported().add("say third");

        // /data remove reloads the same entity with the field omitted.
        saved.remove("commandsOnTeleported");
        portal.readPortalDataFromNbt(saved);
        require(portal.getCommandsOnTeleported() == null, "absent teleport commands must clear the existing list");
        require(!portal.writePortalDataToNbt().contains("commandsOnTeleported"),
            "removed teleport commands must stay absent on the next save");
    }

    private static void checkWrappingPrimitives(ServerLevel level) {
        WorldWrappingPortal source = initialized(new WorldWrappingPortal(WorldWrappingPortal.ENTITY_TYPE, level));
        WorldWrappingPortal restored = initialized(new WorldWrappingPortal(WorldWrappingPortal.ENTITY_TYPE, level));
        for (boolean inward : new boolean[]{false, true}) {
            source.isInward = inward;
            source.zoneId = inward ? 29 : 17;
            restored.readPortalDataFromNbt(source.writePortalDataToNbt());
            require(restored.isInward == inward && restored.zoneId == source.zoneId,
                "wrapping direction and zone ID primitives must survive a save/load round trip");
        }
        CompoundTag withoutWrappingFields = source.writePortalDataToNbt();
        withoutWrappingFields.remove("isInward");
        withoutWrappingFields.remove("zoneId");
        restored.isInward = false;
        restored.zoneId = 99;
        restored.readPortalDataFromNbt(withoutWrappingFields);
        require(restored.isInward && restored.zoneId == -1, "missing wrapping fields must restore their defaults");
    }

    private static void checkRotation(ServerLevel level) {
        Portal source = initialized(new Portal(Portal.ENTITY_TYPE, level));
        Portal restored = initialized(new Portal(Portal.ENTITY_TYPE, level));
        source.setRotationTransformationD(new DQuaternion(0, 1, 0, 0));
        CompoundTag saved = source.writePortalDataToNbt();
        require(saved.contains("rotationA") && saved.getDoubleOr("rotationA", 1) == 0,
            "half-turn fixture must serialize a present zero scalar");
        restored.readPortalDataFromNbt(saved);
        require(source.getRotation().equals(restored.getRotation()), "half-turn rotation must survive save/load");
        require(restored.transformLocalVec(new Vec3(1, 0, 0)).distanceTo(new Vec3(-1, 0, 0)) < 1.0E-6,
            "restored half-turn must preserve the destination transform");
        Portal roundTrip = initialized(new Portal(Portal.ENTITY_TYPE, level));
        roundTrip.readPortalDataFromNbt(restored.writePortalDataToNbt());
        require(source.getRotation().equals(roundTrip.getRotation()), "half-turn must survive a second save/load");
        for (String field : new String[]{"rotationA", "rotationB", "rotationC", "rotationD"}) saved.remove(field);
        restored.readPortalDataFromNbt(saved);
        require(restored.getRotation() == null, "absent rotation must clear the previous transformation");
    }

    private static void checkLegacyMirror(ServerLevel level) {
        BreakableMirror source = initialized(new BreakableMirror(BreakableMirror.ENTITY_TYPE, level));
        source.wallArea = new IntBox(new BlockPos(0, 63, 20), new BlockPos(0, 65, 22));
        source.unbreakable = true;
        CompoundTag legacy = source.writePortalDataToNbt();
        // Older walls used integer coordinates; current saves use doubles.
        legacy.putInt("boxXL", 0);
        legacy.putInt("boxYL", 63);
        legacy.putInt("boxZL", 20);
        legacy.putInt("boxXH", 0);
        legacy.putInt("boxYH", 65);
        legacy.putInt("boxZH", 22);
        BreakableMirror restored = initialized(new BreakableMirror(BreakableMirror.ENTITY_TYPE, level));
        restored.readPortalDataFromNbt(legacy);
        require(restored.wallArea != null && restored.wallArea.l.equals(source.wallArea.l)
            && restored.wallArea.h.equals(source.wallArea.h), "legacy X=0 mirror must retain its wall area");
        require(restored.blockPortalShape == null && restored.isPortalValid(),
            "a legacy mirror without a newer block shape must remain valid");
        restored.tick();
        require(!restored.isRemoved(), "legacy X=0 mirror must survive its first server tick");
        BreakableMirror roundTrip = initialized(new BreakableMirror(BreakableMirror.ENTITY_TYPE, level));
        roundTrip.readPortalDataFromNbt(restored.writePortalDataToNbt());
        require(roundTrip.wallArea != null && roundTrip.wallArea.l.equals(source.wallArea.l)
            && roundTrip.wallArea.h.equals(source.wallArea.h), "current double wall coordinates must survive save/load");
        legacy.remove("boxXL");
        restored.readPortalDataFromNbt(legacy);
        require(restored.wallArea == null, "absent legacy wall must clear the previous area");
    }

    private static void checkOverlayRotation(ServerLevel level) {
        GeneralBreakablePortal portal = initialized(new GeneralBreakablePortal(GeneralBreakablePortal.ENTITY_TYPE, level));
        portal.markOneWay();
        CompoundTag saved = portal.writePortalDataToNbt();
        saved.put("overlayBlockState", NbtUtils.writeBlockState(Blocks.GLASS.defaultBlockState()));
        saved.putDouble("overlayOpacity", 0.75);
        saved.putDouble("overlayOffset", 0.125);
        saved.putDouble("overlayRotationX", 0);
        saved.putDouble("overlayRotationY", 1);
        saved.putDouble("overlayRotationZ", 0);
        saved.putDouble("overlayRotationW", 0);
        portal.readPortalDataFromNbt(saved);
        var overlay = portal.getActualOverlay();
        require(overlay != null && new DQuaternion(0, 1, 0, 0).equals(overlay.rotation()),
            "numeric overlay quaternion with X=0 must load");
        require(overlay.blockState().is(Blocks.GLASS) && overlay.opacity() == 0.75 && overlay.offset() == 0.125,
            "loading overlay rotation must preserve the remaining overlay fields");
        GeneralBreakablePortal restored = initialized(new GeneralBreakablePortal(GeneralBreakablePortal.ENTITY_TYPE, level));
        restored.readPortalDataFromNbt(portal.writePortalDataToNbt());
        require(restored.getActualOverlay() != null && overlay.rotation().equals(restored.getActualOverlay().rotation()),
            "saving a loaded overlay must retain its quaternion");
        for (String field : new String[]{"overlayRotationX", "overlayRotationY", "overlayRotationZ", "overlayRotationW"}) saved.remove(field);
        portal.readPortalDataFromNbt(saved);
        require(portal.getActualOverlay() != null && portal.getActualOverlay().rotation() == null,
            "an overlay without rotation fields must remain unrotated");
    }

    private static void checkBounds(ServerLevel level) {
        Portal portal = initialized(new Portal(Portal.ENTITY_TYPE, level));
        requireBox(portal, new AABB(8, 61, 19.8, 12, 67, 20.2), "initial geometry");
        portal.setPos(40, 70, -30);
        requireBox(portal, new AABB(38, 67, -30.2, 42, 73, -29.8), "movement before the next tick");
        portal.setPos(40, 70, -30);
        requireBox(portal, new AABB(38, 67, -30.2, 42, 73, -29.8), "same-position setPos without a position callback");
        portal.setPosRaw(41, 70, -30);
        requireBox(portal, new AABB(39, 67, -30.2, 43, 73, -29.8), "raw movement callback");
        portal.setPos(40, 70, -30);
        portal.setWidth(10);
        portal.setHeight(8);
        requireBox(portal, new AABB(35, 66, -30.2, 45, 74, -29.8), "resizing before the next tick");
        portal.setOrientation(new Vec3(0, 0, -1), new Vec3(0, 1, 0));
        requireBox(portal, new AABB(39.8, 66, -35, 40.2, 74, -25), "orientation change");
        portal.setPortalState(new PortalState(
            level.dimension(), new Vec3(70, 80, 90), level.dimension(), new Vec3(10, 64, 30),
            1, DQuaternion.identity, DQuaternion.identity, 12, 4
        ));
        requireBox(portal, new AABB(64, 78, 89.8, 76, 82, 90.2), "whole portal state change");
        portal.setPortalShape(BoxPortalShape.FACING_OUTWARDS);
        portal.setThickness(10);
        requireBox(portal, new AABB(63.8, 77.8, 84.8, 76.2, 82.2, 95.2), "3D shape and thickness change");

        Portal animated = initialized(new Portal(Portal.ENTITY_TYPE, level));
        PortalExtension.get(animated).bindCluster = false;
        DeltaUnilateralPortalState delta = new DeltaUnilateralPortalState(
            new Vec3(25, 5, -10), null, new Vec3(2, 2, 1)
        );
        animated.animation.thisSideAnimations.add(new PortalAnimationDriver() {
            @Override public CompoundTag toTag() { return new CompoundTag(); }
            @Override public AnimationResult getAnimationResult(long time, float partialTicks, AnimationContext context) {
                return new AnimationResult(delta, false);
            }
            @Override public DeltaUnilateralPortalState getEndingResult(long time, AnimationContext context) { return delta; }
        });
        animated.tick();
        requireBox(animated, new AABB(31, 63, 9.8, 39, 75, 10.2), "end of the tick after animation moves and resizes");
    }

    private static <T extends Portal> T initialized(T portal) {
        portal.setPos(10, 64, 20);
        portal.setDestDim(portal.level().dimension());
        portal.setDestination(new Vec3(10, 64, 30));
        portal.setOrientation(new Vec3(1, 0, 0), new Vec3(0, 1, 0));
        portal.setPortalSize(4, 6, 0);
        return portal;
    }

    private static void requireBox(Portal portal, AABB expected, String context) {
        AABB actual = portal.getBoundingBox();
        require(close(actual.minX, expected.minX) && close(actual.minY, expected.minY) && close(actual.minZ, expected.minZ)
            && close(actual.maxX, expected.maxX) && close(actual.maxY, expected.maxY) && close(actual.maxZ, expected.maxZ),
            context + ": expected " + expected + ", got " + actual);
    }

    private static boolean close(double actual, double expected) { return Math.abs(actual - expected) < 1.0E-6; }

    private static void require(boolean condition, String message) {
        assertions++;
        if (!condition) throw new AssertionError(message);
    }
}
