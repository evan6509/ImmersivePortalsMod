package org.immersiveportals.verification;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.renderer.state.level.ParticlesRenderState;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundLevelEventPacket;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.mixin.client.particle.IEParticle;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.render.PortalViewState;

import javax.imageio.ImageIO;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/** Observe server level-event particles through real automatic extraction, submit and composition. */
public final class CrossWorldParticleSmokeCheck {
    private static final List<BlockPos> positions = List.of(new BlockPos(-2, 202, 7),
        new BlockPos(16, 202, 11), new BlockPos(17, 201, 11));
    private static final Map<Particle, Integer> identities = new IdentityHashMap<>();
    private static final List<Particle> previousGeneration = new ArrayList<>();
    private static final List<PortalViewState> reusedViews = new ArrayList<>();
    private static final List<RenderTarget> targets = new ArrayList<>();
    private static final List<com.mojang.blaze3d.textures.GpuTextureView> textures = new ArrayList<>();
    private static final List<Entry> stack = new ArrayList<>();
    private static final List<String> events = new ArrayList<>();
    private static final AtomicInteger captures = new AtomicInteger();
    private static UUID root, child;
    private static boolean accepting, armed, observing, completed, gameCapture;
    private static int packetRole = -1, cycle;
    private static volatile Throwable problem;
    private static Path output;
    private static Entry parent, destination;

    static void runIfEnabled(ClientGameTestContext context, TestSingleplayerContext world, UUID rootId, int timeout) {
        if (!Boolean.getBoolean("immptl.clientSmoke.crossWorldParticles")) return;
        output = Path.of(System.getProperty("immptl.clientSmoke.output"));
        UUID childId = world.getServer().computeOnServer(server -> {
            for (int x = 12; x <= 21; x++) for (int y = 198; y <= 206; y++) {
                server.overworld().setBlockAndUpdate(new BlockPos(x, y, 13), Blocks.CONCRETE.pick(DyeColor.BLUE).defaultBlockState());
                server.overworld().setBlockAndUpdate(new BlockPos(x, y, 14), Blocks.SEA_LANTERN.defaultBlockState());
            }
            var portal = new Portal(Portal.ENTITY_TYPE, server.getLevel(Level.NETHER));
            portal.setPos(new Vec3(0.5, 202, 8.5));
            portal.setOrientationAndSize(new Vec3(-1, 0, 0), new Vec3(0, 1, 0), 2, 2);
            portal.setDestinationDimension(Level.OVERWORLD);
            portal.setDestination(new Vec3(16.5, 202, 8.5));
            require(portal.level().addFreshEntity(portal), "server rejected particle fixture portal");
            return portal.getUUID();
        });
        try {
            context.waitFor(client -> receivedChild(childId)
                && client.level.getBlockState(new BlockPos(16, 202, 13)).is(Blocks.CONCRETE.pick(DyeColor.BLUE)), timeout);
            context.waitTicks(80);
            for (int generation = 1; generation <= 2; generation++) {
                int selected = generation;
                screenshot(context, "particles-" + selected + "-baseline");
                context.runOnClient(client -> {
                    home(client);
                    previousGeneration.addAll(identities.keySet());
                    root = rootId; child = childId; cycle = selected;
                    identities.clear(); stack.clear(); captures.set(0); packetRole = -1;
                    parent = null; destination = null; problem = null;
                    completed = false; accepting = true; armed = true;
                });
                // Ordinary world events use PlayerList.broadcast and the production portal-watch redirect.
                // Event 2008 creates exactly one fixed-position EXPLOSION quad. No direct packet sends.
                world.getServer().runOnServer(server -> {
                    var player = server.getPlayerList().getPlayers().getFirst();
                    require(player.level() == server.overworld(), "physical server player left home");
                    var watch = qouteall.imm_ptl.core.chunk_loading.ImmPtlChunkTracking.getWatchRecordForChunk(Level.NETHER, -1, 0);
                    require(watch != null && watch.values().stream().anyMatch(r -> r.player == player && r.isLoadedToPlayer),
                        "parent event chunk has no ordinary loaded watch");
                    server.getLevel(Level.NETHER).levelEvent(null, 2008, positions.getFirst(), 0);
                    server.overworld().levelEvent(null, 2008, positions.get(1), 0);
                    server.overworld().levelEvent(null, 2008, positions.get(2), 0);
                });
                context.waitFor(client -> problem != null || completed && captures.get() == 5, timeout);
                context.runOnClient(client -> {
                    if (problem != null) throw new AssertionError("cross-world particle regression", problem);
                    require(identities.size() == 3 && stack.isEmpty(), "missing/retained particle fixture identities");
                    home(client); accepting = false;
                });
                checkImages();
                // During cycle two take the only nearby opening out of range before expiry.
                Portal opening = context.computeOnClient(client -> (Portal) java.util.stream.StreamSupport
                    .stream(client.level.entitiesForRendering().spliterator(), false)
                    .filter(entity -> entity.getUUID().equals(rootId)).findFirst().orElseThrow());
                Vec3 original = context.computeOnClient(client -> opening.getOriginPos());
                try {
                    if (selected == 2) context.runOnClient(client -> {
                        opening.setOriginPos(original.add(128, 0, 0));
                        require(qouteall.imm_ptl.core.CHelper.getClientNearbyPortals(10)
                            .noneMatch(p -> p.getDestDim() == Level.NETHER), "Nether opening still nearby");
                    });
                    context.waitTicks(20); // HugeExplosionParticle lives 6..9 ticks.
                }
                finally {
                    if (selected == 2) context.runOnClient(client -> opening.setOriginPos(original));
                }
                context.runOnClient(client -> {
                    require(identities.keySet().stream().noneMatch(Particle::isAlive), "fixture particles failed natural cleanup");
                    var groups = (Map<?, ?>) PortalViewSmokeCheck.readField(client.particleEngine, "particles");
                    for (var group : groups.values()) {
                        var particles = groupParticles(group);
                        require(identities.keySet().stream().noneMatch(particles::contains), "expired fixture retained in live engine");
                    }
                    require(parent.groups.keySet().stream().allMatch(QuadParticleRenderState::isEmpty)
                        && destination.groups.keySet().stream().allMatch(QuadParticleRenderState::isEmpty), "consumed outputs were not reset on subsequent real frames");
                    event("cycle=" + selected + "; all three real particles naturally expired and left engine groups");
                });
                screenshot(context, "particles-" + selected + "-expired");
                checkExpired();
            }
            world.getServer().runOnServer(server -> server.getLevel(Level.NETHER).getEntity(childId).discard());
            context.waitFor(client -> !receivedChild(childId), timeout);
            Files.writeString(output.resolve("cross-world-particles-report.txt"), "PASS: watched level-event particles in actual two-depth cross-world views\n"
                + "chain=Overworld -> Nether -> Overworld\nfixture=event2008; one parent and two child quads; two natural-lifetime generations\n"
                + "particlePacketSendParticles=does not address remote watches; levelEvent=ordinary redirected game event\n"
                + String.join("\n", events) + "\n");
        } catch (java.io.IOException e) { throw new AssertionError(e); }
        finally {
            context.runOnClient(client -> { accepting = false; armed = false; observing = false; gameCapture = false; });
            world.getServer().runOnServer(server -> {
                var portal = server.getLevel(Level.NETHER).getEntity(childId); if (portal != null) portal.discard();
            });
        }
        System.out.println("ImmPtl nonempty cross-world particle output isolation passed");
    }

    public static void packet(ClientboundLevelEventPacket packet, Runnable original) {
        int previous = packetRole;
        if (accepting && packet.getType() == 2008) {
            int index = positions.indexOf(packet.getPos());
            if (index >= 0) {
                var world = Minecraft.getInstance().level;
                require(world.dimension() == (index == 0 ? Level.NETHER : Level.OVERWORLD), "particle event handled in wrong real world");
                packetRole = index;
            }
        }
        try { original.run(); } finally { packetRole = previous; }
    }

    public static void created(ParticleOptions options, double x, double y, double z, Particle particle) {
        if (packetRole < 0) return;
        var client = Minecraft.getInstance();
        var pos = positions.get(packetRole);
        require(options == ParticleTypes.EXPLOSION && particle != null, "event omitted its actual explosion particle");
        require(x == pos.getX() + .5 && y == pos.getY() + .5 && z == pos.getZ() + .5, "event changed fixed particle position");
        require(((IEParticle) particle).portal_getWorld() == client.level, "provider attached particle to wrong ClientLevel");
        require(!identities.containsValue(packetRole), "fixture event duplicated particle creation");
        require(!previousGeneration.contains(particle), "new fixture reused an expired particle object");
        identities.put(particle, packetRole);
        event("cycle=" + cycle + "; created role=" + packetRole + "; identity=" + System.identityHashCode(particle)
            + "; world=" + client.level.dimension().identifier() + "; position=" + x + "," + y + "," + z + "; " + particle);
    }

    public static void automatic(Runnable original) {
        if (!armed || identities.size() != 3) { original.run(); return; }
        // Providers enqueue particles. Ordinary game ticking, rather than this observer,
        // must move all three fixture objects into render groups before the assertion.
        var groups = (Map<?, ?>) PortalViewSmokeCheck.readField(Minecraft.getInstance().particleEngine, "particles");
        var live = new ArrayList<Object>();
        for (var group : groups.values()) live.addAll(groupParticles(group));
        if (!live.containsAll(identities.keySet())) {
            var queued = (java.util.Collection<?>) PortalViewSmokeCheck.readField(Minecraft.getInstance().particleEngine, "particlesToAdd");
            event("cycle=" + cycle + "; waiting for ordinary engine handoff; queuedFixture="
                + identities.keySet().stream().filter(queued::contains).count() + "; groupedFixture="
                + identities.keySet().stream().filter(live::contains).count());
            original.run(); return;
        }
        observing = true;
        try {
            original.run();
            require(parent != null && destination != null && parent.drawn && destination.drawn, "nonempty automatic parent/child frame omitted");
            require(parent.submitted && destination.submitted, "nonempty output not submitted");
            require(parent.hits == 1 && destination.hits == 2, "wrong live fixture extraction counts");
            require(stack.isEmpty(), "particle owner stack leaked");
            armed = false; gameCapture = true;
        } catch (RuntimeException | Error failure) { problem = failure; armed = false; }
        finally { observing = false; }
    }

    public static void scope(Portal portal, Runnable original) {
        if (!observing) { original.run(); return; }
        int depth = stack.size() + 1;
        require(depth <= 2 && portal.getUUID().equals(depth == 1 ? root : child), "unexpected automatic particle portal chain");
        var entry = new Entry(depth, PortalViewSmokeCheck.owners(Minecraft.getInstance()));
        stack.add(entry);
        if (depth == 1) parent = entry; else destination = entry;
        try { original.run(); }
        finally {
            Object[] now = PortalViewSmokeCheck.owners(Minecraft.getInstance());
            for (int i = 0; i < now.length; i++) require(now[i] == entry.before[i], "particle render owner not restored: " + depth + "/" + i);
            stack.removeLast();
            if (depth == 2) retained();
        }
    }

    public static void extracted(Particle particle, QuadParticleRenderState group) {
        if (!observing || !identities.containsKey(particle)) return;
        var entry = stack.getLast(); int role = identities.get(particle);
        require((role == 0) == (entry.depth == 1), "wrong-world fixture extracted at live depth " + entry.depth);
        require(((IEParticle) particle).portal_getWorld() == Minecraft.getInstance().level, "extraction did not filter real particle world");
        entry.hits++; entry.groups.put(group, true);
        event("cycle=" + cycle + "; actual quad append role=" + role + "; depth=" + entry.depth
            + "; identity=" + System.identityHashCode(particle) + "; group=" + System.identityHashCode(group)
            + "; currentGroupCount=" + PortalViewSmokeCheck.readField(group, "particleCount"));
    }

    public static void afterExtract(Object extractor) {
        if (!observing) return;
        var client = Minecraft.getInstance(); var entry = stack.getLast();
        entry.view = PortalViewState.liveViews().stream().filter(v -> v.extractor == extractor).findFirst().orElseThrow();
        if (cycle == 1) {
            reusedViews.add(entry.view);
            var target = client.gameRenderer.mainRenderTarget();
            targets.add(target); textures.add(target.getColorTextureView()); textures.add(target.getDepthTextureView());
            textures.add(entry.view.lightmap.getTextureView());
        } else require(entry.view == reusedViews.get(entry.depth - 1)
            && client.gameRenderer.mainRenderTarget() == targets.get(entry.depth - 1), "second generation did not reuse actual depth owner/target");
        require(entry.view.extractor == client.levelExtractor && entry.view.renderer == client.levelRenderer
            && entry.view.state == client.gameRenderer.gameRenderState().levelRenderState
            && entry.view.world == client.level, "live extraction owner disagreement");
        require(client.level.dimension() == (entry.depth == 1 ? Level.NETHER : Level.OVERWORLD), "wrong live destination world");
        require(entry.hits == (entry.depth == 1 ? 1 : 2), "nonempty destination fixture omitted by real particle extraction at depth " + entry.depth);
        require(!entry.groups.isEmpty() && entry.view.state.particlesRenderState.particles.containsAll(entry.groups.keySet()), "fixture group unattached to actual level state");
        entry.fingerprints = entry.groups.keySet().stream().map(PendingOutputSmokeCheck::fingerprint).toList();
        try { Files.writeString(output.resolve("particles-" + cycle + "-depth-" + entry.depth + "-contents.txt"),
            String.join("\n", entry.fingerprints)); }
        catch (java.io.IOException e) { throw new AssertionError(e); }
        if (entry.depth == 2) {
            require(entry.view != parent.view && entry.view.state != parent.view.state, "depth/world view alias");
            require(targets.get(0) != targets.get(1), "child shares parent particle target");
            for (var group : entry.groups.keySet()) require(!parent.groups.containsKey(group), "cross-world quad output aliases parent");
            retained();
        }
        event("cycle=" + cycle + "; extracted depth=" + entry.depth + "; view=" + System.identityHashCode(entry.view)
            + "; state=" + System.identityHashCode(entry.view.state) + "; fixtureCount=" + entry.hits
            + "; groups=" + entry.groups.keySet().stream().map(System::identityHashCode).toList());
    }

    public static void submit(ParticlesRenderState state) {
        if (!observing) return;
        var entry = stack.getLast();
        require(entry.view != null && state == entry.view.state.particlesRenderState, "submit uses different particle owner");
        require(entry.groups.keySet().stream().noneMatch(QuadParticleRenderState::isEmpty), "submit lost nonempty quad contents");
        require(entry.fingerprints.equals(entry.groups.keySet().stream().map(PendingOutputSmokeCheck::fingerprint).toList()), "quad contents changed before submit");
        entry.submitted = true;
    }

    public static void afterDraw() {
        if (!observing) return;
        var entry = stack.getLast(); entry.drawn = true;
        require(entry.submitted, "actual draw omitted fixture submit");
        capture(entry.depth == 1 ? "parent-before" : "child", Minecraft.getInstance().gameRenderer.mainRenderTarget());
    }

    public static void opening(boolean after) {
        if (!observing || stack.size() != 1) return;
        retained();
        capture(after ? "parent-composed" : "parent-after-child", Minecraft.getInstance().gameRenderer.mainRenderTarget());
    }

    public static void composite() {
        if (!gameCapture) return;
        gameCapture = false;
        capture("game", Minecraft.getInstance().gameRenderer.mainRenderTarget()); completed = true;
    }

    private static void retained() {
        require(parent.fingerprints.equals(parent.groups.keySet().stream().map(PendingOutputSmokeCheck::fingerprint).toList()), "child changed nonempty parent particle contents");
    }

    private static void capture(String name, RenderTarget target) {
        Path path = output.resolve("particles-" + cycle + "-" + name + ".png");
        Screenshot.takeScreenshot(target, image -> {
            try (image) { image.writeToFile(path); captures.incrementAndGet(); }
            catch (Throwable failure) { problem = failure; }
        });
    }

    private static void checkImages() throws java.io.IOException {
        String prefix = "particles-" + cycle + "-";
        require(java.util.Arrays.equals(Files.readAllBytes(output.resolve(prefix + "parent-before.png")),
            Files.readAllBytes(output.resolve(prefix + "parent-after-child.png"))), "child draw overwrote parent particle pixels");
        var before = ImageIO.read(output.resolve(prefix + "parent-before.png").toFile());
        var childImage = ImageIO.read(output.resolve(prefix + "child.png").toFile());
        var composed = ImageIO.read(output.resolve(prefix + "parent-composed.png").toFile());
        var game = ImageIO.read(output.resolve(prefix + "game.png").toFile());
        var baseline = ImageIO.read(output.resolve(prefix + "baseline.png").toFile());
        int contribution = 0, retained = 0;
        for (int y = 190; y < 350; y++) for (int x = 400; x < 560; x++) {
            int value = childImage.getRGB(x, y);
            if (neutral(value) && !neutral(baseline.getRGB(x, y)) && value != before.getRGB(x, y)
                && value == composed.getRGB(x, y) && value == game.getRGB(x, y)) contribution++;
        }
        for (int y = 150; y < 390; y++) for (int x = 565; x < 670; x++) {
            int value = before.getRGB(x, y);
            if (neutral(value) && !neutral(baseline.getRGB(x, y)) && value == composed.getRGB(x, y) && value == game.getRGB(x, y)) retained++;
        }
        require(contribution >= 100 && retained >= 100, "actual child particle aperture contribution / retained parent pixels absent: " + contribution + "/" + retained);
        event("cycle=" + cycle + "; native child particle aperture contribution=" + contribution + "; retained parent particle pixels=" + retained
            + "; parentBeforeAfterChildByteIdentical=true");
    }

    private static void screenshot(ClientGameTestContext context, String name) {
        context.takeScreenshot(net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions.of(name)
            .disableCounterPrefix().withDestinationDir(output).withSize(960, 540));
    }

    private static void checkExpired() throws java.io.IOException {
        String prefix = "particles-" + cycle + "-";
        var baseline = ImageIO.read(output.resolve(prefix + "baseline.png").toFile());
        var burst = ImageIO.read(output.resolve(prefix + "game.png").toFile());
        var expired = ImageIO.read(output.resolve(prefix + "expired.png").toFile());
        int stale = 0;
        for (int y = 150; y < 390; y++) for (int x = 400; x < 670; x++) {
            if (!neutral(baseline.getRGB(x, y)) && neutral(burst.getRGB(x, y)) && neutral(expired.getRGB(x, y))) stale++;
        }
        require(stale <= 20, "expired fixture left stale particle pixels: " + stale);
        event("cycle=" + cycle + "; stale particle pixels after natural expiry=" + stale);
    }

    private static boolean neutral(int rgb) {
        int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
        return r > 65 && Math.abs(r - g) < 4 && Math.abs(r - b) < 4;
    }

    private static void home(Minecraft client) {
        require(client.level.dimension() == Level.OVERWORLD && client.player.level() == client.level
            && client.getConnection().getLevel() == client.level, "physical player/listener dimension changed");
    }

    static void assertCleanedUp(ClientGameTestContext context) {
        if (reusedViews.isEmpty()) return;
        context.runOnClient(client -> {
            for (var view : reusedViews) require(!PortalViewState.liveViews().contains(view)
                && PortalViewSmokeCheck.readField(view.extractor, "level") == null
                && view.renderer.viewArea() == null && view.renderer.sectionRenderDispatcher() == null,
                "particle view retained disconnected world/terrain");
            for (var target : targets) require(target.getColorTexture() == null && target.getDepthTexture() == null,
                "particle target attachments survived disconnect");
            for (var texture : textures) require(texture.isClosed() && texture.texture().isClosed(), "particle view texture leaked");
            require(identities.keySet().stream().noneMatch(Particle::isAlive)
                && previousGeneration.stream().noneMatch(Particle::isAlive), "fixture particle survived disconnect");
            identities.clear(); previousGeneration.clear(); reusedViews.clear(); targets.clear(); textures.clear();
            parent = null; destination = null; stack.clear();
        });
        System.out.println("ImmPtl cross-world particle owner and GPU cleanup passed");
    }

    private static boolean receivedChild(UUID id) {
        return java.util.stream.StreamSupport.stream(ClientWorldLoader.getWorld(Level.NETHER).entitiesForRendering().spliterator(), false)
            .anyMatch(e -> e.getUUID().equals(id));
    }

    private static java.util.Collection<?> groupParticles(Object group) {
        try {
            var field = net.minecraft.client.particle.ParticleGroup.class.getDeclaredField("particles");
            field.setAccessible(true);
            return (java.util.Collection<?>) field.get(group);
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    private static void event(String message) {
        events.add(message);
        try { Files.writeString(output.resolve("cross-world-particles-events.txt"), message + "\n",
            java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND); }
        catch (java.io.IOException e) { throw new AssertionError(e); }
    }

    private static void require(boolean value, String message) { if (!value) throw new AssertionError(message); }

    private static final class Entry {
        final int depth;
        final Object[] before;
        final Map<QuadParticleRenderState, Boolean> groups = new IdentityHashMap<>();
        PortalViewState view;
        List<String> fingerprints;
        int hits;
        boolean submitted, drawn;
        Entry(int depth, Object[] before) { this.depth = depth; this.before = before; }
    }
}
