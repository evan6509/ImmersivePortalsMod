package org.immersiveportals.verification;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.DataLayer;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;

/** Test-only observer for actual vanilla light-update packets received by the client listener. */
public final class PortalWatchLightPacketObserver {
    private static final ConcurrentLinkedQueue<PacketObservation> observations = new ConcurrentLinkedQueue<>();
    private static volatile ResourceKey<Level> targetDimension;
    private static volatile int targetChunkX;
    private static volatile int targetChunkZ;
    private static volatile boolean mutationMarked;
    private static volatile long mutationNanos;

    private PortalWatchLightPacketObserver() {}

    public static void begin(ResourceKey<Level> dimension, int chunkX, int chunkZ) {
        targetDimension = null;
        observations.clear();
        mutationMarked = false;
        mutationNanos = 0L;
        targetChunkX = chunkX;
        targetChunkZ = chunkZ;
        targetDimension = dimension;
    }

    public static void markMutation() {
        if (targetDimension == null) throw new IllegalStateException("light packet capture is not armed");
        mutationNanos = System.nanoTime();
        mutationMarked = true;
    }

    private static boolean isAfterMutation(PacketObservation observation) {
        return observation.afterMutation();
    }

    public static void end() {
        targetDimension = null;
    }

    public static void observe(ClientLevel world, ClientboundLightUpdatePacket packet) {
        ResourceKey<Level> expectedDimension = targetDimension;
        if (expectedDimension == null || world == null) return;
        if (!expectedDimension.equals(world.dimension())
            || packet.getX() != targetChunkX || packet.getZ() != targetChunkZ) return;

        var data = packet.getLightData();
        long receivedNanos = System.nanoTime();
        boolean mutationWasMarked = mutationMarked;
        long markedAtNanos = mutationNanos;
        boolean afterMutation = mutationWasMarked && receivedNanos - markedAtNanos >= 0L;
        observations.add(new PacketObservation(
            world.dimension(), packet.getX(), packet.getZ(), receivedNanos, afterMutation,
            world.getLightEngine().getMinLightSection(),
            copyMask(data.getBlockYMask()), copyMask(data.getEmptyBlockYMask()), copyLayers(data.getBlockUpdates()),
            copyMask(data.getSkyYMask()), copyMask(data.getEmptySkyYMask()), copyLayers(data.getSkyUpdates())
        ));
    }

    private static BitSet copyMask(BitSet original) {
        return (BitSet) original.clone();
    }

    private static List<byte[]> copyLayers(List<byte[]> original) {
        List<byte[]> copied = new ArrayList<>(original.size());
        for (byte[] layer : original) copied.add(layer.clone());
        return List.copyOf(copied);
    }

    public static boolean sawBlockLightAt(ResourceKey<Level> dimension, int chunkX, int chunkZ,
                                          BlockPos position, int expectedValue) {
        return observations.stream().anyMatch(observation -> observation.dimension().equals(dimension)
            && observation.chunkX() == chunkX && observation.chunkZ() == chunkZ
            && isAfterMutation(observation) && observation.blockValueAt(position) == expectedValue);
    }

    public static boolean sawSkyLightAt(ResourceKey<Level> dimension, int chunkX, int chunkZ,
                                        BlockPos position, int expectedValue) {
        return observations.stream().anyMatch(observation -> observation.dimension().equals(dimension)
            && observation.chunkX() == chunkX && observation.chunkZ() == chunkZ
            && isAfterMutation(observation) && observation.skyValueAt(position) == expectedValue);
    }

    public static String diagnostics(ResourceKey<Level> dimension, int chunkX, int chunkZ, BlockPos position) {
        return observations.stream().filter(observation -> observation.dimension().equals(dimension)
            && observation.chunkX() == chunkX && observation.chunkZ() == chunkZ)
            .map(observation -> "receivedAfterMutation=" + (observation.receivedNanos() - mutationNanos)
                + " afterMutation=" + isAfterMutation(observation)
                + " minSection=" + observation.minLightSection()
                + " sectionIndex=" + ((position.getY() >> 4) - observation.minLightSection())
                + " blockMask=" + observation.blockYMask() + " emptyBlockMask=" + observation.emptyBlockYMask()
                + " blockValue=" + observation.blockValueAt(position)
                + " skyMask=" + observation.skyYMask() + " emptySkyMask=" + observation.emptySkyYMask()
                + " skyValue=" + observation.skyValueAt(position))
            .toList().toString();
    }

    public static List<PacketObservation> snapshot() {
        return List.copyOf(observations);
    }

    public record PacketObservation(ResourceKey<Level> dimension, int chunkX, int chunkZ,
                                    long receivedNanos, boolean afterMutation, int minLightSection,
                                    BitSet blockYMask, BitSet emptyBlockYMask, List<byte[]> blockUpdates,
                                    BitSet skyYMask, BitSet emptySkyYMask, List<byte[]> skyUpdates) {
        public int blockSections() { return blockYMask.cardinality(); }
        public int skySections() { return skyYMask.cardinality(); }
        public int blockValueAt(BlockPos position) {
            return valueAt(position, blockYMask, emptyBlockYMask, blockUpdates);
        }
        public int skyValueAt(BlockPos position) {
            return valueAt(position, skyYMask, emptySkyYMask, skyUpdates);
        }
        private int valueAt(BlockPos position, BitSet dataMask, BitSet emptyMask, List<byte[]> layers) {
            int sectionIndex = (position.getY() >> 4) - minLightSection;
            if (sectionIndex < 0) return -1;
            if (emptyMask.get(sectionIndex)) return 0;
            if (!dataMask.get(sectionIndex)) return -1;
            int layerIndex = dataMask.get(0, sectionIndex).cardinality();
            if (layerIndex >= layers.size()) return -1;
            DataLayer layer = new DataLayer(layers.get(layerIndex));
            return layer.get(position.getX() & 15, position.getY() & 15, position.getZ() & 15);
        }
    }
}
