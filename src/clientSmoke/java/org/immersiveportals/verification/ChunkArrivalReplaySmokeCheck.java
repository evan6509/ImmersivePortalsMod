package org.immersiveportals.verification;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SectionOcclusionGraph;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.client.renderer.state.level.ChunkLoadingRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.chunk_loading.ImmPtlChunkTracking;
import qouteall.imm_ptl.core.chunk_loading.ImmPtlClientChunkMap;
import qouteall.imm_ptl.core.network.PacketRedirection;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.render.PortalViewState;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;

import javax.imageio.ImageIO;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

/** An actual previously absent chunk delivered by the normal portal watch. */
public final class ChunkArrivalReplaySmokeCheck {
    private static final int X = 1040;
    private static final int CX = X >> 4;
    private static final long CHUNK = ChunkPos.pack(CX, 0);
    private static final BlockPos MARKER = new BlockPos(X + 1, 201, 13);
    private static final long SECTION = SectionPos.of(MARKER).asLong();
    private static final RuntimeException SENTINEL = new RuntimeException("phase14 actual chunk arrival 65,0 extraction sentinel");
    private static final List<String> events = new CopyOnWriteArrayList<>();
    private static final List<UUID> chain = new ArrayList<>();
    private static volatile boolean active, armed, injected, failedCapture, nextCapture;
    private static volatile int sent, received;
    private static Throwable problem;
    private static UUID root, child;
    private static Path output;
    private static PortalViewState failedView, originalView;
    private static boolean failedFrame, nextFrame, firstRecovery, consumed, replayArrival;
    private static int extractions, failedInvocation, claimIndex, recoveryFrames = -1;

    static void runIfEnabled(ClientGameTestContext context, TestSingleplayerContext world,
                             UUID rootId, UUID childId, Path directory, int timeout) {
        if (!Boolean.getBoolean("immptl.clientSmoke.chunkArrivalReplay")) return;
        output = directory; root = rootId; child = childId;
        try {
            context.runOnClient(client -> {
                require(!map(client.level).isChunkLoaded(CX, 0), "arrival fixture chunk already present");
                originalView = childView(client);
                require(!loaded(originalView), "arrival fixture graph already records target");
                events.add("baseline absent chunk=" + CHUNK + "; ClientLevel=" + System.identityHashCode(client.level)
                    + "; existingExtractor=" + System.identityHashCode(originalView.extractor));
            });
            // Prepare server data before exposing the destination. No packet/tracking helper.
            world.getServer().runOnServer(server -> {
                require(ImmPtlChunkTracking.getWatchRecordForChunk(Level.OVERWORLD, CX, 0) == null,
                    "distant target already has watch records");
                for (int x = X - 4; x <= X + 4; x++) for (int y = 198; y <= 206; y++) {
                    server.overworld().setBlockAndUpdate(new BlockPos(x, y, 13),
                        Blocks.CONCRETE.pick(x < X ? DyeColor.BLUE : DyeColor.CYAN).defaultBlockState());
                    server.overworld().setBlockAndUpdate(new BlockPos(x, y, 14), Blocks.SEA_LANTERN.defaultBlockState());
                }
                events.add("server prepared distinct cyan wall; marker=" + MARKER + "; chunk=" + CHUNK + "; section=" + SECTION);
            });
            context.waitTicks(30);
            context.runOnClient(client -> {
                require(!map(client.level).isChunkLoaded(CX, 0) && !loaded(originalView), "server preparation loaded client target");
                active = true; armed = true;
            });
            image(context, "baseline", false);
            route(world, X);
            context.waitFor(client -> problem != null || injected && failedCapture && nextCapture, timeout);
            context.runOnClient(client -> { if (problem != null) throw new AssertionError("arrival observation", problem); });
            // Recovery is exclusively subsequent automatic extractions. No second packet.
            context.waitTicks(80);
            image(context, "recovered", true);
            context.runOnClient(client -> {
                require(sent == 1 && received == 1, "arrival recovery received duplicate target packet");
                require(failedView == originalView && PortalViewState.liveViews().contains(failedView), "recovery replaced live owner");
                require(consumed && loaded(failedView), "ordinary graph did not process target arrival");
            });
            events.add("PASS: real arrival recovered; replayArrival=" + replayArrival + "; sent=1; received=1");
            // Normal watch expiry and reuse, without failure in either removal.
            route(world, 32);
            context.waitFor(client -> !map(client.level).isChunkLoaded(CX, 0), timeout);
            context.waitTicks(20);
            image(context, "removed", false);
            context.runOnClient(client -> require(!loaded(failedView), "normal removal left target in graph"));
            route(world, X);
            context.waitFor(client -> map(client.level).isChunkLoaded(CX, 0), timeout);
            context.waitTicks(80);
            image(context, "reused", true);
            context.runOnClient(client -> require(sent == 2 && received == 2 && loaded(failedView), "ordinary arrival reuse history changed"));
            route(world, 32);
            context.waitFor(client -> !map(client.level).isChunkLoaded(CX, 0), timeout);
            context.waitTicks(20);
            image(context, "removed-again", false);
            context.runOnClient(client -> require(!loaded(failedView), "second normal removal left stale graph"));
            events.add("PASS: normal watch expiry/reuse/expiry; no removal failure contract claimed");
        } finally {
            context.runOnClient(client -> { active = false; armed = false; persist(); });
            route(world, 32);
            context.waitFor(client -> find(ClientWorldLoader.getWorld(Level.NETHER), child).getDestPos().x == 32.5, timeout);
            context.waitTicks(40);
        }
        System.out.println("ImmPtl actual chunk-arrival replay passed");
    }

    private static void route(TestSingleplayerContext world, int x) {
        world.getServer().runOnServer(server -> {
            Portal portal = (Portal) server.getLevel(Level.NETHER).getEntity(child);
            require(portal != null, "server child portal missing");
            portal.getDefaultAnimation().durationTicks = 0;
            portal.setDestination(new Vec3(x + .5, 202, 8.5));
            portal.reloadAndSyncToClient();
            events.add("server ordinary portal destination sync; UUID=" + child + "; destination=" + portal.getDestPos()); persist();
        });
    }

    public static void serverPacket(ServerGamePacketListenerImpl listener, Packet<?> packet) {
        if (!active || !(packet instanceof ClientboundLevelChunkWithLightPacket p) || p.getX() != CX || p.getZ() != 0
            || PacketRedirection.getForceRedirectDimension() != Level.OVERWORLD) return;
        var watch = ImmPtlChunkTracking.getWatchRecordForChunk(Level.OVERWORLD, CX, 0);
        require(watch != null && watch.get(listener.player) != null && watch.get(listener.player).isLoadedToPlayer
            && listener.player.level().dimension() == Level.OVERWORLD, "arrival lacks ordinary loaded player watch");
        require(listener.player.level().getBlockState(MARKER).is(Blocks.CONCRETE.pick(DyeColor.CYAN)), "server marker missing");
        sent++;
        events.add("server ordinary ClientboundLevelChunkWithLightPacket identity=" + System.identityHashCode(packet)
            + "; chunk=" + CX + ",0; player=" + listener.player.getUUID() + "; loadedWatch=true; sent=" + sent); persist();
    }

    public static void beforePacket(ClientLevel level, ClientboundLevelChunkWithLightPacket packet) {
        if (!packet(level, packet)) return;
        require(!map(level).isChunkLoaded(CX, 0), "target packet is replacement, not actual arrival");
        events.add("before actual updateLevelChunk; packet=" + System.identityHashCode(packet) + "; absent=true; ClientLevel="
            + System.identityHashCode(level)); persist();
    }

    public static void received(ClientLevel level, ClientboundLevelChunkWithLightPacket packet) {
        if (!packet(level, packet)) return;
        require(map(level).isChunkLoaded(CX, 0) && level.getBlockState(MARKER).is(Blocks.CONCRETE.pick(DyeColor.CYAN)),
            "real packet did not install actual cyan marker chunk");
        require(!level.getChunk(CX, 0).getSections()[level.getSectionIndex(MARKER.getY())].hasOnlyAir(), "arrival section empty");
        received++;
        events.add("received actual packet=" + System.identityHashCode(packet) + "; chunkObject=" + System.identityHashCode(level.getChunk(CX, 0))
            + "; section=" + SECTION + "; received=" + received + "; actualViewWritableArrivals=" + tracking(originalView.extractor).addedLoadedChunks()); persist();
    }

    private static boolean packet(ClientLevel level, ClientboundLevelChunkWithLightPacket packet) {
        return active && level.dimension() == Level.OVERWORLD && packet.getX() == CX && packet.getZ() == 0;
    }

    public static void automatic(Runnable original) {
        if (!active) { original.run(); return; }
        Object[] before = PortalViewSmokeCheck.owners(Minecraft.getInstance());
        try { original.run(); }
        catch (RuntimeException failure) {
            if (failure != SENTINEL) throw failure;
            require(injected && SENTINEL.getSuppressed().length == 0, "arrival sentinel propagation changed");
            failedFrame = true; firstRecovery = true; recoveryFrames = 0;
            events.add("exact arrival sentinel reached automatic root; production scopes unwound");
        } finally { restored(before); require(chain.isEmpty(), "arrival UUID chain survived unwind"); persist(); }
    }

    public static void scope(UUID portal, Runnable original) {
        if (!active) { original.run(); return; }
        chain.add(portal); Object[] before = PortalViewSmokeCheck.owners(Minecraft.getInstance());
        try { original.run(); } finally { restored(before); chain.removeLast(); }
    }

    public static void extraction(LevelExtractor extractor, Runnable original) {
        if (!target()) { original.run(); return; }
        extractions++; claimIndex = (int) read(tracking(extractor), "updatingSetsIndex");
        if (firstRecovery) {
            firstRecovery = false; nextFrame = true;
            require(extractor == failedView.extractor && extractions == failedInvocation + 1, "arrival recovery changed owner/invocation");
            events.add("next ordinary extraction=" + extractions + "; writableArrivals=" + tracking(extractor).addedLoadedChunks()
                + "; graphLoaded=" + loaded(failedView) + "; sent=" + sent + "; received=" + received);
        }
        original.run();
        if (nextFrame) {
            replayArrival = originalView.state.chunkLoadingRenderState.addedLoadedChunks.contains(CHUNK);
            events.add("next automatic extraction returned; replayArrival=" + replayArrival); persist();
        }
    }

    public static void claimed(LevelExtractor extractor) {
        if (!target() || !armed || received != 1) return;
        var client = Minecraft.getInstance(); var view = originalView; var state = view.state.chunkLoadingRenderState;
        if (!state.addedLoadedChunks.contains(CHUNK)) return;
        var tracking = tracking(extractor); var buffers = (LongOpenHashSet[]) read(tracking, "addedLoadedChunks");
        require(view.extractor == extractor && client.levelExtractor == extractor && client.level == view.world
            && view.state == client.gameRenderer.gameRenderState().levelRenderState && WorldRenderInfo.getRenderingLayer() == 2,
            "arrival claim lacks real owner/world/depth/state");
        require(Math.abs(view.state.cameraRenderState.pos.x - X - .5) < .01, "arrival claimed before ordinary portal route was visible");
        require(state.addedLoadedChunks == buffers[claimIndex] && claimIndex != (int) read(tracking, "updatingSetsIndex")
            && !tracking.addedLoadedChunks().contains(CHUNK), "production did not claim and flip actual arrivals");
        require(!loaded(view) && !state.removedLoadedChunks.contains(CHUNK) && !state.removedEmptySections.contains(SECTION)
            && !state.addedEmptySections.contains(SECTION) && view.state.sectionUpdateRenderStates.isEmpty(),
            "selected arrival mixed with target emptiness/dirty-section transition");
        armed = false; injected = true; failedView = view; failedInvocation = extractions;
        events.add("INJECT AFTER actual arrival claim/flip; invocation=" + extractions + "; chain=" + chain
            + "; ClientLevel=" + System.identityHashCode(view.world) + "; extractor=" + System.identityHashCode(extractor)
            + "; chunk=" + System.identityHashCode(view.world.getChunk(CX, 0)) + "; section=" + SECTION
            + "; claimedIndex=" + claimIndex + "; writableIndex=" + read(tracking, "updatingSetsIndex")
            + "; claimedArrivals=" + state.addedLoadedChunks + "; writableArrivals=" + tracking.addedLoadedChunks()
            + "; addedEmpty=" + state.addedEmptySections + "; removedEmpty=" + state.removedEmptySections
            + "; removedChunks=" + state.removedLoadedChunks + "; graphLoaded=false; sectionUpdates=0; sent=" + sent + "; received=" + received);
        events.add("injectionStack=" + StackWalker.getInstance().walk(f -> f.limit(40).map(Object::toString).toList()));
        persist(); throw SENTINEL;
    }

    public static void graphUpdated(SectionOcclusionGraph graph, ChunkLoadingRenderState state) {
        if (!active || failedView == null || graph != failedView.renderer.sectionOcclusionGraph() || consumed) return;
        if (state.addedLoadedChunks.contains(CHUNK) || loaded(failedView)) {
            require(loaded(failedView), "actual graph ignored claimed arrival"); consumed = true;
            events.add("ordinary SectionOcclusionGraph.update; addedChunks=" + state.addedLoadedChunks
                + "; loadedExpected=" + state.loadedExpectedChunks + "; graphLoaded=true; invocation=" + extractions); persist();
        }
    }

    public static void composite() {
        if (!active || !failedFrame && !nextFrame && !(recoveryFrames >= 1 && recoveryFrames < 5)) return;
        boolean failure = failedFrame; int frame = failure ? 0 : ++recoveryFrames;
        failedFrame = false; nextFrame = false;
        Path file = output.resolve("chunk-arrival-" + (failure ? "failed-frame" : "recovery-frame-" + frame) + ".png");
        Screenshot.takeScreenshot(Minecraft.getInstance().gameRenderer.mainRenderTarget(), image -> {
            try (image) {
                image.writeToFile(file); int count = cyan(file); events.add(file.getFileName() + "; cyan=" + count);
                if (failure) { require(count <= 20, "failed arrival published stale/partial marker"); failedCapture = true; }
                else nextCapture = true;
                persist();
            } catch (Throwable error) { problem = error; }
        });
    }

    private static boolean target() { return active && chain.equals(List.of(root, child)); }
    private static PortalViewState childView(Minecraft client) {
        return PortalViewState.liveViews().stream().filter(v -> v.world == client.level && v.state.cameraRenderState.pos.x > 32
            && v.state.cameraRenderState.pos.x < 33).findFirst().orElseThrow();
    }
    private static Portal find(ClientLevel level, UUID id) {
        for (var entity : level.entitiesForRendering()) if (entity instanceof Portal p && p.getUUID().equals(id)) return p;
        throw new AssertionError("live child portal absent");
    }
    private static ImmPtlClientChunkMap map(ClientLevel level) { return (ImmPtlClientChunkMap) level.getChunkSource(); }
    @SuppressWarnings("unchecked")
    private static ImmPtlClientChunkMap.UpdateTracking tracking(LevelExtractor extractor) {
        var subscriptions = (Map<LevelExtractor, ImmPtlClientChunkMap.UpdateTracking>) read(originalView.world.getChunkSource(), "viewTracking");
        var value = subscriptions.get(extractor); require(value != null, "actual arrival subscription absent"); return value;
    }
    private static boolean loaded(PortalViewState view) { return ((LongOpenHashSet) read(view.renderer.sectionOcclusionGraph(), "loadedChunks")).contains(CHUNK); }
    private static void restored(Object[] before) {
        Object[] after = PortalViewSmokeCheck.owners(Minecraft.getInstance());
        for (int i = 0; i < before.length; i++) require(before[i] == after[i], "arrival owner failed to restore " + i);
    }
    private static void image(ClientGameTestContext context, String name, boolean expected) {
        Path file = context.takeScreenshot(TestScreenshotOptions.of("chunk-arrival-" + name).disableCounterPrefix()
            .withDestinationDir(output).withSize(960, 540));
        int count = cyan(file); events.add(name + "; cyan=" + count + "; sent=" + sent + "; received=" + received); persist();
        require(expected ? count >= 100 : count <= 20, "chunk-arrival " + name + " game-image regression: cyan=" + count);
    }
    private static int cyan(Path file) {
        try {
            var image = ImageIO.read(file.toFile()); int count = 0;
            for (int y = 275; y < 318; y++) for (int x = 432; x < 528; x++) {
                int rgb = image.getRGB(x, y), r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
                if (g > 40 && b > 40 && g > r * 1.7 && b > r * 1.5) count++;
            }
            return count;
        } catch (java.io.IOException error) { throw new AssertionError(error); }
    }
    static void assertCleanedUp(ClientGameTestContext context) {
        if (failedView == null) return;
        context.runOnClient(client -> require(read(failedView.extractor, "level") == null && failedView.renderer.viewArea() == null
            && failedView.renderer.sectionRenderDispatcher() == null && failedView.lightmap.getTextureView().isClosed(), "arrival owner survived disconnect"));
        events.add("PASS: arrival owner detached on disconnect"); persist();
        System.out.println("ImmPtl chunk-arrival replay disconnect cleanup passed");
    }
    private static Object read(Object owner, String name) { return PortalViewSmokeCheck.readField(owner, name); }
    private static synchronized void persist() {
        if (output == null) return;
        try { Files.writeString(output.resolve("chunk-arrival-replay-report.txt"), String.join("\n", events) + "\n"); }
        catch (java.io.IOException error) { throw new AssertionError(error); }
    }
    private static void require(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
