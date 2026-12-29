package qouteall.imm_ptl.core.render;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.CrossFrameResourcePool;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.ProjectionType;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.GlobalSettingsUniform;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.client.renderer.state.LightmapRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector4f;
import org.jetbrains.annotations.Nullable;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.ducks.IECamera;
import qouteall.imm_ptl.core.ducks.IEClientWorld;
import qouteall.imm_ptl.core.ducks.IEGameRenderer;
import qouteall.imm_ptl.core.ducks.IEMinecraftClient;
import qouteall.imm_ptl.core.ducks.IEWorldRenderer;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.render.renderer.PortalRenderer;
import qouteall.imm_ptl.core.render.context_management.PortalRendering;
import qouteall.imm_ptl.core.render.context_management.RenderStates;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;

import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.Consumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;

/**
 * Draws the world behind each visible portal into its own target, and composes that target
 * through the portal's opening. The views of the main camera are drawn before the outer
 * extraction starts, and composed after the outer solid terrain. Portals inside a view are
 * drawn and composed right after that view, one depth at a time.
 */
public final class SinglePortalView implements AutoCloseable {
    /** Each portal seen by the main camera keeps a window-sized target until composition. */
    private static final int MAX_ROOT_VIEWS = 8;
    /** Every retained view holds its own terrain buffers. */
    private static final int MAX_RETAINED_VIEWS = 16;

    /** The frame of the first portal; it also owns the frames of deeper portals. */
    private static SinglePortalView instance;
    /** Frames of the other portals visible to the main camera. */
    private static final List<SinglePortalView> otherRoots = new ArrayList<>();
    private static final List<RetainedView> retainedViews = new ArrayList<>();
    private static SinglePortalView activeFrame;
    private static int automaticViewCount;
    private static int rootIndex;
    private static int unusedRoots;
    /** View bobbing, hurt and nausea movement of the main camera. */
    private static Matrix4f viewEffects = new Matrix4f();
    /** The third-person camera is behind a portal; the first frame replaces the whole image. */
    private static boolean fullScreen;
    private static final Vector4f[] WHOLE_SCREEN = {
        // Reversed depth: 1 is the near plane.
        new Vector4f(-1, -1, 1, 1), new Vector4f(1, -1, 1, 1), new Vector4f(1, 1, 1, 1),
        new Vector4f(-1, -1, 1, 1), new Vector4f(1, 1, 1, 1), new Vector4f(-1, 1, 1, 1)
    };

    private SinglePortalView nextDepth;
    private long lastUse = System.nanoTime();
    private boolean extractionConsumed;
    private final Minecraft client = Minecraft.getInstance();
    private final SecondaryFrameBuffer target = new SecondaryFrameBuffer();
    private PortalViewState view;
    private final CrossFrameResourcePool resources = new CrossFrameResourcePool(3);
    private final ProjectionMatrixBuffer projection = new ProjectionMatrixBuffer("portal view");
    private final GlobalSettingsUniform globals = new GlobalSettingsUniform();
    private final FogRenderer fog = createFogRenderer();
    private final LightmapRenderState lightState = new LightmapRenderState();
    private final StagedVertexBuffer geometry = new StagedVertexBuffer(() -> "Portal opening", 4096);
    /** Triangle list in device coordinates. */
    private Vector4f[] opening;
    private boolean ready;
    private Camera baseCamera;
    @Nullable private Matrix4f fuseDepth;
    private static final RenderPipeline COMPOSITE = compositePipeline(false);
    private static final RenderPipeline FUSE_COMPOSITE = compositePipeline(true);

    private static RenderPipeline compositePipeline(boolean fuse) {
        var shader = Identifier.fromNamespaceAndPath("immersive_portals", "core/portal_composite");
        var builder = RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath("immersive_portals",
                fuse ? "pipeline/portal_fuse" : "pipeline/portal_composite"))
            .withVertexShader(shader).withFragmentShader(shader)
            .withVertexBinding(0, DefaultVertexFormat.POSITION)
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .withCull(false)
            .withDepthStencilState(DepthStencilState.DEFAULT)
            .withColorTargetState(ColorTargetState.DEFAULT);
        if (fuse) {
            builder.withShaderDefine("FUSE_VIEW")
                .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1);
        } else {
            builder.withBindGroupLayout(BindGroupLayouts.SAMPLER0);
        }
        return RenderPipelines.register(builder.build());
    }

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

    /**
     * Terrain meshes and visibility belong to one camera path. A view therefore stays with its
     * portal while that portal is visible, and moves to another portal once it is idle.
     */
    static final class RetainedView {
        final PortalViewState state;
        /** The UUID of the portal, or the output of a GUI view. */
        Object owner;
        int depth;
        Vec3 cameraPos;
        int lastFrame = -1;
        long lastNanos;
        boolean active;

        RetainedView(PortalViewState state) {
            this.state = state;
        }

        boolean isIdle() {
            return !active && lastFrame < RenderStates.frameIndex - 1;
        }

        static boolean canClaim(List<RetainedView> pool, @Nullable RetainedView match, int frame, int reserved) {
            if (reserved == 0 || (match != null && match.lastFrame == frame)) return true;
            // Exact cache hits consume this frame's slots too. Count only views
            // already used, since a root can immediately reclaim last frame's terrain.
            int available = MAX_RETAINED_VIEWS;
            for (RetainedView view : pool) {
                if (view.active || view.lastFrame == frame) available--;
            }
            return available > reserved;
        }
    }

    private static RetainedView acquireView(ClientLevel world, Object owner, int depth, Vec3 cameraPos) {
        RetainedView chosen = null;
        for (RetainedView candidate : retainedViews) {
            if (candidate.state.world == world && !candidate.active
                && candidate.depth == depth && owner.equals(candidate.owner)) {
                chosen = candidate;
                break;
            }
        }
        if (chosen == null) {
            for (RetainedView candidate : retainedViews) {
                // Either the place that the player just left, or a portal that was seen through another one.
                if (candidate.state.world == world && !candidate.active && candidate.lastFrame != RenderStates.frameIndex
                    && (candidate.owner == null || owner.equals(candidate.owner))
                    && candidate.cameraPos.distanceToSqr(cameraPos) < 16) {
                    chosen = candidate;
                    break;
                }
            }
        }
        if (chosen == null) {
            for (RetainedView candidate : retainedViews) {
                if (candidate.state.world == world && candidate.isIdle() && (chosen == null
                    || candidate.cameraPos.distanceToSqr(cameraPos) < chosen.cameraPos.distanceToSqr(cameraPos))) {
                    chosen = candidate;
                }
            }
        }
        if (depth > 1 && !RetainedView.canClaim(retainedViews, chosen, RenderStates.frameIndex, unusedRoots)) {
            return null;
        }
        if (chosen == null) {
            if (retainedViews.size() >= MAX_RETAINED_VIEWS) {
                RetainedView oldest = retainedViews.stream().filter(RetainedView::isIdle)
                    .min(java.util.Comparator.comparingInt(v -> v.lastFrame)).orElse(null);
                if (oldest == null && depth == 1) {
                    // A newly exposed root can displace last frame's nested view immediately,
                    // even when the previous frame used every retained terrain slot.
                    oldest = retainedViews.stream().filter(v -> !v.active && v.lastFrame != RenderStates.frameIndex)
                        .max(java.util.Comparator.comparingInt(v -> v.depth)).orElse(null);
                }
                if (oldest == null) return null;
                retainedViews.remove(oldest);
                oldest.state.close();
            }
            chosen = new RetainedView(new PortalViewState(world));
            retainedViews.add(chosen);
        }
        chosen.owner = owner;
        chosen.depth = depth;
        chosen.cameraPos = cameraPos;
        chosen.lastFrame = RenderStates.frameIndex;
        chosen.lastNanos = System.nanoTime();
        return chosen;
    }

    /**
     * The player walks through a portal. The new surroundings were already compiled for the
     * portal's view, and the old ones will be needed to look back.
     */
    public static void onPlayerCrossing(Portal portal, ClientLevel from, Vec3 fromEye, ClientLevel to, Vec3 toEye) {
        // The terrain around the player still fits.
        if (from == to && fromEye.distanceToSqr(toEye) < 16 * 16) return;
        RetainedView arrival = null;
        for (RetainedView candidate : retainedViews) {
            if (candidate.state.world == to && !candidate.active && candidate.depth == 1
                && portal.getUUID().equals(candidate.owner) && !candidate.isIdle()) {
                arrival = candidate;
                break;
            }
        }
        if (arrival == null) return;
        swapWithMainRenderer(arrival, fromEye);
        if (from != to && retainedViews.size() < MAX_RETAINED_VIEWS) {
            RetainedView departure = new RetainedView(new PortalViewState(from));
            retainedViews.add(departure);
            swapWithMainRenderer(departure, fromEye);
        }
    }

    private static void swapWithMainRenderer(RetainedView view, Vec3 mainCameraPos) {
        ClientLevel world = view.state.world;
        view.state.swapTerrain(ClientWorldLoader.getWorldRenderer(world.dimension()),
            ((IEClientWorld) world).ip_getLevelExtractor());
        view.owner = null;
        view.cameraPos = mainCameraPos;
        view.lastFrame = -1;
        view.lastNanos = System.nanoTime();
    }

    private static void closeIdleViews() {
        // Only between extractions. A pending parent and its siblings still own
        // their targets until the outer world's composition pass has finished.
        if (activeFrame != null || (instance == null && otherRoots.isEmpty() && retainedViews.isEmpty())) return;
        long now = System.nanoTime();
        try (var closing = new MyGameRenderer.RestorationScope()) {
            for (RetainedView candidate : List.copyOf(retainedViews)) {
                if (!candidate.active && PortalViewLifecycle.expired(candidate.lastNanos, now)) {
                    retainedViews.remove(candidate);
                    closing.restoreWith(candidate.state::close);
                }
            }
            instance = retireFrame(instance, now, closing);
            otherRoots.removeIf(root -> retireFrame(root, now, closing) == null);
        }
    }

    private static @Nullable SinglePortalView retireFrame(
        @Nullable SinglePortalView frame, long now, MyGameRenderer.RestorationScope closing
    ) {
        if (frame == null) return null;
        frame.ready = false;
        frame.opening = null;
        frame.nextDepth = retireFrame(frame.nextDepth, now, closing);
        // Other roots can still be using the first root's shared chain of child targets.
        if (frame.nextDepth != null || !PortalViewLifecycle.expired(frame.lastUse, now)) return frame;
        closing.restoreWith(frame::close);
        return null;
    }

    public static void beforeExtraction() {
        Minecraft client = Minecraft.getInstance();
        closeIdleViews();
        automaticViewCount = 0;
        fullScreen = false;
        if (client.level == null || client.player == null
            || IPGlobal.renderMode == IPGlobal.RenderMode.none || IPGlobal.maxPortalLayer <= 0
            || TransformationManager.isIsometricView || IPGlobal.portalRenderLimit <= 0) return;
        RenderStates.resetPortalCount();
        CameraRenderState camera = extractMainCamera();
        var crossPortalView = CrossPortalViewRendering.getView();
        if (crossPortalView != null) {
            fullScreen = renderView(crossPortalView.info(), crossPortalView.portal().getUUID(), null);
            if (fullScreen) return;
        }
        Matrix4f projection = drawnProjection(camera);
        List<Portal> portals = PortalRenderer.getPortalsToRender(camera.viewRotationMatrix, projection);
        int limit = Math.min(MAX_ROOT_VIEWS, IPGlobal.portalRenderLimit);
        if (portals.size() > limit) {
            Matrix4f mvp = new Matrix4f(projection).mul(camera.viewRotationMatrix);
            Vec3 eye = client.gameRenderer.mainCamera().position();
            portals = PortalRenderer.selectRoots(portals, limit, eye, mvp, p -> projectOpening(p, eye, mvp, false).length != 0);
        }
        for (int i = 0; i < portals.size() && automaticViewCount < IPGlobal.portalRenderLimit; i++) {
            Portal root = portals.get(i);
            rootIndex = i;
            unusedRoots = portals.size() - i - 1;
            try {
                renderDestination(root, SinglePortalView::drawWithChildren);
            }
            finally {
                rootIndex = 0;
                unusedRoots = 0;
            }
        }
    }

    /** Draws a view, then the portals inside it from near to far. */
    private static void drawWithChildren(Runnable draw) {
        automaticViewCount++;
        draw.run();
        SinglePortalView parent = activeFrame;
        SinglePortalView child = parent.childFrame(false);
        if (child != null) child.ready = false;
        if (!canDrawChild()) return;
        var camera = Minecraft.getInstance().gameRenderer.gameRenderState().levelRenderState.cameraRenderState;
        for (Portal inner : PortalRenderer.getPortalsToRender(camera.viewRotationMatrix, camera.projectionMatrix)) {
            if (!canDrawChild()) break;
            renderDestination(inner, SinglePortalView::drawWithChildren);
            child = parent.childFrame(false);
            if (child != null && child.ready) {
                // Child scopes restored the parent target, uniforms and owners.
                // Sample the child at the same screen pixel through its aperture.
                child.drawOpening();
            }
        }
    }

    private static boolean canDrawChild() {
        // PortalRenderer already excludes invalid geometry (including reverse pairs).
        return PortalViewLifecycle.canDescend(PortalRendering.getPortalLayer(), PortalRendering.getMaxPortalLayer(),
            automaticViewCount, IPGlobal.portalRenderLimit, unusedRoots);
    }

    /**
     * Draws a view that fills its whole image, with the portals visible in it. Without an
     * output it is kept in the first frame until {@link #compositeFullScreen}.
     */
    static boolean renderView(WorldRenderInfo info, Object owner, @Nullable RenderTarget output) {
        RetainedView retained = acquireView(info.world, owner, 1, info.cameraPos);
        if (retained == null) return false;
        SinglePortalView frame = rootFrame(0);
        SinglePortalView outer = activeFrame;
        frame.beginFrame(null);
        activeFrame = frame;
        try {
            frame.opening = WHOLE_SCREEN;
            if (output == null) frame.target.prepare();
            frame.drawWorld(info, retained, output != null ? output : frame.target.fb, null, null, SinglePortalView::drawWithChildren);
            return frame.ready;
        }
        finally {
            frame.baseCamera = null;
            frame.view = null;
            activeFrame = outer;
        }
    }

    /** Called after the hidden world of the player's side was drawn. */
    public static void compositeFullScreen() {
        if (fullScreen && instance != null && instance.ready) instance.drawOpening();
    }

    private void beginFrame(@Nullable SinglePortalView parent) {
        ready = false;
        extractionConsumed = false;
        fuseDepth = null;
        // WorldRenderInfo reapplies the entire path. Copying the parent's billboard
        // yaw and pitch here would apply its portal rotation twice to the child.
        baseCamera = parent == null ? client.gameRenderer.mainCamera() : parent.baseCamera;
    }

    /** Scoped destination draw; the caller may decorate submission with profiling or failure handling. */
    public static void renderDestination(Portal portal, Consumer<Runnable> submission) {
        SinglePortalView parent = activeFrame;
        if (!portal.isPortalValid()) throw new IllegalArgumentException("Unsupported portal view");
        SinglePortalView frame = parent != null ? parent.childFrame(true) : rootFrame(rootIndex);
        frame.beginFrame(parent);
        activeFrame = frame;
        try {
            frame.extractAndDraw(portal, submission, parent != null);
        }
        finally {
            frame.baseCamera = null;
            frame.view = null;
            activeFrame = parent;
        }
    }

    private static SinglePortalView rootFrame(int index) {
        if (instance == null) instance = new SinglePortalView();
        if (index == 0) return instance;
        while (otherRoots.size() < index) otherRoots.add(new SinglePortalView());
        return otherRoots.get(index - 1);
    }

    private SinglePortalView childFrame(boolean create) {
        // Children are composed before the next root is drawn, so roots can share their frames.
        SinglePortalView owner = otherRoots.contains(this) ? instance : this;
        if (owner.nextDepth == null && create) owner.nextDepth = new SinglePortalView();
        return owner.nextDepth;
    }

    private static CameraRenderState extractMainCamera() {
        Minecraft client = Minecraft.getInstance();
        var camera = client.gameRenderer.mainCamera();
        var state = new CameraRenderState();
        camera.extractRenderState(state, camera.getCameraEntityPartialTicks(client.getDeltaTracker()));
        viewEffects = ((IEGameRenderer) client.gameRenderer)
            .ip_getViewEffects(state, client.getDeltaTracker().getGameTimeDeltaPartialTick(false));
        return state;
    }

    /** The projection used to rasterize the main camera's world. */
    private static Matrix4f drawnProjection(CameraRenderState mainCamera) {
        return new Matrix4f(mainCamera.projectionMatrix).mul(viewEffects);
    }

    /**
     * Bobbing moves the camera by a distance in the main camera's world. That distance grows
     * with the scale of the portals that the view passes through.
     */
    private static Matrix4f destinationProjection(WorldRenderInfo info) {
        if (!info.enableViewBobbing) return new Matrix4f(RenderStates.basicProjectionMatrix);
        float scale = (float) PortalRendering.getExtraModelViewScaling();
        Matrix4f effects = new Matrix4f(viewEffects);
        effects.setTranslation(effects.m30() * scale, effects.m31() * scale, effects.m32() * scale);
        return new Matrix4f(RenderStates.basicProjectionMatrix).mul(effects);
    }

    private static Vector4f[] projectOpening(Portal portal, Vec3 cameraPos, Matrix4f mvp, boolean nested) {
        boolean zeroToOne = RenderSystem.getDevice().getDeviceInfo().isZZeroToOne();
        var triangles = new ArrayList<Vector4f>();
        portal.renderViewAreaMesh(portal.getOriginPos().subtract(cameraPos), (x0, y0, z0, x1, y1, z1, x2, y2, z2) -> {
            Vector4f[] corners = {
                mvp.transform(new Vector4f((float) x0, (float) y0, (float) z0, 1)),
                mvp.transform(new Vector4f((float) x1, (float) y1, (float) z1, 1)),
                mvp.transform(new Vector4f((float) x2, (float) y2, (float) z2, 1))
            };
            // The near plane of a nested view is its parent's exit, which really hides geometry.
            Vector4f[] polygon = PortalOpeningClipping.clip(corners, zeroToOne, !nested);
            for (int i = 1; i + 1 < polygon.length; i++) {
                triangles.add(polygon[0]);
                triangles.add(polygon[i]);
                triangles.add(polygon[i + 1]);
            }
        });
        return triangles.toArray(Vector4f[]::new);
    }

    private void extractAndDraw(Portal portal, Consumer<Runnable> submission, boolean nested) {
        var sourceCamera = client.gameRenderer.mainCamera();
        // The parent terrain was drawn with an oblique near plane. Its aperture
        // must use that exact depth projection, rather than the fresh vanilla one.
        var sourceState = nested ? client.gameRenderer.gameRenderState().levelRenderState.cameraRenderState : extractMainCamera();
        Matrix4f sourceProjection = nested ? new Matrix4f(sourceState.projectionMatrix) : drawnProjection(sourceState);
        Matrix4f mvp = new Matrix4f(sourceProjection).mul(sourceState.viewRotationMatrix);
        opening = projectOpening(portal, sourceCamera.position(), mvp, nested);
        if (opening.length == 0) return;
        var world = ClientWorldLoader.getWorld(portal.getDestDim());
        var pos = portal.transformPoint(sourceCamera.position());
        var retained = acquireView(world, portal.getUUID(), PortalRendering.getPortalLayer() + 1, pos);
        if (retained == null) return;
        target.prepare();
        drawWorld(new WorldRenderInfo.Builder().setWorld(world).setCameraPos(pos)
            .setCameraTransformation(portal.getAdditionalCameraTransformation())
            .setDescription(portal.getDiscriminator())
            .setRenderDistance(client.options.getEffectiveRenderDistance()).setDoRenderHand(false)
            .setDoRenderSky(!portal.isFuseView()).setHasFog(!portal.isFuseView())
            .setOverwriteCameraTransformation(false).build(), retained, target.fb, portal,
            portal.isFuseView() ? sourceProjection : null, submission);
    }

    /** @param portal the portal that this view is seen through, which clips everything in front of its exit */
    private void drawWorld(
        WorldRenderInfo info, RetainedView retained, RenderTarget output, @Nullable Portal portal,
        @Nullable Matrix4f fuseSourceProjection, Consumer<Runnable> submission
    ) {
        lastUse = retained.lastNanos;
        view = retained.state;
        var world = info.world;
        var sourceDimension = client.level.dimension();
        var oldTarget = client.gameRenderer.mainRenderTarget();
        var oldProjection = RenderSystem.getProjectionMatrixBuffer();
        var oldProjectionType = RenderSystem.getProjectionType();
        var oldGlobals = RenderSystem.getGlobalSettingsUniform();
        var oldFog = RenderSystem.getShaderFog();
        var oldLights = RenderSystem.getShaderLights();
        var oldLighting = client.level.dimensionType().cardinalLightType();
        var oldColorOverride = RenderSystem.outputColorTextureOverride;
        var oldDepthOverride = RenderSystem.outputDepthTextureOverride;
        try (var restore = new MyGameRenderer.RestorationScope()) {
            restore.restoreWith(() -> RenderSystem.outputDepthTextureOverride = oldDepthOverride);
            restore.restoreWith(() -> RenderSystem.outputColorTextureOverride = oldColorOverride);
            restore.restoreWith(() -> RenderSystem.setShaderLights(oldLights));
            restore.restoreWith(() -> client.gameRenderer.lighting().updateLevel(oldLighting));
            restore.restoreWith(() -> RenderSystem.setShaderFog(oldFog));
            restore.restoreWith(() -> RenderSystem.setGlobalSettingsUniform(oldGlobals));
            restore.restoreWith(() -> RenderSystem.setProjectionMatrix(oldProjection, oldProjectionType));
            restore.restoreWith(() -> ((IEMinecraftClient) client).ip_setFrameBuffer(oldTarget));
            restore.restoreWith(() -> retained.active = false);
            retained.active = true;
            if (portal != null) {
                PortalRendering.pushPortalLayer(portal);
                restore.restoreWith(PortalRendering::popPortalLayer);
                PortalRendering.onBeginPortalWorldRendering();
            }
            client.gameRenderer.lighting().updateLevel(world.dimensionType().cardinalLightType());
            var destinationRenderer = view.renderer;
            var retainedSections = destinationRenderer.visibleSections();
            MyGameRenderer.renderWorldNew(info, view, ignored -> {
                var camera = client.gameRenderer.mainCamera();
                ((IECamera) camera).ip_copyPortalView(baseCamera, info.cameraPos, world);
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
                    ((IEMinecraftClient) client).ip_setFrameBuffer(output);
                    var state = duck.ip_getLevelRenderState();
                    if (state == ((IEWorldRenderer) ClientWorldLoader.getWorldRenderer(sourceDimension)).ip_getLevelRenderState()) {
                        throw new IllegalStateException("Portal destination shared outer render state");
                    }
                    var cameraState = state.cameraRenderState;
                    camera.extractRenderState(cameraState, 1);
                    faceTransformedView((IECamera) camera, cameraState);
                    cameraState.fogType = camera.getFluidInCamera();
                    cameraState.fogData = fog.setupFog(camera, client.options.getEffectiveRenderDistance(),
                        client.getDeltaTracker(), 0, world);
                    if (!info.hasFog) removeFog(cameraState.fogData);
                    client.levelExtractor.extract(client.getDeltaTracker(), camera,
                        client.getDeltaTracker().getGameTimeDeltaPartialTick(false));
                    cameraState.projectionMatrix = CameraProjection.clipNearPlane(destinationProjection(info),
                        cameraState.viewRotationMatrix, info.cameraPos,
                        portal == null ? null : PortalRendering.getActiveClippingPlane(),
                        RenderSystem.getDevice().getDeviceInfo().isZZeroToOne());
                    if (fuseSourceProjection != null) {
                        fuseDepth = CameraProjection.fuseDepthTransform(fuseSourceProjection,
                            cameraState.projectionMatrix, RenderSystem.getDevice().getDeviceInfo().isZZeroToOne());
                        if (!fuseDepth.isFinite()) return;
                    }
                    // extract clears this flag. Refresh the current camera's tint and
                    // independent lightmap without advancing the world's flicker again.
                    LightmapRenderStateExtractor lightExtractor = view.lightExtractor;
                    lightExtractor.needsUpdate = true;
                    lightExtractor.extract(lightState, 1);
                    ((IEGameRenderer) client.gameRenderer).ip_getLightmapTextureManager().render(lightState);
                    globals.update(output.width, output.height, 0, world.getGameTime(), client.getDeltaTracker(), 0, info.cameraPos, false);
                    RenderSystem.setProjectionMatrix(projection.getBuffer(new Matrix4f(cameraState.projectionMatrix)), ProjectionType.PERSPECTIVE);
                    fog.updateBuffer(cameraState.fogData);
                    submission.accept(() -> {
                        if (extractionConsumed) throw new IllegalStateException("Portal extraction already drawn");
                        renderer.render(resources, client.getDeltaTracker(), false, cameraState,
                            cameraState.viewRotationMatrix, fog.getBuffer(FogRenderer.FogMode.WORLD),
                            cameraState.fogData.color, info.doRenderSky);
                        extractionConsumed = true;
                    });
                    ready = extractionConsumed;
                }
            });
            if (portal != null) PortalRendering.onEndPortalWorldRendering();
        }
    }

    private static void removeFog(FogData fog) {
        fog.environmentalStart = fog.renderDistanceStart = Float.MAX_VALUE / 2;
        fog.environmentalEnd = fog.renderDistanceEnd = fog.skyEnd = fog.cloudEnd = Float.MAX_VALUE;
    }

    /** Particles, name tags and similar quads face the camera as it appears through the portals. */
    private static void faceTransformedView(IECamera camera, CameraRenderState state) {
        Matrix3f toWorld = new Matrix3f(state.viewRotationMatrix).invert();
        // A mirror image has no rotation; flip one axis and let the view mirror the quad back.
        if (toWorld.determinant() < 0) toWorld.scale(-1, 1, 1);
        camera.ip_setBillboardOrientation(new Quaternionf().setFromUnnormalized(toWorld));
        state.orientation.setFromUnnormalized(toWorld);
    }

    /** Called while the outer world's depth attachment contains its solid terrain. */
    public static void composite() {
        if (instance == null || fullScreen) return;
        if (instance.ready) instance.drawOpening();
        for (SinglePortalView root : otherRoots) {
            if (root.ready) root.drawOpening();
        }
    }

    private void drawOpening() {
        var draw = geometry.appendDraw(DefaultVertexFormat.POSITION, PrimitiveTopology.TRIANGLES, null);
        var writer = geometry.getVertexBuilder(draw);
        for (Vector4f v : opening) writer.addVertex(v.x, v.y, v.z);
        try {
            geometry.upload();
            var info = geometry.getExecuteInfo(draw);
            if (info == null) return;
            // This frame's world pass is complete and the parent projection is restored.
            // Reuse the frame's matrix buffer without changing global shader bindings.
            var depthTransform = fuseDepth == null ? null : projection.getBuffer(fuseDepth);
            var main = client.gameRenderer.mainRenderTarget();
            try (var pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "Portal composition", main.getColorTextureView(), Optional.empty(),
                main.getDepthTextureView(), OptionalDouble.empty())) {
                pass.setPipeline(depthTransform == null ? COMPOSITE : FUSE_COMPOSITE);
                var nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
                pass.bindTexture("Sampler0", target.fb.getColorTextureView(), nearest);
                if (depthTransform != null) {
                    pass.setUniform("Projection", depthTransform);
                    pass.bindTexture("Sampler1", target.fb.getDepthTextureView(), nearest);
                }
                pass.setVertexBuffer(0, info.vertexBuffer().slice());
                pass.setIndexBuffer(info.indexBuffer(), info.indexType());
                pass.drawIndexed(info.indexCount(), 1, info.firstIndex(), info.baseVertex(), 0);
            }
        } finally { geometry.endFrame(); }
    }

    public static void cleanUp() {
        List<AutoCloseable> closing = new ArrayList<>(otherRoots);
        if (instance != null) closing.add(instance);
        for (RetainedView retained : retainedViews) closing.add(retained.state);
        instance = null;
        otherRoots.clear();
        retainedViews.clear();
        try (var scope = new MyGameRenderer.RestorationScope()) {
            for (AutoCloseable owner : closing) {
                scope.restoreWith(() -> {
                    try { owner.close(); }
                    catch (RuntimeException e) { throw e; }
                    catch (Exception e) { throw new IllegalStateException(e); }
                });
            }
        }
    }

    public static void disposeWorld(ClientLevel world) {
        for (SinglePortalView frame = instance; frame != null; frame = frame.nextDepth) frame.ready = false;
        for (SinglePortalView root : otherRoots) root.ready = false;
        for (RetainedView retained : List.copyOf(retainedViews)) {
            if (retained.state.world == world) {
                retainedViews.remove(retained);
                retained.state.close();
            }
        }
    }

    @Override public void close() {
        try (var closing = new MyGameRenderer.RestorationScope()) {
            closing.restoreWith(target::close);
            closing.restoreWith(geometry::close);
            closing.restoreWith(fog::close);
            closing.restoreWith(globals::close);
            closing.restoreWith(projection::close);
            closing.restoreWith(resources::close);
            if (nextDepth != null) closing.restoreWith(nextDepth::close);
            nextDepth = null;
            view = null;
        }
    }
}
