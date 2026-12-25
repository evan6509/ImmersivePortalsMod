package org.immersiveportals.verification;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.InactivityFpsLimit;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.render.PortalViewState;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Times complete frames in natural terrain, with and without portals. It reports numbers and
 * has no limit to pass, because they depend on the machine.
 */
public final class TerrainFrameTimeCheck {
    private static final int WIDTH = 1920, HEIGHT = 1080, VIEW_DISTANCE = 12, TICKS = 200;
    private static final int NVX_AVAILABLE_VIDEO_MEMORY = 0x9049;
    private static final List<String> report = new ArrayList<>();
    private static final List<Long> frames = new ArrayList<>();
    private static boolean measuring;
    private static long frameStart;

    private TerrainFrameTimeCheck() {}

    /** The start of extraction and the end of rendering; waiting for ticks and the display is left out. */
    public static void frameStarts() {
        if (!measuring) return;
        GL11.glFinish();
        frameStart = System.nanoTime();
    }

    public static void frameEnds() {
        if (!measuring || frameStart == 0) return;
        GL11.glFinish();
        frames.add(System.nanoTime() - frameStart);
        frameStart = 0;
    }

    static void runIfEnabled(ClientGameTestContext context, int timeout) {
        if (!System.getProperty("immptl.clientSmoke.play", "").equals("terrain")) return;
        report.clear();
        int oldDistance = context.computeOnClient(client -> client.options.renderDistance().get());
        int[] oldSize = context.computeOnClient(client -> new int[]{client.getWindow().getWidth(), client.getWindow().getHeight()});
        boolean clientAdjusts = IPGlobal.enableClientPerformanceAdjustment, serverAdjusts = IPGlobal.enableServerPerformanceAdjustment;
        // The test client draws one frame per tick, which would count as a slow machine and load less.
        IPGlobal.enableClientPerformanceAdjustment = IPGlobal.enableServerPerformanceAdjustment = false;
        InactivityFpsLimit oldLimit = context.computeOnClient(client -> client.options.inactivityFpsLimit().get());
        context.getInput().resizeWindow(WIDTH, HEIGHT);
        context.runOnClient(client -> {
            client.options.renderDistance().set(VIEW_DISTANCE);
            // Otherwise the later scenes run at 30 frames per second, and the card slows down.
            client.options.inactivityFpsLimit().set(InactivityFpsLimit.MINIMIZED);
        });
        try (TestSingleplayerContext world = context.worldBuilder().setUseConsistentSettings(false)
            .adjustSettings(settings -> { settings.setName("ImmPtl Terrain Smoke"); settings.setSeed("1"); }).create()) {
            context.waitFor(client -> client.level != null && client.player != null && client.gui.screen() == null, timeout);
            report.add(context.computeOnClient(client -> GL11.glGetString(GL11.GL_RENDERER) + ", " + client.getWindow().getWidth()
                + "x" + client.getWindow().getHeight() + ", view distance " + client.options.getEffectiveRenderDistance()));
            Vec3 stand = world.getServer().computeOnServer(server -> {
                ServerLevel overworld = server.overworld();
                BlockPos ground = surface(overworld, 0, 0);
                for (BlockPos pos : BlockPos.betweenClosed(ground.offset(-8, 0, -3), ground.offset(8, 6, 14))) {
                    overworld.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                }
                for (BlockPos pos : BlockPos.betweenClosed(ground.offset(-8, -1, -3), ground.offset(8, -1, 14))) {
                    overworld.setBlock(pos, Blocks.GRASS_BLOCK.defaultBlockState(), 2);
                }
                var player = server.getPlayerList().getPlayers().getFirst();
                player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                player.teleportTo(ground.getX() + 0.5, ground.getY(), ground.getZ() + 0.5);
                return new Vec3(ground.getX() + 0.5, ground.getY(), ground.getZ() + 0.5);
            });
            // The first seconds are slower, until the code that draws is compiled.
            turn(context);
            measure(context, "no portal", "terrain-none", timeout);
            List<UUID> created = new ArrayList<>();
            add(world, created, stand, 0, Level.OVERWORLD, 1000);
            measure(context, "one portal to the overworld", "terrain-one", timeout);
            add(world, created, stand, 3, Level.NETHER, 0);
            measure(context, "two portals, one to the nether", "terrain-two", timeout);
            add(world, created, stand, -3, Level.OVERWORLD, 2000);
            add(world, created, stand, 6, Level.OVERWORLD, 3000);
            add(world, created, stand, -6, Level.NETHER, 1000);
            measure(context, "five portals", "terrain-five", timeout);
            world.getServer().runOnServer(server -> created.forEach(id -> server.overworld().getEntity(id).discard()));
            context.waitFor(client -> PortalViewState.liveViews().isEmpty(), 2400);
            measure(context, "portals removed", "terrain-removed", timeout);
        }
        finally {
            measuring = false;
            IPGlobal.enableClientPerformanceAdjustment = clientAdjusts;
            IPGlobal.enableServerPerformanceAdjustment = serverAdjusts;
            context.getInput().resizeWindow(oldSize[0], oldSize[1]);
            context.runOnClient(client -> {
                client.options.renderDistance().set(oldDistance);
                client.options.inactivityFpsLimit().set(oldLimit);
            });
            try { Files.write(output().resolve("terrain-report.txt"), report); }
            catch (IOException e) { throw new AssertionError(e); }
        }
        System.out.println("ImmPtl terrain frame time check finished");
    }

    private static BlockPos surface(ServerLevel level, int x, int z) {
        level.getChunk(x >> 4, z >> 4);
        return new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
    }

    /** A place in the nether with solid ground and open air ahead. */
    private static BlockPos cave(ServerLevel nether, int startX) {
        for (int x = startX; x < startX + 160; x += 8) for (int z = 0; z < 64; z += 8) for (int y = 40; y < 100; y++) {
            BlockPos feet = new BlockPos(x, y, z);
            if (!nether.getBlockState(feet.below()).isSolidRender()) continue;
            boolean open = true;
            for (BlockPos pos : BlockPos.betweenClosed(feet.offset(-2, 0, -1), feet.offset(2, 4, 20))) {
                if (!nether.getBlockState(pos).isAir()) { open = false; break; }
            }
            if (open) return feet;
        }
        throw new AssertionError("no open cave found");
    }

    private static void add(
        TestSingleplayerContext world, List<UUID> created, Vec3 stand, double x,
        net.minecraft.resources.ResourceKey<Level> to, int distance
    ) {
        created.add(world.getServer().computeOnServer(server -> {
            ServerLevel destination = server.getLevel(to);
            BlockPos exit = to == Level.NETHER ? cave(destination, distance) : surface(destination, distance, 0);
            destination.getChunk(exit);
            if (to != Level.NETHER) for (BlockPos pos : BlockPos.betweenClosed(exit.offset(-3, 0, -2), exit.offset(3, 5, 12))) {
                destination.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            }
            Portal portal = new Portal(Portal.ENTITY_TYPE, server.overworld());
            portal.setPos(stand.add(x, 1.5, 6));
            portal.setOrientationAndSize(new Vec3(-1, 0, 0), new Vec3(0, 1, 0), 2.5, 3);
            portal.setDestinationDimension(to);
            portal.setDestination(new Vec3(exit.getX() + 0.5, exit.getY() + 1.5, exit.getZ() + 0.5));
            if (!server.overworld().addFreshEntity(portal)) throw new AssertionError("portal was not created");
            return portal.getUUID();
        }));
    }

    private static void measure(ClientGameTestContext context, String name, String image, int timeout) {
        look(context, 0);
        context.waitTicks(300);
        context.waitFor(client -> client.levelRenderer.hasRenderedAllSections(), timeout);
        context.takeScreenshot(TestScreenshotOptions.of(image).disableCounterPrefix().withDestinationDir(output()).withSize(WIDTH, HEIGHT));
        context.runOnClient(client -> { frames.clear(); frameStart = 0; measuring = true; });
        turn(context);
        String line = context.computeOnClient(client -> {
            measuring = false;
            if (frames.isEmpty()) throw new AssertionError("no frame was measured");
            double[] ms = frames.stream().mapToDouble(n -> n / 1e6).sorted().toArray();
            double median = ms[ms.length / 2];
            Runtime runtime = Runtime.getRuntime();
            String video = GL.getCapabilities().GL_NVX_gpu_memory_info
                ? ", free video memory " + GL11.glGetInteger(NVX_AVAILABLE_VIDEO_MEMORY) / 1024 + " MB" : "";
            return String.format("%s: median %.2f ms (%.0f per second), 95%% below %.2f ms, worst %.2f ms, %d frames, %d views, heap %d MB%s",
                name, median, 1000 / median, ms[ms.length * 95 / 100], ms[ms.length - 1], ms.length,
                PortalViewState.liveViews().size(), (runtime.totalMemory() - runtime.freeMemory()) >> 20, video);
        });
        report.add(line);
        System.out.println("ImmPtl frame time: " + line);
    }

    /** Turning makes the game list the visible terrain again, as in real play. */
    private static void turn(ClientGameTestContext context) {
        for (int tick = 0; tick < TICKS; tick++) {
            look(context, (float) (20 * Math.sin(tick / 12.0)));
            context.waitTick();
        }
    }

    private static void look(ClientGameTestContext context, float yaw) {
        context.runOnClient(client -> {
            client.player.setYRot(yaw); client.player.yRotO = yaw;
            client.player.setXRot(0); client.player.xRotO = 0;
        });
    }

    private static Path output() { return Path.of(System.getProperty("immptl.clientSmoke.output")); }
}
