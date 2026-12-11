package dev.flymetothemcoo.core.input;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class MouseSteeringTest {
    @Test
    void defaultDeadzoneRemovesTremorWithoutAnyVisibleMinimumStep() {
        assertEquals(0.0f, MouseSteering.axisInput(0.9f, 0.005f, 180.0f, 3.5f, 1.0f, 0.0f));
        assertEquals(0.0f, MouseSteering.axisInput(-0.9f, 0.005f, 180.0f, 3.5f, 1.0f, 0.0f));

        float input = MouseSteering.axisInput(1.0f, 0.005f, 180.0f, 3.5f, 1.0f, 0.0f);
        assertEquals(0.05f, input, 0.002f);
        float yawStep = MouseSteering.yawStepDegrees(input, 3.5f);
        assertTrue(yawStep > 0.0f && yawStep < 0.5f,
                "a 1 degree error must be a sub-half-degree per-tick yaw step, got " + yawStep);
    }

    @Test
    void responseIsContinuousAndLinearOutsideTheDeadzone() {
        float previous = Float.NaN;
        for (int i = 0; i <= 1900; i++) {
            float error = 1.0f + i * 0.01f;
            float input = MouseSteering.axisInput(error, 0.005f, 180.0f, 3.5f, 1.0f, 0.0f);
            if (Float.isNaN(previous)) {
                previous = input;
                continue;
            }
            assertTrue(input >= previous, "steering response must be monotonic at error=" + error);
            assertTrue(input - previous < 0.001f,
                    "response must have no quantization step, jump=" + (input - previous));
            previous = input;
        }
    }

    @Test
    void fullDeflectionReachedAtTheConfiguredSpanAndFeedForwardCancelsExistingInput() {
        assertEquals(1.0f, MouseSteering.axisInput(20.0f, 0.005f, 180.0f, 3.5f, 1.0f, 0.0f),
                1.0E-6f);
        assertEquals(-1.0f, MouseSteering.axisInput(-40.0f, 0.005f, 180.0f, 3.5f, 1.0f, 0.0f),
                1.0E-6f);
        assertEquals(0.0f,
                MouseSteering.axisInput(1.0f, 0.005f, 180.0f, 1.0f, 1.0f,
                        Math.max(-1.0f, Math.min(1.0f, 1.0f / (1.0f * 8.0f)))),
                0.002f);
    }

    @Test
    void pitchUsesNinetyDegreeSpanAndRejectsNonFiniteErrors() {
        float input = MouseSteering.axisInput(1.0f, 0.005f, 90.0f, 3.5f, 1.0f, 0.0f);
        assertEquals(0.05f, input, 0.002f);
        assertEquals(0.0f, MouseSteering.axisInput(Float.NaN, 0.005f, 90.0f, 3.5f, 1.0f, 0f));
        assertEquals(0.0f, MouseSteering.axisInput(0.4f, 0.005f, 90.0f, 3.5f, 1.0f, 0f));
    }
}