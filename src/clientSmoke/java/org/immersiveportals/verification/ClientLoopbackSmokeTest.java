package org.immersiveportals.verification;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.BlockPos;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.q_misc_util.dimension.DimensionIntId;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** Requires a real, separate-process TCP connection; integrated worlds cannot satisfy it. */
public final class ClientLoopbackSmokeTest implements FabricClientGameTest {
    private static final int TIMEOUT = 1200;
    private static final BlockPos MARKER = new BlockPos(128, 200, 130);
    private int assertions;

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("immptl.clientSmoke.loopback")) return;
        context.waitForScreen(TitleScreen.class);
        try {
            runConnection(context);
        }
        catch (IOException e) {
            throw new AssertionError("could not record loopback client evidence", e);
        }
    }

    private void runConnection(ClientGameTestContext context) throws IOException {
        Path output = Path.of(System.getProperty("immptl.clientSmoke.output"));
        int port = Integer.getInteger("immptl.clientSmoke.loopbackPort");
        expect(port >= 49152 && port <= 65535, "test requires an unused high port");
        String address = "127.0.0.1:" + port;
        Throwable primary = null;
        try {
            context.runOnClient(client -> {
                expect(client.isOfflineDeveloperMode(), "client account services must be offline");
                ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
                    new ServerData("Disposable loopback smoke", address, ServerData.Type.OTHER), false, null);
            });
            context.waitFor(client -> client.level != null && client.player != null
                && client.getConnection() != null && client.gui.screen() == null
                && client.level.getChunk(client.player.chunkPosition().x(), client.player.chunkPosition().z(), ChunkStatus.FULL, false) != null,
                TIMEOUT);
            var listener = context.computeOnClient(client -> client.getConnection());
            var connection = listener.getConnection();
            var player = context.computeOnClient(client -> client.player);
            var serverPlay = new Properties();
            try (var input = Files.newInputStream(output.resolve("server-play.properties"))) { serverPlay.load(input); }
            long serverPid = Long.parseLong(serverPlay.getProperty("pid"));
            context.runOnClient(client -> {
                expect(client.getSingleplayerServer() == null && !connection.isMemoryConnection(),
                    "separate loopback client has no TCP PLAY connection");
                expect(connection.getRemoteAddress() instanceof InetSocketAddress remote
                    && remote.getAddress().getHostAddress().equals("127.0.0.1") && remote.getPort() == port,
                    "client connected outside its isolated loopback endpoint");
                expect(listener.protocol() == ConnectionProtocol.PLAY && connection.isConnected(), "client did not reach PLAY");
                expect(serverPid != ProcessHandle.current().pid() && ProcessHandle.of(serverPid).map(ProcessHandle::isAlive).orElse(false),
                    "server must be a separate live JVM");
                expect(player.getUUID().toString().equals(serverPlay.getProperty("player")), "server/client login identities differ");
                expect(DimensionIntId.clientRecord != null && ClientWorldLoader.getIsInitialized(), "mod login/world ownership not ready");
                expect(client.level.dimension() == Level.OVERWORLD, "client did not join overworld");
                player.setYRot(0); player.yRotO = 0; player.setXRot(0); player.xRotO = 0;
            });
            System.out.println("IMMPTL_LOOPBACK_CLIENT_PLAY pid=" + ProcessHandle.current().pid() + " serverPid=" + serverPid
                + " remote=" + connection.getRemoteAddress() + " memory=" + connection.isMemoryConnection());
            context.waitFor(client -> {
                var remoteWorld = ClientWorldLoader.getOptionalWorld(Level.NETHER);
                return remoteWorld != null && remoteWorld.getBlockState(MARKER).is(Blocks.GOLD_BLOCK)
                    && client.level.entitiesForRendering().iterator().hasNext();
            }, TIMEOUT);
            context.runOnClient(client -> {
                boolean found = false;
                for (var entity : client.level.entitiesForRendering()) if (entity instanceof Portal
                    && entity.getUUID().toString().equals(serverPlay.getProperty("portal"))) found = true;
                expect(found, "server-created portal was not received over TCP");
                expect(client.level.dimension() == Level.OVERWORLD, "client moved before inactive-world baseline");
            });
            Files.writeString(output.resolve("mutate.request"), "ordinary server update requested after received baseline\n");
            int waited;
            try {
                waited = context.waitFor(client -> ClientWorldLoader.getWorld(Level.NETHER).getBlockState(MARKER).is(Blocks.DIAMOND_BLOCK), TIMEOUT);
            }
            catch (AssertionError failure) {
                throw new AssertionError("loopback inactive portal-watch mutation did not arrive", failure);
            }
            context.runOnClient(client -> {
                expect(client.level.dimension() == Level.OVERWORLD && client.getConnection() == listener,
                    "inactive portal-watch update changed the active world or connection");
                expect(!client.level.getBlockState(MARKER).is(Blocks.DIAMOND_BLOCK), "redirected update contaminated source world");
            });
            System.out.println("IMMPTL_LOOPBACK_INACTIVE_WATCH_UPDATE ticks=" + waited);
            var key = context.computeOnClient(client -> client.options.keyUp);
            double sourceZ = context.computeOnClient(client -> client.player.getZ());
            int progress = 0;
            context.getInput().holdKey(key);
            try {
                for (int ticks = 0; ticks < TIMEOUT; ticks++) {
                    context.waitTick();
                    if (context.computeOnClient(client -> client.level.dimension() == Level.NETHER)) break;
                    if (context.computeOnClient(client -> client.player.getZ() > sourceZ + 0.05)) progress++;
                }
            }
            finally { context.getInput().releaseKey(key); }
            expect(progress > 0, "held input never advanced the network player before crossing");
            context.runOnClient(client -> {
                expect(client.level.dimension() == Level.NETHER && client.player == player && client.getConnection() == listener,
                    "network crossing did not retain the connected player/listener");
                expect(client.level.getBlockState(MARKER).is(Blocks.DIAMOND_BLOCK), "watched destination state did not survive crossing");
                player.setXRot(20); player.xRotO = 20;
            });
            context.waitFor(client -> Files.exists(output.resolve("server-arrival.properties")), TIMEOUT);
            expect(Files.readString(output.resolve("server-arrival.properties")).contains("portalCallback=true"),
                "server did not accept the actual portal packet and run its callback");
            context.waitTicks(20);
            capture(context, output, "loopback-after-crossing");
            Files.writeString(output.resolve("client-play.properties"), "pid=" + ProcessHandle.current().pid() + "\nserverPid=" + serverPid
                + "\nremote=" + connection.getRemoteAddress() + "\nprotocol=PLAY\nmemory=false\nsourceProgressSamples=" + progress + "\n");
        }
        catch (RuntimeException | Error | IOException failure) { primary = failure; throw failure; }
        finally {
            try {
                context.runOnClient(client -> {
                    if (client.getConnection() != null) {
                        client.getConnection().getConnection().disconnect(Component.literal("Disposable loopback smoke finished"));
                    }
                    client.disconnect(new TitleScreen(), false);
                });
                context.waitForScreen(TitleScreen.class);
                context.runOnClient(client -> {
                    expect(client.level == null && client.player == null && client.getConnection() == null,
                        "loopback client disconnect did not finish");
                    expect(!ClientWorldLoader.getIsInitialized() && ClientWorldLoader.WORLD_RENDERER_MAP.isEmpty()
                        && DimensionIntId.clientRecord == null, "mod owners survived network disconnect");
                });
                System.out.println("IMMPTL_LOOPBACK_CLIENT_DISCONNECT");
            }
            catch (RuntimeException | Error cleanup) {
                if (primary == null) throw cleanup;
                primary.addSuppressed(cleanup);
            }
        }
        context.waitFor(client -> Files.exists(output.resolve("server-disconnect.properties")), TIMEOUT);
        expect(Files.exists(output.resolve("server-disconnect.properties")), "dedicated server did not observe orderly disconnect");
        capture(context, output, "loopback-return-title");
        Files.writeString(output.resolve("loopback-report.txt"), "PASS: separate client JVM, loopback TCP login/PLAY/readiness, inactive portal-watch block mutation, held-input on-foot portal crossing and server packet callback, orderly disconnect\nassertions=" + assertions
            + "\nscope=one offline test player; no second simultaneous player, boat/rotated return, sign/entity/container network assertion, or external server\n");
        System.out.println("ImmPtl separate loopback client smoke passed: assertions=" + assertions);
    }

    private void capture(ClientGameTestContext context, Path output, String name) {
        context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix().withDestinationDir(output).withSize(960, 540));
    }

    private void expect(boolean condition, String message) {
        assertions++;
        if (!condition) throw new AssertionError(message);
    }
}
