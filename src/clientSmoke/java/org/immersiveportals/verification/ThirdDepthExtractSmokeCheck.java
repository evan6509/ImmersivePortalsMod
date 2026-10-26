package org.immersiveportals.verification;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTextureView;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import org.joml.Matrix4f;
import qouteall.imm_ptl.core.ducks.IEGameRenderer;
import qouteall.imm_ptl.core.ducks.IEWorldRenderer;
import qouteall.imm_ptl.core.mixin.client.render.IESectionRenderDispatcher;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.render.PortalViewState;
import qouteall.imm_ptl.core.render.SinglePortalView;
import qouteall.imm_ptl.core.render.context_management.FogRendererContext;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;
import qouteall.imm_ptl.core.render.renderer.PortalRenderer;

import javax.imageio.ImageIO;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Interrupts the actual third-depth LevelExtractor.extract after its real particle phase. */
public final class ThirdDepthExtractSmokeCheck {
    private static boolean installed, armed, observing, completed, blocked, recovery;
    private static Throwable problem;
    private static List<UUID> expected;
    private static final List<Entry> stack = new ArrayList<>();
    private static final List<Saved> saved = new ArrayList<>();
    private static final List<String> events = new ArrayList<>();
    private static final RuntimeException primary = new RuntimeException("phase9 inside actual third-depth LevelExtractor.extract sentinel");
    private static Path report;

    static void runIfEnabled(ClientGameTestContext context, UUID root, UUID child, UUID grandchild, Path output, int timeout) {
        if (!Boolean.getBoolean("immptl.clientSmoke.thirdDepthExtract")) return;
        report = output.resolve("third-depth-extract-report.txt");
        context.runOnClient(client -> {
            if (!installed) {
                PortalRenderer.PORTAL_RENDERING_PREDICATE.register(portal -> !blocked);
                installed = true;
            }
            expected = List.of(root, child, grandchild);
            problem = null; completed = false; recovery = false; armed = true;
        });
        try {
            context.waitFor(client -> completed, timeout);
            context.runOnClient(client -> {
                if (problem != null) throw new AssertionError("third-depth failure regression", problem);
                require(stack.isEmpty(), "active observation stack survived exception");
                require(events.contains("failure propagated unchanged to automatic root"), "primary did not reach root boundary");
            });
            context.waitTicks(2);
            int failedRed = image(context, output, "unwound", false);
            context.runOnClient(client -> {
                // Exercise production disposal on the real cached depth chain after it has unwound.
                // Exceptions retain caches until lifecycle cleanup; those are not transient leaks.
                var main = client.gameRenderer.mainRenderTarget();
                var light = ((IEGameRenderer) client.gameRenderer).ip_getLightmapTextureManager();
                SinglePortalView.cleanUp();
                assertDisposed();
                require(!main.getColorTextureView().isClosed() && !light.getTextureView().isClosed(), "cleanup closed main owners");
                events.add("all failed-chain target/color/depth/lightmap owners disposed");
                problem = null; completed = false; recovery = true; blocked = false; armed = true;
            });
            context.waitFor(client -> completed, timeout);
            context.runOnClient(client -> {
                if (problem != null) throw new AssertionError("third-depth recovery regression", problem);
            });
            context.waitTicks(80);
            int recoveredRed = image(context, output, "recovered", true);
            write("PASS: inside actual watched third-depth LevelExtractor.extract, independent finalizers, disposal and fresh frame\n"
                + "chain=Overworld -> Nether -> Overworld -> Overworld\n"
                + "primary=exact sentinel identity at all three unwinds and automatic root\n"
                + "injection=after actual ParticleEngine.extract returns inside LevelExtractor.extract, before cloud/debug and extract return\n"
                + "snapshots=25 entry owner values plus projection type, fog color/stack, visible sections and fixed buffers\n"
                + "finalizers=each depth: real buffers,renderer,resources,fog; no secondary injected failure\n"
                + "unwoundRed=" + failedRed + "\nrecoveredRed=" + recoveredRed + "\n"
                + "failedChainDisposedBeforeRecovery=true\n"
                + "scope=one translation-only watched third aperture; cached targets explicitly disposed after unwind; no allocation/disposal-fault or arbitrary recursion claim\n"
                + String.join("\n", events) + "\n");
        } finally {
            context.runOnClient(client -> { armed = false; observing = false; blocked = false; });
        }
        System.out.println("ImmPtl actual third-depth extraction exception restoration and target cleanup passed");
    }

    /** Catch only at the outside test boundary, after the production call has propagated/unwound. */
    public static void automaticRoot(Runnable original) {
        if (!armed) { original.run(); return; }
        observing = true;
        try {
            original.run();
            require(recovery, "third-depth primary exception was swallowed or not injected");
            require(events.stream().filter(e -> e.startsWith("recovery restored depth ")).count() == 3,
                "fresh recovery did not traverse all three real depths");
        } catch (RuntimeException | Error failure) {
            if (!recovery && failure == primary) {
                if (primary.getSuppressed().length != 0)
                    problem = new AssertionError("extraction sentinel unexpectedly acquired suppressed exceptions", failure);
                else events.add("failure propagated unchanged to automatic root");
            } else problem = failure;
        } finally {
            if (!stack.isEmpty()) problem = new AssertionError("observation stack unbalanced");
            observing = false; armed = false; completed = true; blocked = !recovery;
        }
    }

    /** Called around the actual production renderDestination, including its activeFrame finally. */
    public static void scope(Portal portal, Runnable original) {
        if (!observing) { original.run(); return; }
        var client = Minecraft.getInstance();
        int depth = stack.size() + 1;
        require(depth <= 3 && portal.getUUID().equals(expected.get(depth - 1)), "unexpected actual portal path at depth " + depth);
        var entry = new Entry(depth, portal, snapshot(client));
        stack.add(entry);
        Throwable thrown = null;
        try { original.run(); }
        catch (RuntimeException | Error failure) { thrown = failure; throw failure; }
        finally {
            require(entry.view != null, "actual internal extraction phase not observed: " + depth);
            restored(entry.before, client, depth);
            require(entry.finalizers.equals(List.of("buffers", "renderer", "resources", "fog")),
                "independent finalizers skipped at depth " + depth + ": " + entry.finalizers);
            require(recovery ? thrown == null : thrown == primary, "primary replaced at depth " + depth);
            stack.removeLast();
            if (!stack.isEmpty()) restored(stack.getLast().drawn, client, depth - 1);
            events.add((recovery ? "recovery" : "failure") + " restored depth " + depth
                + "; finalizers=" + entry.finalizers);
        }
    }

    /** Reached from an AFTER injection at the particle invocation inside the actual extract body. */
    public static void afterParticles(Object extractor) {
        if (!observing) return;
        var client = Minecraft.getInstance();
        Entry entry = stack.getLast();
        require(entry.extracting && extractor == client.levelExtractor, "internal phase outside actual destination extraction");
        require(StackWalker.getInstance().walk(frames -> frames.anyMatch(f -> f.getClassName().equals("net.minecraft.client.renderer.extract.LevelExtractor") && f.getMethodName().equals("extract"))), "actual LevelExtractor.extract absent from injection stack");
        entry.internalPhases++;
        entry.frame = read(SinglePortalView.class, "activeFrame");
        entry.view = PortalViewState.liveViews().stream().filter(v -> v.renderer == client.levelRenderer).findFirst().orElseThrow();
        entry.target = client.gameRenderer.mainRenderTarget();
        entry.resources = read(entry.frame, "resources");
        entry.fog = read(entry.frame, "fog");
        var view = entry.view;
        require(view.extractor == client.levelExtractor && view.state == client.gameRenderer.gameRenderState().levelRenderState
            && view.lightmap == ((IEGameRenderer)client.gameRenderer).ip_getLightmapTextureManager()
            && view.buffers == client.gameRenderer.renderBuffers()
            && view.state == ((IEWorldRenderer)client.levelRenderer).ip_getLevelRenderState(), "active renderer/extractor/state/buffers/lightmap mismatch");
        require(WorldRenderInfo.getRenderingLayer() == entry.depth, "three live production render scopes required");
        require(entry.portal.getUUID().equals(expected.get(entry.depth - 1)), "wrong actual extracting portal");
        require(entry.target == read(read(entry.frame, "target"), "fb")
            && entry.target.getColorTextureView() != null && !entry.target.getColorTextureView().isClosed()
            && entry.target.getDepthTextureView() != null && !entry.target.getDepthTextureView().isClosed()
            && !view.lightmap.getTextureView().isClosed() && client.levelRenderer.sectionRenderDispatcher() != null,
            "third view does not own allocated live target/lightmap/terrain");
        require(view.state.gameTime == client.level.getGameTime(), "actual extraction did not populate game time");
        require(client.level.dimension() == (entry.depth == 1 ? Level.NETHER : Level.OVERWORLD), "wrong real destination world");
        int x = entry.depth == 1 ? 0 : entry.depth == 2 ? 32 : 48;
        int z = entry.depth == 1 ? 9 : entry.depth == 2 ? 13 : 17;
        var color = entry.depth == 1 ? DyeColor.MAGENTA : entry.depth == 2 ? DyeColor.BLUE : DyeColor.RED;
        require(client.level.getBlockState(new BlockPos(x, 202, z)).is(Blocks.CONCRETE.pick(color)), "watched destination terrain missing");
        require(Math.abs(client.gameRenderer.mainCamera().position().x - (x + .5)) < .01, "actual destination camera missing");
        for (Entry parent : stack) if (parent != entry) {
            require(parent.view != view && parent.view.renderer != view.renderer && parent.view.extractor != view.extractor
                && parent.view.state != view.state && parent.view.buffers != view.buffers && parent.view.lightmap != view.lightmap
                && parent.target != entry.target && parent.resources != entry.resources && parent.fog != entry.fog
                && ((IEWorldRenderer)parent.view.renderer).ip_getFeatureDispatcher() != ((IEWorldRenderer)view.renderer).ip_getFeatureDispatcher(),
                "depth shares live parent output owners");
        }
        saved.add(new Saved(view, entry.target, List.of(entry.target.getColorTextureView(), entry.target.getDepthTextureView(), view.lightmap.getTextureView())));
        events.add((recovery ? "recovery" : "failure") + " internal particle phase depth " + entry.depth + "; portal=" + entry.portal.getUUID() + "; uuidChain=" + expected);
        if (entry.depth == 3 && !recovery) {
            require(stack.stream().allMatch(e -> e.internalPhases == 1)
                && stack.get(0).extracted && stack.get(1).extracted && !entry.extracted
                && stack.get(0).drawn != null && stack.get(1).drawn != null && entry.drawn == null,
                "injection must follow parent drawing but precede third extraction completion/drawing");
            events.add("INJECT: depth=3; internal=after real particle extraction; thirdExtractReturned=false; thirdDrawn=false; chain=" + expected);
            events.add("injectionStack=" + StackWalker.getInstance().walk(frames -> frames
                .map(Object::toString).limit(40).toList()));
            throw primary;
        }
    }

    /** Wrap and invoke the real body; observe completion without replacing any render state. */
    public static void extraction(Object extractor, Runnable original) {
        if (!observing) { original.run(); return; }
        Entry entry = stack.getLast();
        require(extractor == Minecraft.getInstance().levelExtractor && !entry.extracting && !entry.extracted,
            "unexpected extractor invocation");
        entry.extracting = true;
        try {
            original.run();
            entry.extracted = true;
            require(entry.internalPhases == 1, "actual internal extraction phase not reached exactly once");
        } finally {
            entry.extracting = false;
            events.add((recovery ? "recovery" : "failure") + " extraction depth " + entry.depth
                + "; returned=" + entry.extracted + "; internalPhases=" + entry.internalPhases);
        }
    }

    public static void afterDraw(Portal portal) {
        if (!observing) return;
        Entry entry = stack.getLast();
        require(entry.portal == portal && entry.extracted && !entry.extracting, "draw preceded extraction completion");
        entry.drawn = snapshot(Minecraft.getInstance());
        events.add((recovery ? "recovery" : "failure") + " actual draw depth " + entry.depth + "; portal=" + portal.getUUID());
    }

    public static void finish(Object owner, Runnable original) {
        if (!observing || stack.isEmpty() || stack.getLast().view == null) { original.run(); return; }
        Entry entry = stack.getLast();
        String name = owner == entry.view.buffers ? "buffers" : owner == entry.view.renderer ? "renderer"
            : owner == entry.resources ? "resources" : owner == entry.fog ? "fog" : null;
        original.run();
        if (name != null) {
            entry.finalizers.add(name);
        }
    }

    private record Snapshot(Object[] owners, Object active, Object projectionType, Object fogColor, List<?> fogStack,
                            Object sections, Object fixedBuffers, Matrix4f projection, Matrix4f rotation) {}
    private static Snapshot snapshot(Minecraft client) {
        var dispatcher = client.levelRenderer.sectionRenderDispatcher();
        var camera = client.gameRenderer.gameRenderState().levelRenderState.cameraRenderState;
        return new Snapshot(PortalViewSmokeCheck.owners(client), read(SinglePortalView.class, "activeFrame"),
            RenderSystem.getProjectionType(), FogRendererContext.getCurrentFogColor(),
            List.copyOf((List<?>)read(FogRendererContext.swappingManager, "swappedContext")),
            client.levelRenderer.visibleSections(), dispatcher == null ? null : ((IESectionRenderDispatcher)dispatcher).ip_getFixedBuffers(),
            new Matrix4f(camera.projectionMatrix), new Matrix4f(camera.viewRotationMatrix));
    }
    private static void restored(Snapshot before, Minecraft client, int depth) {
        Snapshot after = snapshot(client);
        for (int i = 0; i < before.owners.length; i++) require(before.owners[i] == after.owners[i], "owner " + i + " not restored at depth " + depth);
        require(before.active == after.active && before.projectionType == after.projectionType && before.fogColor == after.fogColor
            && before.fogStack.equals(after.fogStack) && before.sections == after.sections && before.fixedBuffers == after.fixedBuffers
            && before.projection.equals(after.projection) && before.rotation.equals(after.rotation), "extended snapshot not restored at depth " + depth);
    }
    private static final class Entry {
        final int depth;
        final Portal portal;
        boolean extracting, extracted;
        int internalPhases;
        final Snapshot before;
        final List<String> finalizers = new ArrayList<>();
        Snapshot drawn;
        Object frame, resources, fog;
        PortalViewState view;
        RenderTarget target;
        Entry(int depth, Portal portal, Snapshot before) { this.depth = depth; this.portal = portal; this.before = before; }
    }
    private record Saved(PortalViewState view, RenderTarget target, List<GpuTextureView> textures) {}
    private static void assertDisposed() {
        require(PortalViewState.liveViews().isEmpty(), "live owned portal views remain after cleanup");
        require(read(SinglePortalView.class, "instance") == null && read(SinglePortalView.class, "activeFrame") == null,
            "depth chain remains installed after cleanup");
        for (Saved owner : saved) {
            require(owner.target.getColorTexture() == null && owner.target.getDepthTexture() == null, "live owned target remains");
            require(read(owner.view.extractor, "level") == null && owner.view.renderer.viewArea() == null
                && owner.view.renderer.sectionRenderDispatcher() == null, "owned extractor/terrain survived cleanup");
            for (var texture : owner.textures) require(texture.isClosed() && texture.texture().isClosed(), "owned color/depth/lightmap survived cleanup");
        }
    }
    static void assertCleanedUp(ClientGameTestContext context) {
        if (saved.isEmpty()) return;
        context.runOnClient(client -> { assertDisposed(); require(stack.isEmpty(), "active depths survived disconnect"); });
        try { Files.writeString(report, "PASS: all saved failed/recovery third-depth targets and lightmaps closed at disconnect\n", java.nio.file.StandardOpenOption.APPEND); }
        catch (java.io.IOException failure) { throw new AssertionError(failure); }
        saved.clear();
        System.out.println("ImmPtl third-depth extraction failure disconnect GPU cleanup passed");
    }
    private static int image(ClientGameTestContext context, Path output, String name, boolean recovered) {
        Path path = context.takeScreenshot(TestScreenshotOptions.of("third-extract-" + name).disableCounterPrefix().withDestinationDir(output).withSize(960, 540));
        try {
            var image = ImageIO.read(path.toFile()); int red = 0, blue = 0, magenta = 0;
            for (int y = 120; y < 330; y++) for (int x = 280; x < 680; x++) {
                int rgb = image.getRGB(x, y), r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
                if (r > 45 && r > g * 1.7 && r > b * 1.7) {
                    require(x >= 450 && x < 510 && y >= 240 && y < 305, "grandchild pixels escaped opening after recovery"); red++;
                }
                if (b > 40 && b > r * 1.5 && b > g * 1.5) blue++;
                if (r > 55 && b > 45 && r > g * 1.7 && b > g * 1.5) magenta++;
            }
            require(recovered ? red >= 500 && blue >= 1000 && magenta >= 10000 : red <= 20 && blue <= 100 && magenta <= 100,
                "third-depth " + name + " stale/missing image: " + red + "/" + blue + "/" + magenta);
            return red;
        } catch (java.io.IOException failure) { throw new AssertionError(failure); }
    }
    private static Object read(Object owner, String name) {
        try {
            var field = (owner instanceof Class<?> type ? type : owner.getClass()).getDeclaredField(name);
            field.setAccessible(true); return field.get(owner instanceof Class<?> ? null : owner);
        } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }
    private static void write(String value) {
        try { Files.writeString(report, value); }
        catch (java.io.IOException failure) { throw new AssertionError(failure); }
    }
    private static void require(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
