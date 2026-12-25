package qouteall.imm_ptl.core.render;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.portal.PortalUtils;
import qouteall.imm_ptl.core.render.context_management.RenderStates;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;

/** Continues the third-person camera on the other side of a portal between it and the player. */
public class CrossPortalViewRendering {
    private static final Minecraft client = Minecraft.getInstance();
    /** The camera stays this far from blocks, as in {@link Camera#getMaxZoom}. */
    private static final double BLOCK_MARGIN = 0.15;

    public record View(Portal portal, WorldRenderInfo info) {}

    /** The view behind the portal, or null if the camera is on the player's side. */
    static @Nullable View getView() {
        Entity cameraEntity = client.getCameraEntity();
        if (!IPGlobal.enableCrossPortalView || cameraEntity == null || client.options.getCameraType().isFirstPerson()) {
            return null;
        }
        Vec3 cameraPos = client.gameRenderer.mainCamera().position();
        Vec3 headPos = cameraEntity.getEyePosition(RenderStates.getPartialTick());
        double zoom = cameraPos.distanceTo(headPos);
        if (zoom < 1.0e-4) return null;
        // The vanilla camera stops at blocks behind the portal, so look at its full distance.
        Vec3 end = headPos.add(cameraPos.subtract(headPos).scale(Math.max(zoom, getMaxZoom(cameraEntity)) / zoom));
        var hit = PortalUtils.raytracePortals(client.level, headPos, end, true, p -> p.canTeleportEntity(cameraEntity)).orElse(null);
        if (hit == null) return null;
        Portal portal = hit.getFirst();
        Vec3 crossing = hit.getSecond().hitPos();
        if (crossing.distanceTo(headPos) > zoom + BLOCK_MARGIN) return null;

        return new View(portal, new WorldRenderInfo.Builder()
            .setWorld(ClientWorldLoader.getWorld(portal.getDestDim()))
            .setCameraPos(stopAtBlock(portal, cameraEntity, portal.transformPoint(crossing), portal.transformPoint(end)))
            .setCameraTransformation(portal.getAdditionalCameraTransformation())
            .setOverwriteCameraTransformation(false)
            .setRenderDistance(client.options.getEffectiveRenderDistance())
            .setDoRenderHand(false)
            .build());
    }

    private static Vec3 stopAtBlock(Portal portal, Entity cameraEntity, Vec3 start, Vec3 end) {
        var hit = portal.getDestinationWorld().clip(
            new ClipContext(start, end, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, cameraEntity)
        );
        if (hit.getType() == HitResult.Type.MISS) return end;
        double distance = hit.getLocation().distanceTo(start), length = end.distanceTo(start);
        return start.lerp(end, Math.max(distance - BLOCK_MARGIN, 0) / length);
    }

    /** As in {@link Camera#alignWithEntity}. */
    private static double getMaxZoom(Entity entity) {
        double distance = entity instanceof LivingEntity living ? getMaxZoom(living) : 4;
        return entity.getVehicle() instanceof LivingEntity mount ? Math.max(distance, getMaxZoom(mount)) : distance;
    }

    private static double getMaxZoom(LivingEntity entity) {
        return entity.getScale() * entity.getAttributeValue(Attributes.CAMERA_DISTANCE);
    }
}
