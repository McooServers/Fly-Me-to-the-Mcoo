package dev.flymetothemcoo.core.runtime;

import java.util.Objects;
import java.util.function.BiConsumer;

/**
 * Isolates client render-model failures per vehicle so one broken model can never abort a whole
 * frame or flood the log at 60+ FPS.
 *
 * <p>The hot path uses {@link #report(String, Throwable)} directly inside an existing
 * {@code catch (Throwable)} block: no key string is allocated and no reporter call happens while
 * rendering succeeds. {@link #run(String, RenderBody)} provides the same isolation semantics for
 * non-hot call sites and unit tests.</p>
 */
public final class RenderFailureGate {
    /** A render body that may fail with any throwable. */
    @FunctionalInterface
    public interface RenderBody {
        void render();
    }

    private final FailureLogGate reported = new FailureLogGate();
    private final BiConsumer<String, Throwable> reporter;

    public RenderFailureGate(BiConsumer<String, Throwable> reporter) {
        this.reporter = Objects.requireNonNull(reporter, "reporter");
    }

    /**
     * Reports a failure at most once per key.
     *
     * @return true when the reporter was invoked for this key
     */
    public boolean report(String key, Throwable failure) {
        if (!reported.markReported(key)) {
            return false;
        }
        try {
            reporter.accept(key, failure);
        } catch (VirtualMachineError error) {
            throw error;
        } catch (Throwable ignored) {
            // A logging sink failure must never interrupt the render frame.
        }
        return true;
    }

    /**
     * Runs a render body with the same isolation contract as the inline hot-path catch:
     * {@link VirtualMachineError} is always rethrown, every other {@link Throwable} is reported
     * once and swallowed.
     *
     * @return true when the body completed, false when it was isolated
     */
    public boolean run(String key, RenderBody body) {
        try {
            body.render();
            return true;
        } catch (VirtualMachineError error) {
            throw error;
        } catch (Throwable failure) {
            report(key, failure);
            return false;
        }
    }

    /** Number of distinct render keys that have reported a failure. */
    public int size() {
        return reported.size();
    }
}
