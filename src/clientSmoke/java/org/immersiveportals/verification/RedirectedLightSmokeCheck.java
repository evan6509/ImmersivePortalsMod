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

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Real server packets, delayed past redirect scope exit while Overworld stays active. */
public final class RedirectedLightSmokeCheck {
    private static int assertions;
    public static ClientLevel heldWorld;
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
        try {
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
                    destination.queueLightUpdate(heldTasks.removeFirst());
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
        } finally {
            context.runOnClient(client -> { heldWorld = null; heldTasks.clear(); });
        }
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
                    + "scope=integrated connection, explicit server packet sends, controlled client queue delay; remote multiplayer untested\n");
        } catch (java.io.IOException e) { throw new AssertionError(e); }
        System.out.println("ImmPtl queued redirected light smoke passed: 3 packet paths, " + assertions + " assertions");
    }
    private static void expect(boolean condition, String message) {
        assertions++;
        if (!condition) throw new AssertionError(message);
    }
}
