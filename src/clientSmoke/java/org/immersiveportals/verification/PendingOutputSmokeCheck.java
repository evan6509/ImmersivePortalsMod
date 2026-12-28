package org.immersiveportals.verification;

import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.QuadParticleGroup;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.state.level.ParticlesRenderState;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import org.joml.Matrix4f;

/** Exercises the real transformed group, including reset of a later pending output. */
final class PendingOutputSmokeCheck {
    private static final java.util.List<SingleQuadParticle> installed = new java.util.ArrayList<>();
    private static RuntimeException extractionFailure;
    private static boolean failChild;

    static void install(Minecraft client) {
        for (double x : new double[]{0.5, 32.5}) {
            var particle = new SingleQuadParticle(client.level, x, 202, x < 1 ? 6 : 10, null) {
                { lifetime = 2000; }
                @Override public void tick() { }
                @Override protected Layer getLayer() { return Layer.OPAQUE; }
                @Override public void extract(QuadParticleRenderState output, net.minecraft.client.Camera camera, float tick) {
                    var pos = camera.position();
                    if (extractionFailure != null && (pos.x > 16) == failChild) throw extractionFailure;
                    output.add(Layer.OPAQUE, (float)(this.x-pos.x), (float)(this.y-pos.y), (float)(this.z-pos.z),
                        0, 0, 0, 1, 0.01f, 0, 1, 0, 1, -1, 15728880);
                }
            };
            installed.add(particle); client.particleEngine.add(particle);
        }
    }

    static void remove() { installed.forEach(SingleQuadParticle::remove); installed.clear(); }

    static void checkExtractionFailures(Minecraft client, java.util.UUID parentId, java.util.UUID childId) {
        var portals = java.util.stream.StreamSupport.stream(client.level.entitiesForRendering().spliterator(), false)
            .filter(e -> e instanceof qouteall.imm_ptl.core.portal.Portal).map(e -> (qouteall.imm_ptl.core.portal.Portal)e).toList();
        var parent = portals.stream().filter(p -> p.getUUID().equals(parentId)).findFirst().orElseThrow();
        var child = portals.stream().filter(p -> p.getUUID().equals(childId)).findFirst().orElseThrow();
        for (boolean atChild : new boolean[]{false, true}) {
            var entry = PortalViewSmokeCheck.owners(client);
            var sentinel = new RuntimeException("actual particle extraction failure, child=" + atChild);
            extractionFailure = sentinel; failChild = atChild;
            try {
                qouteall.imm_ptl.core.render.SinglePortalView.renderDestination(parent, draw -> {
                    if (!atChild) throw new AssertionError("parent extraction failure not reached");
                    var pending = PortalViewSmokeCheck.owners(client);
                    try { qouteall.imm_ptl.core.render.SinglePortalView.renderDestination(child, Runnable::run); }
                    finally { assertOwners(pending, client); }
                });
                throw new AssertionError("actual extraction failure swallowed");
            }
            catch (net.minecraft.ReportedException failure) {
                Throwable cause = failure;
                while (cause != null && cause != sentinel) cause = cause.getCause();
                if (cause != sentinel) throw failure;
            }
            finally { extractionFailure = null; assertOwners(entry, client); }
        }
        System.out.println("ImmPtl actual parent/child extraction failure restoration passed");
    }

    private static void assertOwners(Object[] before, Minecraft client) {
        var after = PortalViewSmokeCheck.owners(client);
        for (int i=0;i<before.length;i++) if (before[i] != after[i]) throw new AssertionError("extraction failure owner not restored: " + i);
    }

    static void checkPending(Minecraft client, java.util.UUID childId, int mode, RuntimeException sentinel) {
        Object[] owners = PortalViewSmokeCheck.owners(client);
        var state = client.gameRenderer.gameRenderState().levelRenderState;
        var particles = state.particlesRenderState.particles.stream().filter(p -> p instanceof QuadParticleRenderState)
            .map(p -> (QuadParticleRenderState)p).toList();
        if (particles.isEmpty() || particles.stream().allMatch(QuadParticleRenderState::isEmpty))
            throw new AssertionError("pending parent fixture has no extracted particles");
        var contents = particles.stream().map(PendingOutputSmokeCheck::fingerprint).toList();
        var chunks = chunkSets(state.chunkLoadingRenderState);
        var copies = java.util.Arrays.stream(chunks).map(it.unimi.dsi.fastutil.longs.LongOpenHashSet::clone).toList();
        if (chunks[1].isEmpty()) throw new AssertionError("pending chunk fixture has no section update");
        var child = java.util.stream.StreamSupport.stream(client.level.entitiesForRendering().spliterator(), false)
            .filter(p -> p.getUUID().equals(childId)).map(p -> (qouteall.imm_ptl.core.portal.Portal)p).findFirst().orElseThrow();
        try {
            qouteall.imm_ptl.core.render.SinglePortalView.renderDestination(child, draw -> {
                var childState = client.gameRenderer.gameRenderState().levelRenderState;
                for (var p : childState.particlesRenderState.particles) if (particles.contains(p))
                    throw new AssertionError("pending child shares extracted parent particle group");
                for (var a : chunks) for (var b : chunkSets(childState.chunkLoadingRenderState)) if (a == b)
                    throw new AssertionError("pending child shares parent chunk output");
                if (mode == 1) throw sentinel;
                draw.run();
                childState.particlesRenderState.reset();
                if (mode == 2) throw sentinel;
            });
            if (mode != 0) throw new AssertionError("pending child failure swallowed");
        }
        catch (RuntimeException failure) { if (failure != sentinel) throw failure; }
        Object[] after = PortalViewSmokeCheck.owners(client);
        for (int i=0;i<owners.length;i++) if (owners[i] != after[i]) throw new AssertionError("pending child owner not restored: " + i);
        if (!contents.equals(particles.stream().map(PendingOutputSmokeCheck::fingerprint).toList()))
            throw new AssertionError("pending child consumed/corrupted real parent particles");
        for (int i=0;i<chunks.length;i++) if (!chunks[i].equals(copies.get(i)))
            throw new AssertionError("pending child consumed/corrupted parent chunk output: " + i);
    }

    private static it.unimi.dsi.fastutil.longs.LongOpenHashSet[] chunkSets(net.minecraft.client.renderer.state.level.ChunkLoadingRenderState state) {
        return new it.unimi.dsi.fastutil.longs.LongOpenHashSet[]{state.addedEmptySections, state.removedEmptySections,
            state.addedLoadedChunks, state.removedLoadedChunks, state.loadedExpectedChunks};
    }

    static void checkParticleOutput(Minecraft client) {
        var group = new QuadParticleGroup(client.particleEngine, ParticleRenderType.SINGLE_QUADS);
        var position = client.gameRenderer.mainCamera().position();
        group.add(new SingleQuadParticle(client.level, position.x, position.y, position.z, null) {
            @Override protected Layer getLayer() { return Layer.OPAQUE; }
            @Override public void extract(QuadParticleRenderState output, net.minecraft.client.Camera camera, float tick) {
                output.add(Layer.OPAQUE, tick, 2, 3, 0, 0, 0, 1, 1, 0, 1, 0, 1, -1, 15728880);
            }
        });
        var frustum = new Frustum(new Matrix4f(), new Matrix4f()) {
            @Override public boolean pointInFrustum(double x, double y, double z) { return true; }
        };
        var parent = (QuadParticleRenderState) group.extractRenderState(frustum, client.gameRenderer.mainCamera(), 0.25f);
        String before = fingerprint(parent);
        var child = (QuadParticleRenderState) group.extractRenderState(frustum, client.gameRenderer.mainCamera(), 0.75f);
        if (child == parent) throw new AssertionError("pending child particle output aliases parent");
        if (!before.equals(fingerprint(parent))) throw new AssertionError("child extraction overwrote parent particles");
        if (before.equals(fingerprint(child))) throw new AssertionError("particle fixture did not distinguish camera outputs");
        var childFrame = new ParticlesRenderState(); childFrame.add(child); childFrame.reset();
        group.extractRenderState(frustum, client.gameRenderer.mainCamera(), 1);
        if (parent.isEmpty() || !before.equals(fingerprint(parent))) throw new AssertionError("child reset/re-extraction consumed parent particles");
        parent.clear();
        System.out.println("ImmPtl independent pending particle regression passed");
    }

    static String fingerprint(QuadParticleRenderState state) {
        var layers = (java.util.Map<?, ?>) PortalViewSmokeCheck.readField(state, "particles");
        StringBuilder result = new StringBuilder().append(PortalViewSmokeCheck.readField(state, "particleCount"));
        layers.forEach((layer, storage) -> result.append(layer).append(java.util.Arrays.toString((float[]) PortalViewSmokeCheck.readField(storage, "floatValues")))
            .append(java.util.Arrays.toString((int[]) PortalViewSmokeCheck.readField(storage, "intValues"))));
        return result.toString();
    }
}
