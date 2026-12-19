package dev.flymetothemcoo.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.core.ia.AfterburnerConfig;
import dev.flymetothemcoo.core.ia.VehicleProperties;
import dev.flymetothemcoo.core.perf.LatencyStats;
import dev.flymetothemcoo.core.physics.AirPhysicsSolver;
import dev.flymetothemcoo.core.physics.GroundPhysicsConfig;
import dev.flymetothemcoo.core.physics.GroundPhysicsSolver;
import dev.flymetothemcoo.core.physics.GroundProfile;
import dev.flymetothemcoo.core.physics.VehiclePhysicsInput;
import dev.flymetothemcoo.core.physics.VehiclePhysicsSolver;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Reproducible pure-core benchmark: 100 sidecar IA simulations (50 AIR + 50 GROUND) driven with
 * sustained active control inputs for 60 warmup + 300 measured ticks. The assertion is deliberately
 * generous so slow CI cannot flake; the real numbers are printed into test stdout/XML evidence.
 */
class VehicleSimulationBenchmarkTest {
    private static final int INSTANCES = 100;
    private static final int WARMUP_TICKS = 60;
    private static final int SAMPLE_TICKS = 300;

    @Test
    @Tag("benchmark")
    void hundredActiveSimulationsStayUnderGenerousCeiling() {
        List<VehiclePhysicsSolver> simulations = new ArrayList<>(INSTANCES);
        double[] groundHeights = new double[INSTANCES];
        for (int i = 0; i < INSTANCES; i++) {
            boolean air = i < INSTANCES / 2;
            VehicleProperties properties = air
                    ? VehicleProperties.bambooHopperDefaults()
                    : VehicleProperties.biplaneDefaults();
            float capacity = air ? 100.0f : 120.0f;
            double groundY = 64.0;
            double startY = air ? 76.0 : groundY;
            if (air) {
                simulations.add(new AirPhysicsSolver(properties,
                        VehicleDefinition.FLIGHT_PROFILE_AIRPLANE, capacity, 1.5f, true,
                        capacity, 1.0f, 256.0, i * 4.0, startY, 0.0, 0.0f, 0.0f,
                        capacity, capacity, AfterburnerConfig.DISABLED));
            } else {
                simulations.add(new GroundPhysicsSolver(
                        GroundPhysicsConfig.defaultsFor(GroundProfile.STREET), properties,
                        capacity, 0f, true, capacity, 1.0f, 256.0, i * 4.0, startY, 0.0,
                        0.0f, 0.0f, capacity, capacity));
            }
            groundHeights[i] = groundY;
        }

        long[] samples = new long[SAMPLE_TICKS];
        int totalTicks = WARMUP_TICKS + SAMPLE_TICKS;
        for (int tick = 0; tick < totalTicks; tick++) {
            long start = System.nanoTime();
            for (int i = 0; i < INSTANCES; i++) {
                float throttle = 0.85f + 0.10f * (float) Math.sin(tick * 0.11 + i * 0.7);
                float steer = 0.35f + 0.15f * (float) Math.sin(tick * 0.05 + i * 1.3);
                float pitch = -0.12f + 0.20f * (float) Math.sin(tick * 0.033 + i * 0.9);
                simulations.get(i).step(new VehiclePhysicsInput(
                        new VehicleInput(tick, throttle, steer, pitch, false), true, false, false,
                        groundHeights[i], false, 0f));
            }
            long elapsed = System.nanoTime() - start;
            if (tick >= WARMUP_TICKS) {
                samples[tick - WARMUP_TICKS] = elapsed;
            }
        }

        LatencyStats.Snapshot stats = LatencyStats.ofNanos(samples);
        System.out.println("[t5-core-bench] " + stats.format("VehiclePhysicsSolver x100"));
        System.out.println("[t5-core-bench] per-instance avg="
                + String.format(Locale.ROOT, "%.4f", stats.avgMs() / INSTANCES) + " ms/tick");
        assertTrue(stats.avgMs() < 5.0,
                "100 active simulations must stay well below 5 ms/tick, measured avg="
                        + stats.avgMs());
        assertTrue(stats.count() == SAMPLE_TICKS);
        assertTrue(simulations.stream().anyMatch(sim -> sim.speedBlocksPerTick() > 0.01));
    }

    @Test
    void latencyStatsComputeDeterministicPercentiles() {
        long[] samples = new long[100];
        for (int i = 0; i < samples.length; i++) {
            samples[i] = (i + 1) * 1_000L;
        }
        LatencyStats.Snapshot stats = LatencyStats.ofNanos(samples);
        assertEquals(100, stats.count());
        assertEquals(0.001, stats.minMs(), 1.0e-9);
        assertEquals(0.0505, stats.avgMs(), 1.0e-9);
        assertEquals(0.050, stats.p50Ms(), 1.0e-9);
        assertEquals(0.095, stats.p95Ms(), 1.0e-9);
        assertEquals(0.099, stats.p99Ms(), 1.0e-9);
        assertEquals(0.100, stats.maxMs(), 1.0e-9);
    }
}
