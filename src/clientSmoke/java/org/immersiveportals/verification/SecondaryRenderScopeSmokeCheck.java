package org.immersiveportals.verification;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.Lightmap;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Vector4f;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.RemoteTickSmokeCheck;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.block_manipulation.BlockManipulationClient;
import qouteall.imm_ptl.core.ducks.IEClientWorld;
import qouteall.imm_ptl.core.ducks.IEGameRenderer;
import qouteall.imm_ptl.core.ducks.IEParticleManager;
import qouteall.imm_ptl.core.ducks.IEWorldRenderer;
import qouteall.imm_ptl.core.mixin.client.render.IERenderSystem;
import qouteall.imm_ptl.core.mixin.client.render.IESectionRenderDispatcher;
import qouteall.imm_ptl.core.render.MyGameRenderer;
import qouteall.imm_ptl.core.render.context_management.FogRendererContext;
import qouteall.imm_ptl.core.render.context_management.PortalRendering;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/** Secondary owner/exception restoration only: never invokes the rendering runnable. */
public final class SecondaryRenderScopeSmokeCheck {
    private SecondaryRenderScopeSmokeCheck() {}

    /** Call on the GameTest thread in its loaded Overworld, before world.close(). */
    public static Session runIfEnabled(ClientGameTestContext context, int timeout) {
        if (!Boolean.getBoolean("immptl.clientSmoke.render_scope")) return null;
        context.waitFor(client -> client.level != null && client.player != null
            && client.level.dimension() == Level.OVERWORLD && client.gui.screen() == null
            && client.gui.overlay() == null && client.gameRenderer.mainCamera().isInitialized(), timeout);
        Path output = Path.of(System.getProperty("immptl.clientSmoke.output",
            FabricLoader.getInstance().getGameDir().resolve("verification").toString()));
        Session session = context.computeOnClient(client -> {
            expect(ClientWorldLoader.getIsInitialized() && WorldRenderInfo.getRenderingLayer() == 0
                && !FogRendererContext.swappingManager.isSwapped() && !PortalRendering.isRendering(),
                "secondary scope check requires the ordinary initialized main view");
            expect(ClientWorldLoader.getClientWorlds().stream().noneMatch(world -> world.dimension() == Level.END),
                "scope check requires a cold End; another check already created it");
            Owners main = owners(client.level, client.levelRenderer, client.levelExtractor,
                ((IEGameRenderer) client.gameRenderer).ip_getLightmapTextureManager());
            ClientLevel endWorld = ClientWorldLoader.getWorld(Level.END);
            expect(endWorld.getGameTime() == client.level.getGameTime(), "cold secondary world reset game time");
            RemoteTickSmokeCheck.run(client, endWorld);
            LevelRenderer endRenderer = ClientWorldLoader.WORLD_RENDERER_MAP.get(Level.END);
            LevelExtractor endExtractor = ((IEClientWorld) endWorld).ip_getLevelExtractor();
            Lightmap endLightmap = ClientWorldLoader.getDimensionRenderHelper(Level.END).lightmapTexture;
            expect(endRenderer != null && endExtractor != null && endRenderer.sectionRenderDispatcher() == null,
                "cold secondary world did not retain lazy section-dispatcher initialization");
            Owners end = owners(endWorld, endRenderer, endExtractor, endLightmap);
            expect(main.renderer() != end.renderer() && main.extractor() != end.extractor()
                && main.state() != end.state() && main.lightmap() != end.lightmap(),
                "cold End shared main rendering owners");
            assertPair(main);
            assertPair(end);
            boolean originalSmartCull = client.smartCull;
            try {
                for (boolean smartCull : new boolean[]{false, true}) {
                    client.smartCull = smartCull;
                    checkOne(client, main, end, end, "cross-world, smartCull=" + smartCull);
                    checkOne(client, main, end, main, "same-world, smartCull=" + smartCull);
                    checkNested(client, main, end, "nested, smartCull=" + smartCull);
                }
            }
            finally {
                client.smartCull = originalSmartCull;
            }
            expect(client.level == main.world() && client.levelRenderer == main.renderer()
                && client.levelExtractor == main.extractor() && live(main.lightmap()) && live(end.lightmap()),
                "scope checks lost or closed their main/secondary owners");
            expect(endRenderer.sectionRenderDispatcher() == null,
                "wrapper-only checks unexpectedly initialized secondary terrain drawing");
            return new Session(main, end, output.resolve("secondary-render-scope-report.txt"), 6, 8);
        });
        writeReport(session.report(),
            "PASS: cold End owner installation, sentinel propagation and exact restoration after "
                + "cross-world, same-world and nested wrappers with smartCull=false/true\n"
                + "cases=" + session.cases() + "\nwrappers=" + session.wrappers() + "\n"
                + "scope=secondary owner restoration; no renderLevel, nested drawing or portal travel proof\n", false);
        System.out.println("ImmPtl secondary render scope restoration smoke passed");
        return session;
    }

    /** Call after the owning singleplayer world closes and returns to the title. */
    public static void assertCleanedUp(ClientGameTestContext context, Session session) {
        if (session == null) return;
        context.runOnClient(client -> {
            expect(client.level == null && client.player == null && client.getSingleplayerServer() == null,
                "secondary scope cleanup check ran before disconnect finished");
            expect(!ClientWorldLoader.getIsInitialized() && ClientWorldLoader.WORLD_RENDERER_MAP.isEmpty()
                && ClientWorldLoader.RENDER_HELPER_MAP.isEmpty(), "secondary owners survived disconnect");
            for (Owners saved : new Owners[]{session.main(), session.end()}) {
                expect(readField(saved.extractor(), "level") == null
                    && ((IEClientWorld) saved.world()).ip_getLevelExtractor() == null,
                    "scope fixture retained a disconnected extractor/world owner");
            }
            expect(session.end().lightmap().getTextureView().isClosed()
                && session.end().lightmap().getTextureView().texture().isClosed(),
                "inactive End lightmap was not closed on disconnect");
            expect(((IEGameRenderer) client.gameRenderer).ip_getLightmapTextureManager() == session.main().lightmap()
                && live(session.main().lightmap()), "disconnect closed the preserved active main lightmap");
            expect(WorldRenderInfo.getRenderingLayer() == 0 && !FogRendererContext.swappingManager.isSwapped()
                && (Integer) readField(MyGameRenderer.class, "usingRenderBuffersObjectNum") == 0,
                "scope stacks or render-buffer leases survived disconnect");
        });
        writeReport(session.report(),
            "PASS: disconnected extractors detached, inactive End lightmap closed, active main lightmap preserved\n", true);
        System.out.println("ImmPtl secondary render scope cleanup smoke passed");
    }

    private static void checkOne(Minecraft client, Owners main, Owners end, Owners target, String label) {
        Snapshot before = snapshot(client, main, end);
        WorldRenderInfo info = info(target, before.camera().position());
        Sentinel sentinel = new Sentinel(label);
        RemoteTarget oldRemote = installRemoteTarget(target.world().dimension(), info.cameraPos);
        int[] entered = {0};
        try {
            expectSentinel(sentinel, () -> MyGameRenderer.renderWorldNew(info, runnable -> {
                entered[0]++;
                assertEntered(client, before, target, info);
                perturbScopedState(client, before, target, main, end);
                throw sentinel; // Intentionally before runnable.run(): no extraction or drawing.
            }));
        }
        finally {
            restoreRemoteTarget(oldRemote);
        }
        expect(entered[0] == 1, "render wrapper was not entered exactly once: " + label);
        assertRestored(client, main, end, before, label);
    }

    private static void checkNested(Minecraft client, Owners main, Owners end, String label) {
        Snapshot before = snapshot(client, main, end);
        WorldRenderInfo outer = info(end, before.camera().position());
        Sentinel outerSentinel = new Sentinel(label + " outer");
        Sentinel innerSentinel = new Sentinel(label + " inner");
        RemoteTarget outerRemote = installRemoteTarget(Level.END, outer.cameraPos);
        int[] entered = {0};
        try {
            expectSentinel(outerSentinel, () -> MyGameRenderer.renderWorldNew(outer, unusedOuterRunnable -> {
                entered[0]++;
                assertEntered(client, before, end, outer);
                perturbScopedState(client, before, end, main, end);
                Snapshot insideOuter = snapshot(client, main, end);
                WorldRenderInfo inner = info(main, before.camera().position().add(0.25, 0, 0.25));
                RemoteTarget innerRemote = installRemoteTarget(Level.OVERWORLD, inner.cameraPos);
                try {
                    expectSentinel(innerSentinel, () -> MyGameRenderer.renderWorldNew(inner, unusedInnerRunnable -> {
                        entered[0]++;
                        assertEntered(client, insideOuter, main, inner);
                        perturbScopedState(client, insideOuter, main, main, end);
                        throw innerSentinel;
                    }));
                }
                finally {
                    restoreRemoteTarget(innerRemote);
                }
                assertRestored(client, main, end, insideOuter, label + " inner return");
                throw outerSentinel;
            }));
        }
        finally {
            restoreRemoteTarget(outerRemote);
        }
        expect(entered[0] == 2, "nested wrappers were not each entered exactly once: " + label);
        assertRestored(client, main, end, before, label + " outer return");
    }

    private static void assertEntered(Minecraft client, Snapshot before, Owners target, WorldRenderInfo info) {
        expect(WorldRenderInfo.getRenderingLayer() == before.renderStack().length + 1
            && WorldRenderInfo.getTopRenderInfo() == info, "render-info scope was not pushed");
        expect(client.options.getEffectiveRenderDistance() == 2, "secondary terrain ignored its requested distance");
        expect(client.level == target.world() && client.levelRenderer == target.renderer()
            && client.levelExtractor == target.extractor()
            && client.gameRenderer.gameRenderState().levelRenderState == target.state(),
            "secondary scope did not install its world/renderer/extractor/render-state tuple");
        assertPair(target);
        Camera camera = client.gameRenderer.mainCamera();
        expect(camera != before.camera() && readField(camera, "level") == target.world()
            && camera.entity() == before.cameraFocus() && camera.position().equals(info.cameraPos)
            && camera.xRot() == before.cameraPitch() && camera.yRot() == before.cameraYaw(),
            "secondary camera did not receive destination position/world and existing focus");
        expect(client.player.level() == before.playerWorld() && client.getConnection().getLevel() == before.packetWorld(),
            "secondary render scope moved the physical player or packet world");
        expect(readField(client.particleEngine, "level") == target.world() && client.player.noPhysics,
            "secondary particle/noPhysics state was not installed");
        expect(((IEGameRenderer) client.gameRenderer).ip_getLightmapTextureManager() == target.lightmap()
            && live(target.lightmap()), "secondary scope did not install a live destination lightmap");
        expect(client.hitResult == BlockManipulationClient.remoteHitResult,
            "secondary scope did not select its destination hit target");
        expect(FogRendererContext.swappingManager.getCurrentDimension() == target.world().dimension()
            && fogStack().length == before.fogStack().length + 1, "secondary fog scope was not pushed");
        expect(IERenderSystem.ip_getModelViewStack() != before.modelView(),
            "secondary scope reused the outer model-view stack");
        if (IPGlobal.useSecondaryEntityVertexConsumer) {
            RenderBuffers buffers = client.gameRenderer.renderBuffers();
            expect(buffers != before.clientBuffers(), "secondary scope did not lease separate client RenderBuffers");
            var dispatcher = target.renderer().sectionRenderDispatcher();
            if (dispatcher != null) {
                expect(((IEWorldRenderer) target.renderer()).ip_getRenderBuffers() == buffers
                    && ((IESectionRenderDispatcher) dispatcher).ip_getFixedBuffers() == buffers.fixedBufferPack(),
                    "secondary scope did not install its dispatcher fixed buffers");
            }
            else {
                RendererSnapshot savedTarget = before.mainRenderer().owner() == target.renderer()
                    ? before.mainRenderer() : before.endRenderer();
                expect(((IEWorldRenderer) target.renderer()).ip_getRenderBuffers() == savedTarget.buffers(),
                    "cold renderer retained borrowed buffers that its lazy dispatcher could capture");
            }
        }
    }

    private static void perturbScopedState(Minecraft client, Snapshot before, Owners target, Owners main, Owners end) {
        IERenderSystem.ip_getModelViewStack().translate(0.125f, 0.25f, -0.5f);
        client.hitResult = BlockHitResult.miss(new Vec3(11, 12, 13), Direction.UP, new BlockPos(11, 12, 13));
        client.crosshairPickEntity = client.player;
        client.player.noPhysics = !before.noPhysics();
        client.smartCull = !before.smartCull();
        client.getEntityRenderDispatcher().prepare(before.camera(), client.player);
        client.getBlockEntityRenderDispatcher().prepare(new Vec3(14, 15, 16));
        ((IEParticleManager) client.particleEngine).ip_setWorld(target.world() == main.world() ? end.world() : main.world());
        // Every component differs from its current value, including same-world
        // contexts whose swapping records alias each other.
        Vec3 color = FogRendererContext.getCurrentFogColor();
        FogData fog = new FogData();
        fog.color = new Vector4f(color.x == 0.125 ? 0.5f : 0.125f,
            color.y == 0.25 ? 0.75f : 0.25f, color.z == 0.375 ? 0.875f : 0.375f, 1);
        FogRendererContext.captureFogColor(fog);
    }

    private static Snapshot snapshot(Minecraft client, Owners main, Owners end) {
        Matrix4fStack modelView = IERenderSystem.ip_getModelViewStack();
        int matrixDepth = (Integer) readField(modelView, "curr");
        Matrix4f[] matrices = (Matrix4f[]) readField(modelView, "mats");
        List<Matrix4f> savedMatrices = new ArrayList<>();
        for (int i = 0; i < matrixDepth; i++) savedMatrices.add(new Matrix4f(matrices[i]));
        return new Snapshot(client.level, client.levelRenderer, client.levelExtractor,
            client.gameRenderer.gameRenderState().levelRenderState, client.player.level(),
            client.getConnection().getLevel(), client.gameRenderer.mainCamera(),
            readField(client.gameRenderer.mainCamera(), "level"), client.gameRenderer.mainCamera().entity(),
            client.gameRenderer.mainCamera().position(), client.gameRenderer.mainCamera().xRot(),
            client.gameRenderer.mainCamera().yRot(),
            ((IEGameRenderer) client.gameRenderer).ip_getLightmapTextureManager(),
            readField(client.particleEngine, "level"), client.player.noPhysics, client.smartCull,
            client.hitResult, client.crosshairPickEntity, client.getEntityRenderDispatcher().camera,
            client.getEntityRenderDispatcher().crosshairPickEntity,
            readField(client.getBlockEntityRenderDispatcher(), "cameraPos"),
            client.gameRenderer.renderBuffers(), rendererSnapshot(main.renderer()), rendererSnapshot(end.renderer()),
            modelView, new Matrix4f(modelView), matrixDepth, savedMatrices,
            renderStack(), fogStack(), FogRendererContext.swappingManager.getCurrentDimension(),
            FogRendererContext.getCurrentFogColor(), PortalRendering.getPortalLayer(),
            (Integer) readField(MyGameRenderer.class, "usingRenderBuffersObjectNum"), client.options.getEffectiveRenderDistance());
    }

    private static void assertRestored(Minecraft client, Owners main, Owners end, Snapshot saved, String label) {
        expect(client.options.getEffectiveRenderDistance() == saved.distance(), "terrain distance escaped " + label);
        expect(client.level == saved.world() && client.levelRenderer == saved.renderer()
            && client.levelExtractor == saved.extractor()
            && client.gameRenderer.gameRenderState().levelRenderState == saved.state()
            && client.player.level() == saved.playerWorld() && client.getConnection().getLevel() == saved.packetWorld(),
            "world/renderer/extractor/render-state/player/packet owner was not restored: " + label);
        expect(client.gameRenderer.mainCamera() == saved.camera()
            && readField(saved.camera(), "level") == saved.cameraWorld()
            && saved.camera().entity() == saved.cameraFocus() && saved.camera().position().equals(saved.cameraPos())
            && saved.camera().xRot() == saved.cameraPitch() && saved.camera().yRot() == saved.cameraYaw()
            && ((IEGameRenderer) client.gameRenderer).ip_getLightmapTextureManager() == saved.lightmap()
            && live(saved.lightmap()) && readField(client.particleEngine, "level") == saved.particleWorld(),
            "camera/lightmap/particle owner was not restored: " + label);
        expect(client.player.noPhysics == saved.noPhysics() && client.smartCull == saved.smartCull()
            && client.hitResult == saved.hit() && client.crosshairPickEntity == saved.crosshairEntity(),
            "noPhysics/smartCull/hit target was not restored: " + label);
        expect(client.getEntityRenderDispatcher().camera == saved.entityCamera()
            && client.getEntityRenderDispatcher().crosshairPickEntity == saved.entityCrosshair()
            && readField(client.getBlockEntityRenderDispatcher(), "cameraPos") == saved.blockCameraPos(),
            "entity/block-entity dispatcher camera state was not restored: " + label);
        expect(client.gameRenderer.renderBuffers() == saved.clientBuffers(),
            "client RenderBuffers owner was not restored: " + label);
        assertRendererRestored(main.renderer(), saved.mainRenderer(), label);
        assertRendererRestored(end.renderer(), saved.endRenderer(), label);
        Matrix4fStack modelView = IERenderSystem.ip_getModelViewStack();
        expect(modelView == saved.modelView() && modelView.equals(saved.modelViewMatrix(), 0)
            && (Integer) readField(modelView, "curr") == saved.matrixDepth(),
            "model-view stack identity, matrix or depth was not restored: " + label);
        Matrix4f[] matrices = (Matrix4f[]) readField(modelView, "mats");
        for (int i = 0; i < saved.matrixDepth(); i++) {
            expect(matrices[i].equals(saved.savedMatrices().get(i), 0), "outer saved model-view matrix changed: " + label);
        }
        expect(Arrays.equals(renderStack(), saved.renderStack()) && Arrays.equals(fogStack(), saved.fogStack())
            && FogRendererContext.swappingManager.getCurrentDimension() == saved.fogDimension()
            && FogRendererContext.getCurrentFogColor().equals(saved.fogColor())
            && PortalRendering.getPortalLayer() == saved.portalDepth(),
            "render-info/fog/portal stack or fog color was not restored: " + label);
        expect((Integer) readField(MyGameRenderer.class, "usingRenderBuffersObjectNum") == saved.leasedBuffers(),
            "secondary RenderBuffers lease was leaked: " + label);
        assertPair(main);
        assertPair(end);
    }

    private static RendererSnapshot rendererSnapshot(LevelRenderer renderer) {
        var dispatcher = renderer.sectionRenderDispatcher();
        return new RendererSnapshot(renderer, renderer.visibleSections(), new ArrayList<>(renderer.visibleSections()),
            renderer.nearbyVisibleSections(), new ArrayList<>(renderer.nearbyVisibleSections()),
            ((IEWorldRenderer) renderer).ip_getRenderBuffers(), dispatcher,
            dispatcher == null ? null : ((IESectionRenderDispatcher) dispatcher).ip_getFixedBuffers());
    }

    private static void assertRendererRestored(LevelRenderer renderer, RendererSnapshot saved, String label) {
        expect(renderer.visibleSections() == saved.visibleSections()
            && renderer.visibleSections().equals(saved.visibleContents())
            && renderer.nearbyVisibleSections() == saved.nearbySections()
            && renderer.nearbyVisibleSections().equals(saved.nearbyContents()),
            "renderer visibility list identity or contents changed: " + label);
        expect(((IEWorldRenderer) renderer).ip_getRenderBuffers() == saved.buffers()
            && renderer.sectionRenderDispatcher() == saved.dispatcher(),
            "renderer RenderBuffers/dispatcher owner was not restored: " + label);
        if (saved.dispatcher() != null) {
            expect(((IESectionRenderDispatcher) renderer.sectionRenderDispatcher()).ip_getFixedBuffers() == saved.fixedBuffers(),
                "renderer dispatcher fixed buffers were not restored: " + label);
        }
    }

    private static Owners owners(ClientLevel world, LevelRenderer renderer, LevelExtractor extractor, Lightmap lightmap) {
        return new Owners(world, renderer, extractor, ((IEWorldRenderer) renderer).ip_getLevelRenderState(), lightmap);
    }

    private static void assertPair(Owners owners) {
        expect(ClientWorldLoader.WORLD_RENDERER_MAP.get(owners.world().dimension()) == owners.renderer()
            && ((IEClientWorld) owners.world()).ip_getLevelExtractor() == owners.extractor()
            && ((IEWorldRenderer) owners.renderer()).ip_getLevelRenderState() == owners.state()
            && readField(owners.extractor(), "level") == owners.world()
            && readField(owners.extractor(), "levelRenderer") == owners.renderer()
            && readField(owners.extractor(), "levelRenderState") == owners.state(),
            "persistent world/renderer/extractor/state pair disagrees");
    }

    private static WorldRenderInfo info(Owners target, Vec3 position) {
        return new WorldRenderInfo.Builder().setWorld(target.world()).setCameraPos(position)
            .setRenderDistance(2).setDoRenderHand(false).setEnableViewBobbing(false)
            .setDescription(UUID.randomUUID()).build();
    }

    private static RemoteTarget installRemoteTarget(ResourceKey<Level> dimension, Vec3 position) {
        RemoteTarget old = new RemoteTarget(BlockManipulationClient.remotePointedDim, BlockManipulationClient.remoteHitResult);
        BlockManipulationClient.remotePointedDim = dimension;
        BlockManipulationClient.remoteHitResult = BlockHitResult.miss(position, Direction.UP, BlockPos.containing(position));
        return old;
    }

    private static void restoreRemoteTarget(RemoteTarget old) {
        BlockManipulationClient.remotePointedDim = old.dimension();
        BlockManipulationClient.remoteHitResult = old.hit();
    }

    private static void expectSentinel(Sentinel expected, Runnable action) {
        try {
            action.run();
            throw new AssertionError("secondary scope swallowed its sentinel: " + expected.getMessage());
        }
        catch (Sentinel actual) {
            expect(actual == expected, "secondary scope replaced its original sentinel");
            expect(actual.getSuppressed().length == 0, "secondary restoration attached an unexpected failure");
        }
    }

    private static Object[] renderStack() {
        return ((List<?>) readField(WorldRenderInfo.class, "renderInfoStack")).toArray();
    }

    private static Object[] fogStack() {
        return ((List<?>) readField(FogRendererContext.swappingManager, "swappedContext")).toArray();
    }

    private static boolean live(Lightmap lightmap) {
        return !lightmap.getTextureView().isClosed() && !lightmap.getTextureView().texture().isClosed();
    }

    // Exact cached 26.2/private bookkeeping inspected only by the isolated test mod.
    private static Object readField(Object owner, String name) {
        Class<?> ownerType = owner instanceof Class<?> type ? type : owner.getClass();
        for (Class<?> type = ownerType; type != null; type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(owner instanceof Class<?> ? null : owner);
            }
            catch (NoSuchFieldException e) {
                // Private field may belong to a vanilla superclass (or JOML Matrix4fStack).
            }
            catch (ReflectiveOperationException e) {
                throw new AssertionError("Could not inspect scope field " + name, e);
            }
        }
        throw new AssertionError("Missing scope field " + name + " on " + ownerType.getName());
    }

    private static void writeReport(Path report, String text, boolean append) {
        try {
            Files.createDirectories(report.getParent());
            if (append) Files.writeString(report, text, StandardOpenOption.APPEND);
            else Files.writeString(report, text);
        }
        catch (IOException e) {
            throw new AssertionError("Could not write secondary render scope report", e);
        }
    }

    private static void expect(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static final class Sentinel extends RuntimeException {
        private Sentinel(String label) { super("expected wrapper failure: " + label); }
    }

    private record RemoteTarget(ResourceKey<Level> dimension, HitResult hit) {}
    private record RendererSnapshot(LevelRenderer owner, Object visibleSections, List<?> visibleContents, Object nearbySections,
                                    List<?> nearbyContents, RenderBuffers buffers, Object dispatcher, Object fixedBuffers) {}
    private record Snapshot(ClientLevel world, LevelRenderer renderer, LevelExtractor extractor, LevelRenderState state,
                            Level playerWorld, ClientLevel packetWorld, Camera camera, Object cameraWorld, Entity cameraFocus,
                            Vec3 cameraPos, float cameraPitch, float cameraYaw,
                            Lightmap lightmap, Object particleWorld, boolean noPhysics, boolean smartCull,
                            HitResult hit, Entity crosshairEntity, Camera entityCamera, Entity entityCrosshair,
                            Object blockCameraPos, RenderBuffers clientBuffers, RendererSnapshot mainRenderer,
                            RendererSnapshot endRenderer, Matrix4fStack modelView, Matrix4f modelViewMatrix,
                            int matrixDepth, List<Matrix4f> savedMatrices, Object[] renderStack, Object[] fogStack,
                            ResourceKey<Level> fogDimension, Vec3 fogColor, int portalDepth, int leasedBuffers, int distance) {}
    public record Owners(ClientLevel world, LevelRenderer renderer, LevelExtractor extractor,
                         LevelRenderState state, Lightmap lightmap) {}
    public record Session(Owners main, Owners end, Path report, int cases, int wrappers) {}
}
