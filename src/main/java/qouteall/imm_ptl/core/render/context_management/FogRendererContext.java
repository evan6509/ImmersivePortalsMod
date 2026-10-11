package qouteall.imm_ptl.core.render.context_management;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector4f;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.ducks.IECamera;
import qouteall.imm_ptl.core.mixin.client.accessor.IEGameRenderer_Accessor;

/**
 * {@link FogRenderer}
 * {@link qouteall.imm_ptl.core.mixin.client.multiworld_awareness.MixinFogRenderer}
 */
@SuppressWarnings("SpellCheckingInspection")
public class FogRendererContext {
    private Vec3 color = Vec3.ZERO;
    private static Vec3 currentFogColor = Vec3.ZERO;

    // 26.2 stores fog in extracted FogData rather than static RGB/biome
    // transition fields. Only the portal background color needs a swapped snapshot.
    public static final StaticFieldsSwappingManager<FogRendererContext> swappingManager =
        new StaticFieldsSwappingManager<>(
            context -> currentFogColor = context.color,
            context -> context.color = currentFogColor,
            false, FogRendererContext::new
        );

    public static Vec3 getCurrentFogColor() {
        return currentFogColor;
    }

    public static void restoreFogColor(Vec3 color) {
        currentFogColor = color;
    }

    public static void captureFogColor(FogData data) {
        currentFogColor = new Vec3(data.color.x, data.color.y, data.color.z);
    }
    
    public static void update() {
        swappingManager.setOuterDimension(RenderStates.originalPlayerDimension);
        swappingManager.resetChecks();
        if (ClientWorldLoader.getIsInitialized()) {
            ClientWorldLoader.getClientWorlds().forEach(world -> {
                ResourceKey<Level> dimension = world.dimension();
                swappingManager.contextMap.computeIfAbsent(
                    dimension,
                    k -> new StaticFieldsSwappingManager.ContextRecord<>(
                        dimension,
                        new FogRendererContext(),
                        dimension != RenderStates.originalPlayerDimension
                    )
                );
            });
        }
    }
    
    public static Vec3 getFogColorOf(
        ClientLevel destWorld, Vec3 pos
    ) {
        Minecraft client = Minecraft.getInstance();
        
        ClientLevel oldWorld = client.level;
        
        ResourceKey<Level> newWorldKey = destWorld.dimension();
        
        swappingManager.contextMap.computeIfAbsent(
            newWorldKey,
            k -> new StaticFieldsSwappingManager.ContextRecord<>(
                k, new FogRendererContext(), true
            )
        );
        
        swappingManager.pushSwapping(newWorldKey);
        try {
            client.level = destWorld;
            Camera newCamera = new Camera();
            ((IECamera) newCamera).ip_resetState(pos, destWorld);
            ((IECamera) newCamera).portal_setFocusedEntity(client.getCameraEntity());
            newCamera.attributeProbe().tick(destWorld, pos);

            // setupFog computes CPU data; reuse the existing renderer so querying
            // a color does not allocate and leak GPU uniform buffers.
            FogRenderer renderer = ((IEGameRenderer_Accessor) client.gameRenderer).ip_getFogRenderer();
            FogData fogData = renderer.setupFog(
                newCamera,
                client.options.getEffectiveRenderDistance(),
                client.getDeltaTracker(),
                client.gameRenderer.bossOverlayWorldDarkening(RenderStates.getPartialTick()),
                destWorld
            );
            
            Vector4f fogColor = fogData.color;
            Vec3 result = new Vec3(fogColor.x, fogColor.y, fogColor.z);
            
            return result;
        }
        finally {
            client.level = oldWorld;
            swappingManager.popSwapping();
        }
    }
    
    public static void onPlayerTeleport(ResourceKey<Level> from, ResourceKey<Level> to) {
        swappingManager.updateOuterDimensionAndChangeContext(to);
    }
    
}
