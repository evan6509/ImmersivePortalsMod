package org.immersiveportals.verification;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.chunk_loading.ImmPtlChunkTracking;
import qouteall.imm_ptl.core.portal.Portal;

import javax.imageio.ImageIO;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Two disjoint, server-created children in one actual rendered parent aperture. */
public final class SiblingPortalSmokeCheck {
    private static final ArrayDeque<Draw> draws = new ArrayDeque<>();
    private static boolean observing;
    private static UUID expectedRoot;
    private static Set<UUID> expectedChildren = Set.of();
    private static int completeParents;
    private static final IdentityHashMap<Object, UUID> consumedDraws = new IdentityHashMap<>();
    private static final Set<UUID> composedChildren = new HashSet<>();

    private record Draw(Object owner, UUID portal, Set<UUID> children) {}

    public static void enterDraw(Object owner, Portal portal) {
        if (observing) draws.push(new Draw(owner, portal.getUUID(), new HashSet<>()));
    }

    public static void finishDraw(Object owner, Portal portal, boolean consumed) {
        if (!observing) return;
        Draw completed = draws.pop();
        if (completed.owner != owner || !completed.portal.equals(portal.getUUID()))
            throw new AssertionError("sibling draw observation stack disagrees with real view scopes");
        if (consumed) consumedDraws.put(owner, completed.portal);
        if (consumed && completed.portal.equals(expectedRoot) && completed.children.containsAll(expectedChildren))
            completeParents++;
    }

    public static void composeOpening(Object owner) {
        if (!observing || draws.isEmpty() || draws.peek().owner == owner) return;
        UUID child = consumedDraws.get(owner);
        if (child == null) throw new AssertionError("sibling composition sampled an unconsumed draw");
        draws.peek().children.add(child);
        if (draws.peek().portal.equals(expectedRoot)) composedChildren.add(child);
    }

    static void runIfEnabled(ClientGameTestContext context, TestSingleplayerContext world, UUID root, int timeout) {
        if (!Boolean.getBoolean("immptl.clientSmoke.siblings")) return;
        Path output = Path.of(System.getProperty("immptl.clientSmoke.output"));
        List<UUID> created = new ArrayList<>();
        List<String> measurements = new ArrayList<>();
        int depth = context.computeOnClient(client -> IPGlobal.maxPortalLayer);
        int budget = context.computeOnClient(client -> IPGlobal.portalRenderLimit);
        Throwable primary = null;
        try {
            // Only ordinary server entity/chunk delivery. No client level mutation or test packet sends.
            UUID left = create(world, created, -0.7, 96, DyeColor.BLUE);
            UUID right = create(world, created, 1.8, 128, DyeColor.RED);
            context.runOnClient(client -> { IPGlobal.maxPortalLayer = 2; IPGlobal.portalRenderLimit = 3; });
            received(context, left, 96, DyeColor.BLUE, timeout);
            received(context, right, 128, DyeColor.RED, timeout);
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                if (player.level() != server.overworld()) throw new AssertionError("sibling fixture moved physical player");
                for (int x : new int[]{-1, 1}) if (!ImmPtlChunkTracking.isPlayerWatchingChunk(player, Level.NETHER,
                    x >> 4, 8 >> 4, record -> record.isLoadedToPlayer))
                    throw new AssertionError("sibling source missing loaded portal watch");
                for (int x : new int[]{96, 128}) if (!ImmPtlChunkTracking.isPlayerWatchingChunk(player, Level.OVERWORLD,
                    x >> 4, 13 >> 4, record -> record.isLoadedToPlayer))
                    throw new AssertionError("sibling destination missing loaded portal watch");
            });
            context.runOnClient(client -> {
                var a = find(ClientWorldLoader.getWorld(Level.NETHER), left);
                var b = find(ClientWorldLoader.getWorld(Level.NETHER), right);
                if (a.getBoundingBox().intersects(b.getBoundingBox()) || find(client.level, root) == null)
                    throw new AssertionError("sibling fixture did not create two disjoint children of the real root");
            });
            context.waitTicks(100);
            Counts both = frame(context, output, root, Set.of(left, right), "both", measurements);
            if (both.leftBlue < 1000 || both.rightRed < 1000)
                throw new AssertionError("simultaneous sibling apertures missing from actual parent image: " + both);
            completed(both, "both children");

            context.runOnClient(client -> IPGlobal.maxPortalLayer = 1);
            context.waitTicks(4);
            Counts depthCapped = frame(context, output, root, Set.of(), "depth-capped", measurements);
            absent(depthCapped, true, true, false, "depth cap");
            context.runOnClient(client -> { IPGlobal.maxPortalLayer = 2; IPGlobal.portalRenderLimit = 1; });
            context.waitTicks(4);
            Counts budgetCapped = frame(context, output, root, Set.of(), "budget-one", measurements);
            absent(budgetCapped, true, true, false, "render budget one");
            context.runOnClient(client -> IPGlobal.portalRenderLimit = 2);
            context.waitTicks(4);
            Counts partial = frame(context, output, root, Set.of(left), "budget-two", measurements);
            if (partial.leftBlue < 1000 || partial.rightRed > 20 || partial.red > 20)
                throw new AssertionError("render budget two did not keep only the nearer sibling: " + partial);
            completed(partial, "nearer child under budget");
            context.runOnClient(client -> IPGlobal.portalRenderLimit = 3);
            context.waitTicks(4);
            Counts restored = frame(context, output, root, Set.of(left, right), "restored", measurements);
            if (restored.leftBlue < 1000 || restored.rightRed < 1000) throw new AssertionError("sibling cap reuse lost imagery");
            completed(restored, "restored children");

            remove(context, world, left, timeout);
            Counts removedLeft = frame(context, output, root, Set.of(right), "left-removed", measurements);
            absent(removedLeft, true, false, false, "left removal");
            if (removedLeft.rightRed < 1000) throw new AssertionError("left removal erased surviving right sibling");
            completed(removedLeft, "surviving right child");
            UUID cyanLeft = create(world, created, -0.7, 160, DyeColor.CYAN);
            received(context, cyanLeft, 160, DyeColor.CYAN, timeout);
            context.waitTicks(60);
            Counts reusedLeft = frame(context, output, root, Set.of(cyanLeft, right), "left-reused-cyan", measurements);
            absent(reusedLeft, true, false, false, "left replacement");
            if (reusedLeft.leftCyan < 1000 || reusedLeft.rightRed < 1000) throw new AssertionError("left target reuse lost one sibling");
            completed(reusedLeft, "replacement and right child");
            remove(context, world, right, timeout);
            Counts removedRight = frame(context, output, root, Set.of(cyanLeft), "right-removed", measurements);
            absent(removedRight, true, true, false, "right removal");
            if (removedRight.leftCyan < 1000) throw new AssertionError("right removal erased surviving left sibling");
            completed(removedRight, "surviving replacement");
            UUID blueRight = create(world, created, 1.8, 192, DyeColor.BLUE);
            received(context, blueRight, 192, DyeColor.BLUE, timeout);
            context.waitTicks(60);
            Counts reusedRight = frame(context, output, root, Set.of(cyanLeft, blueRight), "right-reused-blue", measurements);
            absent(reusedRight, false, true, false, "right replacement");
            if (reusedRight.leftCyan < 1000 || reusedRight.rightBlue < 1000 || reusedRight.leftBlue > 100)
                throw new AssertionError("right target reuse retained old imagery or lost a sibling: " + reusedRight);
            completed(reusedRight, "two replacements");
            remove(context, world, cyanLeft, timeout);
            remove(context, world, blueRight, timeout);
            Counts removed = frame(context, output, root, Set.of(), "all-removed", measurements);
            absent(removed, true, true, true, "all child removal");
            try {
                Files.writeString(output.resolve("sibling-composition-report.txt"), "PASS: simultaneous sibling child apertures in one actual parent view\n"
                    + "root=" + root + "\nserverCreatedChildren=" + created + "\nsource=Nether; destinations=Overworld blue/red, cyan/blue replacements\n"
                    + "normalLoadedPortalWatches=true\nphysicalPlayerAndListenerRemainOverworld=true\n"
                    + String.join("\n", measurements) + "\n"
                    + "scope=two disjoint translation-only rectangular children; actual extraction/draw plus same-parent game composition; depth/render caps, individual removal and sequential target reuse\n");
            } catch (java.io.IOException e) { throw new AssertionError(e); }
        } catch (RuntimeException | Error failure) { primary = failure; throw failure; }
        finally {
            var cleanup = new PortalTraversalSmokeCheck.CleanupFailureCollector();
            cleanup.attempt(() -> context.runOnClient(client -> {
                observing = false; draws.clear(); consumedDraws.clear(); expectedChildren = Set.of();
                IPGlobal.maxPortalLayer = depth; IPGlobal.portalRenderLimit = budget;
            }));
            cleanup.attempt(() -> world.getServer().runOnServer(server -> {
                for (UUID id : created) {
                    var entity = server.getLevel(Level.NETHER).getEntity(id); if (entity != null) entity.discard();
                }
            }));
            cleanup.attempt(() -> context.waitFor(client -> created.stream()
                .allMatch(id -> find(ClientWorldLoader.getWorld(Level.NETHER), id) == null), timeout));
            if (primary != null) cleanup.suppressInto(primary); else cleanup.throwIfAny();
        }
        System.out.println("ImmPtl simultaneous sibling composition smoke passed");
    }

    private static UUID create(TestSingleplayerContext world, List<UUID> created, double sourceX, int destX, DyeColor color) {
        UUID id = world.getServer().computeOnServer(server -> {
            var destination = server.overworld();
            for (int x = destX - 4; x <= destX + 4; x++) for (int y = 198; y <= 206; y++) {
                destination.setBlockAndUpdate(new BlockPos(x, y, 13), Blocks.CONCRETE.pick(color).defaultBlockState());
                destination.setBlockAndUpdate(new BlockPos(x, y, 14), Blocks.SEA_LANTERN.defaultBlockState());
            }
            ServerLevel source = server.getLevel(Level.NETHER);
            Portal portal = new Portal(Portal.ENTITY_TYPE, source);
            portal.setPos(new Vec3(sourceX, 202, 8.5));
            portal.setOrientationAndSize(new Vec3(-1, 0, 0), new Vec3(0, 1, 0), 1.4, 1.6);
            portal.setDestinationDimension(Level.OVERWORLD);
            portal.setDestination(new Vec3(destX + 0.5, 202, 8.5));
            if (!source.addFreshEntity(portal)) throw new AssertionError("server rejected sibling child");
            return portal.getUUID();
        });
        created.add(id);
        return id;
    }

    private static void received(ClientGameTestContext context, UUID id, int destX, DyeColor color, int timeout) {
        context.waitFor(client -> find(ClientWorldLoader.getWorld(Level.NETHER), id) != null
            && client.level.getBlockState(new BlockPos(destX, 202, 13)).is(Blocks.CONCRETE.pick(color)), timeout);
        context.runOnClient(client -> {
            if (client.level.dimension() != Level.OVERWORLD || client.player.level() != client.level
                || client.getConnection().getLevel() != client.level || find(client.level, id) != null)
                throw new AssertionError("sibling delivery changed physical world/listener or arrived in wrong world");
        });
    }

    private static void remove(ClientGameTestContext context, TestSingleplayerContext world, UUID id, int timeout) {
        world.getServer().runOnServer(server -> server.getLevel(Level.NETHER).getEntity(id).discard());
        context.waitFor(client -> find(ClientWorldLoader.getWorld(Level.NETHER), id) == null, timeout);
        context.waitTicks(4);
    }

    private static Portal find(ClientLevel level, UUID id) {
        for (var entity : level.entitiesForRendering()) if (entity instanceof Portal portal && entity.getUUID().equals(id)) return portal;
        return null;
    }

    private record Counts(int leftBlue, int rightBlue, int rightRed, int leftCyan, int blue, int red, int cyan, int parents) {}

    private static void completed(Counts count, String label) {
        if (count.parents < 1) throw new AssertionError(label + " did not complete actual child draws within one parent call");
    }

    private static void absent(Counts c, boolean blue, boolean red, boolean cyan, String label) {
        if ((blue && c.blue > 100) || (red && c.red > 20) || (cyan && c.cyan > 100))
            throw new AssertionError(label + " retained stale sibling pixels: " + c);
    }

    private static Counts frame(ClientGameTestContext context, Path output, UUID root, Set<UUID> children,
                                String name, List<String> measurements) {
        Path target = output.resolve("siblings-" + name + ".png");
        if (Files.exists(target)) throw new AssertionError("sibling capture already exists: " + target);
        context.runOnClient(client -> {
            draws.clear(); consumedDraws.clear(); composedChildren.clear();
            expectedRoot = root; expectedChildren = children; completeParents = 0; observing = true;
        });
        context.waitTicks(4);
        Path path = context.takeScreenshot(TestScreenshotOptions.of("siblings-" + name).disableCounterPrefix()
            .withDestinationDir(output).withSize(960, 540));
        int parents = context.computeOnClient(client -> { observing = false; draws.clear(); return completeParents; });
        try {
            var image = ImageIO.read(path.toFile());
            if (image == null || image.getWidth() != 960 || image.getHeight() != 540) throw new AssertionError("invalid sibling GPU capture");
            int lb = 0, rb = 0, rr = 0, lc = 0, blue = 0, red = 0, cyan = 0, magenta = 0;
            int escapedBlue = 0, escapedRed = 0, escapedCyan = 0;
            for (int y = 120; y < 330; y++) for (int x = 280; x < 680; x++) {
                int rgb = image.getRGB(x, y), r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
                // Names refer to world X: facing +Z reverses the image sides.
                boolean left = x >= 480 && x < 620 && y >= 200;
                boolean right = x >= 340 && x < 480 && y >= 200;
                if (b > 40 && b > r * 1.5 && b > g * 1.5) {
                    blue++; if (left) lb++; else if (right) rb++; else escapedBlue++;
                }
                if (r > 45 && r > g * 1.7 && r > b * 1.7) {
                    red++; if (right) rr++; else escapedRed++;
                }
                // Cyan concrete is bluer than green; the sea-lantern frame and
                // inverted crosshair are greener than blue. Keep the same ROI
                // and pixel thresholds while rejecting those unrelated colors.
                if (g > 40 && b > g * 1.05 && g > r * 1.7 && b > r * 1.5) {
                    cyan++; if (left) lc++; else escapedCyan++;
                }
                if (r > 55 && b > 45 && r > g * 1.7 && b > g * 1.5) magenta++;
            }
            Counts counts = new Counts(lb, rb, rr, lc, blue, red, cyan, parents);
            String line = name + "=" + counts + "; escaped=" + escapedBlue + "/" + escapedRed + "/" + escapedCyan
                + "; magenta=" + magenta + "; composedChildren=" + composedChildren + "; expectedChildren=" + children;
            measurements.add(line);
            Files.writeString(output.resolve("sibling-measurements.txt"), line + "\n",
                java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
            System.out.println("Sibling game frame " + line);
            if (escapedBlue > 100 || escapedRed > 20 || escapedCyan > 100)
                throw new AssertionError("destination color escaped sibling apertures: " + line);
            if (magenta < 10000) throw new AssertionError("siblings lost parent magenta surround");
            return counts;
        } catch (java.io.IOException e) { throw new AssertionError(e); }
    }
}
