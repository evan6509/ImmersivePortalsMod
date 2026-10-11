package qouteall.imm_ptl.core.network;

import java.util.ArrayDeque;
import java.util.function.Function;

/** Single-thread FIFO for packets that must wait until a temporary context ends. */
public final class DeferredPacketQueue<T> {
    private final ArrayDeque<T> packets = new ArrayDeque<>();
    private boolean draining;
    private long clearGeneration;

    public void add(T packet) {
        packets.addLast(packet);
    }

    public boolean isDraining() {
        return draining;
    }

    /** The preparation callback returns null to wait, or the application to run. */
    public boolean drain(Function<T, Runnable> prepare) {
        if (draining) {
            return false;
        }
        draining = true;
        try {
            while (!packets.isEmpty()) {
                T packet = packets.getFirst();
                long generation = clearGeneration;
                Runnable application = prepare.apply(packet);
                // Preparation can create a destination world and invoke callbacks
                // that clear the queue on cleanup. Never apply the cancelled
                // packet or remove a replacement received by those callbacks.
                if (generation != clearGeneration || packets.peekFirst() != packet) {
                    continue;
                }
                if (application == null) {
                    return false;
                }
                // Do not replay a packet whose application fails after changing state.
                packets.removeFirst();
                application.run();
            }
            return true;
        }
        finally {
            draining = false;
        }
    }

    public void clear() {
        clearGeneration++;
        packets.clear();
    }
}
