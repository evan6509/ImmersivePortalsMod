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
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import qouteall.imm_ptl.core.chunk_loading.ImmPtlChunkTracking;
import qouteall.imm_ptl.core.chunk_loading.ImmPtlClientChunkMap;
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

/** A real empty -> nonempty section notification lost after its extraction handoff. */
public final class ChunkSetReplaySmokeCheck {
    private static final BlockPos MARKER = new BlockPos(33, 201, 13);
    private static final long SECTION = SectionPos.of(MARKER).asLong();
    private static final RuntimeException SENTINEL = new RuntimeException("phase13 removed-empty-section 2,12,0 extraction sentinel");
    private static final List<String> events = new CopyOnWriteArrayList<>();
    private static final List<UUID> chain = new ArrayList<>();
    private static final List<PortalViewState> saved = new ArrayList<>();
    private static volatile boolean active, armed, injected, failedCapture, nextCapture;
    private static volatile int sent, received, replacementPackets;
    private static Throwable problem;
    private static UUID root, child;
    private static Path output;
    private static boolean failedFrame, nextFrame, firstRecovery;
    private static int extractions, failedInvocation, claimIndex, recoveryFrames = -1;
    private static boolean replayTransition, consumed;
    private static PortalViewState failedView;

    static void runIfEnabled(ClientGameTestContext context, TestSingleplayerContext world,
                             UUID rootId, UUID childId, Path directory, int timeout) {
        if (!Boolean.getBoolean("immptl.clientSmoke.chunkSetReplay")) return;
        output = directory; root = rootId; child = childId;
        int originalFov = context.computeOnClient(client -> client.options.fov().get());
        try {
            // Remove only this fixture's right half wall and its lights. No tracking-set writes.
            world.getServer().runOnServer(server -> wall(server.overworld(), false));
            context.waitFor(client -> empty(client.level), timeout);
            context.waitTicks(40);
            // Added emptiness does not evict an old octree node. A normal FOV change
            // triggers the source's asynchronous full graph rebuild before arming.
            context.runOnClient(client -> client.options.fov().set(originalFov == 110 ? 109 : originalFov + 1));
            context.waitTicks(20);
            context.runOnClient(client -> client.options.fov().set(originalFov));
            context.waitFor(client -> graphEmpty(childView(client)) && childView(client).renderer.visibleSections().stream()
                .noneMatch(s -> s.getSectionNode() == SECTION), timeout);
            context.runOnClient(client -> {
                require(client.level.dimension() == Level.OVERWORLD && client.getConnection().getLevel() == client.level,
                    "physical receiver must remain home");
                var view = childView(client);
                require(graphEmpty(view) && view.renderer.visibleSections().stream().noneMatch(s -> s.getSectionNode() == SECTION),
                    "target was not genuinely empty and excluded by the live destination graph");
                events.add("baseline actual empty section=" + SECTION + "; graphEmpty=true; visible=false; ClientLevel="
                    + System.identityHashCode(view.world) + "; chunk=" + System.identityHashCode(view.world.getChunk(2, 0)));
                active = true;
            });
            image(context, "baseline", false);
            context.runOnClient(client -> armed = true);
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                var watch = ImmPtlChunkTracking.getWatchRecordForChunk(Level.OVERWORLD, 2, 0);
                require(player.level() == server.overworld() && watch != null && watch.values().stream()
                    .anyMatch(r -> r.player == player && r.isLoadedToPlayer), "destination chunk lacks ordinary loaded watch");
                require(empty(server.overworld()), "server marker section was not empty");
                require(server.overworld().setBlockAndUpdate(MARKER, Blocks.CONCRETE.pick(DyeColor.CYAN).defaultBlockState()),
                    "server did not place marker");
                events.add("server AIR -> CYAN; pos=" + MARKER + "; chunk=2,0; section=2,12,0; loadedWatchPlayer=" + player.getUUID());
                persist();
            });
            context.waitFor(client -> problem != null || injected && failedCapture && nextCapture, timeout);
            context.runOnClient(client -> { if (problem != null) throw new AssertionError("chunk-set observation", problem); });
            // Only ordinary automatic frames may recover. No resend, invalidation, cleanup or direct extract.
            context.waitTicks(80);
            image(context, "recovered", true);
            context.runOnClient(client -> {
                require(sent == 1 && received == 1 && replacementPackets == 0, "recovery received a duplicate/replacement packet");
                require(replayTransition && consumed && !graphEmpty(failedView), "next ordinary extraction did not replay membership");
                require(PortalViewState.liveViews().contains(failedView), "recovery replaced the failed owner");
            });
            // Ordinary last-block removal and a second first-block addition reuse the same view.
            for (int generation = 0; generation < 2; generation++) {
                world.getServer().runOnServer(server -> server.overworld().setBlockAndUpdate(MARKER, Blocks.AIR.defaultBlockState()));
                context.waitFor(client -> empty(client.level), timeout);
                context.waitTicks(40);
                image(context, "removed-" + generation, false);
                context.runOnClient(client -> require(graphEmpty(failedView), "last-block removal left stale graph membership"));
                if (generation == 0) {
                    world.getServer().runOnServer(server -> server.overworld().setBlockAndUpdate(MARKER,
                        Blocks.CONCRETE.pick(DyeColor.CYAN).defaultBlockState()));
                    context.waitFor(client -> !empty(client.level), timeout);
                    context.waitTicks(40);
                    image(context, "reused", true);
                    context.runOnClient(client -> require(childView(client) == failedView && sent == 2 && received == 2
                        && replacementPackets == 0 && !graphEmpty(failedView), "reuse changed owner or packet history"));
                }
            }
            events.add("PASS: failed empty-membership removal replay, ordinary removal/reuse/removal; no replacement chunk packet");
        } finally {
            context.runOnClient(client -> { active = false; armed = false; client.options.fov().set(originalFov); persist(); });
            world.getServer().runOnServer(server -> wall(server.overworld(), true));
            context.waitFor(client -> client.level.getBlockState(MARKER).is(Blocks.CONCRETE.pick(DyeColor.BLUE))
                && client.level.getBlockState(new BlockPos(33, 201, 14)).is(Blocks.SEA_LANTERN), timeout);
            context.waitTicks(40);
        }
        System.out.println("ImmPtl failed-extraction empty-section membership replay passed");
    }

    private static void wall(net.minecraft.server.level.ServerLevel level, boolean restore) {
        for (int x = 32; x <= 36; x++) for (int y = 198; y <= 206; y++) {
            level.setBlockAndUpdate(new BlockPos(x, y, 13), restore ? Blocks.CONCRETE.pick(DyeColor.BLUE).defaultBlockState() : Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(new BlockPos(x, y, 14), restore ? Blocks.SEA_LANTERN.defaultBlockState() : Blocks.AIR.defaultBlockState());
        }
    }

    private static boolean empty(Level level) {
        return level.getChunk(2, 0).getSections()[level.getSectionIndex(MARKER.getY())].hasOnlyAir();
    }

    public static void serverPacket(Level level, List<ServerPlayer> players, Packet<?> packet) {
        if (!active || !(packet instanceof ClientboundBlockUpdatePacket p) || !p.getPos().equals(MARKER)
            || !p.getBlockState().is(Blocks.CONCRETE.pick(DyeColor.CYAN))) return;
        require(level.dimension() == Level.OVERWORLD && players.size() == 1, "unexpected server marker recipients");
        sent++;
        events.add("server ordinary ClientboundBlockUpdatePacket identity=" + System.identityHashCode(packet)
            + "; pos=" + p.getPos() + "; state=" + p.getBlockState() + "; recipients=" + players.stream().map(ServerPlayer::getUUID).toList()); persist();
    }

    public static void received(ClientLevel level, ClientboundBlockUpdatePacket packet) {
        if (!active || !packet.getPos().equals(MARKER) || !packet.getBlockState().is(Blocks.CONCRETE.pick(DyeColor.CYAN))) return;
        require(level.dimension() == Level.OVERWORLD && !empty(level) && level.getBlockState(MARKER).equals(packet.getBlockState()),
            "ordinary packet did not change actual section occupancy");
        received++;
        events.add("received ordinary ClientboundBlockUpdatePacket identity=" + System.identityHashCode(packet)
            + "; ClientLevel=" + System.identityHashCode(level) + "; chunk=" + System.identityHashCode(level.getChunk(2, 0))
            + "; section=" + SECTION + "; hasOnlyAir=false; cyanPackets=" + received); persist();
    }

    public static void chunkPacket(ClientLevel level, ClientboundLevelChunkWithLightPacket packet) {
        if (!active || level.dimension() != Level.OVERWORLD || packet.getX() != 2 || packet.getZ() != 0) return;
        replacementPackets++;
        events.add("replacement chunk packet=" + System.identityHashCode(packet)); persist();
    }

    public static void automatic(Runnable original) {
        if (!active) { original.run(); return; }
        Object[] before = PortalViewSmokeCheck.owners(Minecraft.getInstance());
        try { original.run(); }
        catch (RuntimeException failure) {
            if (failure != SENTINEL) throw failure;
            require(injected && SENTINEL.getSuppressed().length == 0, "sentinel propagation changed");
            failedFrame = true; firstRecovery = true; recoveryFrames = 0;
            events.add("exact sentinel reached automatic root; all production scopes unwound");
        } finally {
            restored(before);
            require(chain.isEmpty(), "portal chain survived unwind"); persist();
        }
    }

    public static void scope(UUID portal, Runnable original) {
        if (!active) { original.run(); return; }
        chain.add(portal); Object[] before = PortalViewSmokeCheck.owners(Minecraft.getInstance());
        try { original.run(); }
        finally { restored(before); chain.removeLast(); }
    }

    public static void extraction(LevelExtractor extractor, Runnable original) {
        if (!target()) { original.run(); return; }
        extractions++;
        var tracking = tracking(extractor);
        claimIndex = (int) read(tracking, "updatingSetsIndex");
        if (firstRecovery) {
            firstRecovery = false; nextFrame = true;
            require(extractor == failedView.extractor && extractions == failedInvocation + 1, "recovery not next ordinary extraction");
            events.add("next ordinary extraction invocation=" + extractions + "; sameOwner=true; writableRemoved="
                + tracking.removedEmptySections() + "; graphEmpty=" + graphEmpty(failedView) + "; cyanPackets=" + received);
        }
        original.run();
        if (nextFrame) {
            replayTransition = failedView.state.chunkLoadingRenderState.removedEmptySections.contains(SECTION);
            events.add("next extraction returned; replayRemovedEmpty=" + replayTransition); persist();
        }
    }

    /** AFTER the real flip, before section updates/entities or a destination draw. */
    public static void claimed(LevelExtractor extractor) {
        if (!target() || !armed || received != 1) return;
        var client = Minecraft.getInstance(); var view = childView(client);
        var state = view.state.chunkLoadingRenderState;
        if (!state.removedEmptySections.contains(SECTION)) return;
        var tracking = tracking(extractor);
        var buffers = (LongOpenHashSet[]) read(tracking, "removedEmptySections");
        require(view.extractor == extractor && client.levelExtractor == extractor && view.world == client.level
            && view.state == client.gameRenderer.gameRenderState().levelRenderState && WorldRenderInfo.getRenderingLayer() == 2,
            "claim lacks real destination owner/depth/state");
        require(state.removedEmptySections == buffers[claimIndex] && (int) read(tracking, "updatingSetsIndex") != claimIndex
            && !tracking.removedEmptySections().contains(SECTION), "production did not claim and flip actual subscription buffer");
        require(graphEmpty(view) && !empty(view.world) && view.state.sectionUpdateRenderStates.isEmpty()
            && !state.addedEmptySections.contains(SECTION) && !state.addedLoadedChunks.contains(2L)
            && !state.removedLoadedChunks.contains(2L), "selected event was not exclusively first-block empty-membership removal");
        armed = false; injected = true; failedView = view; failedInvocation = extractions; saved.add(view);
        events.add("INJECT AFTER actual ClientChunkCache.flipUpdateTrackingSets; invocation=" + extractions + "; chain=" + chain
            + "; ClientLevel=" + System.identityHashCode(view.world) + "; extractor=" + System.identityHashCode(extractor)
            + "; chunk=" + System.identityHashCode(view.world.getChunk(2, 0)) + "; section=" + SECTION
            + "; claimedIndex=" + claimIndex + "; writableIndex=" + read(tracking, "updatingSetsIndex")
            + "; addedEmpty=" + state.addedEmptySections + "; removedEmpty=" + state.removedEmptySections
            + "; addedChunks=" + state.addedLoadedChunks + "; removedChunks=" + state.removedLoadedChunks
            + "; graphEmpty=true; sectionUpdates=0; sent=" + sent + "; received=" + received);
        events.add("injectionStack=" + StackWalker.getInstance().walk(f -> f.limit(40).map(Object::toString).toList()));
        persist(); throw SENTINEL;
    }

    public static void graphUpdated(SectionOcclusionGraph graph, ChunkLoadingRenderState state) {
        if (!active || failedView == null || graph != failedView.renderer.sectionOcclusionGraph() || consumed
            || !state.removedEmptySections.contains(SECTION)) return;
        require(!graphEmpty(failedView), "production graph did not consume replayed membership"); consumed = true;
        events.add("ordinary SectionOcclusionGraph.update consumed removedEmpty=" + state.removedEmptySections
            + "; graphEmpty=false; invocation=" + extractions + "; cyanPackets=" + received); persist();
    }

    public static void composite() {
        if (!active || !failedFrame && !nextFrame && !(recoveryFrames >= 1 && recoveryFrames < 4)) return;
        boolean failure = failedFrame; int frame = failure ? 0 : ++recoveryFrames;
        failedFrame = false; nextFrame = false;
        Path file = output.resolve("chunk-set-" + (failure ? "failed-frame" : "recovery-frame-" + frame) + ".png");
        Screenshot.takeScreenshot(Minecraft.getInstance().gameRenderer.mainRenderTarget(), image -> {
            try (image) {
                image.writeToFile(file); int count = cyan(file);
                events.add(file.getFileName() + "; cyan=" + count);
                if (failure) { require(count <= 20, "failed frame published stale/partial marker"); failedCapture = true; }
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
    @SuppressWarnings("unchecked")
    private static ImmPtlClientChunkMap.UpdateTracking tracking(LevelExtractor extractor) {
        var map = (Map<LevelExtractor, ImmPtlClientChunkMap.UpdateTracking>) read(Minecraft.getInstance().level.getChunkSource(), "viewTracking");
        var tracking = map.get(extractor); require(tracking != null, "actual view subscription absent"); return tracking;
    }
    private static boolean graphEmpty(PortalViewState view) {
        return ((LongOpenHashSet) read(view.renderer.sectionOcclusionGraph(), "emptySections")).contains(SECTION);
    }
    private static void restored(Object[] before) {
        Object[] after = PortalViewSmokeCheck.owners(Minecraft.getInstance());
        for (int i = 0; i < before.length; i++) require(before[i] == after[i], "owner did not restore " + i);
    }
    private static void image(ClientGameTestContext context, String name, boolean expected) {
        Path file = context.takeScreenshot(TestScreenshotOptions.of("chunk-set-" + name).disableCounterPrefix()
            .withDestinationDir(output).withSize(960, 540));
        int count = cyan(file); events.add(name + "; cyan=" + count + "; sent=" + sent + "; received=" + received
            + "; replacementPackets=" + replacementPackets); persist();
        require(expected ? count >= 100 : count <= 20, "chunk-set " + name + " game-image regression: cyan=" + count);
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
        if (saved.isEmpty()) return;
        context.runOnClient(client -> {
            for (var view : saved) require(read(view.extractor, "level") == null && view.renderer.viewArea() == null
                && view.renderer.sectionRenderDispatcher() == null && view.lightmap.getTextureView().isClosed(), "chunk-set owner survived disconnect");
        });
        events.add("PASS: failed/reused chunk-set owner detached at disconnect"); persist(); saved.clear();
        System.out.println("ImmPtl chunk-set replay disconnect cleanup passed");
    }
    private static Object read(Object owner, String name) { return PortalViewSmokeCheck.readField(owner, name); }
    private static synchronized void persist() {
        if (output == null) return;
        try { Files.writeString(output.resolve("chunk-set-replay-report.txt"), String.join("\n", events) + "\n"); }
        catch (java.io.IOException error) { throw new AssertionError(error); }
    }
    private static void require(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
