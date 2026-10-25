package org.immersiveportals.verification;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundForgetLevelChunkPacket;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.network.PacketRedirection;
import org.immersiveportals.verification.mixin.ClientLevelLightQueueAccessor;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/** Real server packets, delayed past redirect scope exit while Overworld stays active. */
public final class RedirectedLightSmokeCheck {
    private static int assertions;
    public static ClientLevel heldWorld;
    public static int queueInsertionsBeforeFailure = -1;
    private static int queuedTasksAwaitingDrain;
    public static final List<Runnable> heldTasks = new ArrayList<>(); // client thread only
    private static final BlockPos MARKER = new BlockPos(8, 100, 8);

    public static void runIfEnabled(ClientGameTestContext context, TestSingleplayerContext world, int timeout) {
        if (!Boolean.getBoolean("immptl.clientSmoke.light")) return;
        assertions = 0;
        try {
            world.getServer().runOnServer(server -> {
                var end = server.getLevel(Level.END);
                end.setChunkForced(0, 0, true);
                end.getChunk(0, 0);
                end.setBlockAndUpdate(MARKER, Blocks.SEA_LANTERN.defaultBlockState());
            });
        boolean ready = false;
        for (int i = 0; i < timeout; i++) {
            ready = world.getServer().computeOnServer(server -> server.getLevel(Level.END)
                .getBrightness(LightLayer.BLOCK, MARKER) == 15);
            if (ready) break;
            context.waitTick();
        }
        if (!ready) {
            String details = world.getServer().computeOnServer(server -> {
                var end = server.getLevel(Level.END);
                if (end == null) return "End server level missing";
                var engine = end.getChunkSource().getLightEngine();
                var chunk = end.getChunkSource().getChunk(0, 0, false);
                var layer = engine.getLayerListener(LightLayer.BLOCK).getDataLayerData(
                    net.minecraft.core.SectionPos.of(new ChunkPos(0, 0), MARKER.getY() >> 4));
                int layerValue = layer == null ? -1
                    : layer.get(MARKER.getX() & 15, MARKER.getY() & 15, MARKER.getZ() & 15);
                return "gameTime=" + end.getGameTime() + "; block=" + end.getBlockState(MARKER)
                    + "; chunkLoaded=" + (chunk != null) + "; brightness=" + end.getBrightness(LightLayer.BLOCK, MARKER)
                    + "; layerValue=" + layerValue + "; lightWorkPending=" + engine.hasLightWork();
            });
            throw new AssertionError("server light engine did not light the fixture; " + details);
        }
        expect(ready, "server light engine did not light the fixture");
        var active = context.computeOnClient(client -> client.level);
        var destination = context.computeOnClient(client -> ClientWorldLoader.getWorld(Level.END));
        expect(active.dimension() == Level.OVERWORLD, "light fixture requires active Overworld");
        verifyFailureCleanupPreservesVanillaTask(context, destination);
        runWithHeldTaskFinalizer(context, destination, () -> {
            for (int phase = 0; phase < 3; phase++) {
                final int step = phase;
                context.runOnClient(client -> {
                    expect(heldTasks.isEmpty(), "previous held light task was not consumed");
                    heldWorld = destination;
                });
                world.getServer().runOnServer(server -> {
                    var end = server.getLevel(Level.END);
                    var p = server.getPlayerList().getPlayers().getFirst();
                    var engine = end.getChunkSource().getLightEngine();
                    var fixtureChunk = end.getChunkSource().getChunk(0, 0, false);
                    int fixtureBrightness = end.getBrightness(LightLayer.BLOCK, MARKER);
                    expect(fixtureChunk != null
                            && fixtureChunk.getBlockState(MARKER).is(Blocks.SEA_LANTERN)
                            && fixtureBrightness == 15,
                        "server light fixture missing before packet phase " + step
                            + "; chunkLoaded=" + (fixtureChunk != null)
                            + "; block=" + (fixtureChunk == null ? "<unloaded>" : fixtureChunk.getBlockState(MARKER))
                            + "; brightness=" + fixtureBrightness);
                    switch (step) {
                        case 0 -> PacketRedirection.sendRedirectedPacket(p.connection,
                            new ClientboundLevelChunkWithLightPacket(end.getChunk(0, 0), engine, null, null), Level.END);
                        case 1 -> PacketRedirection.sendRedirectedPacket(p.connection,
                            new ClientboundLightUpdatePacket(new ChunkPos(0, 0), engine, null, null), Level.END);
                        case 2 -> PacketRedirection.sendRedirectedPacket(p.connection,
                            new ClientboundForgetLevelChunkPacket(new ChunkPos(0, 0)), Level.END);
                        default -> throw new AssertionError();
                    }
                });
                context.waitFor(client -> !heldTasks.isEmpty(), timeout);
                context.waitTicks(2); // explicitly exit packet scope and cross multiple ticks
                context.runOnClient(client -> {
                    expect(heldTasks.size() == 1, "expected exactly one delayed runnable per packet, got " + heldTasks.size());
                    expect(client.level == active && client.getConnection().getLevel() == active,
                        "redirect scope did not restore active world before deferred delivery");
                    int activeBefore = active.getBrightness(LightLayer.BLOCK, MARKER);
                    expect(destination.getBrightness(LightLayer.BLOCK, MARKER) == (step == 0 ? 0 : 15),
                        "held packet changed destination lighting before queue release");
                    if (step == 1) {
                        // Clear only the test receiver's stored section, so repeated identical data
                        // cannot satisfy the light-update assertion without executing its runnable.
                        var engine = destination.getLightEngine();
                        engine.queueSectionData(LightLayer.BLOCK, net.minecraft.core.SectionPos.of(MARKER),
                            new net.minecraft.world.level.chunk.DataLayer());
                        engine.runLightUpdates();
                        expect(destination.getBrightness(LightLayer.BLOCK, MARKER) == 0, "light reset failed");
                    }
                    heldWorld = null;
                    Runnable heldTask = heldTasks.get(0);
                    destination.queueLightUpdate(heldTask);
                    heldTasks.remove(0);
                    destination.pollLightUpdates();
                    destination.getLightEngine().runLightUpdates();
                    expect(client.level == active && client.getConnection().getLevel() == active,
                        "deferred light task did not restore connection/world ownership");
                    expect(active.getBrightness(LightLayer.BLOCK, MARKER) == activeBefore,
                        "redirected light changed the active dimension");
                    int expected = step == 2 ? 0 : 15;
                    int actual = destination.getBrightness(LightLayer.BLOCK, MARKER);
                    if (actual != expected) {
                        var receivedChunk = destination.getChunkSource().getChunk(0, 0, false);
                        throw new AssertionError("delayed light phase " + step + " expected " + expected
                            + " in inactive End, got " + actual + "; block=" + destination.getBlockState(MARKER)
                            + "; chunkLoaded=" + (receivedChunk != null) + "; active=" + active.dimension()
                            + "; listener=" + client.getConnection().getLevel().dimension());
                    }
                    expect(true, "delayed light phase " + step + " expected " + expected);
                });
            }
        });
        } finally {
            world.getServer().runOnServer(server -> {
                var end = server.getLevel(Level.END);
                if (end != null) end.setChunkForced(0, 0, false);
            });
        }
        try {
            Files.writeString(Path.of(System.getProperty("immptl.clientSmoke.output"), "redirected-light-report.txt"),
                "PASS: 3 real redirected packet paths, one held runnable each, >=2 ticks delay, inactive End block light 0->15, 0->15, 15->0; active Overworld unchanged; listener restored\n"
                    + "assertions=" + assertions + "\n"
                    + "cleanupProbes=phase-finalizer,dual-failure,pre-existing-throw,bounded-replenish-cap,partial-transfer-second-enqueue\n"
                    + "scope=integrated connection, explicit server packet sends, controlled client queue delay; remote multiplayer untested\n");
        } catch (java.io.IOException e) { throw new AssertionError(e); }
        System.out.println("ImmPtl queued redirected light smoke passed: 3 packet paths, " + assertions + " assertions");
    }
    private static void runWithHeldTaskFinalizer(ClientGameTestContext context, ClientLevel destination, Runnable body) {
        Throwable failure = null;
        try {
            body.run();
        }
        catch (Throwable bodyFailure) {
            failure = bodyFailure;
        }
        try {
            context.runOnClient(client -> restoreHeldTasksForFinally(destination));
        }
        catch (Throwable cleanupFailure) {
            if (failure == null) failure = cleanupFailure;
            else if (failure != cleanupFailure) failure.addSuppressed(cleanupFailure);
        }
        if (failure instanceof RuntimeException runtimeFailure) throw runtimeFailure;
        if (failure instanceof Error errorFailure) throw errorFailure;
        if (failure != null) throw new AssertionError("unexpected checked failure in client smoke", failure);
    }

    private static final int MAX_CLEANUP_DRAIN_ROUNDS = 4096;

    private static Deque<Runnable> lightUpdateQueue(ClientLevel level) {
        return ((ClientLevelLightQueueAccessor) (Object) level).immptl$getLightUpdateQueue();
    }

    private static void restoreHeldTasksForFinally(ClientLevel destination) {
        try {
            restoreHeldTasks(destination);
        }
        catch (RuntimeException | AssertionError firstFailure) {
            if (heldTasks.isEmpty()) throw firstFailure;
            try {
                restoreHeldTasks(destination);
            }
            catch (RuntimeException | AssertionError retryFailure) {
                retryFailure.addSuppressed(firstFailure);
                throw retryFailure;
            }
        }
    }

    private static void restoreHeldTasks(ClientLevel destination) {
        heldWorld = null;
        if (destination == null) {
            if (!heldTasks.isEmpty() || queuedTasksAwaitingDrain > 0)
                throw new AssertionError("cannot restore queued light tasks without their ClientLevel");
            return;
        }
        while (!heldTasks.isEmpty()) {
            Runnable task = heldTasks.get(0);
            destination.queueLightUpdate(task);
            heldTasks.remove(0);
            queuedTasksAwaitingDrain++;
        }
        Deque<Runnable> lightQueue = lightUpdateQueue(destination);
        Throwable drainFailure = null;
        // Include vanilla work that was already queued before the held tasks were restored.
        int drainRounds = Math.min(MAX_CLEANUP_DRAIN_ROUNDS, Math.max(1, lightQueue.size()));
        for (int i = 0; i < drainRounds; i++) {
            int pendingBefore = lightQueue.size();
            try {
                destination.pollLightUpdates();
            }
            catch (RuntimeException | AssertionError failure) {
                if (drainFailure == null) drainFailure = failure;
                else drainFailure.addSuppressed(failure);
            }
            try {
                destination.getLightEngine().runLightUpdates();
            }
            catch (RuntimeException | AssertionError failure) {
                if (drainFailure == null) drainFailure = failure;
                else if (drainFailure != failure) drainFailure.addSuppressed(failure);
            }
            int pendingAfter = lightQueue.size();
            if (pendingAfter == 0) break;
            long requiredRounds = (long) i + 1 + pendingAfter;
            if (requiredRounds > drainRounds) {
                drainRounds = (int) Math.min(MAX_CLEANUP_DRAIN_ROUNDS, requiredRounds);
            }
            if (pendingAfter >= pendingBefore && i + 1 >= MAX_CLEANUP_DRAIN_ROUNDS) break;
        }
        if (lightQueue.isEmpty()) {
            queuedTasksAwaitingDrain = 0;
        }
        else {
            AssertionError unfinished = new AssertionError(
                "light cleanup left " + lightQueue.size() + " vanilla queue task(s) after bounded drain"
            );
            if (drainFailure == null) drainFailure = unfinished;
            else if (drainFailure != unfinished) drainFailure.addSuppressed(unfinished);
        }
        if (drainFailure instanceof RuntimeException failure) throw failure;
        if (drainFailure instanceof Error failure) throw failure;
    }
    private static void verifyFailureCleanupPreservesVanillaTask(ClientGameTestContext context, ClientLevel destination) {
        AtomicInteger phaseTaskExecutions = new AtomicInteger();
        context.runOnClient(client -> {
            expect(heldTasks.isEmpty(), "finalizer probe started with held tasks");
            expect(queuedTasksAwaitingDrain == 0, "finalizer probe started with undrained tasks");
            heldWorld = destination;
            destination.queueLightUpdate(phaseTaskExecutions::incrementAndGet);
            expect(heldTasks.size() == 1, "finalizer probe did not capture its phase task");
        });
        try {
            runWithHeldTaskFinalizer(context, destination,
                () -> { throw new IllegalStateException("intentional packet-body failure"); });
            throw new AssertionError("injected packet-body failure was not propagated");
        }
        catch (IllegalStateException phaseFailure) {
            expect(phaseFailure.getMessage().contains("intentional packet-body failure"),
                "packet body failed for an unexpected reason: " + phaseFailure);
        }
        context.runOnClient(client -> {
            expect(heldWorld == null && heldTasks.isEmpty(), "phase finalizer retained intercepted state");
            expect(phaseTaskExecutions.get() == 1, "phase finalizer did not restore the captured runnable");
        });

        AtomicInteger cleanupFailureExecutions = new AtomicInteger();
        IllegalStateException[] expectedBodyFailure = new IllegalStateException[1];
        context.runOnClient(client -> {
            expect(heldTasks.isEmpty(), "dual-failure probe started with held tasks");
            heldWorld = destination;
            destination.queueLightUpdate(() -> {
                cleanupFailureExecutions.incrementAndGet();
                throw new IllegalArgumentException("intentional cleanup failure");
            });
        });
        try {
            runWithHeldTaskFinalizer(context, destination,
                () -> {
                    expectedBodyFailure[0] = new IllegalStateException("intentional body failure with cleanup failure");
                    throw expectedBodyFailure[0];
                });
            throw new AssertionError("injected body and cleanup failures were not propagated");
        }
        catch (IllegalStateException bodyFailure) {
            expect(bodyFailure == expectedBodyFailure[0], "finalizer replaced the exact packet-body exception object");
            expect(bodyFailure.getMessage().contains("intentional body failure with cleanup failure"),
                "cleanup replaced the original body failure: " + bodyFailure);
            expect(bodyFailure.getSuppressed().length == 1
                    && bodyFailure.getSuppressed()[0].getMessage().contains("intentional cleanup failure"),
                "cleanup failure was not attached as suppressed to the body failure");
        }
        context.runOnClient(client -> {
            expect(heldWorld == null && heldTasks.isEmpty(), "dual-failure finalizer retained intercepted state");
            expect(cleanupFailureExecutions.get() == 1, "dual-failure runnable was not executed exactly once");
        });

        AtomicInteger preExistingThrowExecutions = new AtomicInteger();
        AtomicInteger drainedAfterPreExistingThrow = new AtomicInteger();
        context.runOnClient(client -> {
            expect(heldTasks.isEmpty(), "pre-existing failure probe started with held tasks");
            expect(queuedTasksAwaitingDrain == 0, "pre-existing failure probe started with pending light tasks");
            heldWorld = null;
            destination.queueLightUpdate(() -> {
                preExistingThrowExecutions.incrementAndGet();
                throw new IllegalStateException("intentional pre-existing queue failure");
            });
            heldWorld = destination;
            destination.queueLightUpdate(drainedAfterPreExistingThrow::incrementAndGet);
            expect(heldTasks.size() == 1, "pre-existing failure probe did not capture its held task");
            try {
                restoreHeldTasksForFinally(destination);
                throw new AssertionError("pre-existing queued failure was not observed");
            }
            catch (IllegalStateException drainFailure) {
                expect(drainFailure.getMessage().contains("intentional pre-existing queue failure"),
                    "pre-existing drain failed for an unexpected reason: " + drainFailure);
            }
            expect(preExistingThrowExecutions.get() == 1, "pre-existing throwing runnable executed more than once");
            expect(drainedAfterPreExistingThrow.get() == 1,
                "cleanup stranded a transferred task behind the throwing pre-existing task");
            expect(heldWorld == null && heldTasks.isEmpty(), "pre-existing failure cleanup retained held state");
            expect(queuedTasksAwaitingDrain == 0, "pre-existing failure cleanup retained a transfer count");
        });

        AtomicInteger boundedQueueExecutions = new AtomicInteger();
        boolean[] keepReplenishing = {true};
        Runnable[] replenishingTask = new Runnable[1];
        replenishingTask[0] = () -> {
            boundedQueueExecutions.incrementAndGet();
            if (keepReplenishing[0]) destination.queueLightUpdate(replenishingTask[0]);
        };
        context.runOnClient(client -> {
            AssertionError capFailure = null;
            int remainingAtCap = -1;
            int transfersAtCap = -1;
            int executionsAtCap = -1;
            Throwable probeFailure = null;
            try {
                expect(heldTasks.isEmpty(), "bounded-drain probe started with held tasks");
                expect(queuedTasksAwaitingDrain == 0, "bounded-drain probe started with pending transfers");
                heldWorld = null;
                if (!lightUpdateQueue(destination).isEmpty()) restoreHeldTasks(destination);
                expect(lightUpdateQueue(destination).isEmpty(), "bounded-drain probe could not clear its starting queue");
                destination.queueLightUpdate(replenishingTask[0]);
                heldWorld = destination;
                destination.queueLightUpdate(() -> {});
                expect(heldTasks.size() == 1, "bounded-drain probe did not capture its transferred task");
                try {
                    restoreHeldTasksForFinally(destination);
                }
                catch (AssertionError failure) {
                    capFailure = failure;
                }
                remainingAtCap = lightUpdateQueue(destination).size();
                transfersAtCap = queuedTasksAwaitingDrain;
                executionsAtCap = boundedQueueExecutions.get();
            }
            catch (Throwable failure) {
                probeFailure = failure;
            }
            finally {
                keepReplenishing[0] = false;
                try {
                    restoreHeldTasksForFinally(destination);
                }
                catch (Throwable cleanupFailure) {
                    if (probeFailure == null) probeFailure = cleanupFailure;
                    else if (probeFailure != cleanupFailure) probeFailure.addSuppressed(cleanupFailure);
                }
            }
            if (probeFailure instanceof RuntimeException failure) throw failure;
            if (probeFailure instanceof Error failure) throw failure;
            if (probeFailure != null) throw new AssertionError("bounded-drain probe failed unexpectedly", probeFailure);
            int executionsAfterRecovery = boundedQueueExecutions.get();
            expect(capFailure != null && capFailure.getMessage().contains("after bounded drain"),
                "replenishing vanilla queue did not fail explicitly at its drain cap");
            expect(executionsAtCap >= MAX_CLEANUP_DRAIN_ROUNDS,
                "bounded-drain probe did not reach the configured round limit");
            expect(executionsAfterRecovery > executionsAtCap,
                "bounded-drain recovery did not execute the remaining test-owned queue task");
            expect(remainingAtCap > 0 && transfersAtCap == 1,
                "bounded-drain failure did not retain visible queued work and its pending-transfer count");
            expect(lightUpdateQueue(destination).isEmpty() && queuedTasksAwaitingDrain == 0,
                "bounded-drain probe failed to recover its test-owned queue task");
        });

        AtomicInteger preExistingQueueTask = new AtomicInteger();
        AtomicInteger failedTaskExecutions = new AtomicInteger();
        AtomicInteger drainedAfterFailure = new AtomicInteger();
        context.runOnClient(client -> {
            expect(heldTasks.isEmpty(), "partial-transfer probe started with held tasks");
            expect(queuedTasksAwaitingDrain == 0, "partial-transfer probe started with undrained tasks");
            heldWorld = null;
            destination.queueLightUpdate(preExistingQueueTask::incrementAndGet);
            heldWorld = destination;
            destination.queueLightUpdate(() -> {
                failedTaskExecutions.incrementAndGet();
                throw new IllegalStateException("intentional drain failure probe");
            });
            destination.queueLightUpdate(drainedAfterFailure::incrementAndGet);
            expect(heldTasks.size() == 2, "partial-transfer probe did not capture both tasks");
            queueInsertionsBeforeFailure = 1; // enqueue the throwing task, then fail on its follow-up
            try {
                restoreHeldTasksForFinally(destination);
                throw new AssertionError("injected light-task failure was not observed");
            }
            catch (IllegalStateException drainFailure) {
                expect(drainFailure.getMessage().contains("intentional drain failure probe"),
                    "cleanup drain failed for an unexpected reason: " + drainFailure);
            }
            expect(queueInsertionsBeforeFailure == -1, "second queue-insertion failure was not injected");
            expect(heldWorld == null && heldTasks.isEmpty(), "partial-transfer cleanup retained held state");
            expect(preExistingQueueTask.get() == 1, "cleanup did not process the pre-existing light-queue task");
            expect(failedTaskExecutions.get() == 1, "throwing queued task executed more than once");
            expect(drainedAfterFailure.get() == 1, "cleanup did not drain the follow-up after partial transfer");
            expect(queuedTasksAwaitingDrain == 0, "cleanup left transferred tasks pending");
        });
    }
    private static void expect(boolean condition, String message) {
        assertions++;
        if (!condition) throw new AssertionError(message);
    }
}
