package qouteall.imm_ptl.core.chunk_loading;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.core.SectionPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.apache.commons.lang3.Validate;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import qouteall.imm_ptl.core.CHelper;
import qouteall.imm_ptl.core.McHelper;
import qouteall.imm_ptl.core.compat.sodium_compatibility.SodiumInterface;
import qouteall.imm_ptl.core.ducks.IEClientWorld;
import qouteall.imm_ptl.core.ducks.IEMinecraftClient;
import qouteall.imm_ptl.core.miscellaneous.IPVanillaCopy;
import qouteall.imm_ptl.core.platform_specific.O_O;
import qouteall.q_misc_util.my_util.SignalArged;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.IdentityHashMap;
import java.util.ArrayList;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntPredicate;

/**
 * Vanilla use a 2D array to store the chunk references on client and cannot store the chunks that are far from player.
 * This use map to store the chunk references, to eliminate such limitation.
 * (Two maps, one for main thread and one for other threads)
 */
@Environment(EnvType.CLIENT)
@IPVanillaCopy
public class ImmPtlClientChunkMap extends ClientChunkCache {
    private static final Logger LOGGER = LogManager.getLogger();
    
    // the most chunk accesses are from the main thread,
    // so we use two maps to reduce synchronization.
    // the main thread accesses this map, without synchronization
    protected final Long2ObjectOpenHashMap<LevelChunk> chunkMapForMainThread =
        new Long2ObjectOpenHashMap<>();
    // other threads read this map, with synchronization
    protected final Long2ObjectOpenHashMap<LevelChunk> chunkMapForOtherThreads =
        new Long2ObjectOpenHashMap<>();

    private final UpdateTracking updateTracking = new UpdateTracking();
    private final Map<LevelExtractor, UpdateTracking> viewTracking = new IdentityHashMap<>();

    public void registerView(LevelExtractor extractor) {
        UpdateTracking tracking = updateTracking.fork();
        viewTracking.put(extractor, tracking);
        // A view can be created after the primary extractor consumed arrivals.
        for (LevelChunk chunk : chunkMapForMainThread.values()) {
            tracking.onChunkAdded(chunk.getPos().x(), chunk.getPos().z(), chunk.getMinSectionY(),
                chunk.getSections().length, i -> chunk.getSections()[i].hasOnlyAir());
        }
    }

    public void unregisterView(LevelExtractor extractor) {
        updateTracking.release(viewTracking.remove(extractor));
    }

    /** Unread updates follow the visibility graph that still has to apply them. */
    public void swapPendingUpdates(LevelExtractor a, LevelExtractor b) {
        viewTracking.getOrDefault(a, updateTracking).swapPending(viewTracking.getOrDefault(b, updateTracking));
    }

    public void replayFailedEmptySectionRemovals(LevelExtractor extractor, LongOpenHashSet removed) {
        // A failed extraction flipped these out before its graph could consume
        // them. Replay only to that extractor's newly writable subscription.
        viewTracking.getOrDefault(extractor, updateTracking).removedEmptySections().addAll(removed);
    }

    public void replayFailedChunkArrivals(LevelExtractor extractor, LongOpenHashSet added) {
        // The graph never received arrivals claimed by an extraction that failed.
        // Return them only to that extractor's next writable subscription.
        viewTracking.getOrDefault(extractor, updateTracking).addedLoadedChunks().addAll(added);
    }

    public void replayFailedChunkRemovals(LevelExtractor extractor, LongOpenHashSet removed) {
        // Return removals claimed before failure to this extractor's next frame.
        UpdateTracking tracking = viewTracking.getOrDefault(extractor, updateTracking);
        tracking.submittedChunks.addAll(removed);
        tracking.removedLoadedChunks().addAll(removed);
    }

    public void replayFailedEmptySectionAdditions(LevelExtractor extractor, LongOpenHashSet added) {
        // Return claimed emptiness only to the failing extractor's next frame.
        viewTracking.getOrDefault(extractor, updateTracking).addedEmptySections().addAll(added);
    }

    private UpdateTracking extractionTracking() {
        return viewTracking.getOrDefault(Minecraft.getInstance().levelExtractor, updateTracking);
    }
    
    public final Thread mainThread;
    
    public static final SignalArged<LevelChunk> clientChunkLoadSignal = new SignalArged<>();
    public static final SignalArged<LevelChunk> clientChunkUnloadSignal = new SignalArged<>();
    
    public ImmPtlClientChunkMap(ClientLevel clientWorld, int loadDistance) {
        super(clientWorld, 1);
        // the chunk array is unused. make it small by passing 1 as load distance to super constructor
        
        mainThread = ((IEMinecraftClient) Minecraft.getInstance()).ip_getRunningThread();
    }
    
    @Override
    public void drop(ChunkPos chunkPos) {
        Validate.isTrue(Thread.currentThread() == mainThread);
        
//        LOGGER.info("unload {} {}", level, chunkPos);
        
        LevelChunk chunk = chunkMapForMainThread.get(chunkPos.pack());
        if (chunk != null) {
            modifyChunkMap(chunkMap -> {
                chunkMap.remove(chunkPos.pack());
            });
            updateTracking.onChunkRemoved(
                chunkPos.x(), chunkPos.z(), chunk.getMinSectionY(), chunk.getSections().length
            );
            
            O_O.postClientChunkUnloadEvent(chunk);
            this.level.unload(chunk);
            SodiumInterface.invoker.onClientChunkUnloaded(level, chunkPos.x(), chunkPos.z());
            clientChunkUnloadSignal.emit(chunk);
        }
    }
    
    public <T> T readChunkMap(Function<Long2ObjectOpenHashMap<LevelChunk>, T> func) {
        if (Thread.currentThread() == mainThread) {
            return func.apply(chunkMapForMainThread);
        }
        else {
            synchronized (chunkMapForOtherThreads) {
                return func.apply(chunkMapForOtherThreads);
            }
        }
    }
    
    public void modifyChunkMap(Consumer<Long2ObjectOpenHashMap<LevelChunk>> func) {
        Validate.isTrue(Thread.currentThread() == mainThread);
        func.accept(chunkMapForMainThread);
        synchronized (chunkMapForOtherThreads) {
            func.accept(chunkMapForOtherThreads);
        }
    }
    
    @Override
    public LevelChunk getChunk(int x, int z, ChunkStatus chunkStatus, boolean create) {
        return readChunkMap(chunkMap -> {
            LevelChunk chunk = chunkMap.get(ChunkPos.pack(x, z));
            if (chunk != null) {
                return chunk;
            }
            
            return create ? this.emptyChunk : null;
        });
    }
    
    public boolean isChunkLoaded(int x, int z) {
        return readChunkMap(chunkMap -> {
            return chunkMap.containsKey(ChunkPos.pack(x, z));
        });
    }
    
    @Override
    public void replaceBiomes(int x, int z, FriendlyByteBuf friendlyByteBuf) {
        Validate.isTrue(Thread.currentThread() == mainThread);
        
        long chunkPosLong = ChunkPos.pack(x, z);
        
        LevelChunk worldChunk = chunkMapForMainThread.get(chunkPosLong);
        ChunkPos chunkPos = new ChunkPos(x, z);
        if (worldChunk == null) {
            LOGGER.error("Trying to replace biomes for missing chunk {} {}", x, z);
        }
        else {
            worldChunk.replaceBiomes(friendlyByteBuf);
        }
    }
    
    @Override
    public LevelChunk replaceWithPacketData(
        int x, int z,
        FriendlyByteBuf buf, Map<Heightmap.Types, long[]> heightmaps,
        Consumer<ClientboundLevelChunkPacketData.BlockEntityTagOutput> consumer
    ) {
        Validate.isTrue(Thread.currentThread() == mainThread);
        
        long chunkPosLong = ChunkPos.pack(x, z);
        LevelChunk worldChunk = chunkMapForMainThread.get(chunkPosLong);
        if (worldChunk == null) {
            worldChunk = new LevelChunk(this.level, new ChunkPos(x, z));
            loadChunkDataFromPacket(buf, heightmaps, worldChunk, consumer);
            
            LevelChunk worldChunkToPut = worldChunk; // lambda can only capture effectively final variables
            modifyChunkMap(chunkMap -> {
                chunkMap.put(chunkPosLong, worldChunkToPut);
            });
            updateTracking.onChunkAdded(
                x, z, worldChunk.getMinSectionY(), worldChunk.getSections().length,
                index -> worldChunkToPut.getSections()[index].hasOnlyAir()
            );
        }
        else {
            loadChunkDataFromPacket(buf, heightmaps, worldChunk, consumer);
            LevelChunk updatedChunk = worldChunk;
            updateTracking.refreshEmptySections(
                x, z, worldChunk.getMinSectionY(), worldChunk.getSections().length,
                index -> updatedChunk.getSections()[index].hasOnlyAir()
            );
        }
        
        this.level.onChunkLoaded(new ChunkPos(x, z));
        O_O.postClientChunkLoadEvent(worldChunk);
        SodiumInterface.invoker.onClientChunkLoaded(level, x, z);
        clientChunkLoadSignal.emit(worldChunk);
        
//        LOGGER.info("load {} {} {}", level, x, z);
        
        return worldChunk;
    }
    
    /**
     * {@link net.minecraft.core.IdMap#byIdOrThrow(int)}
     * {@link net.minecraft.world.level.chunk.LinearPalette#read(FriendlyByteBuf)}
     */
    private void loadChunkDataFromPacket(
        FriendlyByteBuf buf,
        Map<Heightmap.Types, long[]> heightmaps,
        LevelChunk worldChunk,
        Consumer<ClientboundLevelChunkPacketData.BlockEntityTagOutput> consumer
    ) {
        try {
            worldChunk.replaceWithPacketData(buf, heightmaps, consumer);
        }
        catch (Exception e) {
            LOGGER.error(
                "Error deserializing chunk packet {} {}",
                worldChunk.getLevel().dimension().identifier(),
                worldChunk.getPos(),
                e
            );
            CHelper.printChat(
                Component
                    .literal("Failed to deserialize chunk packet. %s %s %s".formatted(
                        worldChunk.getLevel().dimension().identifier(),
                        worldChunk.getPos().x(), worldChunk.getPos().z()
                    ))
                    .append(Component.literal(" Report issue:"))
                    .append(McHelper.getLinkText(O_O.getIssueLink()))
                    .withStyle(ChatFormatting.RED)
            );
            
            throw new RuntimeException(e);
        }
    }
    
    public List<LevelChunk> getCopiedChunkList() {
        return readChunkMap((chunkMap) -> {
            return Arrays.asList(chunkMap.values().toArray(new LevelChunk[0]));
        });
    }
    
    @Override
    public void updateViewCenter(int x, int z) {
        // do nothing
    }
    
    @Override
    public void updateViewRadius(int r) {
        // do nothing
    }
    
    @Override
    public String gatherStats() {
        return "Client Chunks (ImmPtl) " + getLoadedChunksCount();
    }
    
    @Override
    public int getLoadedChunksCount() {
        return readChunkMap(chunkMap -> {
            return chunkMap.size();
        });
    }
    
    @Override
    public void onLightUpdate(LightLayer lightType, SectionPos chunkSectionPos) {
        // Match vanilla's section-dirty notification on this world's extractor.
        // Resetting renderer data here destroys the graph between extractions.
        ((IEClientWorld) level).ip_getLevelExtractor().setSectionDirty(
            chunkSectionPos.x(), chunkSectionPos.y(), chunkSectionPos.z()
        );
    }

    @Override
    public LongOpenHashSet addedEmptySections() {
        return extractionTracking().addedEmptySections();
    }

    @Override
    public LongOpenHashSet removedEmptySections() {
        return extractionTracking().removedEmptySections();
    }

    @Override
    public LongOpenHashSet addedLoadedChunks() {
        return extractionTracking().addedLoadedChunks();
    }

    @Override
    public LongOpenHashSet removedLoadedChunks() {
        return extractionTracking().removedLoadedChunks();
    }

    @Override
    public void flipUpdateTrackingSets() {
        extractionTracking().flip();
    }

    @Override
    public void onSectionEmptinessChanged(int x, int y, int z, boolean empty) {
        // Unlike vanilla's rotating storage, our cache has no view-range limit.
        // Only actual loaded chunks should contribute to the visibility graph.
        if (isChunkLoaded(x, z)) {
            updateTracking.onSectionEmptinessChanged(x, y, z, empty);
        }
    }

    /** The 26.2 extraction/render handoff, independent of chunk storage layout. */
    public static final class UpdateTracking {
        private final List<UpdateTracking> subscribers = new ArrayList<>();

        public UpdateTracking fork() {
            UpdateTracking result = new UpdateTracking();
            subscribers.add(result);
            return result;
        }

        public void release(UpdateTracking tracking) {
            subscribers.remove(tracking);
        }
        private final LongOpenHashSet[] addedEmptySections = newSets();
        private final LongOpenHashSet[] removedEmptySections = newSets();
        private final LongOpenHashSet[] addedLoadedChunks = newSets();
        private final LongOpenHashSet[] removedLoadedChunks = newSets();
        // Membership at the last handoff, local to this extractor's visibility graph.
        private LongOpenHashSet submittedChunks = new LongOpenHashSet();
        private int updatingSetsIndex;

        private static LongOpenHashSet[] newSets() {
            return new LongOpenHashSet[]{new LongOpenHashSet(), new LongOpenHashSet()};
        }

        public LongOpenHashSet addedEmptySections() {
            return addedEmptySections[updatingSetsIndex];
        }

        public LongOpenHashSet removedEmptySections() {
            return removedEmptySections[updatingSetsIndex];
        }

        public LongOpenHashSet addedLoadedChunks() {
            return addedLoadedChunks[updatingSetsIndex];
        }

        public LongOpenHashSet removedLoadedChunks() {
            return removedLoadedChunks[updatingSetsIndex];
        }

        void swapPending(UpdateTracking other) {
            LongOpenHashSet submitted = submittedChunks;
            submittedChunks = other.submittedChunks;
            other.submittedChunks = submitted;
            swap(addedEmptySections, other.addedEmptySections);
            swap(removedEmptySections, other.removedEmptySections);
            swap(addedLoadedChunks, other.addedLoadedChunks);
            swap(removedLoadedChunks, other.removedLoadedChunks);
            int index = updatingSetsIndex;
            updatingSetsIndex = other.updatingSetsIndex;
            other.updatingSetsIndex = index;
        }

        private static void swap(LongOpenHashSet[] a, LongOpenHashSet[] b) {
            for (int i = 0; i < a.length; i++) {
                LongOpenHashSet set = a[i];
                a[i] = b[i];
                b[i] = set;
            }
        }

        public void flip() {
            submittedChunks.addAll(addedLoadedChunks());
            submittedChunks.removeAll(removedLoadedChunks());
            // LevelExtractor retains the old sets in ChunkLoadingRenderState.
            // Clear the new writable buffer, leaving that frame's sets intact.
            updatingSetsIndex = (updatingSetsIndex + 1) % 2;
            addedEmptySections().clear();
            removedEmptySections().clear();
            addedLoadedChunks().clear();
            removedLoadedChunks().clear();
        }

        public void onChunkAdded(
            int x, int z, int minSectionY, int sectionCount, IntPredicate isEmpty
        ) {
            long chunk = ChunkPos.pack(x, z);
            addedLoadedChunks().add(chunk);
            // The graph applies removals last. A reload supersedes the pending drop.
            boolean reloaded = removedLoadedChunks().remove(chunk);
            for (int index = 0; index < sectionCount; index++) {
                if (isEmpty.test(index)) {
                    long section = SectionPos.asLong(x, minSectionY + index, z);
                    if (reloaded) removedEmptySections().remove(section);
                    addedEmptySections().add(section);
                }
            }
            for (UpdateTracking subscriber : subscribers) {
                subscriber.onChunkAdded(x, z, minSectionY, sectionCount, isEmpty);
            }
        }

        public void refreshEmptySections(
            int x, int z, int minSectionY, int sectionCount, IntPredicate isEmpty
        ) {
            for (int index = 0; index < sectionCount; index++) {
                onSectionEmptinessChanged(x, minSectionY + index, z, isEmpty.test(index));
            }
        }

        public void onChunkRemoved(int x, int z, int minSectionY, int sectionCount) {
            long chunk = ChunkPos.pack(x, z);
            // An inactive primary can go indefinitely without extracting, even while
            // its portal views flip every frame. Cancel only arrivals it never saw.
            boolean unseen = addedLoadedChunks().remove(chunk) && !submittedChunks.contains(chunk);
            if (!unseen) removedLoadedChunks().add(chunk);
            for (int index = 0; index < sectionCount; index++) {
                long section = SectionPos.asLong(x, minSectionY + index, z);
                addedEmptySections().remove(section);
                if (unseen) removedEmptySections().remove(section);
                else removedEmptySections().add(section);
            }
            for (UpdateTracking subscriber : subscribers) {
                subscriber.onChunkRemoved(x, z, minSectionY, sectionCount);
            }
        }

        public void onSectionEmptinessChanged(int x, int y, int z, boolean empty) {
            // Preserve vanilla's separate addition/removal sets, including when
            // opposite updates for a section occur within one extracted frame.
            (empty ? addedEmptySections() : removedEmptySections()).add(SectionPos.asLong(x, y, z));
            for (UpdateTracking subscriber : subscribers) subscriber.onSectionEmptinessChanged(x, y, z, empty);
        }
    }
    
}
