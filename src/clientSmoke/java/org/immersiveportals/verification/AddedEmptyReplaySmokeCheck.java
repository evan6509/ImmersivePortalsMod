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

/** A real last-block removal and added-empty notification lost after extraction claims it. */
public final class AddedEmptyReplaySmokeCheck {
    private static final BlockPos MARKER = new BlockPos(33, 201, 13);
    private static final long SECTION = SectionPos.of(MARKER).asLong();
    private static final RuntimeException SENTINEL = new RuntimeException("phase16 added-empty-section 2,12,0 extraction sentinel");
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
    private static boolean replayTransition, consumed, meshPublicationCapture;
    private static PortalViewState failedView, selectedView;
    private static Object selectedChunk, selectedSubscription;
    private static net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection markerSection;
    private static int markerPackets, emptinessEvents;
    private static boolean applyingPacket, beforeNonempty, meshEmptyAtExtraction;

    static void runIfEnabled(ClientGameTestContext context, TestSingleplayerContext world,
                             UUID rootId, UUID childId, Path directory, int timeout) {
        if (!Boolean.getBoolean("immptl.clientSmoke.addedEmptyReplay")) return;
        output = directory; root = rootId; child = childId;
        try {
            // Remove the right-half diagnostic wall AND its lights from this section.
            world.getServer().runOnServer(server -> wall(server.overworld(), false));
            context.waitFor(client -> empty(client.level), timeout);
            context.waitTicks(40);
            world.getServer().runOnServer(server -> {
                require(empty(server.overworld()) && nonAir(server.overworld()) == 0, "server preparation section is not all air");
                require(server.overworld().setBlockAndUpdate(MARKER, Blocks.CONCRETE.pick(DyeColor.CYAN).defaultBlockState()), "marker placement failed");
            });
            context.waitFor(client -> nonAir(client.level) == 1 && !graphEmpty(childView(client))
                && childView(client).renderer.visibleSections().stream().anyMatch(v -> v.getSectionNode() == SECTION), timeout);
            context.waitTicks(40);
            context.runOnClient(client -> {
                var view = childView(client);
                require(client.level.dimension() == Level.OVERWORLD && client.getConnection().getLevel() == client.level,
                    "physical receiver must remain home");
                require(!empty(view.world) && nonAir(view.world) == 1 && !graphEmpty(view) && !meshEmpty(view),
                    "baseline lacks real one-block nonempty visible section");
                markerSection = view.renderer.visibleSections().stream().filter(v -> v.getSectionNode() == SECTION).findFirst().orElseThrow();
                selectedView = view; selectedChunk = view.world.getChunk(2, 0); selectedSubscription = tracking(view.extractor);
                events.add("PRE-REMOVAL real section=" + SECTION + "; nonAir=1; graphEmpty=false; meshRenderable=true; ClientLevel="
                    + System.identityHashCode(view.world) + "; chunk=" + System.identityHashCode(selectedChunk)
                    + "; subscription=" + System.identityHashCode(selectedSubscription));
                active = true;
            });
            image(context, "baseline", true);
            context.runOnClient(client -> armed = true);
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                var watch = ImmPtlChunkTracking.getWatchRecordForChunk(Level.OVERWORLD, 2, 0);
                require(player.level() == server.overworld() && watch != null && watch.values().stream()
                    .anyMatch(r -> r.player == player && r.isLoadedToPlayer), "destination chunk lacks ordinary loaded watch");
                require(!empty(server.overworld()) && nonAir(server.overworld()) == 1, "server section does not contain exactly the last marker block");
                require(server.overworld().setBlockAndUpdate(MARKER, Blocks.AIR.defaultBlockState()), "server did not remove last marker");
                require(empty(server.overworld()) && nonAir(server.overworld()) == 0, "server final block removal did not make section all air");
                events.add("server CYAN -> AIR; nonAir=1 -> 0; hasOnlyAir=false -> true; pos=" + MARKER + "; loadedWatchPlayer=" + player.getUUID()); persist();
            });
            context.waitFor(client -> problem != null || injected && failedCapture && nextCapture, timeout);
            context.runOnClient(client -> { if (problem != null) throw new AssertionError("added-empty observation", problem); });
            // Retain the established 80-tick settle; membership must change in the next graph update.
            context.waitTicks(80);
            image(context, "recovered", false);
            context.runOnClient(client -> {
                events.add("settled recovery; graphEmpty=" + graphEmpty(failedView) + "; meshEmpty=" + meshEmpty(failedView)
                    + "; replay=" + replayTransition + "; consumed=" + consumed + "; sent=" + sent + "; received=" + received
                    + "; markerPackets=" + markerPackets); persist();
                require(sent == 1 && received == 1 && markerPackets == 1 && replacementPackets == 0, "recovery received a second block/chunk packet");
                require(replayTransition && consumed && graphEmpty(failedView), "added-empty recovery retained stale nonempty graph membership after 80 ordinary ticks");
                require(meshPublicationCapture && meshEmpty(failedView) && empty(failedView.world) && PortalViewState.liveViews().contains(failedView), "recovery replaced owner or retained terrain");
            });
            // Ordinary server first-block reuse and last-block removal; same view, no manual graph changes.
            world.getServer().runOnServer(server -> server.overworld().setBlockAndUpdate(MARKER, Blocks.CONCRETE.pick(DyeColor.CYAN).defaultBlockState()));
            context.waitFor(client -> !empty(client.level) && !graphEmpty(failedView), timeout);
            context.waitTicks(40); image(context, "reused", true);
            context.runOnClient(client -> require(childView(client) == failedView && nonAir(client.level) == 1 && markerPackets == 2,
                "reuse replaced owner, packet history, or one-block occupancy"));
            world.getServer().runOnServer(server -> server.overworld().setBlockAndUpdate(MARKER, Blocks.AIR.defaultBlockState()));
            context.waitFor(client -> empty(client.level) && graphEmpty(failedView), timeout);
            context.waitTicks(40); image(context, "removed", false);
            context.runOnClient(client -> require(meshEmpty(failedView) && sent == 2 && received == 2 && markerPackets == 3 && replacementPackets == 0,
                "ordinary removal left stale terrain or changed packet history"));
            events.add("PASS: actual last-block added-empty replay, ordinary one-block reuse/removal, same owner; no replacement chunk packet");
        } finally {
            context.runOnClient(client -> { active = false; armed = false; persist(); });
            world.getServer().runOnServer(server -> wall(server.overworld(), true));
            context.waitFor(client -> client.level.getBlockState(MARKER).is(Blocks.CONCRETE.pick(DyeColor.BLUE))
                && client.level.getBlockState(new BlockPos(33, 201, 14)).is(Blocks.SEA_LANTERN), timeout);
            context.waitTicks(40);
        }
        System.out.println("ImmPtl actual added-empty replay passed");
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

    private static int nonAir(Level level) {
        var section = level.getChunk(2, 0).getSections()[level.getSectionIndex(MARKER.getY())];
        int count = 0;
        for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++)
            if (!section.getBlockState(x, y, z).isAir()) count++;
        return count;
    }
    private static boolean meshEmpty(PortalViewState view) {
        var section = view.renderer.visibleSections().stream().filter(v -> v.getSectionNode() == SECTION).findFirst().orElse(markerSection);
        if (section == null) return false;
        var mesh = section.sectionMesh.get();
        return (mesh instanceof net.minecraft.client.renderer.chunk.CompiledSectionMesh
            || mesh == net.minecraft.client.renderer.chunk.CompiledSectionMesh.EMPTY) && !mesh.hasRenderableLayers();
    }
    public static void serverPacket(Level level, List<ServerPlayer> players, Packet<?> packet) {
        if (!active || !(packet instanceof ClientboundBlockUpdatePacket p) || !p.getPos().equals(MARKER) || !p.getBlockState().isAir()) return;
        require(level.dimension() == Level.OVERWORLD && players.size() == 1 && empty(level), "unexpected ordinary last-block packet/recipients");
        sent++;
        events.add("server ordinary AIR ClientboundBlockUpdatePacket identity=" + System.identityHashCode(packet)
            + "; pos=" + p.getPos() + "; recipients=" + players.stream().map(ServerPlayer::getUUID).toList()); persist();
    }
    public static void beforePacket(ClientLevel level, ClientboundBlockUpdatePacket packet) {
        if (!active || !packet.getPos().equals(MARKER)) return;
        markerPackets++;
        if (!packet.getBlockState().isAir()) return;
        require(level == selectedView.world && level.getChunk(2, 0) == selectedChunk && nonAir(level) == 1 && !empty(level)
            && !graphEmpty(selectedView), "actual AIR receiver lacks original nonempty section/graph");
        beforeNonempty = true; applyingPacket = true;
        events.add("before actual setServerVerifiedBlockState; nonAir=1; hasOnlyAir=false; graphEmpty=false; chunk="
            + System.identityHashCode(selectedChunk)); persist();
    }
    public static void emptiness(ImmPtlClientChunkMap map, int x, int y, int z, boolean empty) {
        if (!active || !applyingPacket || !empty || SectionPos.asLong(x, y, z) != SECTION) return;
        require(map == selectedView.world.getChunkSource() && beforeNonempty && empty(selectedView.world)
            && nonAir(selectedView.world) == 0 && tracking(selectedView.extractor) == selectedSubscription
            && tracking(selectedView.extractor).addedEmptySections().contains(SECTION) && !graphEmpty(selectedView),
            "normal onSectionEmptinessChanged(true) did not publish actual all-air subscription");
        emptinessEvents++;
        events.add("normal client onSectionEmptinessChanged(true); nonAir=0; hasOnlyAir=true; graphEmpty=false; subscription="
            + System.identityHashCode(selectedSubscription) + "; writableAdded=" + tracking(selectedView.extractor).addedEmptySections()
            + "; stack=" + StackWalker.getInstance().walk(f -> f.limit(24).map(Object::toString).toList())); persist();
    }
    public static void received(ClientLevel level, ClientboundBlockUpdatePacket packet) {
        if (!active || !packet.getPos().equals(MARKER) || !packet.getBlockState().isAir()) return;
        require(applyingPacket && level == selectedView.world && empty(level) && nonAir(level) == 0
            && level.getChunk(2, 0) == selectedChunk && emptinessEvents == received + 1, "ordinary packet did not change actual section to all air");
        applyingPacket = false; received++;
        events.add("received ordinary AIR packet identity=" + System.identityHashCode(packet) + "; ClientLevel="
            + System.identityHashCode(level) + "; chunk=" + System.identityHashCode(selectedChunk) + "; received=" + received); persist();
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
        meshEmptyAtExtraction = selectedView != null && meshEmpty(selectedView);
        var tracking = tracking(extractor);
        claimIndex = (int) read(tracking, "updatingSetsIndex");
        if (firstRecovery) {
            firstRecovery = false; nextFrame = true;
            require(extractor == failedView.extractor && extractions == failedInvocation + 1, "recovery not next ordinary extraction");
            events.add("next ordinary extraction invocation=" + extractions + "; sameOwner=true; writableAdded="
                + tracking.addedEmptySections() + "; graphEmpty=" + graphEmpty(failedView) + "; cyanPackets=" + received);
        }
        original.run();
        if (nextFrame) {
            replayTransition = failedView.state.chunkLoadingRenderState.addedEmptySections.contains(SECTION);
            events.add("next extraction returned; replayAddedEmpty=" + replayTransition); persist();
        }
    }

    /** AFTER the real flip, before section updates/entities or a destination draw. */
    public static void claimed(LevelExtractor extractor) {
        if (!target() || !armed || received != 1) return;
        var client = Minecraft.getInstance(); var view = childView(client);
        var state = view.state.chunkLoadingRenderState;
        if (!state.addedEmptySections.contains(SECTION)) return;
        var tracking = tracking(extractor);
        var buffers = (LongOpenHashSet[]) read(tracking, "addedEmptySections");
        require(view.extractor == extractor && client.levelExtractor == extractor && view.world == client.level
            && view.state == client.gameRenderer.gameRenderState().levelRenderState && WorldRenderInfo.getRenderingLayer() == 2,
            "claim lacks real destination owner/depth/state");
        require(state.addedEmptySections == buffers[claimIndex] && (int) read(tracking, "updatingSetsIndex") != claimIndex
            && !tracking.addedEmptySections().contains(SECTION), "production did not claim and flip actual subscription buffer");
        require(!graphEmpty(view) && empty(view.world) && nonAir(view.world) == 0 && view == selectedView && tracking == selectedSubscription && emptinessEvents == 1 && view.state.sectionUpdateRenderStates.isEmpty()
            && !state.removedEmptySections.contains(SECTION) && !state.addedLoadedChunks.contains(2L)
            && !state.removedLoadedChunks.contains(2L), "selected event was not exclusively last-block added-empty transition");
        require(state.addedEmptySections.size() == 1, "actual added-empty claim is not exact singleton");
        armed = false; injected = true; failedView = view; failedInvocation = extractions; saved.add(view);
        events.add("INJECT AFTER actual ClientChunkCache.flipUpdateTrackingSets; invocation=" + extractions + "; chain=" + chain
            + "; ClientLevel=" + System.identityHashCode(view.world) + "; extractor=" + System.identityHashCode(extractor)
            + "; chunk=" + System.identityHashCode(view.world.getChunk(2, 0)) + "; section=" + SECTION
            + "; claimedIndex=" + claimIndex + "; writableIndex=" + read(tracking, "updatingSetsIndex")
            + "; addedEmpty=" + state.addedEmptySections + "; removedEmpty=" + state.removedEmptySections
            + "; addedChunks=" + state.addedLoadedChunks + "; removedChunks=" + state.removedLoadedChunks
            + "; graphEmpty=false; sectionUpdates=0; sent=" + sent + "; received=" + received);
        events.add("injectionStack=" + StackWalker.getInstance().walk(f -> f.limit(40).map(Object::toString).toList()));
        persist(); throw SENTINEL;
    }

    public static void graphUpdated(SectionOcclusionGraph graph, ChunkLoadingRenderState state) {
        if (!active || failedView == null || graph != failedView.renderer.sectionOcclusionGraph() || consumed
            || !state.addedEmptySections.contains(SECTION)) return;
        require(graphEmpty(failedView) && extractions == failedInvocation + 1, "production graph did not synchronously consume added-empty in next extraction"); consumed = true;
        events.add("ordinary SectionOcclusionGraph.update consumed addedEmpty=" + state.addedEmptySections
            + "; graphEmpty=true; invocation=" + extractions + "; cyanPackets=" + received); persist();
    }

    public static void composite() {
        if (!active || !failedFrame && !nextFrame && !(recoveryFrames >= 1 && recoveryFrames < 5)
            && !(failedView != null && !meshPublicationCapture && meshEmptyAtExtraction)) return;
        boolean failure = failedFrame; boolean completedBeforeDraw = meshEmptyAtExtraction; int frame = failure ? 0 : ++recoveryFrames;
        failedFrame = false; nextFrame = false;
        Path file = output.resolve("added-empty-" + (failure ? "failed-frame" : "recovery-frame-" + frame) + ".png");
        Screenshot.takeScreenshot(Minecraft.getInstance().gameRenderer.mainRenderTarget(), image -> {
            try (image) {
                image.writeToFile(file); int count = cyan(file);
                events.add(file.getFileName() + "; cyan=" + count + "; meshEmptyBeforeExtraction=" + completedBeforeDraw);
                if (failure) { require(count <= 20, "failed frame published stale/partial marker"); failedCapture = true; }
                else {
                    if (completedBeforeDraw) {
                        require(count <= 20, "stale cyan after source mesh publication completed");
                        meshPublicationCapture = true;
                    }
                    nextCapture = true;
                }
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
        Path file = context.takeScreenshot(TestScreenshotOptions.of("added-empty-" + name).disableCounterPrefix()
            .withDestinationDir(output).withSize(960, 540));
        int count = cyan(file); events.add(name + "; cyan=" + count + "; sent=" + sent + "; received=" + received
            + "; replacementPackets=" + replacementPackets); persist();
        require(expected ? count >= 100 : count <= 20, "added-empty " + name + " game-image regression: cyan=" + count);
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
                && view.renderer.sectionRenderDispatcher() == null && view.lightmap.getTextureView().isClosed(), "added-empty owner survived disconnect");
        });
        events.add("PASS: failed/reused added-empty owner detached at disconnect"); persist(); saved.clear();
        System.out.println("ImmPtl added-empty replay disconnect cleanup passed");
    }
    private static Object read(Object owner, String name) { return PortalViewSmokeCheck.readField(owner, name); }
    private static synchronized void persist() {
        if (output == null) return;
        try { Files.writeString(output.resolve("added-empty-replay-report.txt"), String.join("\n", events) + "\n"); }
        catch (java.io.IOException error) { throw new AssertionError(error); }
    }
    private static void require(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
