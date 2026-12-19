package dev.flymetothemcoo.core.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.core.physics.GroundStateSnapshot;
import org.junit.jupiter.api.Test;

/** Render-smoothing contract for the 10 Hz ground telemetry feed (P6-2). */
class GroundTelemetrySmootherTest {
    private static final float EPSILON = 1.0E-4f;

    private static GroundStateSnapshot snapshot(float wheelSpin, float wheelSteer, float steering,
                                                float forwardSpeed, float speed, float drift,
                                                float pitch, float roll, float fl, float fr,
                                                float rl, float rr) {
        return new GroundStateSnapshot(wheelSpin, wheelSteer, steering, forwardSpeed, speed, drift,
                pitch, roll, fl, fr, rl, rr, false, false, false, false, true, 0f,
                false, false, false);
    }

    private static GroundStateSnapshot snapshotWithLaunch(float launch) {
        return new GroundStateSnapshot(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f,
                false, false, false, false, true, launch, false, false, false);
    }

    @Test
    void firstSnapshotSeedsAllChannelsWithoutInterpolation() {
        GroundTelemetrySmoother smoother = new GroundTelemetrySmoother();
        assertFalse(smoother.isInitialized());
        smoother.accept(snapshot(90f, 14f, 0.5f, 12f, 13f, 4f, 1.5f, -2f,
                0.1f, 0.2f, 0.3f, 0.4f));
        assertTrue(smoother.isInitialized());
        assertEquals(90f, smoother.wheelSpinDeg(1f), EPSILON);
        assertEquals(14f, smoother.wheelSteerDeg(1f), EPSILON);
        assertEquals(0.5f, smoother.steeringWheelNorm(1f), EPSILON);
        assertEquals(12f, smoother.forwardSpeedMps(1f), EPSILON);
        assertEquals(13f, smoother.speedMps(1f), EPSILON);
        assertEquals(4f, smoother.driftAngleDeg(1f), EPSILON);
        assertEquals(1.5f, smoother.bodyPitchDynDeg(1f), EPSILON);
        assertEquals(-2f, smoother.bodyRollDynDeg(1f), EPSILON);
        assertEquals(0.1f, smoother.suspensionFl(1f), EPSILON);
        assertEquals(0.2f, smoother.suspensionFr(1f), EPSILON);
        assertEquals(0.3f, smoother.suspensionRl(1f), EPSILON);
        assertEquals(0.4f, smoother.suspensionRr(1f), EPSILON);
    }

    @Test
    void wheelSpinExtrapolatesAtThePacketVelocityInsteadOfJumping() {
        GroundTelemetrySmoother smoother = new GroundTelemetrySmoother();
        smoother.accept(snapshot(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f));
        // Two client ticks pass before the next 10 Hz packet arrives.
        smoother.tick();
        smoother.tick();
        assertEquals(0f, smoother.wheelSpinDeg(1f), EPSILON);

        smoother.accept(snapshot(180f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f));
        // The packet delta (180 deg over 2 ticks) becomes 90 deg/tick; the current angle must not
        // snap to 180 on arrival.
        assertEquals(0f, smoother.wheelSpinDeg(0f), EPSILON);
        smoother.tick();
        assertEquals(90f, smoother.wheelSpinDeg(1f), EPSILON);
        smoother.tick();
        assertEquals(180f, smoother.wheelSpinDeg(1f), EPSILON);
        // Partial-tick sampling lerps between the previous and current tick.
        smoother.tick();
        assertEquals(180f, smoother.wheelSpinDeg(0f), EPSILON);
        assertEquals(225f, smoother.wheelSpinDeg(0.5f), EPSILON);
    }

    @Test
    void wheelSpinVelocityUsesTheActualTickGap() {
        GroundTelemetrySmoother smoother = new GroundTelemetrySmoother();
        smoother.accept(snapshot(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f));
        smoother.tick();
        smoother.tick();
        smoother.tick();
        smoother.accept(snapshot(60f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f));
        smoother.tick();
        assertEquals(20f, smoother.wheelSpinDeg(1f), EPSILON,
                "60 deg over a three-tick gap is 20 deg/tick");
    }

    @Test
    void wheelSpinSnapsOnTeleportSizedJumps() {
        GroundTelemetrySmoother smoother = new GroundTelemetrySmoother();
        smoother.accept(snapshot(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f));
        smoother.tick();
        smoother.accept(snapshot(GroundTelemetrySmoother.WHEEL_SPIN_RESET_DEG + 1f,
                0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f));
        assertEquals(GroundTelemetrySmoother.WHEEL_SPIN_RESET_DEG + 1f,
                smoother.wheelSpinDeg(1f), EPSILON);
        smoother.tick();
        assertEquals(GroundTelemetrySmoother.WHEEL_SPIN_RESET_DEG + 1f,
                smoother.wheelSpinDeg(1f), EPSILON, "a snapped wheel must not keep spinning");
    }

    @Test
    void scalarChannelsApproachWithoutOvershootAndRejectNonFinite() {
        GroundTelemetrySmoother smoother = new GroundTelemetrySmoother();
        smoother.accept(snapshot(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f));
        smoother.accept(snapshot(Float.NaN, 28f, 1f, 10f, 10f, Float.POSITIVE_INFINITY,
                -2f, 2f, 0.5f, -0.5f, 0f, 0f));
        assertEquals(0f, smoother.wheelSpinDeg(1f), EPSILON, "NaN wheel spin is ignored");
        assertEquals(0f, smoother.driftAngleDeg(1f), EPSILON, "infinite drift is ignored");
        smoother.tick();
        assertEquals(12.6f, smoother.wheelSteerDeg(1f), EPSILON);
        assertEquals(0.45f, smoother.steeringWheelNorm(1f), EPSILON);
        assertEquals(4.5f, smoother.forwardSpeedMps(1f), EPSILON);
        smoother.tick();
        assertEquals(19.53f, smoother.wheelSteerDeg(1f), EPSILON);
        assertTrue(smoother.wheelSteerDeg(1f) <= 28f, "no overshoot");
    }

    @Test
    void launchChargeIsSmoothlyApproachedAndClamped() {
        GroundTelemetrySmoother smoother = new GroundTelemetrySmoother();
        smoother.accept(snapshotWithLaunch(0.8f));
        assertEquals(0.8f, smoother.launchCharge(1f), EPSILON);
        smoother.accept(snapshotWithLaunch(0.2f));
        smoother.tick();
        float approaching = smoother.launchCharge(1f);
        assertTrue(approaching > 0.2f && approaching < 0.8f,
                "launch charge must interpolate, got " + approaching);
        smoother.accept(snapshotWithLaunch(5f));
        for (int tick = 0; tick < 20; tick++) {
            smoother.tick();
        }
        assertEquals(1f, smoother.launchCharge(1f), EPSILON);
        smoother.accept(snapshotWithLaunch(-5f));
        for (int tick = 0; tick < 20; tick++) {
            smoother.tick();
        }
        assertEquals(0f, smoother.launchCharge(1f), EPSILON);
        smoother.clear();
        assertEquals(0f, smoother.launchCharge(1f), EPSILON);
    }

    @Test
    void clearDropsInitialization() {
        GroundTelemetrySmoother smoother = new GroundTelemetrySmoother();
        smoother.accept(snapshot(10f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f));
        smoother.clear();
        assertFalse(smoother.isInitialized());
        assertEquals(0f, smoother.wheelSpinDeg(1f), EPSILON);
    }

    /** P6-14: spring travel must cross the 10 Hz packet boundary more softly than speed. */
    @Test
    void suspensionTravelApproachesMoreSlowlyThanTheScalarChannels() {
        GroundTelemetrySmoother smoother = new GroundTelemetrySmoother();
        smoother.accept(snapshot(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f));
        smoother.accept(snapshot(0f, 0f, 0f, 10f, 10f, 0f, 0f, 0f, 1f, 1f, 1f, 1f));
        smoother.tick();
        assertEquals(GroundTelemetrySmoother.SUSPENSION_ALPHA, smoother.suspensionFl(1f), EPSILON);
        assertTrue(smoother.suspensionFl(1f) < GroundTelemetrySmoother.SCALAR_ALPHA,
                "suspension must be softer than the scalar channel");
        assertEquals(GroundTelemetrySmoother.SCALAR_ALPHA * 10f,
                smoother.forwardSpeedMps(1f), EPSILON);
        for (int tick = 0; tick < 30; tick++) {
            smoother.tick();
        }
        assertEquals(1f, smoother.suspensionFl(1f), EPSILON,
                "a stationary spring target must settle without overshoot");
    }

    /**
     * Regression: TCP coalescing delivered two 10 Hz packets in one client tick with a four-tick
     * gap between batches. The old client-error/elapsed estimate diverged here and kept spinning
     * the wheels after the server had already parked them.
     */
    @Test
    void batchedPacketsKeepCruiseSpeedAndStopWithoutGhostSpin() {
        GroundTelemetrySmoother smoother = new GroundTelemetrySmoother();
        smoother.accept(snapshot(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f));

        float serverSpin = 0f;
        // The first four client ticks run before the first packet batch arrives.
        for (int tick = 0; tick < 4; tick++) {
            smoother.tick();
        }
        // Two 10 Hz packets arrive together. The server advances 170 deg per tick, so each
        // packet carries a 340 deg delta and the pair covers the four elapsed client ticks.
        serverSpin += 340f;
        smoother.accept(snapshot(serverSpin, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f));
        serverSpin += 340f;
        smoother.accept(snapshot(serverSpin, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f));

        float rendered = smoother.wheelSpinDeg(1f);
        for (int batch = 0; batch < 4; batch++) {
            for (int tick = 0; tick < 4; tick++) {
                smoother.tick();
                float now = smoother.wheelSpinDeg(1f);
                float step = now - rendered;
                assertEquals(170f, step, EPSILON,
                        "batched cruise must advance exactly 170 deg/tick without spikes");
                rendered = now;
            }
            if (batch < 3) {
                // The next packet pair arrives at the end of this four-tick client batch.
                serverSpin += 340f;
                smoother.accept(snapshot(serverSpin, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f));
                serverSpin += 340f;
                smoother.accept(snapshot(serverSpin, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f));
            }
        }

        // The vehicle parks: the first still packet must zero the velocity on arrival, and the
        // next 40 client ticks must not show any ghost rotation.
        smoother.accept(snapshot(serverSpin, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f));
        float parked = smoother.wheelSpinDeg(1f);
        for (int tick = 0; tick < 40; tick++) {
            smoother.tick();
            assertEquals(parked, smoother.wheelSpinDeg(1f), EPSILON,
                    "parked wheel must not keep spinning");
        }
    }

    /** Regression: jittered 1/3-tick arrival gaps must never double the wheel speed. */
    @Test
    void jitteredPacketArrivalNeverOverspeedsOrReversesTheWheel() {
        GroundTelemetrySmoother smoother = new GroundTelemetrySmoother();
        smoother.accept(snapshot(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f));
        smoother.tick();
        float serverSpin = 340f;
        smoother.accept(snapshot(serverSpin, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f));
        float rendered = smoother.wheelSpinDeg(1f);

        for (int packet = 0; packet < 10; packet++) {
            int gap = packet % 2 == 0 ? 3 : 1;
            for (int tick = 0; tick < gap; tick++) {
                smoother.tick();
                float now = smoother.wheelSpinDeg(1f);
                float step = now - rendered;
                assertTrue(step > 0f,
                        "wheel must never reverse or freeze, step=" + step);
                assertTrue(step <= 170f + EPSILON,
                        "wheel must never exceed the true 170 deg/tick, step=" + step);
                rendered = now;
            }
            serverSpin += 340f;
            smoother.accept(snapshot(serverSpin, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f));
        }
    }

    /** Regression: a still packet later in the same client-tick batch cancels rolling at once. */
    @Test
    void sameTickBatchEndingInAParkedPacketStopsImmediately() {
        GroundTelemetrySmoother smoother = new GroundTelemetrySmoother();
        smoother.accept(snapshot(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f));
        for (int tick = 0; tick < 4; tick++) {
            smoother.tick();
        }
        smoother.accept(snapshot(340f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f));
        smoother.accept(snapshot(680f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f));
        for (int tick = 0; tick < 4; tick++) {
            smoother.tick();
        }
        assertEquals(680f, smoother.wheelSpinDeg(1f), EPSILON);

        // Packet A reports rolling, packet B arrives in the same tick and reports parked.
        smoother.accept(snapshot(1020f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f));
        smoother.accept(snapshot(1020f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f));
        float stopped = smoother.wheelSpinDeg(1f);
        for (int tick = 0; tick < 40; tick++) {
            smoother.tick();
            assertEquals(stopped, smoother.wheelSpinDeg(1f), EPSILON,
                    "a parked packet in the same tick batch must cancel the rolling velocity");
        }
    }

    /** Regression: lost packets must fade the extrapolated wheel velocity out instead of spinning. */
    @Test
    void stalePacketsFadeTheWheelVelocityToZero() {
        GroundTelemetrySmoother smoother = new GroundTelemetrySmoother();
        smoother.accept(snapshot(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f));
        smoother.tick();
        smoother.tick();
        smoother.accept(snapshot(340f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f));
        float rendered = smoother.wheelSpinDeg(1f);

        for (int tick = 0; tick < GroundTelemetrySmoother.MAX_EXTRAPOLATION_TICKS; tick++) {
            smoother.tick();
            float now = smoother.wheelSpinDeg(1f);
            assertEquals(170f, now - rendered, EPSILON,
                    "inside the 300 ms window the wheel keeps cruising");
            rendered = now;
        }

        float previousStep = 170f;
        boolean faded = false;
        for (int tick = 0; tick < 40; tick++) {
            smoother.tick();
            float now = smoother.wheelSpinDeg(1f);
            float step = now - rendered;
            assertTrue(step >= 0f, "fade-out must never reverse");
            assertTrue(step <= previousStep + EPSILON, "fade-out must be monotonic");
            if (step < previousStep - EPSILON) {
                faded = true;
            }
            previousStep = step;
            rendered = now;
        }
        assertTrue(faded, "velocity must decay after MAX_EXTRAPOLATION_TICKS");

        float frozen = smoother.wheelSpinDeg(1f);
        for (int tick = 0; tick < 20; tick++) {
            smoother.tick();
            assertEquals(frozen, smoother.wheelSpinDeg(1f), EPSILON,
                    "wheel must be fully stopped after the fade-out");
        }
    }
}
