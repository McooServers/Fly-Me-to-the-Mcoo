package dev.flymetothemcoo.core.ia;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Locks the shared seat transform to the exact 20 Hz interpolation invariant: for a constant
 * attitude the seat offset is identical at both tick samples, so lerping the camera and the
 * aircraft leaves zero relative motion and eliminates the double-vision vibration.
 */
class SeatTransformTest {
    private static final float YAW = 35f;
    private static final float PITCH = -12f;
    private static final float ROLL = 7f;
    private static final float SEAT_X = 0.6f;
    private static final float SEAT_Y = 0.75f;
    private static final float SEAT_Z = -0.4f;
    private static final double ATTACHMENT_X = 0.0;
    private static final double ATTACHMENT_Y = 0.5;
    private static final double ATTACHMENT_Z = 0.0;

    @Test
    void yawNinetyRotatesLocalPositiveXOntoPositiveZ() {
        SeatTransform.SeatPosition seat = SeatTransform.compute(
                0, 0, 0, 90f, 0f, 0f,
                1f, 0f, 0f, 0, 0, 0);
        assertEquals(0.0, seat.x(), 1.0E-6);
        assertEquals(0.0, seat.y(), 1.0E-6);
        assertEquals(1.0, seat.z(), 1.0E-6);
    }

    @Test
    void pitchNinetyRotatesLocalPositiveYOntoPositiveZ() {
        SeatTransform.SeatPosition seat = SeatTransform.compute(
                0, 0, 0, 0f, 90f, 0f,
                0f, 1f, 0f, 0, 0, 0);
        assertEquals(0.0, seat.x(), 1.0E-6);
        assertEquals(0.0, seat.y(), 1.0E-6);
        assertEquals(1.0, seat.z(), 1.0E-6);
    }

    @Test
    void rollNinetyRotatesLocalPositiveXOntoPositiveY() {
        SeatTransform.SeatPosition seat = SeatTransform.compute(
                0, 0, 0, 0f, 0f, 90f,
                1f, 0f, 0f, 0, 0, 0);
        assertEquals(0.0, seat.x(), 1.0E-6);
        assertEquals(1.0, seat.y(), 1.0E-6);
        assertEquals(0.0, seat.z(), 1.0E-6);
    }

    @Test
    void previousAndCurrentSeatSamplesKeepTheExactRelativeOffset() {
        double p0x = 10.0;
        double p0y = 64.0;
        double p0z = -5.0;
        double p1x = 10.25;
        double p1y = 64.1;
        double p1z = -5.3;

        SeatTransform.SeatPosition previous = SeatTransform.compute(
                p0x, p0y, p0z, YAW, PITCH, ROLL,
                SEAT_X, SEAT_Y, SEAT_Z, ATTACHMENT_X, ATTACHMENT_Y, ATTACHMENT_Z);
        SeatTransform.SeatPosition current = SeatTransform.compute(
                p1x, p1y, p1z, YAW, PITCH, ROLL,
                SEAT_X, SEAT_Y, SEAT_Z, ATTACHMENT_X, ATTACHMENT_Y, ATTACHMENT_Z);

        double offsetX = previous.x() - p0x;
        double offsetY = previous.y() - p0y;
        double offsetZ = previous.z() - p0z;
        assertEquals(offsetX, current.x() - p1x, 1.0E-6);
        assertEquals(offsetY, current.y() - p1y, 1.0E-6);
        assertEquals(offsetZ, current.z() - p1z, 1.0E-6);

        for (float t = 0f; t <= 1f; t += 0.25f) {
            double lerpSeatX = previous.x() + (current.x() - previous.x()) * t;
            double lerpSeatY = previous.y() + (current.y() - previous.y()) * t;
            double lerpSeatZ = previous.z() + (current.z() - previous.z()) * t;
            double lerpProxyX = p0x + (p1x - p0x) * t;
            double lerpProxyY = p0y + (p1y - p0y) * t;
            double lerpProxyZ = p0z + (p1z - p0z) * t;
            assertEquals(offsetX, lerpSeatX - lerpProxyX, 1.0E-6,
                    "camera-relative X offset must not oscillate at t=" + t);
            assertEquals(offsetY, lerpSeatY - lerpProxyY, 1.0E-6,
                    "camera-relative Y offset must not oscillate at t=" + t);
            assertEquals(offsetZ, lerpSeatZ - lerpProxyZ, 1.0E-6,
                    "camera-relative Z offset must not oscillate at t=" + t);
        }
    }

    @Test
    void oneTickSampleIsContinuousAtTheTickBoundary() {
        SeatTransform.SeatPosition first = SeatTransform.compute(
                4.0, 70.0, 2.0, YAW, PITCH, ROLL,
                SEAT_X, SEAT_Y, SEAT_Z, ATTACHMENT_X, ATTACHMENT_Y, ATTACHMENT_Z);
        SeatTransform.SeatPosition second = SeatTransform.compute(
                4.5, 70.05, 1.5, YAW, PITCH, ROLL,
                SEAT_X, SEAT_Y, SEAT_Z, ATTACHMENT_X, ATTACHMENT_Y, ATTACHMENT_Z);

        double step = Math.sqrt(sq(first.x() - second.x()) + sq(first.y() - second.y())
                + sq(first.z() - second.z()));
        // The seat is a rigid offset: the per-tick step equals the proxy step exactly.
        double proxyStep = Math.sqrt(sq(0.5) + sq(0.05) + sq(-0.5));
        assertEquals(proxyStep, step, 1.0E-6);
        assertTrue(step < 0.75, "per-tick camera step must stay small");
    }

    private static double sq(double value) {
        return value * value;
    }
}