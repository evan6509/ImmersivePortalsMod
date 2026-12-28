package org.immersiveportals.verification;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.portal.EndPortalEntity;
import qouteall.imm_ptl.core.portal.global_portals.GlobalPortalStorage;
import qouteall.imm_ptl.core.portal.global_portals.VerticalConnectingPortal;
import qouteall.imm_ptl.peripheral.dim_stack.DimStackInfo;
import qouteall.imm_ptl.core.portal.Mirror;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.portal.PortalManipulation;
import qouteall.imm_ptl.core.portal.nether_portal.NetherPortalEntity;
import qouteall.imm_ptl.core.render.GuiPortalRendering;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;
import qouteall.q_misc_util.my_util.DQuaternion;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.StreamSupport;

/** What a player does first: look at several kinds of portals, light a nether portal, walk through it and back. */
public final class NormalPlaySmokeCheck {
    private static final int WIDTH = 960, HEIGHT = 540;
    private static final int GROUND = -60;
    private static final double EYE = GROUND + 1.62;
    private static final List<String> report = new ArrayList<>();
    private static final List<String> failures = new ArrayList<>();

    private NormalPlaySmokeCheck() {}

    public static void runIfEnabled(ClientGameTestContext context, TestSingleplayerContext world, int timeout) {
        String part = System.getProperty("immptl.clientSmoke.play", "");
        if (part.isEmpty() || part.equals("terrain")) return; // {@link TerrainFrameTimeCheck}
        report.clear();
        failures.clear();
        try {
            context.runOnClient(client -> client.options.bobView().set(true));
            if (part.equals("gallery")) gallery(context, world, timeout);
            else if (part.equals("fuse")) fuse(context, world, timeout);
            else if (part.equals("nested")) nested(context, world, timeout);
            else if (part.equals("nether")) netherPortal(context, world, timeout);
            else if (part.equals("cameras")) cameras(context, world, timeout);
            else throw new AssertionError("client_play_smoke must be gallery, fuse, nested, nether, cameras or terrain, not " + part);
        }
        finally {
            try {
                Files.write(output().resolve("normal-play-report.txt"), report);
            }
            catch (IOException e) { throw new AssertionError(e); }
        }
        if (!failures.isEmpty()) throw new AssertionError("Normal play checks failed: " + failures);
        System.out.println("ImmPtl normal play smoke passed: " + report.size() + " checks");
    }

    private static void fuse(ClientGameTestContext context, TestSingleplayerContext world, int timeout) {
        List<UUID> ids = world.getServer().computeOnServer(server -> {
            ServerLevel level = server.overworld();
            fill(level, -9, GROUND, -2, 9, GROUND + 6, 16, Blocks.AIR.defaultBlockState());
            server.getPlayerList().getPlayers().getFirst().teleportTo(0.5, GROUND, 0.5);
            room(server.getLevel(Level.NETHER), 0, DyeColor.LIME, DyeColor.BLUE);
            Portal fused = portal(level, 0.5, 0);
            fused.setFuseView(true);
            Portal sky = portal(level, -2.5, 0);
            sky.setDestinationDimension(Level.OVERWORLD);
            sky.setDestination(new Vec3(0, 220, 0));
            sky.setFuseView(true);
            fill(level, -9, GROUND, 14, 4, GROUND + 5, 14, concrete(DyeColor.RED));
            // Between the aperture (z=7) and the virtual wall (z=11.5).
            fill(level, 1, GROUND, 9, 2, GROUND + 3, 9, concrete(DyeColor.BLUE));
            Portal outer = portal(level, 3.5, 0);
            outer.setDestinationDimension(Level.OVERWORLD);
            outer.setDestination(new Vec3(40.5, GROUND + 1.5, 0.5));
            Portal inner = portal(level, 42.5, 0);
            inner.setPos(42.5, GROUND + 1.5, 5);
            inner.setFuseView(true);
            inner.setScaling(2);
            inner.setRotation(DQuaternion.rotationByDegrees(new Vec3(0, 1, 0), 90));
            List<Portal> portals = List.of(fused, sky, outer, inner);
            portals.forEach(level::addFreshEntity);
            return portals.stream().map(Portal::getUUID).toList();
        });
        look(context, 0, 0);
        context.waitFor(client -> ClientWorldLoader.getOptionalWorld(Level.NETHER) != null
            && ClientWorldLoader.getWorld(Level.NETHER).getBlockState(new BlockPos(0, 202, 5))
                .is(Blocks.CONCRETE.pick(DyeColor.LIME)), timeout);
        context.waitTicks(100);
        BufferedImage image = capture(context, "play-fuse");
        expectColor(image, "destination in front of local wall", 0, 0.4, Hue.GREEN);
        expectColor(image, "local block behind aperture occludes destination", 1.2, 0.4, Hue.BLUE);
        expectColor(image, "empty destination preserves local wall", -2.5, 0.4, Hue.RED);
        expectColor(image, "nested rotated scaled fuse", 3.5, 0.4, Hue.BLUE);

        world.getServer().runOnServer(server -> {
            ServerLevel level = server.overworld(), nether = server.getLevel(Level.NETHER);
            ids.forEach(id -> level.getEntity(id).discard());
            level.setBlockAndUpdate(new BlockPos(0, -50, 0), Blocks.BARRIER.defaultBlockState());
            server.getPlayerList().getPlayers().getFirst().teleportTo(0.5, -49, 0.5);
            for (var type : VerticalConnectingPortal.ConnectorType.values()) {
                var link = VerticalConnectingPortal.createConnectingPortal(level, type, nether,
                    1, false, 0, -54, -41,
                    type == VerticalConnectingPortal.ConnectorType.floor ? 0 : 220,
                    type == VerticalConnectingPortal.ConnectorType.floor ? 200 : 256);
                DimStackInfo.initializeFuseViewProperty(link);
                GlobalPortalStorage.get(level).addPortal(link);
            }
            fill(nether, -6, 195, -6, 6, 195, 6, concrete(DyeColor.LIME));
            fill(nether, -6, 196, -6, 6, 196, 6, Blocks.AIR.defaultBlockState());
            fill(nether, -6, 225, -6, 6, 225, 6, concrete(DyeColor.MAGENTA));
            for (int y : new int[]{197, 223}) {
                fill(nether, -6, y, -6, 6, y, 6, Blocks.SEA_LANTERN.defaultBlockState());
                fill(nether, -4, y, -4, 4, y, 4, Blocks.AIR.defaultBlockState());
            }
        });
        look(context, 0, 90);
        context.waitTicks(100);
        expectAhead(capture(context, "play-fuse-floor"), "floor connector", 0.1, 0.1, Hue.GREEN);
        look(context, 0, -90);
        context.waitTicks(60);
        expectAhead(capture(context, "play-fuse-ceiling"), "ceiling connector", 0.1, 0.1, Hue.MAGENTA);

        world.getServer().runOnServer(server -> {
            GlobalPortalStorage.get(server.overworld()).removePortals(p -> p instanceof VerticalConnectingPortal);
        });
        look(context, 0, 90);
        double stationaryY = Double.NaN;
        for (var mode : List.of(IPGlobal.EndPortalMode.scaledView, IPGlobal.EndPortalMode.scaledViewRotating)) {
            world.getServer().runOnServer(server -> {
                var level = server.overworld();
                level.getEntitiesOfClass(EndPortalEntity.class, new net.minecraft.world.phys.AABB(-4, -60, -4, 4, -48, 4))
                    .forEach(Portal::discard);
                var previous = IPGlobal.endPortalMode;
                try {
                    IPGlobal.endPortalMode = mode;
                    EndPortalEntity.onEndPortalComplete(level, new Vec3(0.5, -51, 0.5));
                } finally {
                    IPGlobal.endPortalMode = previous;
                }
            });
            context.waitFor(client -> ClientWorldLoader.getOptionalWorld(Level.END) != null, timeout);
            context.waitTicks(40);
            // Place the marker after the dragon fight has initialized the island.
            world.getServer().runOnServer(server -> {
                var end = server.getLevel(Level.END);
                fill(end, -24, 110, -24, 24, 110, 24, concrete(DyeColor.MAGENTA));
                fill(end, 32, 110, -5, 43, 110, 5, concrete(DyeColor.LIME));
                if (!end.getBlockState(new BlockPos(0, 110, 0)).is(Blocks.CONCRETE.pick(DyeColor.MAGENTA))) {
                    throw new AssertionError("failed to place End marker");
                }
            });
            context.waitFor(client -> ClientWorldLoader.getWorld(Level.END).getBlockState(new BlockPos(0, 110, 0))
                .is(Blocks.CONCRETE.pick(DyeColor.MAGENTA)), 240);
            context.waitTicks(80);
            BufferedImage endView = capture(context, "play-fuse-" + mode);
            expectAhead(endView, mode.toString(), 0.04, 0.04, Hue.MAGENTA);
            // The center stays magenta even if rotation is lost. The +X lime marker
            // starts left of center and sweeps down as the portal turns 0.5°/tick.
            double markerY = endMarkerY(endView);
            if (mode == IPGlobal.EndPortalMode.scaledView) {
                stationaryY = markerY;
                check("static End marker on horizontal axis", Math.abs(markerY - HEIGHT / 2) < 10, "y=" + markerY);
            } else {
                check("rotating End marker moves down", markerY - stationaryY > 25, "y=" + markerY);
            }
        }
    }

    private static double endMarkerY(BufferedImage image) {
        int count = 0, sumY = 0;
        for (int y = HEIGHT / 2 - 94; y < HEIGHT / 2 + 94; y++) {
            for (int x = WIDTH / 2 - 94; x < WIDTH / 2 + 94; x++) {
                int rgb = image.getRGB(x, y);
                int g = green(rgb);
                if (g > 55 && g > 1.6 * red(rgb) && g > 3 * blue(rgb)) {
                    count++;
                    sumY += y;
                }
            }
        }
        return count > 100 ? (double) sumY / count : Double.NaN;
    }

    private static void nested(ClientGameTestContext context, TestSingleplayerContext world, int timeout) {
        world.getServer().runOnServer(server -> {
            ServerLevel level = server.overworld();
            fill(level, -5, GROUND, -3, 5, GROUND + 5, 9, Blocks.AIR.defaultBlockState());
            server.getPlayerList().getPlayers().getFirst().teleportTo(0.5, GROUND, 0.5);
            Portal outer = portal(level, 0.5, 0);
            outer.setDestinationDimension(Level.OVERWORLD);
            outer.setDestination(new Vec3(40.5, GROUND + 1.5, 0.5));
            level.addFreshEntity(outer);
            room(server.getLevel(Level.NETHER), 0, DyeColor.LIME, DyeColor.BLUE);
            Portal inner = portal(level, 40.5, 0);
            inner.setPos(40.5, GROUND + 1.5, 5);
            inner.setOrientationAndSize(new Vec3(-1, 0, 0), new Vec3(0, 1, 0), 4, 4);
            level.addFreshEntity(inner);
        });
        look(context, 0, 0);
        context.waitFor(client -> ClientWorldLoader.getOptionalWorld(Level.NETHER) != null
            && ClientWorldLoader.getWorld(Level.NETHER).getBlockState(new BlockPos(0, 202, 5))
                .is(Blocks.CONCRETE.pick(DyeColor.LIME)), timeout);
        context.waitTicks(80);
        BufferedImage clear = capture(context, "nested-clear");
        expectColor(clear, "nested destination", 1.1, 0.3, Hue.GREEN);
        world.getServer().runOnServer(server -> {
            ServerLevel level = server.overworld();
            fill(level, 41, GROUND, 3, 42, GROUND + 2, 3, Blocks.STAINED_GLASS.pick(DyeColor.RED).defaultBlockState());
            // Keep the water behind the exit plane and in front of the nested aperture.
            for (int z : new int[]{2, 4}) fill(level, 38, GROUND, z, 39, GROUND + 2, z,
                Blocks.OAK_FENCE_GATE.defaultBlockState().setValue(net.minecraft.world.level.block.FenceGateBlock.OPEN, true));
            fill(level, 38, GROUND, 3, 39, GROUND + 2, 3, Blocks.WATER.defaultBlockState());
        });
        context.waitTicks(30);
        BufferedImage tinted = capture(context, "nested-translucent");
        int before = pixel(clear, 1.1, 0.3), glass = pixel(tinted, 1.1, 0.3);
        check("red glass blends over the nested view", red(glass) > red(before) + 10
            && green(glass) < green(before) && green(glass) > 25, hex(before) + " -> " + hex(glass));
        before = pixel(clear, -0.1, 0.3);
        int water = pixel(tinted, -0.1, 0.3);
        check("water blends over the nested view", blue(water) > blue(before) + 10
            && green(water) < green(before) && green(water) > 25, hex(before) + " -> " + hex(water));
    }

    private static void gallery(ClientGameTestContext context, TestSingleplayerContext world, int timeout) {
        List<UUID> portals = world.getServer().computeOnServer(server -> {
            ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
            ServerLevel overworld = server.overworld(), nether = server.getLevel(Level.NETHER);
            fill(overworld, -12, GROUND, -8, 12, GROUND + 6, 16, Blocks.AIR.defaultBlockState());
            fill(overworld, -24, GROUND, -7, 12, GROUND + 5, -7, concrete(DyeColor.RED));
            player.teleportTo(0.5, GROUND, 0.5);
            // Looking along +z meets the first color; a portal turned by 90 degrees meets the second.
            room(nether, 0, DyeColor.LIME, DyeColor.BLUE);
            room(nether, 40, DyeColor.LIME, DyeColor.BLUE);
            room(nether, 80, DyeColor.ORANGE, DyeColor.WHITE);
            room(nether, 120, DyeColor.MAGENTA, DyeColor.WHITE);
            List<Portal> created = new ArrayList<>();
            created.add(portal(overworld, 6.5, 0));
            Portal turned = portal(overworld, 3.5, 40);
            turned.setRotation(DQuaternion.rotationByDegrees(new Vec3(0, 1, 0), 90));
            created.add(turned);
            Portal scaled = portal(overworld, 0.5, 80);
            scaled.setScaling(2);
            created.add(scaled);
            Portal round = portal(overworld, -2.5, 120);
            PortalManipulation.makePortalRound(round, 30);
            created.add(round);
            Mirror mirror = new Mirror(Mirror.ENTITY_TYPE, overworld);
            place(mirror, -5.5);
            mirror.setDestinationDimension(Level.OVERWORLD);
            mirror.setDestination(mirror.getOriginPos());
            created.add(mirror);
            created.forEach(overworld::addFreshEntity);
            return created.stream().map(Portal::getUUID).toList();
        });
        look(context, 0, 0);
        context.waitFor(client -> portals.stream().allMatch(id -> StreamSupport
            .stream(client.level.entitiesForRendering().spliterator(), false).anyMatch(e -> e.getUUID().equals(id))), timeout);
        context.waitFor(client -> ClientWorldLoader.getWorld(Level.NETHER).getBlockState(new BlockPos(120, 202, 5))
            .is(Blocks.CONCRETE.pick(DyeColor.MAGENTA)), timeout);
        context.waitTicks(100);
        BufferedImage image = capture(context, "play-gallery");
        expectColor(image, "plain portal", 6.5, 0, Hue.GREEN);
        expectColor(image, "turned portal", 3.5, 0, Hue.BLUE);
        expectColor(image, "scaled portal", 0.5, 0.6, Hue.ORANGE);
        expectColor(image, "round portal", -2.5, 0, Hue.MAGENTA);
        expectNot(image, "round portal corner", -2.5 + 0.93, 1.4, Hue.MAGENTA);
        expectColor(image, "mirror", -5.5, 0.9, Hue.RED);

        // A translucent block in front of a portal is drawn over the view, not under it.
        world.getServer().runOnServer(server -> fill(server.overworld(), 4, GROUND, 5, 5, GROUND + 2, 5,
            Blocks.STAINED_GLASS.pick(DyeColor.RED).defaultBlockState()));
        context.waitTicks(20);
        BufferedImage behindGlass = capture(context, "play-glass");
        int before = pixel(image, 6.5, 0), after = pixel(behindGlass, 6.5, 0);
        check("glass tints the portal view", red(after) > red(before) + 10 && green(after) < green(before) && green(after) > 25,
            hex(before) + " -> " + hex(after));

        // An open screen does not hide the portals behind it.
        context.runOnClient(client -> client.setScreenAndShow(new net.minecraft.client.gui.screens.PauseScreen(false)));
        context.waitTicks(3);
        expectColor(capture(context, "play-screen"), "turned portal behind an open screen", 3.5, 0, Hue.BLUE);
        context.runOnClient(client -> client.setScreenAndShow(null));

        // Two views show the world where these blocks change, and the main camera does not.
        world.getServer().runOnServer(server -> {
            ServerLevel nether = server.getLevel(Level.NETHER);
            fill(nether, 45, 198, -4, 45, 206, 4, concrete(DyeColor.ORANGE));
            fill(nether, 116, 198, 5, 124, 206, 5, concrete(DyeColor.LIME));
        });
        context.waitTicks(20);
        BufferedImage changed = capture(context, "play-changed-blocks");
        expectColor(changed, "wall changed behind the turned portal", 3.5, 0, Hue.ORANGE);
        expectColor(changed, "wall changed behind the round portal", -2.5, 0, Hue.GREEN);

        // A portal onto its own position must continue the scene exactly, also while bobbing.
        world.getServer().runOnServer(server -> {
            portals.forEach(id -> server.overworld().getEntity(id).discard());
            ServerLevel overworld = server.overworld();
            fill(overworld, 4, GROUND, 5, 5, GROUND + 2, 5, Blocks.AIR.defaultBlockState());
            for (int x = -8; x <= 8; x++) for (int y = GROUND; y < GROUND + 5; y++) {
                overworld.setBlockAndUpdate(new BlockPos(x, y, 14), concrete((x + y & 1) == 0 ? DyeColor.WHITE : DyeColor.BLACK));
            }
            Portal same = new Portal(Portal.ENTITY_TYPE, overworld);
            place(same, 0.5);
            same.setDestinationDimension(Level.OVERWORLD);
            same.setDestination(same.getOriginPos());
            overworld.addFreshEntity(same);
        });
        context.waitTicks(60);
        BufferedImage still = capture(context, "play-seam-still");
        context.getInput().holdKey(options -> options.keyUp);
        context.waitTicks(9);
        capture(context, "play-seam-walking");
        context.getInput().releaseKey(options -> options.keyUp);
        // The checkerboard has only two colors, so a misplaced view shows other ones at the seam.
        check("same-place portal shows the wall", brightness(pixel(still, 0.5, 0)) > 0, hex(pixel(still, 0.5, 0)));
        world.getServer().runOnServer(server -> server.overworld().getEntitiesOfClass(Portal.class,
            new net.minecraft.world.phys.AABB(-10, GROUND - 5, -10, 10, GROUND + 10, 20)).forEach(Portal::discard));
        context.waitTicks(5);
    }

    private static void cameras(ClientGameTestContext context, TestSingleplayerContext world, int timeout) {
        world.getServer().runOnServer(server -> {
            ServerLevel overworld = server.overworld(), nether = server.getLevel(Level.NETHER);
            fill(overworld, -12, GROUND, -8, 12, GROUND + 6, 16, Blocks.AIR.defaultBlockState());
            room(nether, 0, DyeColor.LIME, DyeColor.GRAY);
            fill(nether, -4, 198, -5, 4, 206, -5, concrete(DyeColor.ORANGE));
            Portal portal = portal(overworld, 0.5, 0);
            overworld.addFreshEntity(portal);
            PortalManipulation.completeBiWayPortal(portal, Portal.ENTITY_TYPE);
            server.getPlayerList().getPlayers().getFirst().teleportTo(0.5, GROUND, 6);
        });
        look(context, 180, 0);
        context.waitFor(client -> ClientWorldLoader.getWorld(Level.NETHER).getBlockState(new BlockPos(0, 202, -5))
            .is(Blocks.CONCRETE.pick(DyeColor.ORANGE)), timeout);
        // The camera is four blocks behind the player and the portal one block.
        context.runOnClient(client -> client.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
        context.waitTicks(100);
        BufferedImage behind = capture(context, "play-third-person");
        expectAhead(behind, "the room around the third-person camera", 0.42, 0.1, Hue.ORANGE);
        expectAhead(behind, "the player's side through the portal behind them", 0.22, -0.25, Hue.GREEN);
        // A wall on the far side stops the camera, which otherwise would look at its back.
        world.getServer().runOnServer(server -> fill(server.getLevel(Level.NETHER), -4, 198, 2, 4, 206, 2, concrete(DyeColor.CYAN)));
        context.waitTicks(20);
        BufferedImage blocked = capture(context, "play-third-person-wall");
        expectAhead(blocked, "the view from in front of a wall behind the camera", 0.35, -0.25, Hue.GREEN);
        world.getServer().runOnServer(server -> fill(server.getLevel(Level.NETHER), -4, 198, 2, 4, 206, 2, Blocks.AIR.defaultBlockState()));
        context.runOnClient(client -> client.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));

        RenderTarget[] target = new RenderTarget[1];
        context.runOnClient(client -> {
            target[0] = new TextureTarget("gui portal check", 2, 2, true, GpuFormat.RGBA8_UNORM);
            client.setScreenAndShow(new GuiViewScreen(target[0]));
        });
        context.waitTicks(40);
        BufferedImage gui = capture(context, "play-gui-view");
        expectAhead(gui, "a view drawn in a GUI", 0.3, 0.1, Hue.ORANGE);
        context.runOnClient(client -> client.setScreenAndShow(null));
        context.waitTicks(3);
        context.runOnClient(client -> target[0].destroyBuffers());

        // Two views of the sky. Walking from one to the other changes which one is drawn first.
        world.getServer().runOnServer(server -> {
            ServerLevel overworld = server.overworld();
            overworld.getEntitiesOfClass(Portal.class, new net.minecraft.world.phys.AABB(-10, GROUND - 5, -10, 10, GROUND + 10, 20))
                .forEach(Portal::discard);
            for (double x : new double[]{3.5, -2.5}) {
                Portal sky = portal(overworld, x, 0);
                sky.setDestinationDimension(Level.OVERWORLD);
                sky.setDestination(new Vec3(x, 250, 0.5));
                overworld.addFreshEntity(sky);
            }
            server.getPlayerList().getPlayers().getFirst().teleportTo(3.5, GROUND, 0.5);
        });
        look(context, 0, 0);
        context.waitTicks(60);
        for (double x : new double[]{3.5, -2.5}) {
            world.getServer().runOnServer(server -> server.getPlayerList().getPlayers().getFirst().teleportTo(x, GROUND, 0.5));
            context.waitTicks(20);
            BufferedImage image = capture(context, "play-sky-from-" + (x > 0 ? "left" : "right"));
            for (double portal : new double[]{3.5, -2.5}) {
                // Above the horizon the edge of the opening must be invisible.
                int seen = pixel(image, portal - x + 0.5 + 0.9, 0.9), open = pixel(image, portal - x + 0.5 + 1.1, 0.9);
                check("the sky is behind the " + (portal > 0 ? "left" : "right") + " portal", Math.abs(red(seen) - red(open)) < 6
                    && Math.abs(green(seen) - green(open)) < 6 && Math.abs(blue(seen) - blue(open)) < 6, hex(seen) + " and " + hex(open));
            }
        }

        // Stepping sideways without turning shows other terrain through the opening.
        world.getServer().runOnServer(server -> {
            ServerLevel overworld = server.overworld();
            overworld.getEntitiesOfClass(Portal.class, new net.minecraft.world.phys.AABB(-10, GROUND - 5, -10, 10, GROUND + 10, 20))
                .forEach(Portal::discard);
            Portal same = portal(overworld, 3.5, 0);
            same.setDestinationDimension(Level.OVERWORLD);
            // Far enough away that the main view does not draw the same sections.
            same.setDestination(same.getOriginPos().add(0, 0, 64));
            overworld.addFreshEntity(same);
            server.getPlayerList().getPlayers().getFirst().teleportTo(0.5, GROUND, 0.5);
        });
        context.waitTicks(60);
        world.getServer().runOnServer(server -> server.getPlayerList().getPlayers().getFirst().teleportTo(7.5, GROUND, 0.5));
        context.waitTicks(20);
        expectAhead(capture(context, "play-side-step"), "the ground through the portal after a side step", 0.615, -0.05, Hue.GREEN);
    }

    /** Asks for a view of the room each frame, as a mod's screen would. */
    private static final class GuiViewScreen extends net.minecraft.client.gui.screens.Screen {
        private final RenderTarget target;

        GuiViewScreen(RenderTarget target) {
            super(net.minecraft.network.chat.Component.literal("view"));
            this.target = target;
        }

        @Override
        public void extractRenderState(net.minecraft.client.gui.GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
            super.extractRenderState(graphics, mouseX, mouseY, delta);
            GuiPortalRendering.submitNextFrameRendering(new WorldRenderInfo.Builder()
                .setWorld(ClientWorldLoader.getWorld(Level.NETHER)).setCameraPos(new Vec3(0.5, 202.5, 2.5))
                .setCameraTransformation(new org.joml.Matrix4f()).setOverwriteCameraTransformation(true)
                .setEnableViewBobbing(false).setDoRenderSky(false).setHasFog(false).build(), target);
            graphics.blit(target.getColorTextureView(), com.mojang.blaze3d.systems.RenderSystem.getSamplerCache()
                    .getClampToEdge(com.mojang.blaze3d.textures.FilterMode.LINEAR),
                width / 4, height / 4, width * 3 / 4, height * 3 / 4, 0, 1, 1, 0);
        }

        @Override
        public boolean isPauseScreen() { return false; }
    }

    private static void netherPortal(ClientGameTestContext context, TestSingleplayerContext world, int timeout) {
        world.getServer().runOnServer(server -> {
            ServerLevel overworld = server.overworld();
            fill(overworld, -12, GROUND, -8, 12, GROUND + 6, 18, Blocks.AIR.defaultBlockState());
            fill(overworld, -1, GROUND - 1, 12, 2, GROUND + 3, 12, Blocks.OBSIDIAN.defaultBlockState());
            fill(overworld, 0, GROUND, 12, 1, GROUND + 2, 12, Blocks.AIR.defaultBlockState());
            ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
            player.teleportTo(1, GROUND, 9.2);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FLINT_AND_STEEL));
        });
        context.waitTicks(10);
        // Aim at the top of the lower frame, 3.3 blocks away and 1.62 below the eyes.
        look(context, 0, (float) Math.toDegrees(Math.atan2(1.62, 3.3)));
        context.waitTicks(3);
        context.getInput().pressKey(options -> options.keyUse);
        context.waitFor(client -> StreamSupport.stream(client.level.entitiesForRendering().spliterator(), false)
            .anyMatch(e -> e instanceof NetherPortalEntity), Math.max(timeout, 1200));
        look(context, 0, 0);
        ResourceKey<Level> destination = context.computeOnClient(client -> StreamSupport
            .stream(client.level.entitiesForRendering().spliterator(), false)
            .filter(e -> e instanceof NetherPortalEntity).map(e -> ((Portal) e).getDestDim()).findFirst().orElseThrow());
        check("lighting the frame made a nether portal", destination == Level.NETHER, destination.identifier().toString());
        // Give the player something recognizable to look at on the other side.
        world.getServer().runOnServer(server -> {
            Portal portal = server.overworld().getEntitiesOfClass(NetherPortalEntity.class,
                new net.minecraft.world.phys.AABB(-3, GROUND - 3, 10, 4, GROUND + 6, 15)).getFirst();
            ServerLevel nether = server.getLevel(Level.NETHER);
            Vec3 forward = portal.transformLocalVec(new Vec3(0, 0, 1)), exit = portal.transformPoint(new Vec3(1, GROUND, 12.5));
            Vec3 side = portal.transformLocalVec(new Vec3(1, 0, 0));
            for (int along = 1; along <= 6; along++) for (int across = -3; across <= 3; across++) for (int up = -1; up <= 4; up++) {
                Vec3 at = exit.add(forward.scale(along)).add(side.scale(across)).add(0, up + 0.5, 0);
                BlockState state = along == 6 ? concrete(DyeColor.CYAN) : up == -1 ? concrete(DyeColor.WHITE)
                    : up == 4 ? Blocks.SEA_LANTERN.defaultBlockState() : Blocks.AIR.defaultBlockState();
                nether.setBlockAndUpdate(BlockPos.containing(at), state);
            }
        });
        context.waitTicks(120);
        BufferedImage lit = capture(context, "play-nether-portal");
        int seen = lit.getRGB(WIDTH / 2, HEIGHT / 2 - 40);
        check("the nether is visible through the portal", Hue.CYAN.matches(seen), hex(seen));
        int first = cross(context, Level.NETHER, "play-arrived", timeout).getRGB(WIDTH / 2, HEIGHT / 2 - 40);
        check("the nether is drawn right after arriving", Hue.CYAN.matches(first), hex(first));
        int wall = capture(context, "play-in-nether").getRGB(WIDTH / 2, HEIGHT / 2 - 40);
        check("the player arrived in front of the wall", Hue.CYAN.matches(wall), hex(wall));
        look(context, 180, 0);
        context.waitTicks(60);
        BufferedImage back = capture(context, "play-look-back");
        int home = back.getRGB(WIDTH / 2, HEIGHT / 2 + 60);
        check("the overworld is visible from the nether", green(home) > red(home) && green(home) > blue(home), hex(home));
        first = cross(context, Level.OVERWORLD, "play-returned", timeout).getRGB(WIDTH / 2, HEIGHT / 2 + 60);
        check("the overworld is drawn right after returning", green(first) > red(first) && green(first) > blue(first), hex(first));
        boolean alive = context.computeOnClient(client -> client.player.isAlive() && client.getConnection().isAcceptingMessages());
        check("the player came back alive and connected", alive, "");
    }

    private static BufferedImage cross(ClientGameTestContext context, ResourceKey<Level> to, String name, int timeout) {
        context.getInput().holdKey(options -> options.keyUp);
        boolean arrived = false;
        try {
            for (int tick = 0; tick < 100 && !arrived; tick++) {
                context.waitTick();
                arrived = context.computeOnClient(client -> client.level.dimension() == to);
            }
        }
        finally {
            context.getInput().releaseKey(options -> options.keyUp);
        }
        BufferedImage first = capture(context, name);
        check("walking through reached " + to.identifier(), arrived, "");
        // A server correction would send the player back.
        context.waitTicks(20);
        check("the player stayed in " + to.identifier(),
            context.computeOnClient(client -> client.level.dimension() == to), "");
        return first;
    }

    private static Portal portal(ServerLevel level, double x, int room) {
        Portal portal = new Portal(Portal.ENTITY_TYPE, level);
        place(portal, x);
        portal.setDestinationDimension(Level.NETHER);
        portal.setDestination(new Vec3(room + 0.5, 202.5, 0.5));
        return portal;
    }

    private static void place(Portal portal, double x) {
        portal.setPos(x, GROUND + 1.5, 7);
        portal.setOrientationAndSize(new Vec3(-1, 0, 0), new Vec3(0, 1, 0), 2, 3);
    }

    private static void room(ServerLevel level, int centerX, DyeColor forward, DyeColor sideways) {
        for (int x = -5; x <= 5; x++) for (int y = -5; y <= 5; y++) for (int z = -5; z <= 5; z++) {
            BlockState state = Blocks.AIR.defaultBlockState();
            if (Math.abs(y) == 5) state = Blocks.SEA_LANTERN.defaultBlockState();
            else if (z == 5) state = concrete(forward);
            else if (x == 5) state = concrete(sideways);
            else if (x == -5 || z == -5) state = concrete(DyeColor.GRAY);
            level.setBlock(new BlockPos(centerX + x, 202 + y, z), state, 2);
        }
    }

    private static BlockState concrete(DyeColor color) {
        return Blocks.CONCRETE.pick(color).defaultBlockState();
    }

    private static void fill(ServerLevel level, int x0, int y0, int z0, int x1, int y1, int z1, BlockState state) {
        for (BlockPos pos : BlockPos.betweenClosed(x0, y0, z0, x1, y1, z1)) level.setBlock(pos, state, 2);
    }

    private static void look(ClientGameTestContext context, float yaw, float pitch) {
        context.runOnClient(client -> {
            client.player.setYRot(yaw); client.player.yRotO = yaw;
            client.player.setXRot(pitch); client.player.xRotO = pitch;
        });
    }

    private static BufferedImage capture(ClientGameTestContext context, String name) {
        Path file = context.takeScreenshot(TestScreenshotOptions.of(name)
            .disableCounterPrefix().withDestinationDir(output()).withSize(WIDTH, HEIGHT));
        try { return ImageIO.read(file.toFile()); }
        catch (IOException e) { throw new AssertionError(e); }
    }

    private static Path output() {
        return Path.of(System.getProperty("immptl.clientSmoke.output"));
    }

    /** The pixel of a point on the portals' plane, seen from the gallery position with the default field of view. */
    private static int pixel(BufferedImage image, double x, double aboveCenter) {
        double focal = HEIGHT / 2.0 / Math.tan(Math.toRadians(35));
        return image.getRGB((int) (WIDTH / 2.0 - focal * (x - 0.5) / 6.5),
            (int) (HEIGHT / 2.0 - focal * (GROUND + 1.5 + aboveCenter - EYE) / 6.5));
    }

    /** Checks a point given by the slopes to the right of and above the center of the view. */
    private static void expectAhead(BufferedImage image, String name, double right, double up, Hue hue) {
        double focal = HEIGHT / 2.0 / Math.tan(Math.toRadians(35));
        int color = image.getRGB((int) (WIDTH / 2.0 + focal * right), (int) (HEIGHT / 2.0 - focal * up));
        check(name + " shows " + hue, hue.matches(color), hex(color));
    }

    private static void expectColor(BufferedImage image, String name, double x, double above, Hue hue) {
        int color = pixel(image, x, above);
        check(name + " shows " + hue, hue.matches(color), hex(color));
    }

    private static void expectNot(BufferedImage image, String name, double x, double above, Hue hue) {
        int color = pixel(image, x, above);
        check(name + " does not show " + hue, !hue.matches(color), hex(color));
    }

    private static void check(String name, boolean passed, String detail) {
        String line = (passed ? "PASS " : "FAIL ") + name + (detail.isEmpty() ? "" : " (" + detail + ")");
        report.add(line);
        System.out.println("ImmPtl normal play: " + line);
        if (!passed) failures.add(line);
    }

    private static int red(int rgb) { return rgb >> 16 & 255; }
    private static int green(int rgb) { return rgb >> 8 & 255; }
    private static int blue(int rgb) { return rgb & 255; }
    private static int brightness(int rgb) { return red(rgb) + green(rgb) + blue(rgb); }
    private static String hex(int rgb) { return String.format("#%06x", rgb & 0xffffff); }

    private enum Hue {
        RED { boolean test(int r, int g, int b) { return r > 1.7 * g && r > 1.7 * b; } },
        GREEN { boolean test(int r, int g, int b) { return g > 1.25 * r && g > 1.5 * b; } },
        BLUE { boolean test(int r, int g, int b) { return b > 1.5 * r && b > 1.5 * g; } },
        ORANGE { boolean test(int r, int g, int b) { return r > 1.5 * g && g > 2 * b; } },
        MAGENTA { boolean test(int r, int g, int b) { return r > 1.7 * g && b > 1.5 * g; } },
        CYAN { boolean test(int r, int g, int b) { return b > 2 * r && g > 2 * r; } };

        abstract boolean test(int r, int g, int b);

        boolean matches(int rgb) {
            return brightness(rgb) > 60 && test(red(rgb), green(rgb), blue(rgb));
        }
    }
}
