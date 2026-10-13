package qouteall.imm_ptl.core.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import com.mojang.blaze3d.vertex.QuadInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import qouteall.imm_ptl.core.CHelper;
import qouteall.imm_ptl.core.compat.iris_compatibility.IrisInterface;
import qouteall.imm_ptl.core.compat.sodium_compatibility.SodiumInterface;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.portal.nether_portal.BlockPortalShape;
import qouteall.imm_ptl.core.portal.nether_portal.BreakablePortalEntity;
import qouteall.imm_ptl.core.render.context_management.PortalRendering;
import qouteall.imm_ptl.core.render.context_management.RenderStates;

import java.util.ArrayList;
import java.util.List;

@Environment(EnvType.CLIENT)
public class OverlayRendering {
    private static final RandomSource random = RandomSource.create();
    
    
    public static boolean shouldRenderOverlay(Portal portal) {
        if (portal instanceof BreakablePortalEntity breakablePortalEntity) {
            if (breakablePortalEntity.getActualOverlay() != null) {
                return breakablePortalEntity.isInFrontOfPortal(CHelper.getCurrentCameraPos());
            }
        }
        return false;
    }
    
    private static boolean shaderOverlayWarned = false;
    
    public static void onRenderPortalEntity(
        Portal portal,
        PoseStack matrixStack,
        SubmitNodeCollector vertexConsumerProvider
    ) {
        if (portal instanceof BreakablePortalEntity) {
            renderBreakablePortalOverlay(
                ((BreakablePortalEntity) portal),
                RenderStates.getPartialTick(),
                matrixStack,
                vertexConsumerProvider
            );
        }
    }
    
    public static List<BakedQuad> getQuads(BlockStateModel model, Vec3 portalNormal) {
        Direction facing = Direction.getApproximateNearest(portalNormal);
        
        List<BlockStateModelPart> parts = new ArrayList<>();
        model.collectParts(random, parts);
        
        List<BakedQuad> result = new ArrayList<>();
        for (BlockStateModelPart part : parts) {
            result.addAll(part.getQuads(facing));
            result.addAll(part.getQuads(null));
        }
        
        if (result.isEmpty()) {
            for (BlockStateModelPart part : parts) {
                for (Direction direction : Direction.values()) {
                    result.addAll(part.getQuads(direction));
                }
            }
        }
        
        return result;
    }
    
    /**
     * {@link net.minecraft.client.renderer.entity.FallingBlockRenderer}
     */
    private static void renderBreakablePortalOverlay(
        BreakablePortalEntity portal,
        float partialTick,
        PoseStack matrixStack,
        SubmitNodeCollector vertexConsumerProvider
    ) {
        var overlay = portal.getActualOverlay();
        if (overlay == null || portal.blockPortalShape == null) {
            return;
        }
        var model = Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(overlay.blockState());
        List<BakedQuad> quads = List.copyOf(getQuads(model, portal.getNormal()));
        int alpha = (int) Math.round(Math.max(0, Math.min(1, overlay.opacity())) * 255);
        Vec3 offset = portal.getNormal().scale(overlay.offset() + 0.001);
        for (BlockPos block : portal.blockPortalShape.area) {
            Vec3 relative = Vec3.atLowerCornerOf(block).subtract(portal.getOriginPos()).add(offset);
            matrixStack.pushPose();
            try {
                matrixStack.translate(relative.x, relative.y, relative.z);
                if (overlay.rotation() != null) {
                    matrixStack.translate(0.5, 0.5, 0.5);
                    matrixStack.mulPose(overlay.rotation().toMcQuaternion());
                    matrixStack.translate(-0.5, -0.5, -0.5);
                }
                vertexConsumerProvider.submitCustomGeometry(matrixStack, Sheets.translucentBlockItemSheet(), (pose, vertices) -> {
                    QuadInstance instance = new QuadInstance();
                    instance.setColor(alpha << 24 | 0xFFFFFF);
                    instance.setLightCoords(0xF000F0);
                    instance.setOverlayCoords(OverlayTexture.NO_OVERLAY);
                    for (BakedQuad quad : quads) {
                        vertices.putBakedQuad(pose, quad, instance);
                    }
                });
            }
            finally {
                matrixStack.popPose();
            }
        }
    }
}
