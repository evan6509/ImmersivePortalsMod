package org.immersiveportals.verification;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.render.PortalViewState;
import qouteall.imm_ptl.core.render.SinglePortalView;
import qouteall.imm_ptl.core.render.renderer.PortalRenderer;

import javax.imageio.ImageIO;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/** Real watched Nether child, composed into a Nether parent viewed from the Overworld. */
final class CrossWorldNestedSmokeCheck {
    private static boolean installed, probing, manual;
    private static final List<PortalViewState> views = new ArrayList<>();
    private static final List<RenderTarget> targets = new ArrayList<>();
    private static final List<com.mojang.blaze3d.textures.GpuTextureView> textures = new ArrayList<>();

    static void runIfEnabled(ClientGameTestContext context, TestSingleplayerContext world, UUID root, int timeout) {
        if (!Boolean.getBoolean("immptl.clientSmoke.crossWorldNested")) return;
        Path output = Path.of(System.getProperty("immptl.clientSmoke.output"));
        UUID child = world.getServer().computeOnServer(server -> {
            wall(server.overworld(), 32, DyeColor.BLUE);
            server.getLevel(Level.NETHER).setBlockAndUpdate(new BlockPos(0, 202, 7), Blocks.GOLD_BLOCK.defaultBlockState());
            return addChild(server.getLevel(Level.NETHER), Level.OVERWORLD, 32);
        });
        AtomicReference<UUID> replacement = new AtomicReference<>();
        int limit = context.computeOnClient(client -> IPGlobal.maxPortalLayer);
        int budget = context.computeOnClient(client -> IPGlobal.portalRenderLimit);
        Throwable primary = null;
        try {
            context.waitFor(client -> find(ClientWorldLoader.getWorld(Level.NETHER), child) != null
                && client.level.getBlockState(new BlockPos(32, 202, 13)).is(Blocks.CONCRETE.pick(DyeColor.BLUE)), timeout);
            context.runOnClient(client -> {
                if (find(client.level, child) != null || client.level.dimension() != Level.OVERWORLD
                    || client.player.level() != client.level || client.getConnection().getLevel() != client.level)
                    throw new AssertionError("cross-world fixture did not receive a remote child while player/listener stayed home");
            });
            context.waitTicks(100);
            int blue = image(context, output, "aperture", false);
            if (blue < 1000) throw new AssertionError("cross-world child aperture missing from actual parent image: blue=" + blue);
            context.runOnClient(client -> IPGlobal.maxPortalLayer = 1);
            context.waitTicks(4);
            int capped = image(context, output, "depth-capped", false);
            if (capped > 100) throw new AssertionError("cross-world depth cap retained child pixels");
            context.runOnClient(client -> IPGlobal.maxPortalLayer = limit);
            context.waitTicks(4);
            int restored = image(context, output, "depth-restored", false);
            if (restored < 1000) throw new AssertionError("cross-world depth reuse lost child pixels");
            context.runOnClient(client -> IPGlobal.portalRenderLimit = 1);
            context.waitTicks(4);
            int budgetCapped = image(context, output, "budget-capped", false);
            if (budgetCapped > 100) throw new AssertionError("cross-world budget cap retained child pixels");
            context.runOnClient(client -> IPGlobal.portalRenderLimit = budget);
            context.waitTicks(4);

            PartialTargetAllocationSmokeCheck.runIfEnabled(context, root, child, output, timeout);
            TargetResizeFailureSmokeCheck.runIfEnabled(context, root, child, output, timeout);
            ChunkEventReplaySmokeCheck.runIfEnabled(context, world, root, child, output, timeout);
            ChunkSetReplaySmokeCheck.runIfEnabled(context, world, root, child, output, timeout);
            AddedEmptyReplaySmokeCheck.runIfEnabled(context, world, root, child, output, timeout);
            ChunkArrivalReplaySmokeCheck.runIfEnabled(context, world, root, child, output, timeout);
            ChunkRemovalReplaySmokeCheck.runIfEnabled(context, world, root, child, output, timeout);
            DeeperPortalSmokeCheck.runIfEnabled(context, world, root, child, output, timeout);

            // Independent destination targets and exact root/parent restoration,
            // including child work while the parent's extraction is still pending.
            context.runOnClient(client -> {
                if (!installed) {
                    PortalRenderer.PORTAL_RENDERING_PREDICATE.register(portal -> !probing || manual);
                    installed = true;
                }
                probing = true;
            });
            var failure = new AtomicReference<Throwable>();
            var captures = new AtomicInteger();
            for (boolean pending : new boolean[]{true, false}) for (int mode = 0; mode < 3; mode++) {
                int selected = mode;
                context.runOnClient(client -> drawCase(client, root, child, pending, selected,
                    !pending && selected == 0 ? output : null, failure, captures));
                context.waitTicks(2);
            }
            context.waitFor(client -> failure.get() != null || captures.get() == 3, timeout);
            if (failure.get() != null) throw new AssertionError("cross-world GPU capture failed", failure.get());
            try {
                if (!java.security.MessageDigest.isEqual(Files.readAllBytes(output.resolve("cross-world-parent-before.png")),
                    Files.readAllBytes(output.resolve("cross-world-parent-after.png"))))
                    throw new AssertionError("cross-world child overwrote independent parent target");
                if (bluePixels(output.resolve("cross-world-child.png"), false, false) < 10000)
                    throw new AssertionError("cross-world child target did not draw destination terrain");
            } catch (java.io.IOException e) { throw new AssertionError(e); }
            context.runOnClient(client -> probing = false);
            world.getServer().runOnServer(server -> server.getLevel(Level.NETHER).getEntity(child).discard());
            context.waitFor(client -> find(ClientWorldLoader.getWorld(Level.NETHER), child) == null, timeout);
            context.waitTicks(4);
            int removed = image(context, output, "child-removed", false);
            if (removed > 100) throw new AssertionError("removed cross-world child retained pixels");

            // Reuse this exact depth's target for a different destination world.
            replacement.set(world.getServer().computeOnServer(server -> {
                wall(server.getLevel(Level.NETHER), 64, DyeColor.CYAN);
                return addChild(server.getLevel(Level.NETHER), Level.NETHER, 64);
            }));
            context.waitFor(client -> find(ClientWorldLoader.getWorld(Level.NETHER), replacement.get()) != null
                && ClientWorldLoader.getWorld(Level.NETHER).getBlockState(new BlockPos(64, 202, 13))
                    .is(Blocks.CONCRETE.pick(DyeColor.CYAN)), timeout);
            context.waitTicks(60);
            int cyan = image(context, output, "reused-other-world", true);
            if (cyan < 1000) throw new AssertionError("cross-world depth target did not draw replacement world: cyan=" + cyan);
            world.getServer().runOnServer(server -> server.getLevel(Level.NETHER).getEntity(replacement.get()).discard());
            context.waitFor(client -> find(ClientWorldLoader.getWorld(Level.NETHER), replacement.get()) == null, timeout);
            context.waitTicks(4);
            int removedCyan = image(context, output, "replacement-removed", true);
            if (removedCyan > 100) throw new AssertionError("reused cross-world depth retained replacement pixels");
            try {
                Files.writeString(output.resolve("cross-world-nested-report.txt"), "PASS: Overworld -> Nether -> Overworld actual apertures\n"
                    + "childReceivedOnlyInNether=true\nphysicalPlayerAndListenerRemainOverworld=true\n"
                    + "blue=" + blue + "\ndepthCapped=" + capped + "\ndepthRestored=" + restored
                    + "\nbudgetCapped=" + budgetCapped + "\nremoved=" + removed + "\nreusedNetherCyan=" + cyan
                    + "\nremovedReplacementCyan=" + removedCyan + "\nentryValues=25\n"
                    + "cases=pending/postDraw x success/beforeChildDrawFailure/afterChildDrawFailure\n"
                    + "parentTargetByteIdentical=true\nparentPendingOutputsUnchanged=true\n"
                    + "scope=two translation-only rectangular depths; terrain, basic fog/lightmap owners; no arbitrary recursion/special particles/entities claim\n");
            } catch (java.io.IOException e) { throw new AssertionError(e); }
        } catch (RuntimeException | Error e) { primary = e; throw e; }
        finally {
            // Attempt all rollback actions, retaining the body failure as primary.
            var cleanup = new PortalTraversalSmokeCheck.CleanupFailureCollector();
            cleanup.attempt(() -> context.runOnClient(client -> {
                probing = false; manual = false; IPGlobal.maxPortalLayer = limit; IPGlobal.portalRenderLimit = budget;
            }));
            cleanup.attempt(() -> world.getServer().runOnServer(server -> {
                var level = server.getLevel(Level.NETHER);
                for (UUID id : replacement.get() == null ? List.of(child) : List.of(child, replacement.get())) {
                    var entity = level.getEntity(id); if (entity != null) entity.discard();
                }
                level.setBlockAndUpdate(new BlockPos(0, 202, 7), Blocks.AIR.defaultBlockState());
            }));
            cleanup.attempt(() -> context.waitFor(client -> find(ClientWorldLoader.getWorld(Level.NETHER), child) == null
                && (replacement.get() == null || find(ClientWorldLoader.getWorld(Level.NETHER), replacement.get()) == null), timeout));
            if (primary != null) cleanup.suppressInto(primary); else cleanup.throwIfAny();
        }
        System.out.println("ImmPtl cross-world nested composition smoke passed");
    }

    private static UUID addChild(net.minecraft.server.level.ServerLevel source,
                                 net.minecraft.resources.ResourceKey<Level> destination, int x) {
        Portal portal = new Portal(Portal.ENTITY_TYPE, source);
        portal.setPos(new Vec3(0.5, 202, 8.5));
        portal.setOrientationAndSize(new Vec3(-1, 0, 0), new Vec3(0, 1, 0), 2, 2);
        portal.setDestinationDimension(destination);
        portal.setDestination(new Vec3(x + 0.5, 202, 8.5));
        if (!source.addFreshEntity(portal)) throw new AssertionError("cross-world child rejected");
        return portal.getUUID();
    }

    private static void wall(net.minecraft.server.level.ServerLevel level, int center, DyeColor color) {
        for (int x = center - 4; x <= center + 4; x++) for (int y = 198; y <= 206; y++) {
            level.setBlockAndUpdate(new BlockPos(x, y, 13), Blocks.CONCRETE.pick(color).defaultBlockState());
            level.setBlockAndUpdate(new BlockPos(x, y, 14), Blocks.SEA_LANTERN.defaultBlockState());
        }
    }

    private static void drawCase(Minecraft client, UUID root, UUID child, boolean pending, int mode, Path output,
                                 AtomicReference<Throwable> failure, AtomicInteger captures) {
        Object[] outer = PortalViewSmokeCheck.owners(client);
        RuntimeException sentinel = new RuntimeException("cross-world child draw failure " + pending + ":" + mode);
        manual = true;
        try {
            SinglePortalView.renderDestination(find(client.level, root), parentDraw -> {
                var parent = active(client);
                var parentTarget = client.gameRenderer.mainRenderTarget();
                if (parent.world != ClientWorldLoader.getWorld(Level.NETHER) || parent.world == outer[0])
                    throw new AssertionError("cross-world parent world was not installed");
                remember(parent, parentTarget);
                if (!pending) parentDraw.run();
                var entry = PortalViewSmokeCheck.owners(client);
                var particles = parent.state.particlesRenderState.particles.stream()
                    .filter(p -> p instanceof net.minecraft.client.renderer.state.level.QuadParticleRenderState)
                    .map(p -> PendingOutputSmokeCheck.fingerprint((net.minecraft.client.renderer.state.level.QuadParticleRenderState)p)).toList();
                var chunks = chunkFingerprint(parent);
                if (output != null) capture(parentTarget, output.resolve("cross-world-parent-before.png"), failure, captures);
                try {
                    SinglePortalView.renderDestination(find(client.level, child), draw -> {
                        var view = active(client);
                        if (view.world != outer[0] || view.world == parent.world || view == parent
                            || view.state == parent.state || view.extractor == parent.extractor || view.renderer == parent.renderer
                            || view.buffers == parent.buffers || view.lightmap == parent.lightmap
                            || client.gameRenderer.mainRenderTarget() == parentTarget
                            || client.levelExtractor != view.extractor || client.gameRenderer.gameRenderState().levelRenderState != view.state
                            || view.state.skyRenderState.skybox != client.level.dimensionType().skybox()
                            || !client.level.getBlockState(new BlockPos(32, 202, 13)).is(Blocks.CONCRETE.pick(DyeColor.BLUE))
                            || Math.abs(view.state.cameraRenderState.pos.x - 32.5) > .01)
                            throw new AssertionError("cross-world child did not extract independent real destination owners/terrain/camera");
                        remember(view, client.gameRenderer.mainRenderTarget());
                        if (mode == 1) throw sentinel;
                        draw.run();
                        if (output != null) capture(client.gameRenderer.mainRenderTarget(), output.resolve("cross-world-child.png"), failure, captures);
                        view.state.particlesRenderState.reset();
                        if (mode == 2) throw sentinel;
                    });
                    if (mode != 0) throw new AssertionError("cross-world child failure swallowed");
                } catch (RuntimeException e) { if (e != sentinel) throw e; }
                finally { restored(entry, client); }
                if (!particles.equals(parent.state.particlesRenderState.particles.stream()
                    .filter(p -> p instanceof net.minecraft.client.renderer.state.level.QuadParticleRenderState)
                    .map(p -> PendingOutputSmokeCheck.fingerprint((net.minecraft.client.renderer.state.level.QuadParticleRenderState)p)).toList())
                    || !chunks.equals(chunkFingerprint(parent))) throw new AssertionError("cross-world child changed retained parent output");
                if (output != null) capture(parentTarget, output.resolve("cross-world-parent-after.png"), failure, captures);
                if (pending) parentDraw.run();
            });
        } finally { manual = false; restored(outer, client); }
    }

    private static List<it.unimi.dsi.fastutil.longs.LongOpenHashSet> chunkFingerprint(PortalViewState view) {
        var c = view.state.chunkLoadingRenderState;
        return java.util.stream.Stream.of(c.addedEmptySections, c.removedEmptySections, c.addedLoadedChunks,
            c.removedLoadedChunks, c.loadedExpectedChunks).map(it.unimi.dsi.fastutil.longs.LongOpenHashSet::clone).toList();
    }
    private static Portal find(net.minecraft.client.multiplayer.ClientLevel level, UUID id) {
        for (var entity : level.entitiesForRendering()) if (entity instanceof Portal p && p.getUUID().equals(id)) return p;
        return null;
    }
    private static PortalViewState active(Minecraft client) {
        return PortalViewState.liveViews().stream().filter(v -> v.renderer == client.levelRenderer).findFirst().orElseThrow();
    }
    private static void restored(Object[] before, Minecraft client) {
        Object[] after = PortalViewSmokeCheck.owners(client);
        for (int i = 0; i < before.length; i++) if (before[i] != after[i]) throw new AssertionError("cross-world owner not restored: " + i);
    }
    private static void remember(PortalViewState view, RenderTarget target) {
        if (!views.contains(view)) views.add(view);
        if (!targets.contains(target)) targets.add(target);
        for (var texture : List.of(target.getColorTextureView(), target.getDepthTextureView(), view.lightmap.getTextureView()))
            if (!textures.contains(texture)) textures.add(texture);
    }
    private static void capture(RenderTarget target, Path path, AtomicReference<Throwable> failure, AtomicInteger captures) {
        Screenshot.takeScreenshot(target, image -> {
            try (image) { image.writeToFile(path); captures.incrementAndGet(); }
            catch (Throwable e) { failure.compareAndSet(null, e); }
        });
    }
    private static int image(ClientGameTestContext context, Path output, String name, boolean cyan) {
        return bluePixels(context.takeScreenshot(TestScreenshotOptions.of("cross-world-" + name)
            .disableCounterPrefix().withDestinationDir(output).withSize(960, 540)), cyan, true);
    }
    private static int bluePixels(Path path, boolean cyan, boolean aperture) {
        try {
            var image = ImageIO.read(path.toFile()); int count = 0, blue = 0, magenta = 0, gold = 0;
            for (int y = 0; y < image.getHeight(); y++) for (int x = 0; x < image.getWidth(); x++) {
                int rgb = image.getRGB(x, y), r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
                boolean inner = x >= 400 && x < 560 && y >= 190 && y < 350;
                boolean isBlue = b > 40 && b > r * 1.5 && b > g * 1.5;
                if (isBlue) { blue++; if (aperture && !inner) throw new AssertionError("cross-world blue escaped child aperture"); }
                if (cyan ? inner && g > 40 && b > 40 && g > r * 1.7 && b > r * 1.5 : isBlue) count++;
                if (x >= 280 && x < 680 && y >= 120 && y < 420 && r > 55 && b > 45 && r > g * 1.7 && b > g * 1.5) magenta++;
                if (x >= 450 && x < 510 && y >= 211 && y < 270 && r > 80 && g > 65 && b < g * .7) gold++;
            }
            if (aperture && (magenta < 10000 || gold < 500)) throw new AssertionError("cross-world parent surround/occluder absent: " + magenta + "/" + gold);
            if (cyan && blue > 100) throw new AssertionError("reused destination world retained stale blue: " + blue);
            return count;
        } catch (java.io.IOException e) { throw new AssertionError(e); }
    }
    static void assertCleanedUp(ClientGameTestContext context) {
        if (views.isEmpty()) return;
        context.runOnClient(client -> {
            if (!PortalViewState.liveViews().isEmpty()) throw new AssertionError("cross-world views survived disconnect");
            for (var view : views) if (PortalViewSmokeCheck.readField(view.extractor, "level") != null
                || view.renderer.viewArea() != null || view.renderer.sectionRenderDispatcher() != null)
                throw new AssertionError("cross-world view retained disconnected terrain");
            for (var target : targets) if (target.getColorTexture() != null || target.getDepthTexture() != null)
                throw new AssertionError("cross-world target survived disconnect");
            for (var texture : textures) if (!texture.isClosed() || !texture.texture().isClosed())
                throw new AssertionError("cross-world color/depth/lightmap view or texture leaked");
            if (client.gameRenderer.mainRenderTarget().getColorTextureView().isClosed()) throw new AssertionError("main target was closed");
        });
        views.clear(); targets.clear(); textures.clear();
        System.out.println("ImmPtl cross-world nested GPU cleanup passed");
    }
}
