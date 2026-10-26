package org.immersiveportals.verification;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.chunk_loading.ImmPtlChunkTracking;
import qouteall.imm_ptl.core.portal.Portal;

import javax.imageio.ImageIO;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Normal server/watch delivery and GPU pixels, with read-only real draw observation. */
public final class OverlapPortalSmokeCheck {
    private record Draw(Object owner, UUID portal, List<UUID> children) {}
    private record Rect(float left, float top, float right, float bottom, float depth) {
        boolean inside(int x, int y, int inset) {
            return x >= left + inset && x < right - inset && y >= top + inset && y < bottom - inset;
        }
    }
    private static final ArrayDeque<Draw> draws = new ArrayDeque<>();
    private static final IdentityHashMap<Object, UUID> consumed = new IdentityHashMap<>();
    private static final Map<UUID, Rect> projected = new HashMap<>();
    private static boolean observing;
    private static UUID root;
    private static List<UUID> expectedOrder = List.of();
    private static int parents;
    private static List<UUID> lastOrder = List.of();

    public static void enterDraw(Object owner, Portal portal) {
        if (!observing) return;
        if (expectedOrder.contains(portal.getUUID())) {
            var client = Minecraft.getInstance();
            if (client.level.dimension() != Level.NETHER || draws.isEmpty() || !draws.peek().portal.equals(root))
                throw new AssertionError("overlap child was not extracted inside the normal Nether parent");
            var camera = client.gameRenderer.mainCamera();
            if (camera.position().distanceTo(new Vec3(0.5, 202, 0.5)) > 0.02)
                throw new AssertionError("unexpected parent virtual camera: " + camera.position());
            var state = client.gameRenderer.gameRenderState().levelRenderState.cameraRenderState;
            Matrix4f mvp = new Matrix4f(state.projectionMatrix).mul(state.viewRotationMatrix);
            float left = Float.POSITIVE_INFINITY, top = left, right = Float.NEGATIVE_INFINITY, bottom = right, depth = 0;
            // Compute the fixture's world-space corners independently of the
            // renderer's stored opening or child target. Facing +Z reverses X.
            for (int dx : new int[]{-1, 1}) for (int dy : new int[]{-1, 1}) {
                var point = portal.position().add(dx * portal.getWidth() / 2, dy * portal.getHeight() / 2, 0).subtract(camera.position());
                Vector4f clip = mvp.transform(new Vector4f((float) point.x, (float) point.y, (float) point.z, 1));
                if (clip.w <= 0) throw new AssertionError("overlap fixture crossed the camera plane");
                clip.div(clip.w);
                float x = (1 + clip.x) * 480, y = (1 - clip.y) * 270;
                left = Math.min(left, x); right = Math.max(right, x);
                top = Math.min(top, y); bottom = Math.max(bottom, y); depth = clip.z;
            }
            projected.put(portal.getUUID(), new Rect(left, top, right, bottom, depth));
        }
        draws.push(new Draw(owner, portal.getUUID(), new ArrayList<>()));
    }

    public static void finishDraw(Object owner, Portal portal, boolean extractionConsumed) {
        if (!observing) return;
        var draw = draws.pop();
        if (draw.owner != owner || !draw.portal.equals(portal.getUUID())) throw new AssertionError("overlap draw stack mismatch");
        if (extractionConsumed) consumed.put(owner, portal.getUUID());
        if (extractionConsumed && draw.portal.equals(root)) {
            if (!draw.children.equals(expectedOrder))
                throw new AssertionError("actual overlap drawOpening order/parent mismatch: " + draw.children + " expected " + expectedOrder);
            lastOrder = List.copyOf(draw.children); parents++;
        }
    }

    public static void composeOpening(Object owner) {
        if (!observing || draws.isEmpty() || draws.peek().owner == owner) return;
        UUID child = consumed.get(owner);
        if (child == null) throw new AssertionError("overlap opening sampled an unconsumed child draw");
        draws.peek().children.add(child);
    }

    static void runIfEnabled(ClientGameTestContext context, TestSingleplayerContext world, UUID parent, int timeout) {
        if (!Boolean.getBoolean("immptl.clientSmoke.overlap")) return;
        Path output = Path.of(System.getProperty("immptl.clientSmoke.output"));
        List<UUID> created = new ArrayList<>();
        List<String> measured = new ArrayList<>();
        int depth = context.computeOnClient(client -> IPGlobal.maxPortalLayer);
        int budget = context.computeOnClient(client -> IPGlobal.portalRenderLimit);
        Throwable primary = null;
        try {
            // Spawn FAR first so registration order cannot masquerade as distance ordering.
            UUID far = create(world, created, false, 256, DyeColor.RED);
            UUID near = create(world, created, true, 224, DyeColor.BLUE);
            context.runOnClient(client -> { IPGlobal.maxPortalLayer = 2; IPGlobal.portalRenderLimit = 3; });
            received(context, far, 256, DyeColor.RED, timeout);
            received(context, near, 224, DyeColor.BLUE, timeout);
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                if (player.level() != server.overworld()) throw new AssertionError("overlap moved the physical player");
                for (int x : new int[]{0, 1}) if (!ImmPtlChunkTracking.isPlayerWatchingChunk(player, Level.NETHER, x >> 4, 7 >> 4,
                    record -> record.isLoadedToPlayer)) throw new AssertionError("overlap source lacks normal loaded watch");
                for (int x : new int[]{224, 256}) if (!ImmPtlChunkTracking.isPlayerWatchingChunk(player, Level.OVERWORLD, x >> 4, 13 >> 4,
                    record -> record.isLoadedToPlayer)) throw new AssertionError("overlap destination lacks normal loaded watch");
            });
            context.waitTicks(100);
            Rect[] regions = frame(context, output, parent, List.of(near, far), null, "both", "blue", "red", "blue", measured);
            if (!(regions[0].depth > regions[1].depth)) throw new AssertionError("near plane did not have larger reversed depth");
            remove(context, world, near, timeout);
            frame(context, output, parent, List.of(far), regions, "near-removed", "red", "red", "magenta", measured);
            UUID cyan = create(world, created, true, 288, DyeColor.CYAN);
            received(context, cyan, 288, DyeColor.CYAN, timeout); context.waitTicks(60);
            frame(context, output, parent, List.of(cyan, far), regions, "near-replaced-cyan", "cyan", "red", "cyan", measured);
            remove(context, world, far, timeout);
            frame(context, output, parent, List.of(cyan), regions, "far-removed", "cyan", "magenta", "cyan", measured);
            UUID blue = create(world, created, false, 320, DyeColor.BLUE);
            received(context, blue, 320, DyeColor.BLUE, timeout); context.waitTicks(60);
            frame(context, output, parent, List.of(cyan, blue), regions, "far-replaced-blue", "cyan", "blue", "cyan", measured);
            remove(context, world, cyan, timeout);
            frame(context, output, parent, List.of(blue), regions, "replacement-near-removed", "blue", "blue", "magenta", measured);
            remove(context, world, blue, timeout);
            frame(context, output, parent, List.of(), regions, "all-removed", "magenta", "magenta", "magenta", measured);
            try {
                Files.writeString(output.resolve("overlap-composition-report.txt"), "PASS: nearer sibling owns actual projected overlap; farther sibling survives outside\n"
                    + "serverCreatedChildren=" + created + "\nroot=" + parent + "\nfarSpawnedBeforeNear=true\nnormalLoadedPortalWatches=true\n"
                    + "near=(0.2,202,7),size=2.4x2.4;far=(1.1,202,8.5),size=2.8x2.4;parentCamera=(0.5,202,0.5)\n"
                    + "depth=parent clipped projection,near GREATER than far; actual drawOpening calls within same completed parent invocation\n"
                    + String.join("\n", measured) + "\nscope=bounded translation-only flat diagnostic imagery, integrated connection, Mesa OpenGL\n");
            } catch (java.io.IOException e) { throw new AssertionError(e); }
        } catch (RuntimeException | Error failure) { primary = failure; throw failure; }
        finally {
            var cleanup = new PortalTraversalSmokeCheck.CleanupFailureCollector();
            cleanup.attempt(() -> context.runOnClient(client -> {
                observing = false; draws.clear(); consumed.clear(); projected.clear(); expectedOrder = List.of();
                IPGlobal.maxPortalLayer = depth; IPGlobal.portalRenderLimit = budget;
            }));
            cleanup.attempt(() -> world.getServer().runOnServer(server -> {
                for (UUID id : created) { var entity = server.getLevel(Level.NETHER).getEntity(id); if (entity != null) entity.discard(); }
            }));
            cleanup.attempt(() -> context.waitFor(client -> created.stream().allMatch(id -> find(ClientWorldLoader.getWorld(Level.NETHER), id) == null), timeout));
            if (primary != null) cleanup.suppressInto(primary); else cleanup.throwIfAny();
        }
        System.out.println("ImmPtl overlapping sibling composition smoke passed");
    }

    private static UUID create(TestSingleplayerContext world, List<UUID> created, boolean near, int destX, DyeColor color) {
        UUID id = world.getServer().computeOnServer(server -> {
            for (int x = destX - 4; x <= destX + 4; x++) for (int y = 198; y <= 206; y++) {
                server.overworld().setBlockAndUpdate(new BlockPos(x, y, 13), Blocks.CONCRETE.pick(color).defaultBlockState());
                server.overworld().setBlockAndUpdate(new BlockPos(x, y, 14), Blocks.SEA_LANTERN.defaultBlockState());
            }
            var source = server.getLevel(Level.NETHER);
            Portal portal = new Portal(Portal.ENTITY_TYPE, source);
            portal.setPos(new Vec3(near ? 0.2 : 1.1, 202, near ? 7 : 8.5));
            portal.setOrientationAndSize(new Vec3(-1, 0, 0), new Vec3(0, 1, 0), near ? 2.4 : 2.8, 2.4);
            portal.setDestinationDimension(Level.OVERWORLD);
            portal.setDestination(new Vec3(destX + 0.5, 202, near ? 7 : 8.5));
            if (!source.addFreshEntity(portal)) throw new AssertionError("server rejected overlap child");
            return portal.getUUID();
        });
        created.add(id); return id;
    }

    private static Portal find(ClientLevel level, UUID id) {
        for (var entity : level.entitiesForRendering()) if (entity instanceof Portal p && p.getUUID().equals(id)) return p;
        return null;
    }

    private static void received(ClientGameTestContext context, UUID id, int destX, DyeColor color, int timeout) {
        context.waitFor(client -> find(ClientWorldLoader.getWorld(Level.NETHER), id) != null
            && client.level.getBlockState(new BlockPos(destX, 202, 13)).is(Blocks.CONCRETE.pick(color)), timeout);
        context.runOnClient(client -> {
            if (client.level.dimension() != Level.OVERWORLD || client.player.level() != client.level
                || client.getConnection().getLevel() != client.level || find(client.level, id) != null)
                throw new AssertionError("overlap delivery changed physical world/listener or used wrong world");
        });
    }

    private static void remove(ClientGameTestContext context, TestSingleplayerContext world, UUID id, int timeout) {
        world.getServer().runOnServer(server -> server.getLevel(Level.NETHER).getEntity(id).discard());
        context.waitFor(client -> find(ClientWorldLoader.getWorld(Level.NETHER), id) == null, timeout);
        context.waitTicks(4);
    }

    private static String color(int rgb) {
        int r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
        if (b > 40 && b > r * 1.5 && b > g * 1.5) return "blue";
        if (r > 45 && r > g * 1.7 && r > b * 1.7) return "red";
        if (g > 40 && b > g * 1.05 && g > r * 1.7 && b > r * 1.5) return "cyan";
        if (r > 55 && b > 45 && r > g * 1.7 && b > g * 1.5) return "magenta";
        return "other";
    }

    private static Rect[] frame(ClientGameTestContext context, Path output, UUID parent, List<UUID> children,
                                Rect[] regions, String name, String overlap, String farOnly, String nearOnly, List<String> measured) {
        if (Files.exists(output.resolve("overlap-" + name + ".png"))) throw new AssertionError("overlap capture already exists");
        context.runOnClient(client -> {
            draws.clear(); consumed.clear(); projected.clear(); root = parent;
            expectedOrder = children; parents = 0; lastOrder = List.of(); observing = true;
        });
        context.waitTicks(4);
        Path path = context.takeScreenshot(TestScreenshotOptions.of("overlap-" + name).disableCounterPrefix().withDestinationDir(output).withSize(960, 540));
        int complete = context.computeOnClient(client -> { observing = false; draws.clear(); return parents; });
        if (complete < 1) throw new AssertionError("overlap capture had no completed actual parent draw");
        Rect[] bounds = regions == null ? new Rect[]{projected.get(children.get(0)), projected.get(children.get(1))} : regions;
        if (bounds[0] == null || bounds[1] == null) throw new AssertionError("missing independently projected children");
        Map<String, Map<String, Integer>> counts = new HashMap<>();
        for (String key : List.of("overlap", "farOnly", "nearOnly")) counts.put(key, new HashMap<>());
        try {
            var image = ImageIO.read(path.toFile());
            if (image == null || image.getWidth() != 960 || image.getHeight() != 540) throw new AssertionError("invalid native overlap capture");
            int escaped = 0;
            for (int y = 120; y < 330; y++) for (int x = 280; x < 680; x++) {
                if (x >= 468 && x < 492 && y >= 258 && y < 282) continue; // inverted crosshair
                boolean near = bounds[0].inside(x, y, 4), far = bounds[1].inside(x, y, 4);
                boolean outsideNear = !bounds[0].inside(x, y, -4), outsideFar = !bounds[1].inside(x, y, -4);
                String region = near && far ? "overlap" : near && outsideFar ? "nearOnly" : far && outsideNear ? "farOnly" : null;
                String color = color(image.getRGB(x, y));
                if (region != null) counts.get(region).merge(color, 1, Integer::sum);
                if (outsideNear && outsideFar && List.of("blue", "red", "cyan").contains(color)) escaped++;
            }
            String line = name + ": bounds=" + List.of(bounds) + "; regions=" + counts + "; escaped=" + escaped
                + "; completedParents=" + complete + "; actualOrder=" + lastOrder + "; expectedOrder=" + children;
            measured.add(line);
            Files.writeString(output.resolve("overlap-measurements.txt"), line + "\n", java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
            System.out.println("Overlap game frame " + line);
            for (var expected : Map.of("overlap", overlap, "farOnly", farOnly, "nearOnly", nearOnly).entrySet()) {
                var values = counts.get(expected.getKey());
                int total = values.values().stream().mapToInt(Integer::intValue).sum();
                int correct = values.getOrDefault(expected.getValue(), 0);
                if (total < 500 || correct < total * 0.97)
                    throw new AssertionError("overlap ownership/reveal mismatch in " + name + " region " + expected.getKey()
                        + ": expected=" + expected.getValue() + "; " + line);
                for (String stale : List.of("blue", "red", "cyan")) if (!stale.equals(expected.getValue()) && values.getOrDefault(stale, 0) > 20)
                    throw new AssertionError("stale overlap destination " + stale + " in " + name + ": " + line);
            }
            if (escaped > 100) throw new AssertionError("overlap destination escaped projected apertures: " + line);
        } catch (java.io.IOException e) { throw new AssertionError(e); }
        return bounds;
    }
}
