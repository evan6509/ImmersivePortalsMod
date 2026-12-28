package org.immersiveportals.verification;

import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL45;
import qouteall.imm_ptl.core.mixin.client.render.IESectionRenderDispatcher;
import qouteall.imm_ptl.core.render.PortalViewState;
import qouteall.imm_ptl.core.render.SecondaryFrameBuffer;
import qouteall.imm_ptl.core.render.SinglePortalView;
import qouteall.imm_ptl.core.render.context_management.FogRendererContext;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;
import qouteall.imm_ptl.core.render.renderer.PortalRenderer;

import javax.imageio.ImageIO;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Observes native allocations and interrupts a provisional target before fb adoption. */
public final class PartialTargetAllocationSmokeCheck {
    private static final boolean ENABLED = Boolean.getBoolean("immptl.clientSmoke.partialTargetAllocation");
    private static final Map<Object, Resource> resources = new IdentityHashMap<>();
    private static final List<Fbo> fbos = new ArrayList<>();
    private static final List<String> events = new ArrayList<>();
    private static final List<UUID> chain = new ArrayList<>();
    private static RenderTarget allocating, partial, physicalMain;
    private static SecondaryFrameBuffer failedOwner;
    private static Object failedFrame;
    private static List<UUID> expected;
    private static boolean active, armed, done, blocked, installed;
    private static int injections;
    private static Throwable problem;
    private static Path report;
    private static final RuntimeException sentinel = new RuntimeException("phase17 partial secondary target depth-pair sentinel");

    static void runIfEnabled(ClientGameTestContext context, UUID root, UUID child, Path output, int timeout) {
        if (!ENABLED) return;
        report = output.resolve("partial-target-allocation-report.txt");
        expected = List.of(root, child);
        image(context, output, "baseline", true);
        context.runOnClient(client -> {
            if (!installed) { PortalRenderer.PORTAL_RENDERING_PREDICATE.register(p -> !blocked); installed = true; }
            physicalMain = client.gameRenderer.mainRenderTarget();
            checkGl("baseline");
            require(resources.values().stream().filter(r -> !r.closed()).count() >= 8, "normal two-depth baseline allocations absent");
            require(fbos.stream().anyMatch(f -> !f.deleted), "normal baseline created no real cached framebuffer");
            events.add("BASELINE live " + inventory());
            SinglePortalView.cleanUp();
            assertDisposed(List.copyOf(resources.values()));
            assertFbosDisposed();
            require(PortalViewState.liveViews().isEmpty(), "baseline live view owners survived cleanup");
            mainAlive(); checkGl("baseline disposed");
            events.add("BASELINE leak-free after real normal allocation/draw/disposal " + inventory());
            active = true; armed = true;
        });
        try {
            context.waitFor(client -> done, timeout);
            context.waitTicks(2);
            image(context, output, "failed-frame", false);
            context.runOnClient(client -> {
                persist();
                if (problem != null) throw new AssertionError("partial target allocation contract", problem);
                require(injections == 1 && partial != null && failedOwner.fb == null, "failed constructor transferred target ownership");
                require(read(SinglePortalView.class, "activeFrame") == null && chain.isEmpty(), "active failure owners survived unwind");
                var acquired = resources.values().stream().filter(r -> r.target == partial).toList();
                require(acquired.size() == 2, "partial allocation did not acquire exactly a real depth texture and view");
                events.add("UNWOUND before any test cleanup " + inventory());
                for (Resource r : acquired) events.add("UNWOUND acquired=" + r + "; nativeAlive=" + GL11.glIsTexture(r.glId)
                    + "; textureViews=" + read(r.value instanceof GpuTexture ? r.value : ((GpuTextureView)r.value).texture(), "views")
                    + "; fboMembership=" + memberships(acquired));
                checkGl("unwound before assertion"); persist();
                // This is the RED assertion. Do not rescue or dispose the provisional target in the harness.
                assertDisposed(acquired);
                require(partial.getDepthTexture() == null && partial.getDepthTextureView() == null
                    && partial.getColorTexture() == null && partial.getColorTextureView() == null, "failed provisional target retains attachments");
                require(memberships(acquired).isEmpty(), "partial allocation orphan framebuffer attachment");
                mainAlive(); checkGl("failure disposed");
                events.add("PASS partial allocation disposed before any explicit cleanup; same sentinel propagated");
                blocked = false; active = false;
            });
            context.waitTicks(100);
            image(context, output, "recovered", true);
            context.runOnClient(client -> {
                require(read(SinglePortalView.class, "instance") != null, "automatic recovery has no owner");
                require(failedOwner.fb != null && read(failedFrame, "target") == failedOwner, "recovery did not reuse same failed view owner");
                require(!failedOwner.fb.getColorTexture().isClosed() && !failedOwner.fb.getDepthTextureView().isClosed(), "recovery target not live");
                events.add("RECOVERY ordinary same-owner target=" + id(failedOwner.fb) + " " + inventory());
                checkGl("automatic recovery"); persist();
            });
        } finally {
            context.runOnClient(client -> { active = false; armed = false; blocked = false; persist(); });
        }
        System.out.println("ImmPtl actual partial target allocation cleanup and automatic recovery passed");
    }

    public static void allocation(RenderTarget target, Runnable original) {
        if (!ENABLED || !"secondary".equals(read(target, "label"))) { original.run(); return; }
        var before = allocating; allocating = target;
        try { original.run(); }
        finally { allocating = before; }
    }

    public static void created(Object device, Object value) {
        if (allocating == null) return;
        require(!resources.containsKey(value), "GPU resource returned twice");
        var r = new Resource(value, allocating); resources.put(value, r);
        require(GL11.glIsTexture(r.glId), "real device returned no live native texture");
        events.add("ACQUIRE device=" + id(device) + " backend=" + id(read(device, "backend")) + " " + r);
    }

    /** AFTER depth-view field adoption into the temporary constructor receiver; fb is still null. */
    public static void afterDepthPair(RenderTarget target) {
        // A new view also creates a renderer, whose own targets are not under test.
        if (!active || !armed || allocating != target || !chain.equals(expected)) return;
        armed = false; injections++;
        var client = Minecraft.getInstance();
        failedFrame = read(SinglePortalView.class, "activeFrame");
        failedOwner = (SecondaryFrameBuffer) read(failedFrame, "target"); partial = target;
        require(failedOwner.fb == null && WorldRenderInfo.getRenderingLayer() == 1, "not inside initial child allocation under live parent");
        require(client.gameRenderer.mainRenderTarget() != target, "partial target became active render owner");
        require(target.getDepthTexture() != null && target.getDepthTextureView() != null
            && target.getDepthTextureView().texture() == target.getDepthTexture()
            && target.getColorTexture() == null && target.getColorTextureView() == null, "wrong actual allocation stage");
        require(resources.containsKey(target.getDepthTexture()) && resources.containsKey(target.getDepthTextureView()), "missing real device return observations");
        require((int) read(target.getDepthTexture(), "views") == 1, "actual depth view reference count differs");
        require(memberships(resources.values().stream().filter(r -> r.target == target).toList()).isEmpty(), "undrawn provisional target has framebuffer members");
        require(PortalViewState.liveViews().stream().anyMatch(v -> v.renderer == client.levelRenderer && v.extractor == client.levelExtractor), "active parent renderer/extractor absent");
        mainAlive(); checkGl("injection");
        events.add("INJECT after real depth texture/view acquisition; provisionalTarget=" + id(target) + "; target.owner.fb=null; activeChild="
            + id(failedFrame) + "; chain=" + chain + "; parentTarget=" + id(client.gameRenderer.mainRenderTarget()) + "; " + inventory());
        sentinel.fillInStackTrace();
        for (var frame : sentinel.getStackTrace()) events.add("  at " + frame);
        persist(); throw sentinel;
    }

    public static void automatic(Runnable original) {
        if (!active) { original.run(); return; }
        try { original.run(); require(!armed, "partial allocation injection not reached"); }
        catch (RuntimeException | Error error) {
            if (error == sentinel && injections == 1 && sentinel.getSuppressed().length == 0) events.add("PRIMARY exact sentinel at automatic root");
            else problem = error;
        } finally { done = true; blocked = true; persist(); }
    }

    public static void scope(UUID portal, Runnable original) {
        if (!active) { original.run(); return; }
        Snapshot before = snapshot(); chain.add(portal); Throwable thrown = null;
        try { original.run(); }
        catch (RuntimeException | Error error) { thrown = error; throw error; }
        finally {
            restored(before);
            if (thrown != sentinel) throw new AssertionError("partial allocation sentinel not preserved at depth " + chain.size(), thrown);
            events.add("UNWIND depth=" + chain.size() + "; 25 owners and extended state restored; active=" + id(read(SinglePortalView.class, "activeFrame")));
            chain.removeLast();
        }
    }

    public static void close(Object value) {
        Resource r = resources.get(value); if (r == null) return;
        r.closes++; events.add("CLOSE " + r);
    }
    public static void destroy(Object value) {
        Resource r = resources.get(value); if (r == null) return;
        r.destroys++; events.add("DESTROY " + r + "; views=" + read(value, "views"));
    }
    public static void nativeDelete(int texture) {
        for (Resource r : resources.values()) if (r.value instanceof GpuTexture && r.glId == texture && r.deletes == 0) {
            r.deletes++; require(!GL11.glIsTexture(texture), "texture survived actual native deletion");
            events.add("NATIVE_DELETE texture=" + texture + "; glIsTexture=false");
            break;
        }
    }
    public static void fboCreated(Object key, int nativeId) {
        if (!ENABLED) return;
        List<?> attachments = (List<?>) read(key, "associatedAttachments");
        if (attachments.stream().noneMatch(resources::containsKey)) return;
        var f = new Fbo(key, nativeId); fbos.add(f);
        require(GL30.glIsFramebuffer(nativeId), "cached framebuffer has no native object");
        for (int i = 0; i < attachments.size(); i++) {
            Object a = attachments.get(i); if (a == null) continue;
            int expectedId = a instanceof GpuTexture t ? ((GlTexture)t).glId() : ((GlTexture)((GpuTextureView)a).texture()).glId();
            GpuTexture texture = a instanceof GpuTexture t ? t : ((GpuTextureView)a).texture();
            int slot = texture.getFormat().hasDepthAspect() ? GL30.GL_DEPTH_ATTACHMENT : GL30.GL_COLOR_ATTACHMENT0 + i;
            require(GL45.glGetNamedFramebufferAttachmentParameteri(nativeId, slot, GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_NAME) == expectedId, "native framebuffer attachment membership differs");
        }
        events.add("FBO_CREATE id=" + nativeId + "; attachments=" + attachments.stream().map(PartialTargetAllocationSmokeCheck::id).toList());
    }
    public static void fboDestroyed(Object key) {
        for (Fbo f : fbos) if (f.key == key && !f.deleted) { f.calls++; events.add("FBO_DESTROY id=" + f.nativeId); }
    }
    public static void nativeFboDelete(int nativeId) {
        for (Fbo f : fbos) if (f.nativeId == nativeId && !f.deleted) {
            f.deletes++; f.deleted = true;
            require(!GL30.glIsFramebuffer(nativeId), "framebuffer survived native deletion");
            events.add("FBO_NATIVE_DELETE id=" + nativeId); break;
        }
    }

    private static void assertDisposed(List<Resource> acquired) {
        for (Resource r : acquired) {
            require(r.closed() && r.closes == 1 && (r.value instanceof GpuTextureView || r.destroys == 1 && r.deletes == 1)
                , "partial allocation leaked acquired resource or disposed it other than once: " + r);
            require(((List<?>)read(r.value, "fboKeys")).isEmpty(), "disposed resource retains framebuffer association " + r);
            if (r.value instanceof GpuTexture) require((int)read(r.value, "views") == 0, "disposed texture retains live views");
        }
    }
    private static void assertFbosDisposed() {
        for (Fbo f : fbos) require(f.deleted && f.calls == 1 && f.deletes == 1, "owned framebuffer not disposed exactly once " + f.nativeId);
    }
    private static List<String> memberships(List<Resource> acquired) {
        Object backend = read(RenderSystem.getDevice(), "backend");
        Map<?, ?> cache = (Map<?, ?>)read(read(backend, "frameBufferCache"), "cache");
        var result = new ArrayList<String>();
        for (var e : cache.entrySet()) for (Object a : (List<?>)read(e.getKey(), "associatedAttachments"))
            if (acquired.stream().anyMatch(r -> r.value == a)) result.add(e.getValue() + ":" + id(a));
        return result;
    }
    private static void checkGl(String stage) {
        int error = GL11.glGetError();
        var messages = RenderSystem.getDevice().getLastDebugMessages();
        events.add("GL stage=" + stage + "; error=" + error + "; debugging=" + RenderSystem.getDevice().isDebuggingEnabled() + "; messages=" + messages);
        require(error == GL11.GL_NO_ERROR && messages.isEmpty(), "unexpected GL/debug error " + stage + ": " + messages);
    }
    private static void mainAlive() {
        // The borrowed physical main target remains in the outer snapshot, even inside a parent draw.
        var main = physicalMain;
        require(main.getColorTexture() != null && !main.getColorTexture().isClosed()
            && GL11.glIsTexture(((GlTexture) main.getColorTexture()).glId()), "normal main framebuffer was disposed");
    }
    private record Snapshot(Object[] owners, Object active, Object projectionType, Object fogColor, List<?> fogStack,
                            Object sections, Object fixedBuffers, Matrix4f projection, Matrix4f rotation) {}
    private static Snapshot snapshot() {
        var client = Minecraft.getInstance(); var dispatcher = client.levelRenderer.sectionRenderDispatcher();
        var camera = client.gameRenderer.gameRenderState().levelRenderState.cameraRenderState;
        return new Snapshot(PortalViewSmokeCheck.owners(client), read(SinglePortalView.class, "activeFrame"), RenderSystem.getProjectionType(),
            FogRendererContext.getCurrentFogColor(), List.copyOf((List<?>)read(FogRendererContext.swappingManager, "swappedContext")),
            client.levelRenderer.visibleSections(), dispatcher == null ? null : ((IESectionRenderDispatcher)dispatcher).ip_getFixedBuffers(),
            new Matrix4f(camera.projectionMatrix), new Matrix4f(camera.viewRotationMatrix));
    }
    private static void restored(Snapshot before) {
        Snapshot after = snapshot();
        for (int i = 0; i < before.owners.length; i++) require(before.owners[i] == after.owners[i], "partial failure did not restore owner " + i);
        require(before.active == after.active && before.projectionType == after.projectionType && before.fogColor == after.fogColor
            && before.fogStack.equals(after.fogStack) && before.sections == after.sections && before.fixedBuffers == after.fixedBuffers
            && before.projection.equals(after.projection) && before.rotation.equals(after.rotation), "partial failure extended snapshot differs");
    }
    static void assertCleanedUp(ClientGameTestContext context) {
        if (!ENABLED || report == null) return;
        context.runOnClient(client -> {
            assertDisposed(List.copyOf(resources.values())); assertFbosDisposed();
            require(PortalViewState.liveViews().isEmpty() && read(SinglePortalView.class, "instance") == null, "disconnect retained view owners");
            mainAlive(); checkGl("disconnect"); events.add("PASS disconnect all tracked view-owned resources disposed exactly once " + inventory()); persist();
        });
        System.out.println("ImmPtl partial target allocation disconnect native GPU cleanup passed");
    }
    private static void image(ClientGameTestContext context, Path output, String name, boolean present) {
        Path file = context.takeScreenshot(TestScreenshotOptions.of("partial-allocation-" + name).disableCounterPrefix().withDestinationDir(output).withSize(960, 540));
        try {
            var image = ImageIO.read(file.toFile()); int blue = 0;
            for (int y = 0; y < image.getHeight(); y++) for (int x = 0; x < image.getWidth(); x++) {
                int rgb = image.getRGB(x, y), r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
                if (b > 40 && b > r * 1.5 && b > g * 1.5) {
                    require(x >= 400 && x < 560 && y >= 190 && y < 350, "child blue marker escaped expected aperture"); blue++;
                }
            }
            events.add("IMAGE " + name + "; blue=" + blue); persist();
            require(present ? blue >= 1000 : blue <= 100, "partial allocation " + name + " missing real marker: " + blue);
        } catch (java.io.IOException e) { throw new AssertionError(e); }
    }
    private static String inventory() {
        return "textures=" + resources.values().stream().filter(r -> r.value instanceof GpuTexture).count()
            + "; views=" + resources.values().stream().filter(r -> r.value instanceof GpuTextureView).count()
            + "; live=" + resources.values().stream().filter(r -> !r.closed()).count()
            + "; nativeDeletes=" + resources.values().stream().mapToInt(r -> r.deletes).sum()
            + "; fbos=" + fbos.size() + "; liveFbos=" + fbos.stream().filter(f -> !f.deleted).count();
    }
    private static final class Resource {
        final Object value; final RenderTarget target; final int glId; int closes, destroys, deletes;
        Resource(Object value, RenderTarget target) { this.value = value; this.target = target; glId = ((GlTexture)(value instanceof GpuTexture t ? t : ((GpuTextureView)value).texture())).glId(); }
        boolean closed() { return value instanceof GpuTexture t ? t.isClosed() : ((GpuTextureView)value).isClosed(); }
        @Override public String toString() { return id(value) + " target=" + id(target) + " glId=" + glId + " closed=" + closed() + " closes=" + closes + " destroys=" + destroys + " nativeDeletes=" + deletes; }
    }
    private static final class Fbo {
        final Object key; final int nativeId; int calls, deletes; boolean deleted;
        Fbo(Object key, int nativeId) { this.key = key; this.nativeId = nativeId; }
    }
    private static Object read(Object owner, String name) {
        Class<?> type = owner instanceof Class<?> t ? t : owner.getClass();
        while (type != null) {
            try { var f = type.getDeclaredField(name); f.setAccessible(true); return f.get(owner instanceof Class<?> ? null : owner); }
            catch (NoSuchFieldException e) { type = type.getSuperclass(); }
            catch (ReflectiveOperationException e) { throw new AssertionError(e); }
        }
        throw new AssertionError("missing field " + name);
    }
    private static String id(Object value) { return value == null ? "null" : value.getClass().getSimpleName() + "@" + Integer.toHexString(System.identityHashCode(value)); }
    private static void persist() {
        if (report == null) return;
        try { Files.createDirectories(report.getParent()); Files.writeString(report, String.join("\n", events) + "\n"); }
        catch (java.io.IOException e) { throw new AssertionError(e); }
    }
    private static void require(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
