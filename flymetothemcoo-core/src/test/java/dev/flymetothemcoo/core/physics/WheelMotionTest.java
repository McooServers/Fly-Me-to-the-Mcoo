package dev.flymetothemcoo.core.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Direct contract tests for the shared front-axle Ackermann integration. */
class WheelMotionTest {
    private static final double BASE = 2.5;
    private static final double MAX_RATE = 30;

    @Test
    void stoppedVehicleDoesNotMoveOrRotate() {
        WheelMotion motion = new WheelMotion();
        assertEquals(0.0, motion.roll(37, 0, 40, BASE, 0.3, -0.2, MAX_RATE), 1.0E-12);
        assertEquals(37.0, motion.yaw, 1.0E-6);
        assertEquals(0.0, motion.dx, 1.0E-12);
        assertEquals(0.0, motion.dz, 1.0E-12);
        assertEquals(0.0, motion.vx, 1.0E-12);
        assertEquals(0.0, motion.vz, 1.0E-12);
    }

    @Test
    void forwardAndReverseTravelAreMirrored() {
        WheelMotion forward = new WheelMotion();
        WheelMotion reverse = new WheelMotion();
        assertEquals(0.0, forward.roll(0, 0.01, 0, BASE, 0, 0, MAX_RATE), 1.0E-12);
        assertEquals(0.0, reverse.roll(0, -0.01, 0, BASE, 0, 0, MAX_RATE), 1.0E-12);
        assertEquals(0.01, forward.dz, 1.0E-12);
        assertEquals(-0.01, reverse.dz, 1.0E-12);
        assertEquals(0.0, forward.dx, 1.0E-12);
        assertEquals(0.0, reverse.dx, 1.0E-12);
        assertEquals(0.01, forward.vz, 1.0E-12);
        assertEquals(-0.01, reverse.vz, 1.0E-12);
        assertEquals(0.0, forward.vx, 1.0E-12);
        assertEquals(0.0, reverse.vx, 1.0E-12);
    }

    @Test
    void tinySteerProducesTinyWellFormedAckermannResponse() {
        WheelMotion motion = new WheelMotion();
        double rate = motion.roll(0, 0.01, 0.0001, BASE, 0, 0, MAX_RATE);
        double expected = Math.toDegrees(0.01 * Math.tan(Math.toRadians(0.0001)) / BASE) * 20;
        assertEquals(expected, rate, 1.0E-9);
        assertTrue(rate > 0 && rate < 1.0E-4,
                "a tiny steer must stay a tiny rate instead of snapping or vanishing");
        assertTrue(motion.dx < 0, "positive yaw turns towards world -X at heading zero");
        assertEquals(0.01, motion.dz, 1.0E-5);
    }

    @Test
    void lowSpeedFollowsExactAckermannArc() {
        for (double steer : new double[] {40, 20}) {
            WheelMotion motion = new WheelMotion();
            double travel = 0.01;
            double rate = motion.roll(0, travel, steer, BASE, 0, 0, MAX_RATE);
            double expectedRate = Math.toDegrees(
                    travel * Math.tan(Math.toRadians(steer)) / BASE) * 20;
            assertEquals(expectedRate, rate, 1.0E-9);
            assertEquals(expectedRate / 20, motion.yaw, 1.0E-7,
                    "per-tick heading change must equal the exact Ackermann angle");
            assertEquals(travel, Math.hypot(motion.dx, motion.dz), 1.0E-7,
                    "the arc chord must preserve the commanded travel");
            assertTrue(motion.dx < 0 && motion.dz > 0);
            assertTrue(motion.vx < 0 && motion.vz > 0);
        }
    }

    @Test
    void highSpeedRateClampsAtMaxRateAndStaysMonotonic() {
        double previous = -1;
        for (double steer : new double[] {0, 2, 5, 10, 20, 35, 40}) {
            WheelMotion motion = new WheelMotion();
            double rate = motion.roll(0, 1.0, steer, BASE, 0, 0, MAX_RATE);
            assertTrue(rate >= previous, "rate must grow monotonically with steer");
            assertTrue(rate <= MAX_RATE);
            previous = rate;
        }
        assertEquals(MAX_RATE, previous, 1.0E-9);
        assertEquals(-MAX_RATE,
                new WheelMotion().roll(0, 1.0, -40, BASE, 0, 0, MAX_RATE), 1.0E-9);
        assertEquals(-MAX_RATE / 2,
                new WheelMotion().roll(0, 1.0, -40, BASE, 0, 0, MAX_RATE / 2), 1.0E-9);
    }
}
