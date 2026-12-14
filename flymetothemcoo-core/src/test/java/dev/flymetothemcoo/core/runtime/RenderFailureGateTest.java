package dev.flymetothemcoo.core.runtime;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Render isolation contract: no throwable escapes, one log per model, VM errors rethrow. */
class RenderFailureGateTest {
    @Test
    void successfulRenderDoesNotReport() {
        List<Throwable> reported = new ArrayList<>();
        RenderFailureGate gate = new RenderFailureGate((key, failure) -> reported.add(failure));

        assertTrue(gate.run("p:alpha:42", () -> {
        }));
        assertEquals(0, reported.size());
        assertEquals(0, gate.size());
    }

    @Test
    void ordinaryFailureIsSwallowedAndReportedOncePerModel() {
        List<String> keys = new ArrayList<>();
        List<Throwable> failures = new ArrayList<>();
        RenderFailureGate gate = new RenderFailureGate((key, failure) -> {
            keys.add(key);
            failures.add(failure);
        });
        IllegalStateException first = new IllegalStateException("broken model");

        assertFalse(gate.run("p:alpha:42", () -> {
            throw first;
        }));
        assertFalse(gate.run("p:alpha:42", () -> {
            throw new IllegalArgumentException("second frame");
        }));
        assertEquals(List.of("p:alpha:42"), keys);
        assertEquals(List.of(first), failures);

        assertFalse(gate.run("p:beta:43", () -> {
            throw new IllegalStateException("other model");
        }));
        assertEquals(2, reportedCount(keys));
        assertEquals(2, gate.size());
    }

    @Test
    void directReportDeduplicatesTheSameKey() {
        List<String> keys = new ArrayList<>();
        RenderFailureGate gate = new RenderFailureGate((key, failure) -> keys.add(key));
        assertTrue(gate.report("def:entity", new IllegalStateException("boom")));
        assertFalse(gate.report("def:entity", new IllegalStateException("boom again")));
        assertEquals(1, keys.size());
        assertEquals("def:entity", keys.get(0));
    }

    @Test
    void virtualMachineErrorsAreAlwaysRethrown() {
        RenderFailureGate gate = new RenderFailureGate((key, failure) -> {
            throw new AssertionError("VM error must not be reported");
        });
        OutOfMemoryError error = new OutOfMemoryError("heap");
        OutOfMemoryError thrown = assertThrows(OutOfMemoryError.class,
                () -> gate.run("p:alpha:42", () -> {
                    throw error;
                }));
        assertEquals(error, thrown);
    }

    @Test
    void reporterFailureDoesNotEscapeTheRenderBoundary() {
        RenderFailureGate gate = new RenderFailureGate((key, failure) -> {
            throw new IllegalStateException("logging broke");
        });
        assertDoesNotThrow(() -> gate.run("p:alpha:42", () -> {
            throw new IllegalArgumentException("model broke");
        }));
    }

    private static int reportedCount(List<String> keys) {
        return keys.size();
    }
}
