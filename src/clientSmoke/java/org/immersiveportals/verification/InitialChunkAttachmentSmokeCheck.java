package org.immersiveportals.verification;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import qouteall.imm_ptl.core.chunk_loading.ImmPtlChunkTracking;

/** Test-only sync fixture; register its main entrypoint before connecting the integrated client. */
public final class InitialChunkAttachmentSmokeCheck implements ModInitializer {
    private static final int EXPECTED_VALUE = 0x26_02_17;
    private static AttachmentType<Integer> attachment;

    @Override
    public void onInitialize() {
        if (!Boolean.getBoolean("immptl.clientSmoke.teleport")) return;
        attachment = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("immptl_client_smoke", "initial_chunk_value"),
            builder -> builder.syncWith(ByteBufCodecs.VAR_INT, AttachmentSyncPredicate.all())
        );
    }

    /** Call on the server thread after placing the Nether marker, before requesting the teleport. */
    public static Fixture prepareBeforeFirstSend(ServerLevel level, BlockPos marker) {
        expect(attachment != null, "initial chunk attachment was not registered before login configuration");
        expect(level.dimension() == Level.NETHER, "initial attachment fixture must use the unvisited Nether");
        LevelChunk chunk = level.getChunkAt(marker);
        var pos = chunk.getPos();
        var watches = ImmPtlChunkTracking.getWatchRecordForChunk(level.dimension(), pos.x(), pos.z());
        expect(watches == null || watches.isEmpty(),
            "initial attachment fixture already has ImmPtl chunk tracking or pending sends");
        expect(PlayerLookup.tracking(level, pos).isEmpty(),
            "initial attachment fixture already has Fabric chunk viewers");
        AttachmentTarget target = (AttachmentTarget) chunk;
        expect(!target.hasAttached(attachment), "initial attachment fixture was already set");
        // Current Fabric LevelChunkMixin sends mutations immediately to PlayerLookup.tracking(...).
        // There are no viewers here, and this sync-only value is never mutated again or stored in NBT.
        target.setAttached(attachment, EXPECTED_VALUE);
        return new Fixture(level.dimension(), pos.x(), pos.z(), EXPECTED_VALUE);
    }

    /** Call on the test thread after Nether arrival, while the same singleplayer world remains open. */
    public static void awaitInitialValue(ClientGameTestContext context, Fixture fixture, int timeout) {
        context.runOnClient(client -> expect(client.level != null
            && client.level.dimension() == fixture.dimension(),
            "initial attachment check ran before arrival in the prepared dimension"));
        context.waitFor(client -> {
            if (client.level == null || client.level.dimension() != fixture.dimension()) return false;
            var chunk = client.level.getChunk(fixture.chunkX(), fixture.chunkZ(), ChunkStatus.FULL, false);
            return chunk != null && Integer.valueOf(fixture.value()).equals(
                ((AttachmentTarget) chunk).getAttached(attachment));
        }, timeout);
        System.out.println("ImmPtl initial Fabric chunk attachment smoke passed: "
            + fixture.dimension().identifier() + " " + fixture.chunkX() + "," + fixture.chunkZ());
    }

    private static void expect(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    public record Fixture(ResourceKey<Level> dimension, int chunkX, int chunkZ, int value) {}
}
