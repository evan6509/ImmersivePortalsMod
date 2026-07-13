package qouteall.imm_ptl.core.mixin.common.chunk_sync;

// TODO: ChunkTaskPriorityQueueSorter and ProcessorMailbox removed in MC 26.2
// The mailbox concept no longer exists. This accessor needs re-implementation.
// import net.minecraft.server.level.ChunkTaskPriorityQueueSorter;
// import net.minecraft.util.thread.ProcessorMailbox;
// import net.minecraft.util.thread.StrictQueue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

// @Mixin(ChunkTaskPriorityQueueSorter.class)
public interface IEChunkTaskPriorityQueueSorter {
//    @Accessor("mailbox")
//    ProcessorMailbox<StrictQueue.IntRunnable> ip_getMailBox();
}
