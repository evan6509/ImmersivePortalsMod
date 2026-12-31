package org.immersiveportals.verification;

import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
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

/** Resize a retained secondary TextureTarget through Fabric GameTest's virtual window. */
public final class TargetResizeFailureSmokeCheck {
    private static final boolean ENABLED = Boolean.getBoolean("immptl.clientSmoke.targetResizeFailure");
    private static final Map<Object, Resource> resources = new IdentityHashMap<>();
    private static final List<Fbo> fbos = new ArrayList<>();
    private static final List<String> events = new ArrayList<>();
    private static final List<UUID> chain = new ArrayList<>();
    private static RenderTarget allocating, selectedTarget, resizing, physicalMain;
    private static SecondaryFrameBuffer failedOwner;
    private static Object failedFrame;
    private static List<UUID> expected;
    private static List<Resource> oldResources;
    private static boolean active, armed, done, blocked, installed, failedCapture, capturePending;
    private static int injections, prepares, resizes, teardowns, clientCallbacks;
    private static int oldWidth, oldHeight;
    private static final int NEW_WIDTH = 1024, NEW_HEIGHT = 576;
    private static Throwable problem;
    private static Path report, output;
    private static final RuntimeException sentinel = new RuntimeException("phase18 live secondary resize replacement-depth-pair sentinel");

    static void runIfEnabled(ClientGameTestContext context, UUID root, UUID child, Path directory, int timeout) {
        if (!ENABLED) return;
        output = directory; report = output.resolve("target-resize-failure-report.txt"); expected = List.of(root, child);
        image(context, output, "baseline", true);
        context.runOnClient(client -> {
            if (!installed) { PortalRenderer.PORTAL_RENDERING_PREDICATE.register(p -> !blocked); installed = true; }
            physicalMain = client.gameRenderer.mainRenderTarget(); oldWidth = physicalMain.width; oldHeight = physicalMain.height;
            require(oldWidth == 960 && oldHeight == 540, "accepted baseline resolution differs");
            failedFrame = read(read(SinglePortalView.class, "instance"), "nextDepth");
            failedOwner = (SecondaryFrameBuffer) read(failedFrame, "target"); selectedTarget = failedOwner.fb;
            require(selectedTarget != null && selectedTarget.width == oldWidth && selectedTarget.height == oldHeight, "no already-owned baseline child target");
            require((boolean) read(failedFrame, "ready"), "baseline child has not actually rendered");
            oldResources = resources.values().stream().filter(r -> r.target == selectedTarget && !r.closed()).toList();
            require(oldResources.size() == 4 && !memberships(oldResources).isEmpty(), "baseline child lacks actual texture/view/FBO ownership");
            mainAlive(); checkGl("baseline");
            events.add("BASELINE retainedView=" + id(failedFrame) + "; owner=" + id(failedOwner) + "; target=" + id(selectedTarget)
                + "; dimensions=" + oldWidth + "x" + oldHeight + "; resources=" + oldResources + "; actualFboMembership=" + memberships(oldResources));
            active = true; armed = true;
        });
        try {
            context.runOnClient(client -> setWindowSize(client, NEW_WIDTH, NEW_HEIGHT));
            context.waitFor(client -> done && failedCapture, timeout);
            context.runOnClient(client -> {
                persist(); if (problem != null) throw new AssertionError("real target resize contract", problem);
                require(injections == 1 && resizes == 1 && prepares >= 1 && teardowns == 2, "actual old teardown/partial-cleanup resize sequence differs");
                require(read(SinglePortalView.class, "activeFrame") == null && chain.isEmpty(), "failure active owner survived unwind");
                var partial = resources.values().stream().filter(r -> r.target == selectedTarget && !oldResources.contains(r)).toList();
                require(partial.size() == 2, "replacement did not acquire exactly actual depth texture and view");
                events.add("UNWOUND old=" + oldResources + "; partial=" + partial + "; retainedFb=" + id(failedOwner.fb)
                    + "; dimensions=" + selectedTarget.width + "x" + selectedTarget.height + "; cache=" + memberships(oldResources) + memberships(partial));
                assertDisposed(oldResources); assertDisposed(partial);
                require(memberships(oldResources).isEmpty() && memberships(partial).isEmpty(), "old/replacement stale cache attachment");
                for (Resource r : partial) require(!GL11.glIsTexture(r.glId), "partial replacement live native orphan");
                require(selectedTarget.getDepthTexture() == null && selectedTarget.getDepthTextureView() == null
                    && selectedTarget.getColorTexture() == null && selectedTarget.getColorTextureView() == null, "failed target retains attachments");
                mainAlive(); checkGl("unwound"); persist();
                require(failedOwner.fb == null, "failed resize kept an empty target at the requested dimensions");
                events.add("PASS old and partial resources disposed once; failed target cannot skip automatic recovery");
                armed = false; blocked = false; active = false;
            });
            // Do not change dimensions to rescue a dead target. The next automatic draw
            // at the failed size has to recreate both attachments on this same owner.
            context.waitFor(client -> failedOwner.fb != null && failedOwner.fb != selectedTarget
                && failedOwner.fb.width == NEW_WIDTH && failedOwner.fb.height == NEW_HEIGHT
                && failedOwner.fb.getColorTextureView() != null && failedOwner.fb.getDepthTextureView() != null
                && (boolean) read(failedFrame, "ready"), timeout);
            context.runOnClient(client -> {
                require(physicalMain.width == NEW_WIDTH && physicalMain.height == NEW_HEIGHT, "main target changed before retry");
                require(!failedOwner.fb.getColorTextureView().isClosed() && !failedOwner.fb.getDepthTextureView().isClosed(),
                    "same-size retry returned closed attachments");
                events.add("PASS automatic same-size retry target=" + id(failedOwner.fb) + " " + inventory());
                checkGl("same-size retry");
                setWindowSize(client, oldWidth, oldHeight);
            });
            context.waitFor(client -> client.getWindow().getWidth() == oldWidth && client.getWindow().getHeight() == oldHeight
                && client.gameRenderer.mainRenderTarget().width == oldWidth && client.gameRenderer.mainRenderTarget().height == oldHeight
                && failedOwner.fb != null && failedOwner.fb.width == oldWidth && failedOwner.fb.height == oldHeight
                && failedOwner.fb.getColorTextureView() != null && failedOwner.fb.getDepthTextureView() != null, timeout);
            context.waitTicks(100);
            image(context, output, "recovered", true);
            context.runOnClient(client -> {
                require(read(read(SinglePortalView.class, "instance"), "nextDepth") == failedFrame && read(failedFrame, "target") == failedOwner,
                    "automatic recovery replaced retained view or target owner");
                require(!failedOwner.fb.getColorTexture().isClosed() && !failedOwner.fb.getDepthTextureView().isClosed(), "recovery attachments not live");
                events.add("RECOVERY ordinary same retainedView=" + id(failedFrame) + "; owner=" + id(failedOwner) + "; target=" + id(failedOwner.fb)
                    + "; size=" + failedOwner.fb.width + "x" + failedOwner.fb.height + "; " + inventory());
                checkGl("automatic recovery"); persist();
            });
        } finally {
            context.runOnClient(client -> {
                active = false; armed = false; blocked = false;
                if (client.getWindow().getWidth() != oldWidth || client.getWindow().getHeight() != oldHeight) {
                    client.getWindow().setWindowed(oldWidth, oldHeight);
                }
                persist();
            });
        }
        System.out.println("ImmPtl real live target resize failure and automatic recovery passed");
    }

    private static void setWindowSize(Minecraft client, int width, int height) {
        // Fabric cancels native framebuffer callbacks. setWindowed drives its virtual
        // window, including Minecraft.resizeGui, then GameRenderer resizes on render.
        int before = clientCallbacks;
        events.add("REQUEST GameTest window size=" + width + "x" + height);
        client.getWindow().setWindowed(width, height);
        require(client.getWindow().getWidth() == width && client.getWindow().getHeight() == height
            && clientCallbacks > before, "GameTest window did not apply resize");
    }

    public static void windowCallback(long handle, int width, int height, boolean after) {
        if (!ENABLED || report == null || handle != Minecraft.getInstance().getWindow().handle()) return;
        events.add("NATIVE_FRAMEBUFFER_CALLBACK " + (after ? "RETURN" : "HEAD") + " handle=" + handle + "; size=" + width + "x" + height
            + "; Window=" + Minecraft.getInstance().getWindow().getWidth() + "x" + Minecraft.getInstance().getWindow().getHeight()); persist();
    }
    public static void clientCallback() {
        if (!ENABLED || report == null) return;
        clientCallbacks++; events.add("MINECRAFT resizeGui RETURN count=" + clientCallbacks); persist();
    }
    public static void prepare(SecondaryFrameBuffer owner, int width, int height, Runnable original) {
        if (active && owner == failedOwner) {
            prepares++; events.add("PREPARE same owner=" + id(owner) + "; fb=" + id(owner.fb) + "; requested=" + width + "x" + height
                + "; owned=" + (owner.fb == null ? "null" : owner.fb.width + "x" + owner.fb.height) + "; chain=" + chain);
        }
        original.run();
    }
    public static void resize(RenderTarget target, int width, int height, Runnable original) {
        if (!active || target != selectedTarget || !armed) { original.run(); return; }
        require(failedOwner.fb == selectedTarget && chain.equals(expected), "resize is not same owned automatic child target");
        require(width == NEW_WIDTH && height == NEW_HEIGHT && target.width == oldWidth && target.height == oldHeight,
            "not actual changed-dimension resize");
        require(physicalMain.width == width && physicalMain.height == height, "resize preceded main target change");
        resizes++; resizing = target;
        events.add("RESIZE owned target=" + id(target) + "; old=" + target.width + "x" + target.height + "; new=" + width + "x" + height
            + "; stack=" + StackWalker.getInstance().walk(f -> f.limit(25).map(Object::toString).toList())); persist();
        try { original.run(); } finally { resizing = null; }
    }
    public static void teardown(RenderTarget target, boolean after) {
        if (!active || target != selectedTarget || resizing != target) return;
        if (!after) teardowns++;
        events.add("DESTROY_BUFFERS " + (after ? "RETURN" : "HEAD") + " target=" + id(target) + "; count=" + teardowns
            + "; oldResources=" + oldResources + "; cache=" + memberships(oldResources)); persist();
    }
    public static void allocation(RenderTarget target, Runnable original) {
        if (!ENABLED || !"secondary".equals(read(target, "label"))) { original.run(); return; }
        var before = allocating; allocating = target;
        try { original.run(); } finally { allocating = before; }
    }
    public static void created(Object device, Object value) {
        if (allocating == null) return;
        require(!resources.containsKey(value), "GPU resource returned twice");
        var r = new Resource(value, allocating); resources.put(value, r);
        require(GL11.glIsTexture(r.glId), "real device returned no live native texture");
        events.add("ACQUIRE device=" + id(device) + " backend=" + id(read(device, "backend")) + " " + r);
    }
    public static void afterDepthPair(RenderTarget target) {
        if (!active || !armed || resizing != target || target != selectedTarget) return;
        armed = false; injections++;
        var client = Minecraft.getInstance();
        require(failedOwner.fb == target && read(SinglePortalView.class, "activeFrame") == failedFrame && chain.equals(expected)
            && WorldRenderInfo.getRenderingLayer() == 1, "fault is not owned child resize under live parent");
        require(teardowns == 1 && target.width == NEW_WIDTH && target.height == NEW_HEIGHT, "replacement allocation before old teardown/dimension adoption");
        assertDisposed(oldResources);
        require(memberships(oldResources).isEmpty(), "old FBO attachments survived teardown");
        require(target.getDepthTexture() != null && target.getDepthTextureView() != null
            && target.getDepthTextureView().texture() == target.getDepthTexture()
            && target.getColorTexture() == null && target.getColorTextureView() == null, "wrong replacement allocation boundary");
        require(resources.containsKey(target.getDepthTexture()) && resources.containsKey(target.getDepthTextureView()), "missing actual device returns");
        require((int) read(target.getDepthTexture(), "views") == 1, "replacement actual view refcount differs");
        mainAlive(); checkGl("injection");
        events.add("INJECT real resize AFTER replacement depth texture/view acquired; target=" + id(target) + "; owner.fb=" + id(failedOwner.fb)
            + "; retainedView=" + id(failedFrame) + "; chain=" + chain + "; liveParent=" + id(client.gameRenderer.mainRenderTarget()) + "; " + inventory());
        sentinel.fillInStackTrace(); for (var frame : sentinel.getStackTrace()) events.add("  at " + frame);
        persist(); throw sentinel;
    }
    public static void automatic(Runnable original) {
        if (!active || done) { original.run(); return; }
        Snapshot before = snapshot();
        try { original.run(); }
        catch (RuntimeException | Error error) {
            if (error == sentinel && injections == 1 && sentinel.getSuppressed().length == 0) events.add("PRIMARY exact sentinel at automatic root");
            else problem = error;
            restored(before); done = true; blocked = true; capturePending = true; persist();
        }
    }
    public static void scope(UUID portal, Runnable original) {
        if (!active || done) { original.run(); return; }
        Snapshot before = snapshot(); chain.add(portal); Throwable thrown = null;
        try { original.run(); }
        catch (RuntimeException | Error error) { thrown = error; throw error; }
        finally {
            restored(before);
            if (thrown != null) {
                require(thrown == sentinel, "resize sentinel not preserved at depth " + chain.size());
                events.add("UNWIND depth=" + chain.size() + "; 25 owners and extended state restored; active=" + id(read(SinglePortalView.class, "activeFrame")));
            }
            chain.removeLast();
        }
    }
    public static void composite() {
        if (!capturePending) return;
        capturePending = false;
        Screenshot.takeScreenshot(Minecraft.getInstance().gameRenderer.mainRenderTarget(), image -> {
            try (image) {
                Path file = output.resolve("target-resize-failed-frame.png"); image.writeToFile(file);
                int blue = blue(file, false); events.add("IMAGE failed-frame; blue=" + blue + "; native=" + image.getWidth() + "x" + image.getHeight());
                require(blue <= 100, "failed resize published partial aperture"); failedCapture = true; persist();
            } catch (Throwable error) { problem = error; failedCapture = true; persist(); }
        });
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
        events.add("FBO_CREATE id=" + nativeId + "; attachments=" + attachments.stream().map(TargetResizeFailureSmokeCheck::id).toList());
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
                , "target resize leaked acquired resource or disposed it other than once: " + r);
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
        for (int i = 0; i < before.owners.length; i++) require(before.owners[i] == after.owners[i], "resize failure did not restore owner " + i);
        require(before.active == after.active && before.projectionType == after.projectionType && before.fogColor == after.fogColor
            && before.fogStack.equals(after.fogStack) && before.sections == after.sections && before.fixedBuffers == after.fixedBuffers
            && before.projection.equals(after.projection) && before.rotation.equals(after.rotation), "resize failure extended snapshot differs");
    }
    static void assertCleanedUp(ClientGameTestContext context) {
        if (!ENABLED || report == null) return;
        context.runOnClient(client -> {
            assertDisposed(List.copyOf(resources.values())); assertFbosDisposed();
            require(PortalViewState.liveViews().isEmpty() && read(SinglePortalView.class, "instance") == null, "disconnect retained view owners");
            mainAlive(); checkGl("disconnect"); events.add("PASS disconnect all tracked view-owned resources disposed exactly once " + inventory()); persist();
        });
        System.out.println("ImmPtl real target resize disconnect native GPU cleanup passed");
    }
    private static void image(ClientGameTestContext context, Path output, String name, boolean present) {
        Path file = context.takeScreenshot(TestScreenshotOptions.of("target-resize-" + name).disableCounterPrefix().withDestinationDir(output).withSize(960, 540));
        int count = blue(file, true); events.add("IMAGE " + name + "; blue=" + count); persist();
        require(present ? count >= 1000 : count <= 100, "target resize " + name + " missing real marker: " + count);
    }
    private static int blue(Path file, boolean aperture) {
        try {
            var image = ImageIO.read(file.toFile()); int count = 0;
            for (int y = 0; y < image.getHeight(); y++) for (int x = 0; x < image.getWidth(); x++) {
                int rgb = image.getRGB(x, y), r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
                if (b > 40 && b > r * 1.5 && b > g * 1.5) {
                    if (aperture) require(x >= 400 && x < 560 && y >= 190 && y < 350, "child blue marker escaped expected aperture"); count++;
                }
            }
            return count;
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
