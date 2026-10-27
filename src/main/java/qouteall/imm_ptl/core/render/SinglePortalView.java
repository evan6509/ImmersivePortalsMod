package qouteall.imm_ptl.core.render;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.resource.CrossFrameResourcePool;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.ProjectionType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.GlobalSettingsUniform;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.client.renderer.state.LightmapRenderState;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.ducks.IECamera;
import qouteall.imm_ptl.core.ducks.IEGameRenderer;
import qouteall.imm_ptl.core.ducks.IEMinecraftClient;
import qouteall.imm_ptl.core.ducks.IEWorldRenderer;
import qouteall.imm_ptl.core.portal.Mirror;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.portal.shape.RectangularPortalShape;
import qouteall.imm_ptl.core.render.renderer.PortalRenderer;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;

import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.Consumer;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.multiplayer.ClientLevel;

/**
 * Translation-only view owners retained per active depth. Destination extraction and drawing
 * finish before outer extraction starts. Every view has independent extracted
 * particle and chunk outputs, including while its parent's draw is pending.
 */
public final class SinglePortalView implements AutoCloseable {
    private static SinglePortalView instance;
    private static SinglePortalView activeFrame;
    private static final Set<UUID> automaticPath = new HashSet<>();
    private static int automaticViewCount;
    private SinglePortalView nextDepth;
    private boolean extractionConsumed;
    private final Minecraft client = Minecraft.getInstance();
    private final SecondaryFrameBuffer target = new SecondaryFrameBuffer();
    private final Map<ClientLevel, PortalViewState> views = new IdentityHashMap<>();
    private final CrossFrameResourcePool resources = new CrossFrameResourcePool(3);
    private final ProjectionMatrixBuffer projection = new ProjectionMatrixBuffer("portal view");
    private final GlobalSettingsUniform globals = new GlobalSettingsUniform();
    private final FogRenderer fog = createFogRenderer();
    private final LightmapRenderState lightState = new LightmapRenderState();
    private final LightmapRenderStateExtractor lightExtractor = new LightmapRenderStateExtractor(client.gameRenderer, client);
    private final StagedVertexBuffer geometry = new StagedVertexBuffer(() -> "Portal opening", 4096);
    private Vector4f[] opening;
    private boolean ready;
    private static final RenderPipeline COMPOSITE = RenderPipelines.register(RenderPipeline.builder()
        .withLocation(Identifier.fromNamespaceAndPath("immersive_portals", "pipeline/portal_composite"))
        .withVertexShader(Identifier.fromNamespaceAndPath("immersive_portals", "core/portal_composite"))
        .withFragmentShader(Identifier.fromNamespaceAndPath("immersive_portals", "core/portal_composite"))
        .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
        .withVertexBinding(0, DefaultVertexFormat.POSITION)
        .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
        .withCull(false)
        .withDepthStencilState(DepthStencilState.DEFAULT)
        .withColorTargetState(ColorTargetState.DEFAULT).build());

    private static FogRenderer createFogRenderer() {
        // FogRenderer's constructor installs its empty uniform globally. A new
        // depth can be allocated inside a live parent scope, before its snapshot.
        var entryFog = RenderSystem.getShaderFog();
        try {
            return new FogRenderer();
        }
        finally {
            RenderSystem.setShaderFog(entryFog);
        }
    }

    public static void beforeExtraction() {
        Minecraft client = Minecraft.getInstance();
        if (instance != null) instance.ready = false;
        if (client.level == null || client.player == null || client.gui.screen() != null
            || IPGlobal.renderMode != IPGlobal.RenderMode.normal || IPGlobal.maxPortalLayer <= 0
            || TransformationManager.isIsometricView || IPGlobal.portalRenderLimit <= 0) return;
        Portal portal = null;
        for (var entity : client.level.entitiesForRendering()) {
            if (entity instanceof Portal p && eligible(p, client)) { portal = p; break; }
        }
        if (portal == null) return;
        if (instance == null) instance = new SinglePortalView();
        automaticPath.clear();
        automaticViewCount = 0;
        Portal root = portal;
        renderDestination(root, draw -> drawWithChildren(root, draw));
    }

    /** Rectangular children consumed in order after drawing their parent. */
    private static void drawWithChildren(Portal portal, Runnable draw) {
        automaticPath.add(portal.getUUID());
        automaticViewCount++;
        try {
            draw.run();
            SinglePortalView parent = activeFrame;
            if (parent.nextDepth != null) parent.nextDepth.ready = false;
            if (automaticPath.size() >= IPGlobal.maxPortalLayer || automaticViewCount >= IPGlobal.portalRenderLimit) return;
            var client = Minecraft.getInstance();
            var candidates = new java.util.ArrayList<Portal>();
            for (var entity : client.level.entitiesForRendering()) {
                if (entity instanceof Portal child && !automaticPath.contains(child.getUUID()) && eligible(child, client)) candidates.add(child);
            }
            candidates.sort(java.util.Comparator.comparingDouble(child -> child.getDistanceToNearestPointInPortal(client.gameRenderer.mainCamera().position())));
            for (Portal child : candidates) {
                if (automaticViewCount >= IPGlobal.portalRenderLimit) break;
                renderDestination(child, childDraw -> drawWithChildren(child, childDraw));
                if (parent.nextDepth != null && parent.nextDepth.ready) {
                    // Child scopes restored the parent target, uniforms and owners.
                    // Sample the child at the same screen pixel through its aperture.
                    parent.nextDepth.drawOpening();
                }
            }
        }
        finally { automaticPath.remove(portal.getUUID()); }
    }

    private static boolean eligible(Portal p, Minecraft client) {
        return p.isPortalValid() && p.isVisible()
            && PortalRenderer.PORTAL_RENDERING_PREDICATE.invoker().test(p) && !(p instanceof Mirror) && !p.hasScaling()
            && p.getPortalShape() instanceof RectangularPortalShape
            && p.getRotation() == null && !p.isFuseView()
            && p.getWidth() > 0 && p.getHeight() > 0
            && p.isRoughlyVisibleTo(client.gameRenderer.mainCamera().position())
            && p.getDistanceToNearestPointInPortal(client.gameRenderer.mainCamera().position()) < 64;
    }

    /** Scoped destination draw; the caller may decorate submission with profiling or failure handling. */
    public static void renderDestination(Portal portal, Consumer<Runnable> submission) {
        SinglePortalView parent = activeFrame;
        if (!eligible(portal, Minecraft.getInstance())) throw new IllegalArgumentException("Unsupported portal view");
        if (instance == null) instance = new SinglePortalView();
        SinglePortalView frame = instance;
        if (parent != null) {
            if (parent.nextDepth == null) parent.nextDepth = new SinglePortalView();
            frame = parent.nextDepth;
        }
        frame.extractionConsumed = false;
        activeFrame = frame;
        try {
            frame.extractAndDraw(portal, submission, parent != null);
        }
        finally {
            activeFrame = parent;
        }
    }

    private void extractAndDraw(Portal portal, Consumer<Runnable> submission, boolean nested) {
        ready = false;
        var sourceCamera = client.gameRenderer.mainCamera();
        var cameraState = new CameraRenderState();
        sourceCamera.extractRenderState(cameraState, 1);
        if (!cameraState.cullFrustum.isVisible(portal.getThinBoundingBox())) return;
        // The parent terrain was drawn with an oblique near plane. Its aperture
        // must use that exact depth projection, rather than the fresh vanilla one.
        var sourceState = nested ? client.gameRenderer.gameRenderState().levelRenderState.cameraRenderState : cameraState;
        Matrix4f mvp = new Matrix4f(sourceState.projectionMatrix).mul(sourceState.viewRotationMatrix);
        var vertices = portal.getFourVerticesLocal(0);
        var perimeter = new Vector4f[4];
        // Portal vertices use a grid order; clipping needs their perimeter.
        int[] order = {0, 1, 3, 2};
        for (int i = 0; i < 4; i++) {
            var relative = portal.position().add(vertices[order[i]]).subtract(sourceCamera.position());
            perimeter[i] = mvp.transform(new Vector4f((float) relative.x, (float) relative.y, (float) relative.z, 1));
        }
        opening = PortalOpeningClipping.clip(perimeter, RenderSystem.getDevice().getDeviceInfo().isZZeroToOne());
        if (opening.length < 3) return;
        target.prepare();
        var oldTarget = client.gameRenderer.mainRenderTarget();
        var oldProjection = RenderSystem.getProjectionMatrixBuffer();
        var oldProjectionType = RenderSystem.getProjectionType();
        var oldGlobals = RenderSystem.getGlobalSettingsUniform();
        var oldFog = RenderSystem.getShaderFog();
        var oldColorOverride = RenderSystem.outputColorTextureOverride;
        var oldDepthOverride = RenderSystem.outputDepthTextureOverride;
        try (var restore = new MyGameRenderer.RestorationScope()) {
            restore.restoreWith(() -> RenderSystem.outputDepthTextureOverride = oldDepthOverride);
            restore.restoreWith(() -> RenderSystem.outputColorTextureOverride = oldColorOverride);
            restore.restoreWith(() -> RenderSystem.setShaderFog(oldFog));
            restore.restoreWith(() -> RenderSystem.setGlobalSettingsUniform(oldGlobals));
            restore.restoreWith(() -> RenderSystem.setProjectionMatrix(oldProjection, oldProjectionType));
            restore.restoreWith(() -> ((IEMinecraftClient) client).ip_setFrameBuffer(oldTarget));
            var world = ClientWorldLoader.getWorld(portal.getDestDim());
            var pos = portal.transformPoint(sourceCamera.position());
            var view = views.computeIfAbsent(world, PortalViewState::new);
            var destinationRenderer = view.renderer;
            var retainedSections = destinationRenderer.visibleSections();
            MyGameRenderer.renderWorldNew(new WorldRenderInfo.Builder().setWorld(world).setCameraPos(pos)
                .setRenderDistance(client.options.getEffectiveRenderDistance()).setDoRenderHand(false)
                .setEnableViewBobbing(false).setOverwriteCameraTransformation(false).build(), view, ignored -> {
                var camera = client.gameRenderer.mainCamera();
                ((IECamera) camera).ip_copyPortalView(sourceCamera, pos, world);
                var renderer = client.levelRenderer;
                var duck = (IEWorldRenderer) renderer;
                renderer.visibleSections().addAll(retainedSections);
                try (var finish = new MyGameRenderer.RestorationScope()) {
                    finish.restoreWith(fog::endFrame);
                    finish.restoreWith(resources::endFrame);
                    finish.restoreWith(renderer::endFrame);
                    finish.restoreWith(view.buffers::endFrame);
                    finish.restoreWith(() -> {
                        retainedSections.clear();
                        retainedSections.addAll(renderer.visibleSections());
                    });
                    finish.restoreWith(() -> ((IEMinecraftClient) client).ip_setFrameBuffer(oldTarget));
                    ((IEMinecraftClient) client).ip_setFrameBuffer(target.fb);
                    var state = duck.ip_getLevelRenderState();
                    if (state == ((IEWorldRenderer) ClientWorldLoader.getWorldRenderer(portal.level().dimension())).ip_getLevelRenderState()) {
                        throw new IllegalStateException("Portal destination shared outer render state");
                    }
                    camera.extractRenderState(state.cameraRenderState, 1);
                    state.cameraRenderState.fogType = camera.getFluidInCamera();
                    state.cameraRenderState.fogData = fog.setupFog(camera, client.options.getEffectiveRenderDistance(),
                        client.getDeltaTracker(), 0, world);
                    client.levelExtractor.extract(client.getDeltaTracker(), camera,
                        client.getDeltaTracker().getGameTimeDeltaPartialTick(false));
                    var keepNormal = portal.getNormal().scale(-1);
                    var exitOffset = portal.getDestPos().subtract(pos);
                    var normalInView = state.cameraRenderState.viewRotationMatrix.transformDirection(keepNormal.toVector3f());
                    var exitPlane = new Vector4f(normalInView, (float) -keepNormal.dot(exitOffset));
                    state.cameraRenderState.projectionMatrix = CameraProjection.withPortalNearPlane(
                        state.cameraRenderState.projectionMatrix, exitPlane, RenderSystem.getDevice().getDeviceInfo().isZZeroToOne());
                    lightExtractor.tick();
                    lightExtractor.extract(lightState, 1);
                    ((IEGameRenderer) client.gameRenderer).ip_getLightmapTextureManager().render(lightState);
                    globals.update(target.fb.width, target.fb.height, 0, world.getGameTime(), client.getDeltaTracker(), 0, pos, false);
                    RenderSystem.setProjectionMatrix(projection.getBuffer(new Matrix4f(state.cameraRenderState.projectionMatrix)), ProjectionType.PERSPECTIVE);
                    fog.updateBuffer(state.cameraRenderState.fogData);
                    submission.accept(() -> {
                        if (extractionConsumed) throw new IllegalStateException("Portal extraction already drawn");
                        renderer.render(resources, client.getDeltaTracker(), false, state.cameraRenderState,
                            state.cameraRenderState.viewRotationMatrix, fog.getBuffer(FogRenderer.FogMode.WORLD),
                            state.cameraRenderState.fogData.color, true);
                        extractionConsumed = true;
                    });
                    ready = extractionConsumed;
                }
            });
        }
    }

    /** Called while the outer world's depth attachment still contains terrain depth. */
    public static void composite() {
        if (instance != null && instance.ready) instance.drawOpening();
    }

    private void drawOpening() {
        var draw = geometry.appendDraw(DefaultVertexFormat.POSITION, PrimitiveTopology.TRIANGLES, null);
        var writer = geometry.getVertexBuilder(draw);
        // A clipped convex rectangle can have more than four vertices.
        for (int i = 1; i + 1 < opening.length; i++) {
            for (int index : new int[]{0, i, i + 1}) {
                Vector4f v = opening[index];
                writer.addVertex(v.x, v.y, v.z);
            }
        }
        try {
            geometry.upload();
            var info = geometry.getExecuteInfo(draw);
            if (info == null) return;
            var main = client.gameRenderer.mainRenderTarget();
            try (var pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "Portal composition", main.getColorTextureView(), Optional.empty(),
                main.getDepthTextureView(), OptionalDouble.empty())) {
                pass.setPipeline(COMPOSITE);
                pass.bindTexture("Sampler0", target.fb.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
                pass.setVertexBuffer(0, info.vertexBuffer().slice());
                pass.setIndexBuffer(info.indexBuffer(), info.indexType());
                pass.drawIndexed(info.indexCount(), 1, info.firstIndex(), info.baseVertex(), 0);
            }
        } finally { geometry.endFrame(); }
    }

    public static void cleanUp() {
        SinglePortalView previous = instance;
        instance = null;
        if (previous != null) previous.close();
    }

    public static void disposeWorld(ClientLevel world) {
        if (instance == null) return;
        instance.disposeViewWorld(world);
    }

    private void disposeViewWorld(ClientLevel world) {
        ready = false;
        var view = views.remove(world);
        if (view != null) view.close();
        if (nextDepth != null) nextDepth.disposeViewWorld(world);
    }

    @Override public void close() {
        if (nextDepth != null) {
            nextDepth.close();
            nextDepth = null;
        }
        for (PortalViewState view : views.values()) view.close();
        views.clear();
        resources.close();
        projection.close();
        globals.close();
        fog.close();
        geometry.close();
        if (target.fb != null) target.fb.destroyBuffers();
    }
}
