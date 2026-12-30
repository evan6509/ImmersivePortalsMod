package org.immersiveportals.verification;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import qouteall.imm_ptl.core.chunk_loading.ImmPtlClientChunkMap.UpdateTracking;

/** Chunk visibility handoff checks without a client, world, window, or GPU. */
public final class ClientChunkTrackingCheck {
    private static int assertions;

    public static void main(String[] args) {
        checkArrivalAndBufferOwnership();
        checkReplacementAndEmptiness();
        checkUnloadAndIsolation();
        checkIndependentViews();
        checkDormantDimension();
        System.out.println("Client chunk tracking verification passed: " + assertions + " assertions");
    }

    private static void checkArrivalAndBufferOwnership() {
        UpdateTracking updates = new UpdateTracking();
        updates.onChunkAdded(-7, 9, -4, 4, index -> index == 0 || index == 2);
        Frame first = capture(updates);
        contents(first.addedChunks(), "arrival must report the loaded chunk", ChunkPos.pack(-7, 9));
        contents(first.addedEmpty(), "arrival must report only empty sections with actual vertical coordinates",
            SectionPos.asLong(-7, -4, 9), SectionPos.asLong(-7, -2, 9));
        contents(first.removedChunks(), "arrival must not report an unload");
        contents(first.removedEmpty(), "arrival must not report nonempty sections as removals");

        updates.flip();
        Frame second = capture(updates);
        expect(first.addedChunks() != second.addedChunks() && first.removedChunks() != second.removedChunks()
            && first.addedEmpty() != second.addedEmpty() && first.removedEmpty() != second.removedEmpty(),
            "all four update kinds must have distinct writable and extracted buffers");
        empty(second, "new writable buffer must start empty");
        contents(first.addedChunks(), "flip must leave the extracted frame's arrivals intact", ChunkPos.pack(-7, 9));
        contents(first.addedEmpty(), "flip must leave the extracted frame's empty sections intact",
            SectionPos.asLong(-7, -4, 9), SectionPos.asLong(-7, -2, 9));

        // Remote chunks are outside vanilla's rotating view range but remain valid.
        updates.onChunkAdded(100_000, -70_000, 5, 2, index -> index == 1);
        updates.onChunkRemoved(4, -3, -1, 2);
        contents(first.addedChunks(), "next-frame writes must not mutate extracted arrivals", ChunkPos.pack(-7, 9));
        contents(first.removedChunks(), "next-frame unloads must not mutate extracted removals");
        contents(first.removedEmpty(), "next-frame section removals must not mutate extracted removals");
        contents(second.addedChunks(), "distant remote chunk coordinates must remain distinct", ChunkPos.pack(100_000, -70_000));
        contents(second.addedEmpty(), "positive section heights must retain their coordinates",
            SectionPos.asLong(100_000, 6, -70_000));
        contents(second.removedChunks(), "unload must enter the current writable buffer", ChunkPos.pack(4, -3));

        updates.flip();
        Frame reused = capture(updates);
        expect(reused.addedChunks() == first.addedChunks() && reused.removedChunks() == first.removedChunks()
            && reused.addedEmpty() == first.addedEmpty() && reused.removedEmpty() == first.removedEmpty(),
            "second flip must reuse the completed frame's four buffers");
        empty(reused, "reused writable buffers must not replay old updates");
        contents(second.addedChunks(), "recycling the prior buffer must preserve the current extracted frame",
            ChunkPos.pack(100_000, -70_000));
        contents(second.removedEmpty(), "recycling must preserve every section removal in the extracted frame",
            SectionPos.asLong(4, -1, -3), SectionPos.asLong(4, 0, -3));
    }

    private static void checkReplacementAndEmptiness() {
        UpdateTracking updates = new UpdateTracking();
        updates.onChunkAdded(0, 0, -4, 3, index -> index == 0);
        updates.flip();
        updates.refreshEmptySections(0, 0, -4, 3, index -> index == 2);
        Frame replacement = capture(updates);
        contents(replacement.addedChunks(), "repeat packet replacement must not create another chunk arrival");
        contents(replacement.removedChunks(), "repeat packet replacement must not unload the chunk");
        contents(replacement.addedEmpty(), "replacement must report newly empty sections", SectionPos.asLong(0, -2, 0));
        contents(replacement.removedEmpty(), "replacement must report every currently nonempty section",
            SectionPos.asLong(0, -4, 0), SectionPos.asLong(0, -3, 0));

        updates.flip();
        updates.onSectionEmptinessChanged(-1, -4, -2, true);
        updates.onSectionEmptinessChanged(-1, -4, -2, true);
        contents(updates.addedEmptySections(), "duplicate empty notifications must deduplicate",
            SectionPos.asLong(-1, -4, -2));
        updates.onSectionEmptinessChanged(-1, -4, -2, false);
        contents(updates.removedEmptySections(), "empty-to-nonempty transition must reach rendering",
            SectionPos.asLong(-1, -4, -2));
        contents(updates.addedEmptySections(), "opposite same-frame changes must retain vanilla's separate sets",
            SectionPos.asLong(-1, -4, -2));
    }

    private static void checkUnloadAndIsolation() {
        UpdateTracking firstWorld = new UpdateTracking();
        UpdateTracking secondWorld = new UpdateTracking();
        firstWorld.onChunkAdded(3, -8, -4, 4, index -> index % 2 == 0);
        firstWorld.flip();
        firstWorld.onChunkRemoved(3, -8, -4, 4);
        Frame removal = capture(firstWorld);
        contents(removal.removedChunks(), "drop must report the loaded chunk's removal", ChunkPos.pack(3, -8));
        contents(removal.removedEmpty(), "drop must remove every vertical section, including previously nonempty ones",
            SectionPos.asLong(3, -4, -8), SectionPos.asLong(3, -3, -8),
            SectionPos.asLong(3, -2, -8), SectionPos.asLong(3, -1, -8));
        contents(removal.addedChunks(), "drop must not report a new arrival");
        contents(removal.addedEmpty(), "drop must not report empty section additions");
        empty(capture(secondWorld), "one dimension's chunks must not contaminate another dimension's updates");
        firstWorld.flip();
        empty(capture(firstWorld), "consumed unloads must not repeat in the next frame");
        contents(removal.removedChunks(), "the extracted removal must survive the handoff", ChunkPos.pack(3, -8));
    }

    private static Frame capture(UpdateTracking updates) {
        return new Frame(updates.addedLoadedChunks(), updates.removedLoadedChunks(),
            updates.addedEmptySections(), updates.removedEmptySections());
    }

    private static void checkIndependentViews() {
        UpdateTracking primary = new UpdateTracking();
        UpdateTracking first = primary.fork();
        UpdateTracking nested = primary.fork();
        primary.onChunkAdded(7, -3, -4, 2, i -> i == 1);
        Frame primaryFrame = capture(primary), firstFrame = capture(first), nestedFrame = capture(nested);
        contents(firstFrame.addedChunks(), "first view receives arrivals", ChunkPos.pack(7, -3));
        contents(nestedFrame.addedEmpty(), "nested view receives empty sections", SectionPos.asLong(7, -3, -3));
        first.flip();
        first.flip();
        contents(primaryFrame.addedChunks(), "view recycling must not consume the primary's pending arrival", ChunkPos.pack(7, -3));
        contents(nestedFrame.addedEmpty(), "view recycling must not clear the nested view's pending emptiness", SectionPos.asLong(7, -3, -3));
        primary.flip();
        nested.flip();
        primary.onSectionEmptinessChanged(7, -3, -3, false);
        contents(first.removedEmptySections(), "updates fan out after unequal extraction counts", SectionPos.asLong(7, -3, -3));
        contents(nested.removedEmptySections(), "nested view receives later section mutations", SectionPos.asLong(7, -3, -3));
        primary.onChunkRemoved(7, -3, -4, 2);
        contents(first.removedLoadedChunks(), "unloads reach the first view", ChunkPos.pack(7, -3));
        contents(nested.removedLoadedChunks(), "unloads reach nested views", ChunkPos.pack(7, -3));
        first.flip();
        primary.release(first);
        primary.onChunkAdded(9, 9, 0, 1, i -> true);
        empty(capture(first), "released views must stop retaining world updates");
        contents(nested.addedLoadedChunks(), "releasing one view preserves the others", ChunkPos.pack(9, 9));
    }

    private static void checkDormantDimension() {
        UpdateTracking primary = new UpdateTracking();
        UpdateTracking active = primary.fork();
        for (int i = 0; i < 10_000; i++) {
            primary.onChunkAdded(i, 0, -4, 24, section -> section >= 12);
            primary.onSectionEmptinessChanged(i, 9, 0, false);
            active.flip();
            primary.onChunkRemoved(i, 0, -4, 24);
            if (!active.removedLoadedChunks().contains(ChunkPos.pack(i, 0))) {
                throw new AssertionError("active view missed unload " + i);
            }
            active.flip();
        }
        empty(capture(primary), "unseen chunks must leave no history in a dormant dimension");
        empty(capture(active), "active subscription must consume its own history");

        primary.onChunkAdded(1, 2, 0, 2, i -> i == 0);
        active.flip();
        primary.onChunkRemoved(1, 2, 0, 2);
        primary.onChunkAdded(1, 2, 0, 2, i -> i == 1);
        contents(active.addedLoadedChunks(), "reload must reach active view", ChunkPos.pack(1, 2));
        contents(active.removedLoadedChunks(), "a stale removal must never win over a reload");
        contents(active.removedEmptySections(), "reload clears old emptiness", SectionPos.asLong(1, 0, 2));
        contents(active.addedEmptySections(), "reload publishes new emptiness", SectionPos.asLong(1, 1, 2));
        primary.onChunkRemoved(1, 2, 0, 2);
        empty(capture(primary), "unseen reload followed by drop");
        contents(active.removedLoadedChunks(), "the graph that saw the original still needs the drop", ChunkPos.pack(1, 2));
    }

    private static void empty(Frame frame, String message) {
        expect(frame.addedChunks().isEmpty() && frame.removedChunks().isEmpty()
            && frame.addedEmpty().isEmpty() && frame.removedEmpty().isEmpty(), message);
    }

    private static void contents(LongOpenHashSet actual, String message, long... expected) {
        expect(actual.equals(new LongOpenHashSet(expected)), message);
    }

    private static void expect(boolean condition, String message) {
        assertions++;
        if (!condition) throw new AssertionError(message);
    }

    private record Frame(LongOpenHashSet addedChunks, LongOpenHashSet removedChunks,
                         LongOpenHashSet addedEmpty, LongOpenHashSet removedEmpty) {}
}
