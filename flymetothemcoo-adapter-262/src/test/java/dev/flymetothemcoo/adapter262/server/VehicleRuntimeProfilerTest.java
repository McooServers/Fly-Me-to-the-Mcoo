package dev.flymetothemcoo.adapter262.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.core.physics.SweptBlockCollision;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** Targeted contract test for the profiler extracted from {@link VehicleRuntime}. */
class VehicleRuntimeProfilerTest {
    @AfterEach
    void resetProfiler() {
        VehicleRuntimeProfiler.setEnabled(false);
    }

    @Test
    void profilerRecordsPhasesAndResetsToEmptySummary() {
        VehicleRuntimeProfiler.setEnabled(true);
        assertTrue(VehicleRuntimeProfiler.enabled());
        assertEquals("profile=empty", VehicleRuntimeProfiler.summary());

        VehicleRuntimeProfiler.recordTick(1_000L, 2_000L, 3_000L);
        String summary = VehicleRuntimeProfiler.summary();
        assertTrue(summary.contains("vehicleTicks=1"));
        assertTrue(summary.contains("physics=1.000 us"));
        assertTrue(summary.contains("entityWrite=2.000 us"));
        assertTrue(summary.contains("telemetry=3.000 us"));
        assertTrue(summary.contains("total=6.000 us"));

        VehicleRuntimeProfiler.reset();
        assertEquals("profile=empty", VehicleRuntimeProfiler.summary());

        VehicleRuntimeProfiler.setEnabled(false);
        assertFalse(VehicleRuntimeProfiler.enabled());
    }

    @Test
    void collisionOutcomeCountersAccumulateIntoSummary() {
        VehicleRuntimeProfiler.setEnabled(true);
        VehicleRuntimeProfiler.recordTick(1L, 1L, 1L);
        VehicleRuntimeProfiler.recordCollision(
                SweptBlockCollision.OUTCOME_BLOCKED, 1_000L, true, false, true);
        VehicleRuntimeProfiler.recordCollision(
                SweptBlockCollision.OUTCOME_CLEAR, 2_000L, false, false, false);
        String summary = VehicleRuntimeProfiler.summary();
        assertTrue(summary.contains("blocked=1.000 us(n=1)"));
        assertTrue(summary.contains("clear=2.000 us(n=1)"));
        assertTrue(summary.contains("blockedAxes x=1 y=0 z=1"));
    }
}
