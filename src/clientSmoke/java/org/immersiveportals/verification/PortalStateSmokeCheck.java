package org.immersiveportals.verification;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.portal.PortalExtension;
import qouteall.imm_ptl.core.portal.PortalState;
import qouteall.imm_ptl.core.portal.animation.AnimationContext;
import qouteall.imm_ptl.core.portal.animation.AnimationResult;
import qouteall.imm_ptl.core.portal.animation.DeltaUnilateralPortalState;
import qouteall.imm_ptl.core.portal.animation.PortalAnimationDriver;
import qouteall.imm_ptl.core.portal.global_portals.WorldWrappingPortal;
import qouteall.imm_ptl.core.portal.shape.BoxPortalShape;
import qouteall.q_misc_util.Helper;
import qouteall.q_misc_util.my_util.DQuaternion;

import java.util.UUID;

/** Actual entity and ValueInput checks on the integrated server, without spawning test entities. */
public final class PortalStateSmokeCheck {
    private static int assertions;

    public static void run(ServerLevel level) {
        assertions = 0;
        checkPlayerRestriction(level);
        checkWrappingPrimitives(level);
        checkBounds(level);
        System.out.println("Portal state smoke checks passed: " + assertions + " assertions");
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
