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
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundForgetLevelChunkPacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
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

/** Actual watched chunk removal; graph membership is the recovery oracle after retargeting. */
public final class ChunkRemovalReplaySmokeCheck {
    private static final int X = 1296, CX = X >> 4;
    private static final long CHUNK = ChunkPos.pack(CX, 0);
    private static final BlockPos MARKER = new BlockPos(X + 1, 201, 13);
    private static final RuntimeException SENTINEL = new RuntimeException("phase15 actual chunk removal 81,0 extraction sentinel");
    private static final List<String> events = new CopyOnWriteArrayList<>();
    private static final List<UUID> chain = new ArrayList<>();
    private static volatile boolean active, armed, injected, failedCapture, nextCapture;
    private static volatile int sent, received, arrivals;
    private static Throwable problem;
    private static UUID root, child;
    private static Path output;
    private static PortalViewState view;
    private static LevelChunk markerChunk;
    private static boolean failedFrame, nextFrame, firstRecovery, consumed, replayRemoval;
    private static int extractions, failedInvocation, claimIndex, recoveryFrames = -1;

    static void runIfEnabled(ClientGameTestContext context, TestSingleplayerContext world,
                             UUID rootId, UUID childId, Path directory, int timeout) {
        if (!Boolean.getBoolean("immptl.clientSmoke.chunkRemovalReplay")) return;
        output = directory; root = rootId; child = childId;
        try {
            context.runOnClient(client -> {
                require(!map(client.level).isChunkLoaded(CX, 0), "removal fixture target already loaded");
                view = PortalViewState.liveViews().stream().filter(v -> v.world == client.level
                    && v.state.cameraRenderState.pos.x > 32 && v.state.cameraRenderState.pos.x < 33).findFirst().orElseThrow();
                require(!loaded(), "removal fixture graph already contains target");
            });
            world.getServer().runOnServer(server -> {
                require(ImmPtlChunkTracking.getWatchRecordForChunk(Level.OVERWORLD, CX, 0) == null, "target already watched");
                for (int x = X - 4; x <= X + 4; x++) for (int y = 198; y <= 206; y++) {
                    server.overworld().setBlockAndUpdate(new BlockPos(x, y, 13),
                        Blocks.CONCRETE.pick(x < X ? DyeColor.BLUE : DyeColor.CYAN).defaultBlockState());
                    server.overworld().setBlockAndUpdate(new BlockPos(x, y, 14), Blocks.SEA_LANTERN.defaultBlockState());
                }
            });
            context.runOnClient(client -> active = true);
            route(world, X);
            context.waitFor(client -> map(client.level).isChunkLoaded(CX, 0) && loaded(), timeout);
            context.waitTicks(80);
            image(context, "present", true);
            context.runOnClient(client -> {
                markerChunk = view.world.getChunk(CX, 0);
                require(arrivals == 1 && loaded() && PortalViewState.liveViews().contains(view)
                    && markerChunk.getBlockState(MARKER).is(Blocks.CONCRETE.pick(DyeColor.CYAN)), "target not present in actual view");
                events.add("PRE-REMOVAL visible actual marker; chunk=" + CHUNK + "; chunkObject=" + System.identityHashCode(markerChunk)
                    + "; world=" + System.identityHashCode(view.world) + "; extractor=" + System.identityHashCode(view.extractor)
                    + "; subscription=" + System.identityHashCode(tracking(view.extractor)) + "; graphLoaded=true; camera=" + view.state.cameraRenderState.pos);
                armed = true; persist();
            });
            route(world, 32);
            context.waitFor(client -> problem != null || injected && failedCapture && nextCapture, timeout);
            context.runOnClient(client -> { if (problem != null) throw new AssertionError("removal observation", problem); });
            // No packet, invalidation, reload, FOV change or direct extraction during recovery.
            context.waitTicks(80);
            image(context, "recovered", false);
            context.runOnClient(client -> {
                events.add("settled recovery; graphLoaded=" + loaded() + "; consumed=" + consumed + "; replayRemoval=" + replayRemoval
                    + "; sent=" + sent + "; received=" + received + "; arrivals=" + arrivals); persist();
                require(sent == 1 && received == 1 && arrivals == 1 && !map(view.world).isChunkLoaded(CX, 0), "recovery packet history changed");
                require(!loaded() && consumed, "chunk-removal recovery retained stale graph membership after 80 ordinary ticks");
            });
            events.add("PASS: actual removal replay recovered matching graph without second forget/arrival");
            route(world, X);
            context.waitFor(client -> map(client.level).isChunkLoaded(CX, 0) && loaded(), timeout);
            context.waitTicks(80);
            image(context, "reused", true);
            context.runOnClient(client -> require(arrivals == 2 && PortalViewState.liveViews().contains(view), "normal reuse replaced owner/history"));
            route(world, 32);
            context.waitFor(client -> !map(client.level).isChunkLoaded(CX, 0), timeout);
            context.waitTicks(20);
            image(context, "removed-again", false);
            context.runOnClient(client -> require(!loaded() && sent == 2 && received == 2, "normal removal/reuse left stale membership"));
            events.add("PASS: normal arrival reuse and second ordinary watch-expiry removal");
        } finally {
            context.runOnClient(client -> { active = false; armed = false; persist(); });
            route(world, 32);
            context.waitTicks(40);
        }
        System.out.println("ImmPtl actual chunk-removal replay passed");
    }

    private static void route(TestSingleplayerContext world, int x) {
        world.getServer().runOnServer(server -> {
            Portal portal = (Portal) server.getLevel(Level.NETHER).getEntity(child);
            require(portal != null, "server child missing");
            portal.getDefaultAnimation().durationTicks = 0;
            portal.setDestination(new Vec3(x + .5, 202, 8.5));
            portal.reloadAndSyncToClient();
            events.add("server ordinary destination sync; root=" + root + "; child=" + child + "; destination=" + portal.getDestPos()); persist();
        });
    }

    public static void serverPacket(ServerGamePacketListenerImpl listener, Packet<?> packet) {
        if (!active || !(packet instanceof ClientboundCustomPayloadPacket cp) || !(cp.payload() instanceof PacketRedirection.Payload payload)
            || payload.dimensionIntId() != 0 || !(payload.packet() instanceof ClientboundForgetLevelChunkPacket p) || p.pos().pack() != CHUNK) return;
        var watch = ImmPtlChunkTracking.getWatchRecordForChunk(Level.OVERWORLD, CX, 0);
        require(watch != null && watch.get(listener.player) != null && watch.get(listener.player).isLoadedToPlayer
            && watch.get(listener.player).isValid && listener.player.level().dimension() == Level.OVERWORLD, "forget lacks ordinary loaded watch");
        var stack = StackWalker.getInstance().walk(f -> f.limit(35).map(Object::toString).toList());
        require(stack.stream().anyMatch(s -> s.contains("ImmPtlChunkTracking.purge")), "forget did not come from watch expiry");
        sent++;
        events.add("server ordinary send redirected forget; wrapper=" + System.identityHashCode(packet) + "; packet=" + System.identityHashCode(p)
            + "; chunk=" + p.pos() + "; dimensionId=" + payload.dimensionIntId() + "; watch=" + watch.get(listener.player)
            + "; sent=" + sent + "; stack=" + stack); persist();
    }

    public static void beforePacket(ClientLevel level, ClientboundForgetLevelChunkPacket packet) {
        if (!packet(level, packet)) return;
        require(map(level).isChunkLoaded(CX, 0) && loaded() && level.getChunk(CX, 0) == markerChunk,
            "real forget target was not previously loaded in the actual selected graph");
        events.add("before actual ClientChunkCache.drop; forget=" + System.identityHashCode(packet) + "; world=" + System.identityHashCode(level)
            + "; chunkObject=" + System.identityHashCode(markerChunk) + "; graphLoaded=true; writableRemovals=" + tracking(view.extractor).removedLoadedChunks()); persist();
    }
    public static void received(ClientLevel level, ClientboundForgetLevelChunkPacket packet) {
        if (!packet(level, packet)) return;
        require(!map(level).isChunkLoaded(CX, 0) && tracking(view.extractor).removedLoadedChunks().contains(CHUNK), "actual drop did not publish removal");
        received++;
        events.add("after actual handleForgetLevelChunk; forget=" + System.identityHashCode(packet) + "; received=" + received
            + "; actualWritableRemovals=" + tracking(view.extractor).removedLoadedChunks() + "; graphLoaded=" + loaded()); persist();
    }
    public static void arrival(ClientLevel level, ClientboundLevelChunkWithLightPacket packet) {
        if (!active || level != view.world || packet.getX() != CX || packet.getZ() != 0) return;
        arrivals++; markerChunk = level.getChunk(CX, 0);
        events.add("ordinary target arrival=" + arrivals + "; chunkObject=" + System.identityHashCode(markerChunk)); persist();
    }
    private static boolean packet(ClientLevel level, ClientboundForgetLevelChunkPacket packet) { return active && level == view.world && packet.pos().pack() == CHUNK; }

    public static void automatic(Runnable original) {
        if (!active) { original.run(); return; }
        Object[] before = PortalViewSmokeCheck.owners(Minecraft.getInstance());
        try { original.run(); }
        catch (RuntimeException failure) {
            if (failure != SENTINEL) throw failure;
            require(injected && SENTINEL.getSuppressed().length == 0, "removal sentinel propagation changed");
            failedFrame = true; firstRecovery = true; recoveryFrames = 0;
            events.add("exact removal sentinel reached automatic root; both production scopes unwound");
        } finally { restored(before); require(chain.isEmpty(), "removal chain survived unwind"); persist(); }
    }
    public static void scope(UUID portal, Runnable original) {
        if (!active) { original.run(); return; }
        chain.add(portal); Object[] before = PortalViewSmokeCheck.owners(Minecraft.getInstance());
        try { original.run(); } finally { restored(before); chain.removeLast(); }
    }
    public static void extraction(LevelExtractor extractor, Runnable original) {
        if (!target()) { original.run(); return; }
        require(extractor == view.extractor, "actual subscription owner changed");
        extractions++; claimIndex = (int) read(tracking(extractor), "updatingSetsIndex");
        if (firstRecovery) {
            firstRecovery = false; nextFrame = true;
            require(extractions == failedInvocation + 1, "recovery skipped actual extraction");
            events.add("next ordinary extraction=" + extractions + "; writableRemovals=" + tracking(extractor).removedLoadedChunks()
                + "; graphLoaded=" + loaded() + "; sent=" + sent + "; received=" + received);
        }
        original.run();
        if (nextFrame) { replayRemoval = view.state.chunkLoadingRenderState.removedLoadedChunks.contains(CHUNK);
            events.add("next automatic extraction returned; replayRemoval=" + replayRemoval); persist(); }
    }
    public static void claimed(LevelExtractor extractor) {
        if (!target() || !armed || received != 1) return;
        var client = Minecraft.getInstance(); var state = view.state.chunkLoadingRenderState;
        if (!state.removedLoadedChunks.contains(CHUNK)) return;
        var tracking = tracking(extractor); var buffers = (LongOpenHashSet[]) read(tracking, "removedLoadedChunks");
        require(view.extractor == extractor && client.levelExtractor == extractor && client.level == view.world
            && view.renderer == client.levelRenderer && view.state == client.gameRenderer.gameRenderState().levelRenderState
            && WorldRenderInfo.getRenderingLayer() == 2, "removal claim lacks actual world/renderer/extractor/state/depth");
        require(Math.abs(view.state.cameraRenderState.pos.x - 32.5) < .01, "ordinary retarget not visible");
        require(state.removedLoadedChunks == buffers[claimIndex] && claimIndex != (int) read(tracking, "updatingSetsIndex")
            && !tracking.removedLoadedChunks().contains(CHUNK), "production did not claim/flip actual removal generation");
        require(loaded() && !map(view.world).isChunkLoaded(CX, 0) && !state.addedLoadedChunks.contains(CHUNK)
            && view.state.sectionUpdateRenderStates.isEmpty(), "removal mixed with arrival or occurred after dirty claim/graph consumption");
        armed = false; injected = true; failedInvocation = extractions;
        events.add("INJECT AFTER real removal claim/flip; invocation=" + extractions + "; chain=" + chain
            + "; world=" + System.identityHashCode(view.world) + "; extractor=" + System.identityHashCode(extractor)
            + "; subscription=" + System.identityHashCode(tracking) + "; removedChunkObject=" + System.identityHashCode(markerChunk)
            + "; claimedIndex=" + claimIndex + "; writableIndex=" + read(tracking, "updatingSetsIndex")
            + "; claimedRemovals=" + state.removedLoadedChunks + "; writableRemovals=" + tracking.removedLoadedChunks()
            + "; addedChunks=" + state.addedLoadedChunks + "; removedEmpty=" + state.removedEmptySections
            + "; graphLoaded=true; sectionUpdates=0; sent=" + sent + "; received=" + received + "; arrivals=" + arrivals);
        events.add("injectionStack=" + StackWalker.getInstance().walk(f -> f.limit(40).map(Object::toString).toList()));
        persist(); throw SENTINEL;
    }
    public static void graphUpdated(SectionOcclusionGraph graph, ChunkLoadingRenderState state) {
        if (!active || !injected || consumed || graph != view.renderer.sectionOcclusionGraph()) return;
        if (state.removedLoadedChunks.contains(CHUNK)) {
            require(!loaded() && extractions == failedInvocation + 1, "removal must leave graph membership synchronously at next ordinary update");
            consumed = true; events.add("ordinary graph.update consumed actual replay; invocation=" + extractions
                + "; removed=" + state.removedLoadedChunks + "; graphLoaded=false; sent=" + sent + "; received=" + received); persist();
        }
    }
    public static void composite() {
        if (!active || !failedFrame && !nextFrame && !(recoveryFrames >= 1 && recoveryFrames < 5)) return;
        boolean failure = failedFrame; int frame = failure ? 0 : ++recoveryFrames;
        failedFrame = false; nextFrame = false;
        Path file = output.resolve("chunk-removal-" + (failure ? "failed-frame" : "recovery-frame-" + frame) + ".png");
        Screenshot.takeScreenshot(Minecraft.getInstance().gameRenderer.mainRenderTarget(), image -> {
            try (image) { image.writeToFile(file); events.add(file.getFileName() + "; cyan=" + cyan(file) + "; graphLoaded=" + loaded());
                if (failure) failedCapture = true; else nextCapture = true; persist(); }
            catch (Throwable error) { problem = error; }
        });
    }
    private static boolean target() { return active && chain.equals(List.of(root, child)); }
    private static ImmPtlClientChunkMap map(ClientLevel level) { return (ImmPtlClientChunkMap) level.getChunkSource(); }
    @SuppressWarnings("unchecked")
    private static ImmPtlClientChunkMap.UpdateTracking tracking(LevelExtractor extractor) {
        var subscriptions = (Map<LevelExtractor, ImmPtlClientChunkMap.UpdateTracking>) read(view.world.getChunkSource(), "viewTracking");
        var value = subscriptions.get(extractor); require(value != null, "actual removal subscription absent"); return value;
    }
    private static boolean loaded() { return ((LongOpenHashSet) read(view.renderer.sectionOcclusionGraph(), "loadedChunks")).contains(CHUNK); }
    private static void restored(Object[] before) {
        Object[] after = PortalViewSmokeCheck.owners(Minecraft.getInstance());
        for (int i = 0; i < before.length; i++) require(before[i] == after[i], "removal owner failed to restore " + i);
    }
    private static void image(ClientGameTestContext context, String name, boolean expected) {
        Path file = context.takeScreenshot(TestScreenshotOptions.of("chunk-removal-" + name).disableCounterPrefix().withDestinationDir(output).withSize(960, 540));
        int count = cyan(file); events.add(name + "; cyan=" + count + "; graphLoaded=" + loaded() + "; sent=" + sent + "; received=" + received); persist();
        require(expected ? count >= 100 : count <= 20, "chunk-removal " + name + " game-image regression: cyan=" + count);
    }
    private static int cyan(Path file) {
        try { var image = ImageIO.read(file.toFile()); int count = 0;
            for (int y = 275; y < 318; y++) for (int x = 432; x < 528; x++) {
                int rgb = image.getRGB(x, y), r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
                if (g > 40 && b > 40 && g > r * 1.7 && b > r * 1.5) count++;
            } return count;
        } catch (java.io.IOException error) { throw new AssertionError(error); }
    }
    static void assertCleanedUp(ClientGameTestContext context) {
        if (view == null) return;
        context.runOnClient(client -> require(read(view.extractor, "level") == null && view.renderer.viewArea() == null
            && view.renderer.sectionRenderDispatcher() == null && view.lightmap.getTextureView().isClosed(), "removal owner survived disconnect"));
        events.add("PASS: removal owner detached on disconnect"); persist();
        System.out.println("ImmPtl chunk-removal replay disconnect cleanup passed");
    }
    private static Object read(Object owner, String name) { return PortalViewSmokeCheck.readField(owner, name); }
    private static synchronized void persist() {
        if (output == null) return;
        try { Files.writeString(output.resolve("chunk-removal-replay-report.txt"), String.join("\n", events) + "\n"); }
        catch (java.io.IOException error) { throw new AssertionError(error); }
    }
    private static void require(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
