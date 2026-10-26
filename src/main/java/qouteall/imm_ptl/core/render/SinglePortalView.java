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
import net.minecraft.client.multiplayer.ClientLevel;

/**
 * Translation-only view owners retained per active depth. Destination extraction and drawing
 * finish before outer extraction starts, so reusable particle extraction records
 * cannot overwrite a pending outer frame. A child may start only after its parent
 * draw consumes extraction; independent pending particle outputs remain unfinished.
 */
public final class SinglePortalView implements AutoCloseable {
    private static SinglePortalView instance;
    private static SinglePortalView activeFrame;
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
        .withPrimitiveTopology(PrimitiveTopology.QUADS)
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
        renderDestination(portal, Runnable::run);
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
        if (parent != null && !parent.extractionConsumed) {
            throw new IllegalStateException("Nested portal extraction requires drawing the parent first");
        }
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
            frame.extractAndDraw(portal, submission);
        }
        finally {
            activeFrame = parent;
        }
    }

    private void extractAndDraw(Portal portal, Consumer<Runnable> submission) {
        ready = false;
        var sourceCamera = client.gameRenderer.mainCamera();
        var cameraState = new CameraRenderState();
        sourceCamera.extractRenderState(cameraState, 1);
        if (!cameraState.cullFrustum.isVisible(portal.getThinBoundingBox())) return;
        Matrix4f mvp = new Matrix4f(cameraState.projectionMatrix).mul(cameraState.viewRotationMatrix);
        var vertices = portal.getFourVerticesLocal(0);
        opening = new Vector4f[4];
        for (int i = 0; i < 4; i++) {
            var relative = portal.position().add(vertices[i]).subtract(sourceCamera.position());
            Vector4f clip = mvp.transform(new Vector4f((float) relative.x, (float) relative.y, (float) relative.z, 1));
            // Crossing the camera plane needs homogeneous clipping, deferred with rotated views.
            if (clip.w <= 0) return;
            opening[i] = clip.div(clip.w);
        }
        target.prepare();
        var oldTarget = client.gameRenderer.mainRenderTarget();
        var oldProjection = RenderSystem.getProjectionMatrixBuffer();
        var oldProjectionType = RenderSystem.getProjectionType();
        var oldGlobals = RenderSystem.getGlobalSettingsUniform();
        var oldFog = RenderSystem.getShaderFog();
        var oldColorOverride = RenderSystem.outputColorTextureOverride;
        var oldDepthOverride = RenderSystem.outputDepthTextureOverride;
        var world = ClientWorldLoader.getWorld(portal.getDestDim());
        var pos = portal.transformPoint(sourceCamera.position());
        var view = views.computeIfAbsent(world, PortalViewState::new);
        var destinationRenderer = view.renderer;
        var retainedSections = destinationRenderer.visibleSections();
        try {
            MyGameRenderer.renderWorldNew(new WorldRenderInfo.Builder().setWorld(world).setCameraPos(pos)
                .setRenderDistance(client.options.getEffectiveRenderDistance()).setDoRenderHand(false)
                .setEnableViewBobbing(false).setOverwriteCameraTransformation(false).build(), view, ignored -> {
                var camera = client.gameRenderer.mainCamera();
                ((IECamera) camera).ip_copyPortalView(sourceCamera, pos, world);
                var renderer = client.levelRenderer;
                var duck = (IEWorldRenderer) renderer;
                renderer.visibleSections().addAll(retainedSections);
                try {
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
                        renderer.render(resources, client.getDeltaTracker(), false, state.cameraRenderState,
                            state.cameraRenderState.viewRotationMatrix, fog.getBuffer(FogRenderer.FogMode.WORLD),
                            state.cameraRenderState.fogData.color, true);
                        extractionConsumed = true;
                    });
                    ready = true;
                } finally {
                    ((IEMinecraftClient) client).ip_setFrameBuffer(oldTarget);
                    retainedSections.clear();
                    retainedSections.addAll(renderer.visibleSections());
                    view.buffers.endFrame();
                    renderer.endFrame();
                    resources.endFrame();
                    fog.endFrame();
                }
            });
        } finally {
            ((IEMinecraftClient) client).ip_setFrameBuffer(oldTarget);
            RenderSystem.setProjectionMatrix(oldProjection, oldProjectionType);
            RenderSystem.setGlobalSettingsUniform(oldGlobals);
            RenderSystem.setShaderFog(oldFog);
            RenderSystem.outputColorTextureOverride = oldColorOverride;
            RenderSystem.outputDepthTextureOverride = oldDepthOverride;
        }
    }

    /** Called while the outer world's depth attachment still contains terrain depth. */
    public static void composite() {
        if (instance != null && instance.ready) instance.drawOpening();
    }

    private void drawOpening() {
        var draw = geometry.appendDraw(DefaultVertexFormat.POSITION, PrimitiveTopology.QUADS, null);
        var writer = geometry.getVertexBuilder(draw);
        // Portal vertices use a grid order; emit the perimeter for a quad.
        for (int index : new int[]{0, 1, 3, 2}) {
            Vector4f v = opening[index];
            writer.addVertex(v.x, v.y, v.z);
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
