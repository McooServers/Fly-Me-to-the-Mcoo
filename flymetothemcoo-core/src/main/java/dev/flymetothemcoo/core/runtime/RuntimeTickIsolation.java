package dev.flymetothemcoo.core.runtime;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;

/**
 * Runs per-runtime tick and persistence work with per-item failure isolation.
 *
 * <p>Each runtime is ticked and persisted in a separate try/catch block. A
 * {@link VirtualMachineError} is always rethrown; any other {@link Throwable} removes only the
 * failing runtime, reports it once, and continues with the remaining runtimes.</p>
 *
 * <p>The normal path performs no per-item allocation. The isolated-failure list is allocated only
 * when a failure actually occurs.</p>
 *
 * @param <T> runtime handle type
 * @param <C> per-tick context type
 */
public final class RuntimeTickIsolation<T, C> {
    private final BiPredicate<T, C> tickAction;
    private final BiConsumer<T, C> persistAction;
    private final BiConsumer<T, Throwable> failureReporter;

    public RuntimeTickIsolation(BiPredicate<T, C> tickAction,
                                BiConsumer<T, C> persistAction,
                                BiConsumer<T, Throwable> failureReporter) {
        this.tickAction = Objects.requireNonNull(tickAction, "tickAction");
        this.persistAction = Objects.requireNonNull(persistAction, "persistAction");
        this.failureReporter = Objects.requireNonNull(failureReporter, "failureReporter");
    }

    /**
     * Ticks and persists every runtime in the iterator.
     *
     * <p>The tick action returns {@code false} when the runtime should be removed without being
     * treated as a failure (for example an already-discarded proxy).</p>
     *
     * @return isolated runtimes, or {@code null} when every runtime succeeded
     */
    public List<T> run(Iterator<T> iterator, C context) {
        List<T> isolated = null;
        while (iterator.hasNext()) {
            T runtime = iterator.next();
            boolean keep;
            try {
                keep = tickAction.test(runtime, context);
            } catch (VirtualMachineError error) {
                throw error;
            } catch (Throwable failure) {
                iterator.remove();
                isolated = add(isolated, runtime);
                report(runtime, failure);
                continue;
            }
            if (!keep) {
                iterator.remove();
                continue;
            }
            try {
                persistAction.accept(runtime, context);
            } catch (VirtualMachineError error) {
                throw error;
            } catch (Throwable failure) {
                iterator.remove();
                isolated = add(isolated, runtime);
                report(runtime, failure);
            }
        }
        return isolated;
    }

    private void report(T runtime, Throwable failure) {
        try {
            failureReporter.accept(runtime, failure);
        } catch (VirtualMachineError error) {
            throw error;
        } catch (Throwable ignored) {
            // A reporter failure must never interrupt the remaining runtime ticks.
        }
    }

    private static <T> List<T> add(List<T> isolated, T runtime) {
        if (isolated == null) {
            isolated = new ArrayList<>(4);
        }
        isolated.add(runtime);
        return isolated;
    }
}