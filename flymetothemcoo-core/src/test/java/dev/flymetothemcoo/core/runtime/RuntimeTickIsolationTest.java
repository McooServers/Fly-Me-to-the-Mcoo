package dev.flymetothemcoo.core.runtime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;
import org.junit.jupiter.api.Test;

class RuntimeTickIsolationTest {
    private static final class FakeRuntime {
        private final int id;
        private boolean failTick;
        private boolean failPersist;
        private boolean stop;
        private boolean vmError;
        private int ticks;
        private int persists;

        private FakeRuntime(int id) {
            this.id = id;
        }
    }

    private static RuntimeTickIsolation<FakeRuntime, Object> isolation(
            List<FakeRuntime> reported, BiConsumer<FakeRuntime, Throwable> reporter) {
        return new RuntimeTickIsolation<>(
                (runtime, ignored) -> {
                    runtime.ticks++;
                    if (runtime.vmError) {
                        throw new OutOfMemoryError("test-oom-" + runtime.id);
                    }
                    if (runtime.failTick) {
                        throw new IllegalStateException("tick-" + runtime.id);
                    }
                    return !runtime.stop;
                },
                (runtime, ignored) -> {
                    runtime.persists++;
                    if (runtime.failPersist) {
                        throw new IllegalStateException("persist-" + runtime.id);
                    }
                },
                reporter == null ? (runtime, failure) -> reported.add(runtime) : reporter);
    }

    @Test
    void tickFailureRemovesOnlyFailingRuntimeAndKeepsOthersTicking() {
        List<FakeRuntime> runtimes = new ArrayList<>();
        FakeRuntime first = new FakeRuntime(1);
        FakeRuntime failing = new FakeRuntime(2);
        FakeRuntime last = new FakeRuntime(3);
        failing.failTick = true;
        runtimes.add(first);
        runtimes.add(failing);
        runtimes.add(last);
        List<FakeRuntime> reported = new ArrayList<>();

        List<FakeRuntime> isolated = isolation(reported, null).run(runtimes.iterator(), null);

        assertEquals(List.of(first, last), runtimes);
        assertEquals(List.of(failing), isolated);
        assertEquals(List.of(failing), reported);
        assertEquals(1, first.ticks);
        assertEquals(1, last.ticks);
        assertEquals(1, first.persists);
        assertEquals(1, last.persists);
    }

    @Test
    void persistenceFailureAlsoIsolatesOnlyThatRuntime() {
        List<FakeRuntime> runtimes = new ArrayList<>();
        FakeRuntime first = new FakeRuntime(1);
        FakeRuntime failing = new FakeRuntime(2);
        FakeRuntime last = new FakeRuntime(3);
        failing.failPersist = true;
        runtimes.add(first);
        runtimes.add(failing);
        runtimes.add(last);
        List<FakeRuntime> reported = new ArrayList<>();

        List<FakeRuntime> isolated = isolation(reported, null).run(runtimes.iterator(), null);

        assertEquals(List.of(first, last), runtimes);
        assertEquals(List.of(failing), isolated);
        assertEquals(List.of(failing), reported);
        assertEquals(3, first.ticks + failing.ticks + last.ticks);
    }

    @Test
    void normalTickReturningFalseRemovesWithoutReporting() {
        List<FakeRuntime> runtimes = new ArrayList<>();
        FakeRuntime first = new FakeRuntime(1);
        FakeRuntime stopped = new FakeRuntime(2);
        stopped.stop = true;
        runtimes.add(first);
        runtimes.add(stopped);
        List<FakeRuntime> reported = new ArrayList<>();

        List<FakeRuntime> isolated = isolation(reported, null).run(runtimes.iterator(), null);

        assertNull(isolated);
        assertEquals(List.of(first), runtimes);
        assertTrue(reported.isEmpty());
    }

    @Test
    void virtualMachineErrorIsRethrownAndLeavesRuntimeUntouched() {
        List<FakeRuntime> runtimes = new ArrayList<>();
        FakeRuntime failing = new FakeRuntime(1);
        failing.vmError = true;
        runtimes.add(failing);
        List<FakeRuntime> reported = new ArrayList<>();

        assertThrows(OutOfMemoryError.class,
                () -> isolation(reported, null).run(runtimes.iterator(), null));
        assertEquals(List.of(failing), runtimes);
        assertTrue(reported.isEmpty());
    }

    @Test
    void reporterFailureDoesNotInterruptRemainingRuntimes() {
        List<FakeRuntime> runtimes = new ArrayList<>();
        FakeRuntime failing = new FakeRuntime(1);
        FakeRuntime last = new FakeRuntime(2);
        failing.failTick = true;
        runtimes.add(failing);
        runtimes.add(last);
        List<FakeRuntime> reported = new ArrayList<>();
        BiConsumer<FakeRuntime, Throwable> failingReporter = (runtime, failure) -> {
            reported.add(runtime);
            throw new IllegalStateException("reporter-failed");
        };

        List<FakeRuntime> isolated = isolation(reported, failingReporter).run(runtimes.iterator(), null);

        assertEquals(List.of(last), runtimes);
        assertEquals(List.of(failing), isolated);
        assertEquals(List.of(failing), reported);
        assertEquals(1, last.ticks);
    }

    @Test
    void failureLogGateOnlyMarksTheFirstReport() {
        FailureLogGate gate = new FailureLogGate();
        UUID instanceId = UUID.randomUUID();
        String scanKey = "scan:" + instanceId;

        assertTrue(gate.markReported(instanceId));
        assertFalse(gate.markReported(instanceId));
        assertTrue(gate.markReported(scanKey));
        assertFalse(gate.markReported(scanKey));
        assertTrue(gate.markReported("store:dirty"));
        assertFalse(gate.markReported(" "));
        assertEquals(3, gate.size());
    }
}