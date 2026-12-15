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
}
