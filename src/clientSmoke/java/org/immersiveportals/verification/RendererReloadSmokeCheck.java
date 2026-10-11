package org.immersiveportals.verification;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.renderer.CloudRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.world.level.Level;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.ducks.IEClientWorld;
import qouteall.imm_ptl.core.ducks.IEWorldRenderer;

import java.lang.reflect.Field;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/** Live-world reload checks used only by the isolated clientSmoke verification mod. */
public final class RendererReloadSmokeCheck {
    private RendererReloadSmokeCheck() {
    }

    /** Call on the test thread while its singleplayer world is open. */
    public static Session runIfEnabled(ClientGameTestContext context, int timeout) {
        if (!Boolean.getBoolean("immptl.clientSmoke.reload")) {
            return null;
        }
        context.waitFor(client -> client.level != null && client.player != null
            && client.gui.screen() == null && client.gui.overlay() == null, timeout);
        Owners owners = context.computeOnClient(client -> {
            expect(client.level.dimension() == Level.OVERWORLD,
                "reload smoke must start in the overworld");
            expect(ClientWorldLoader.getIsInitialized(), "client worlds were not initialized");
            ClientLevel mainWorld = client.level;
            LevelRenderer mainRenderer = client.levelRenderer;
            LevelExtractor mainExtractor = client.levelExtractor;
            LevelRenderState mainState = state(mainRenderer);
            ClientLevel secondaryWorld = ClientWorldLoader.getWorld(Level.NETHER);
            LevelRenderer secondaryRenderer = ClientWorldLoader.WORLD_RENDERER_MAP.get(Level.NETHER);
            LevelExtractor secondaryExtractor = ((IEClientWorld) secondaryWorld).ip_getLevelExtractor();
            expect(secondaryRenderer != null && secondaryExtractor != null,
                "secondary world renderer or extractor was not registered");
            expect(mainWorld != secondaryWorld && mainRenderer != secondaryRenderer
                && mainExtractor != secondaryExtractor,
                "secondary world did not receive distinct renderer and extractor owners");
            expect(mainRenderer.cloudRenderer() != secondaryRenderer.cloudRenderer(),
                "secondary renderer borrowed the main cloud renderer object");
            expect(readField(mainRenderer.cloudRenderer(), "ubo") != null
                && readField(mainRenderer.cloudRenderer(), "ubo")
                    != readField(secondaryRenderer.cloudRenderer(), "ubo"),
                "cloud renderers shared their GPU uniform-buffer owner");
            Owners result = new Owners(
                mainWorld, mainRenderer, mainExtractor, mainState,
                secondaryWorld, secondaryRenderer, secondaryExtractor, state(secondaryRenderer)
            );
            assertOwnership(client, result);
            Object initialCloudData = readField(mainRenderer.cloudRenderer(), "texture");
            expect(initialCloudData != null
                && readField(secondaryRenderer.cloudRenderer(), "texture") == initialCloudData,
                "secondary cloud renderer was not initialized with current prepared CPU data");
            assertTemporaryFailureRestoresOwners(client, result);
            return result;
        });

        Object oldCloudData = context.computeOnClient(client ->
            readField(owners.mainRenderer().cloudRenderer(), "texture"));
        CompletableFuture<Void> reload = context.computeOnClient(Minecraft::reloadResourcePacks);
        // Fabric pauses the client during test code. Advance harness ticks before joining.
        int reloadWaitTicks = context.waitFor(client -> reload.isDone(), timeout);
        try {
            reload.join(); // Already complete; evaluated on the test thread, never the client thread.
        }
        catch (CompletionException e) {
            throw new AssertionError("real resource reload failed", e.getCause());
        }
        context.waitFor(client -> client.gui.overlay() == null, timeout);
        context.waitTicks(2);
        context.runOnClient(client -> {
            assertOwnership(client, owners);
            CloudRenderer mainClouds = owners.mainRenderer().cloudRenderer();
            CloudRenderer secondaryClouds = owners.secondaryRenderer().cloudRenderer();
            Object newCloudData = readField(mainClouds, "texture");
            expect(newCloudData != null && newCloudData != oldCloudData,
                "real resource reload did not prepare fresh CPU cloud data");
            expect(readField(secondaryClouds, "texture") == newCloudData,
                "resource reload did not fan out CPU cloud data to the secondary renderer");
            expect(client.gui.screen() == null && client.gameRenderer.mainCamera().entity() == client.player,
                "world or local-player camera changed during resource reload");
        });
        System.out.println("ImmPtl renderer reload smoke passed after " + reloadWaitTicks + " ticks");
        return new Session(owners, reloadWaitTicks);
    }

    /** Call after the owning TestSingleplayerContext has closed and returned to the title. */
    public static void assertCleanedUp(ClientGameTestContext context, Session session) {
        if (session == null) {
            return;
        }
        context.runOnClient(client -> {
            Owners owners = session.owners();
            expect(client.level == null && client.player == null,
                "reload cleanup check ran before world disconnect completed");
            expect(readField(owners.mainExtractor(), "level") == null,
                "saved main extractor retained its disconnected world");
            expect(readField(owners.secondaryExtractor(), "level") == null,
                "saved inactive extractor retained its disconnected world");
            expect(((IEClientWorld) owners.mainWorld()).ip_getLevelExtractor() == null
                && ((IEClientWorld) owners.secondaryWorld()).ip_getLevelExtractor() == null,
                "disconnected worlds retained their extractor references");
            expect(!ClientWorldLoader.getIsInitialized() && ClientWorldLoader.WORLD_RENDERER_MAP.isEmpty(),
                "renderer ownership survived world disconnect");
        });
    }

    private static void assertOwnership(Minecraft client, Owners owners) {
        expect(client.level == owners.mainWorld() && client.player != null
            && client.player.level() == owners.mainWorld()
            && client.levelRenderer == owners.mainRenderer() && client.levelExtractor == owners.mainExtractor(),
            "active world/renderer/extractor ownership changed");
        expect(client.gameRenderer.gameRenderState().levelRenderState == owners.mainState(),
            "GameRenderer lost the active level render state");
        expect(owners.mainState() != owners.secondaryState(),
            "secondary renderer shared the active level render state");
        expect(ClientWorldLoader.WORLD_RENDERER_MAP.get(Level.OVERWORLD) == owners.mainRenderer()
            && ClientWorldLoader.WORLD_RENDERER_MAP.get(Level.NETHER) == owners.secondaryRenderer()
            && ClientWorldLoader.getClientWorlds().contains(owners.secondaryWorld()),
            "client world maps lost their renderer owners");
        assertPair(owners.mainWorld(), owners.mainRenderer(), owners.mainExtractor(), owners.mainState());
        assertPair(owners.secondaryWorld(), owners.secondaryRenderer(), owners.secondaryExtractor(),
            owners.secondaryState());
    }

    private static void assertPair(
        ClientLevel world, LevelRenderer renderer, LevelExtractor extractor, LevelRenderState state
    ) {
        expect(((IEClientWorld) world).ip_getLevelExtractor() == extractor
            && state(renderer) == state && readField(extractor, "levelRenderState") == state,
            "world, renderer and extractor did not retain the same level render state");
        expect(readField(extractor, "level") == world && readField(extractor, "levelRenderer") == renderer,
            "extractor retained a different world or renderer");
    }

    private static void assertTemporaryFailureRestoresOwners(Minecraft client, Owners owners) {
        ClientPacketListener connection = client.getConnection();
        expect(connection != null, "temporary-world test requires a live connection");
        ClientLevel oldPacketWorld = connection.getLevel();
        Object oldParticleWorld = readField(client.particleEngine, "level");
        Object oldCameraWorld = readField(client.gameRenderer.mainCamera(), "level");
        boolean oldSwitched = ClientWorldLoader.getIsWorldSwitched();
        IllegalStateException expectedFailure = new IllegalStateException("expected temporary-world smoke failure");
        try {
            ClientWorldLoader.withSwitchedWorld(owners.secondaryWorld(), (Runnable) () -> {
                expect(client.level == owners.secondaryWorld()
                    && client.levelRenderer == owners.secondaryRenderer()
                    && client.levelExtractor == owners.secondaryExtractor()
                    && connection.getLevel() == owners.secondaryWorld()
                    && readField(client.particleEngine, "level") == owners.secondaryWorld()
                    && ClientWorldLoader.getIsWorldSwitched(),
                    "temporary-world scope did not install the secondary owners");
                expect(client.player.level() == owners.mainWorld(),
                    "temporary-world scope moved the physical player");
                throw expectedFailure;
            });
            throw new AssertionError("temporary-world smoke did not propagate its failure");
        }
        catch (IllegalStateException e) {
            expect(e == expectedFailure, "temporary-world scope threw an unexpected failure");
        }
        assertOwnership(client, owners);
        expect(connection.getLevel() == oldPacketWorld
            && readField(client.particleEngine, "level") == oldParticleWorld
            && readField(client.gameRenderer.mainCamera(), "level") == oldCameraWorld
            && ClientWorldLoader.getIsWorldSwitched() == oldSwitched,
            "temporary-world failure did not restore packet, particle or camera owners");
    }

    private static LevelRenderState state(LevelRenderer renderer) {
        return ((IEWorldRenderer) renderer).ip_getLevelRenderState();
    }

    // Inspection of exact cached MC26.2 fields; no test writes or synthetic invalidation flags.
    private static Object readField(Object owner, String name) {
        try {
            Field field = owner.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(owner);
        }
        catch (ReflectiveOperationException e) {
            throw new AssertionError("Could not inspect MC26.2 owner field " + name, e);
        }
    }

    private static void expect(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    public record Session(Owners owners, int reloadWaitTicks) {
    }

    public record Owners(
        ClientLevel mainWorld, LevelRenderer mainRenderer, LevelExtractor mainExtractor,
        LevelRenderState mainState, ClientLevel secondaryWorld, LevelRenderer secondaryRenderer,
        LevelExtractor secondaryExtractor, LevelRenderState secondaryState
    ) {
    }
}
