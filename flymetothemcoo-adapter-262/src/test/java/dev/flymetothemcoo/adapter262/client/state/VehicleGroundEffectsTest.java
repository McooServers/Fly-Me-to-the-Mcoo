package dev.flymetothemcoo.adapter262.client.state;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Pure geometry helpers for the vanilla ground dust/smoke emitters (P6-2). */
class VehicleGroundEffectsTest {
    private static final float EPSILON = 1.0E-5f;

    @Test
    void rearWheelOffsetsAreSymmetricAndBehindTheVehicle() {
        float[] offsets = VehicleGroundEffectsController.rearWheelOffsets(2.0f);
        assertEquals(2, offsets.length);
        assertEquals(0.64f, offsets[0], EPSILON, "track half-width follows the hitbox width");
        assertTrue(offsets[1] < 0f, "the rear of a +Z-facing vehicle is negative Z");
        assertEquals(-0.9f, offsets[1], EPSILON);
    }

    @Test
    void invalidWidthFallsBackToTheDefaultGroundHitbox() {
        float[] nan = VehicleGroundEffectsController.rearWheelOffsets(Float.NaN);
        float[] zero = VehicleGroundEffectsController.rearWheelOffsets(0f);
        assertEquals(0.384f, nan[0], EPSILON);
        assertEquals(-0.54f, nan[1], EPSILON);
        assertEquals(nan[0], zero[0], EPSILON);
        assertEquals(nan[1], zero[1], EPSILON);
    }

    @Test
    void offsetsStayInsideAReasonableTyreFootprint() {
        for (float width : new float[] {0.8f, 1.2f, 2.5f, 4.0f, 8.0f}) {
            float[] offsets = VehicleGroundEffectsController.rearWheelOffsets(width);
            assertTrue(offsets[0] >= 0.28f, "never collapse both tyres to the centreline");
            assertTrue(offsets[1] <= -0.5f, "dust/smoke must originate behind the vehicle");
        }
    }
}
