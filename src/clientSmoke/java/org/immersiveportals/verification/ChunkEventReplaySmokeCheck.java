package org.immersiveportals.verification;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.SectionUpdateTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import qouteall.imm_ptl.core.chunk_loading.ImmPtlChunkTracking;
import qouteall.imm_ptl.core.render.PortalViewState;
import qouteall.imm_ptl.core.render.SinglePortalView;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;

import javax.imageio.ImageIO;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

/** One ordinary watched block replacement, interrupted after its real dirty-state claim. */
public final class ChunkEventReplaySmokeCheck {
    private static final BlockPos MARKER = new BlockPos(33, 201, 13);
    private static final long SECTION = SectionPos.of(MARKER).asLong();
    private static final RuntimeException SENTINEL = new RuntimeException("phase12 chunk-event claim 33,201,13 extraction sentinel");
    private static final List<String> events = new CopyOnWriteArrayList<>();
    private static final List<UUID> chain = new ArrayList<>();
    private static final List<PortalViewState> saved = new ArrayList<>();
    private static volatile boolean active, armed, injected, failedCapture, nextCapture;
    private static volatile int sent, received;
    private static Throwable problem;
    private static UUID root, child;
    private static Path output;
    private static boolean failedFrame, nextFrame, firstRecovery;
    private static int extractions, failedInvocation;
    private static int recoveryFrames = -1;
    private static boolean replayDirty, replayUpdate;
    private static PortalViewState failedView;

    static void runIfEnabled(ClientGameTestContext context, TestSingleplayerContext world,
                             UUID rootId, UUID childId, Path directory, int timeout) {
        if (!Boolean.getBoolean("immptl.clientSmoke.chunkEventReplay")) return;
        output = directory;
        context.runOnClient(client -> {
            root = rootId; child = childId; active = true;
            require(client.level.dimension() == Level.OVERWORLD && client.getConnection().getLevel() == client.level,
                "physical receiver must remain home");
            require(client.level.getBlockState(MARKER).is(Blocks.CONCRETE.pick(DyeColor.BLUE)), "baseline block missing");
        });
        try {
            image(context, "baseline", false);
            context.runOnClient(client -> armed = true);
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                var watch = ImmPtlChunkTracking.getWatchRecordForChunk(Level.OVERWORLD, 2, 0);
                require(player.level() == server.overworld() && watch != null && watch.values().stream()
                    .anyMatch(r -> r.player == player && r.isLoadedToPlayer), "destination chunk lacks ordinary loaded watch");
                require(server.overworld().setBlockAndUpdate(MARKER, Blocks.CONCRETE.pick(DyeColor.CYAN).defaultBlockState()),
                    "server did not change the one marker block");
                events.add("server mutation pos=" + MARKER + "; chunk=2,0; section=2,12,0; blue -> cyan; watchLoaded=true");
                persist();
            });
            context.waitFor(client -> problem != null || injected && failedCapture && nextCapture, timeout);
            context.runOnClient(client -> { if (problem != null) throw new AssertionError("chunk-event observation", problem); });
            // Vanilla compiles/uploads sections after drawing; allow ordinary frames to publish that mesh.
            // No second server update, invalidation, reload, view cleanup or direct extraction is allowed here.
            context.waitTicks(80);
            image(context, "recovered", true);
            context.runOnClient(client -> {
                require(sent == 1 && received == 1, "recovery received a second marker update");
                require(replayDirty && replayUpdate, "next ordinary frame did not replay the claimed rebuild");
                require(failedView != null && PortalViewState.liveViews().contains(failedView), "recovery replaced failed owner");
                require(client.level.getBlockState(MARKER).is(Blocks.CONCRETE.pick(DyeColor.CYAN)), "received state vanished");
            });
            world.getServer().runOnServer(server -> server.overworld().setBlockAndUpdate(MARKER,
                Blocks.CONCRETE.pick(DyeColor.BLUE).defaultBlockState()));
            context.waitFor(client -> client.level.getBlockState(MARKER).is(Blocks.CONCRETE.pick(DyeColor.BLUE)), timeout);
            context.waitTicks(40);
            image(context, "marker-removed", false);
            events.add("PASS: ordinary removal reuses the same depth with no cyan marker"); persist();
        } finally {
            context.runOnClient(client -> { active = false; armed = false; persist(); });
        }
        System.out.println("ImmPtl failed-extraction watched block-event replay passed");
    }

    public static void serverPacket(Level level, List<ServerPlayer> players, Packet<?> packet) {
        if (!active || !(packet instanceof ClientboundBlockUpdatePacket p) || !p.getPos().equals(MARKER)
            || !p.getBlockState().is(Blocks.CONCRETE.pick(DyeColor.CYAN))) return;
        require(level.dimension() == Level.OVERWORLD && players.size() == 1, "unexpected server marker recipients");
        sent++;
        events.add("server ordinary ClientboundBlockUpdatePacket identity=" + System.identityHashCode(packet)
            + "; pos=" + p.getPos() + "; state=" + p.getBlockState() + "; recipients=" + players.stream().map(ServerPlayer::getUUID).toList());
        persist();
    }

    public static void received(ClientLevel level, ClientboundBlockUpdatePacket packet) {
        if (!active || !packet.getPos().equals(MARKER) || !packet.getBlockState().is(Blocks.CONCRETE.pick(DyeColor.CYAN))) return;
        require(level.dimension() == Level.OVERWORLD && level.getChunkSource().getChunk(2, 0, false) != null
            && level.getBlockState(MARKER).equals(packet.getBlockState()), "packet did not update actual destination chunk");
        received++;
        events.add("received ordinary ClientboundBlockUpdatePacket identity=" + System.identityHashCode(packet)
            + "; ClientLevel=" + System.identityHashCode(level) + "; pos=" + packet.getPos() + "; state=" + packet.getBlockState());
        persist();
    }

    public static void automatic(Runnable original) {
        if (!active) { original.run(); return; }
        Object[] before = PortalViewSmokeCheck.owners(Minecraft.getInstance());
        try { original.run(); }
        catch (RuntimeException failure) {
            if (failure != SENTINEL) throw failure;
            require(injected && SENTINEL.getSuppressed().length == 0, "sentinel propagation changed");
            failedFrame = true; firstRecovery = true;
            recoveryFrames = 0;
            events.add("exact sentinel reached automatic root; all production scopes unwound");
        } finally {
            Object[] after = PortalViewSmokeCheck.owners(Minecraft.getInstance());
            for (int i = 0; i < before.length; i++) require(before[i] == after[i], "root owner failed to restore " + i);
            require(chain.isEmpty(), "portal chain survived unwind"); persist();
        }
    }

    public static void scope(UUID portal, Runnable original) {
        if (!active) { original.run(); return; }
        chain.add(portal);
        Object[] before = PortalViewSmokeCheck.owners(Minecraft.getInstance());
        try { original.run(); }
        finally {
            Object[] after = PortalViewSmokeCheck.owners(Minecraft.getInstance());
            for (int i = 0; i < before.length; i++) require(before[i] == after[i], "nested owner failed to restore " + i);
            chain.removeLast();
        }
    }

    public static void extraction(LevelExtractor extractor, Runnable original) {
        if (!active || chain.size() != 2 || !chain.equals(List.of(root, child))) { original.run(); return; }
        extractions++;
        if (firstRecovery) {
            firstRecovery = false; nextFrame = true;
            require(extractor == failedView.extractor && extractions == failedInvocation + 1, "recovery not next ordinary extraction");
            var tracker = (SectionUpdateTracker) read(extractor, "sectionUpdateTracker");
            replayDirty = tracker.getDirtyState(SECTION).isDirty();
            events.add("next ordinary extraction invocation=" + extractions + "; sameOwner=true; targetDirty="
                + replayDirty + "; packets=" + received);
        }
        original.run();
        if (nextFrame) {
            var state = Minecraft.getInstance().gameRenderer.gameRenderState().levelRenderState;
            replayUpdate = state.sectionUpdateRenderStates.stream().anyMatch(s -> s.sectionNode() == SECTION);
            events.add("next extraction returned; targetSectionUpdate=" + replayUpdate
                + "; chunkUpdatePriority=" + Minecraft.getInstance().options.prioritizeChunkUpdates().get()); persist();
        }
    }

    /** AFTER the actual setNotDirty in the real extraction loop, before any child draw. */
    public static void claimed(LevelExtractor extractor) {
        if (!active || !armed || received != 1 || chain.size() != 2 || !chain.equals(List.of(root, child))) return;
        var client = Minecraft.getInstance();
        var view = PortalViewState.liveViews().stream().filter(v -> v.extractor == extractor).findFirst().orElseThrow();
        if (view.state.sectionUpdateRenderStates.stream().noneMatch(s -> s.sectionNode() == SECTION)) return;
        var tracker = (SectionUpdateTracker) read(extractor, "sectionUpdateTracker");
        if (tracker.getDirtyState(SECTION).isDirty()) return;
        require(view.world == client.level && view.world.dimension() == Level.OVERWORLD
            && view.renderer == client.levelRenderer && view.state == client.gameRenderer.gameRenderState().levelRenderState
            && WorldRenderInfo.getRenderingLayer() == 2 && client.level.getBlockState(MARKER).is(Blocks.CONCRETE.pick(DyeColor.CYAN)),
            "claim lacks actual destination ownership/state");
        require(StackWalker.getInstance().walk(f -> f.anyMatch(s -> s.getClassName().equals(LevelExtractor.class.getName())
            && s.getMethodName().equals("extract"))), "real extract absent from stack");
        armed = false; injected = true; failedView = view; failedInvocation = extractions; saved.add(view);
        events.add("INJECT after actual SectionDirtyState.setNotDirty; before child extraction return/draw; invocation="
            + extractions + "; chain=" + chain + "; ClientLevel=" + System.identityHashCode(client.level)
            + "; section=" + SECTION + "; retainedUpdates=" + view.state.sectionUpdateRenderStates.stream().map(s -> s.sectionNode()).toList());
        events.add("injectionStack=" + StackWalker.getInstance().walk(f -> f.limit(40).map(Object::toString).toList()));
        persist(); throw SENTINEL;
    }

    public static void composite() {
        if (!active || !failedFrame && !nextFrame && !(recoveryFrames >= 1 && recoveryFrames < 4)) return;
        boolean failure = failedFrame;
        int frame = failure ? 0 : ++recoveryFrames;
        failedFrame = false; nextFrame = false;
        Path file = output.resolve("chunk-event-" + (failure ? "failed-frame" : frame == 1 ? "next-frame" : "replay-frame-" + frame) + ".png");
        Screenshot.takeScreenshot(Minecraft.getInstance().gameRenderer.mainRenderTarget(), image -> {
            try (image) {
                image.writeToFile(file);
                int count = cyan(file);
                events.add(file.getFileName() + "; cyan=" + count);
                if (failure) { require(count <= 20, "failed frame published stale/partial marker pixels"); failedCapture = true; }
                else nextCapture = true;
                persist();
            } catch (Throwable error) { problem = error; }
        });
    }

    private static void image(ClientGameTestContext context, String name, boolean expected) {
        Path file = context.takeScreenshot(TestScreenshotOptions.of("chunk-event-" + name).disableCounterPrefix()
            .withDestinationDir(output).withSize(960, 540));
        int count = cyan(file); events.add(name + "; cyan=" + count + "; sent=" + sent + "; received=" + received); persist();
        require(expected ? count >= 100 : count <= 20, "chunk-event " + name + " game-image regression: cyan=" + count);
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
                && view.renderer.sectionRenderDispatcher() == null && view.lightmap.getTextureView().isClosed(), "chunk-event owner survived disconnect");
        });
        events.add("PASS: failed/reused chunk-event owner detached at disconnect"); persist(); saved.clear();
        System.out.println("ImmPtl chunk-event replay disconnect cleanup passed");
    }

    private static Object read(Object owner, String name) { return PortalViewSmokeCheck.readField(owner, name); }
    private static synchronized void persist() {
        if (output == null) return;
        try { Files.writeString(output.resolve("chunk-event-replay-report.txt"), String.join("\n", events) + "\n"); }
        catch (java.io.IOException error) { throw new AssertionError(error); }
    }
    private static void require(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
