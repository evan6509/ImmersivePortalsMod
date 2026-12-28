package qouteall.imm_ptl.core.network;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** Captures the owner of deferred work without capturing the current mutable context. */
public final class CapturedContextTask {
    private CapturedContextTask() {}

    public static <T> Runnable wrap(
        T owner, Supplier<T> getContext, Consumer<T> setContext, Runnable task
    ) {
        return () -> {
            T previous = getContext.get();
            setContext.accept(owner);
            try {
                task.run();
            }
            finally {
                setContext.accept(previous);
            }
        };
    }
}
