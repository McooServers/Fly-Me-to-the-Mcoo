package dev.flymetothemcoo.core.input;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class MouseSteeringTest {
    @Test
    void largeAimOffsetReturnsOnEitherSideWithoutSnapping() {
        for (float direction : new float[] {-1f, 1f}) {
            float error = direction * 135f;
            for (int frame = 0; frame < 450; frame++) {
                float step = MouseSteering.aimReturnStep(error, direction, frame / 60.0, 1.0 / 60.0);
                assertTrue(Math.abs(step) <= Math.abs(error));
                error -= step;
            }
            assertEquals(0f, error);
        }
    }

    @Test
    void returnRampsFromZeroToTwentyFourDegreesPerSecondOverOneSecond() {
        float previous = 0f;
        for (int frame = 0; frame < 20; frame++) {
            float step = MouseSteering.aimReturnStep(135f, 1f, frame / 20.0, 1.0 / 20.0);
            if (frame == 0) {
                assertEquals(0.003f, step, 0.0001f);
            }
            assertTrue(step > previous && step < 1.2f);
            previous = step;
        }
        assertEquals(0.6f, MouseSteering.aimReturnStep(135f, 1f, 0.475, 0.05), 0.0001f);
        assertEquals(1.2f, MouseSteering.aimReturnStep(135f, 1f, 1.0, 0.05));
        assertEquals(1.2f, MouseSteering.aimReturnStep(135f, 1f, 3.0, 0.05));
        assertEquals(6f * (1f - (float) Math.exp(-0.2)),
                MouseSteering.aimReturnStep(6f, 1f, 1.0, 0.05), 0.001f);
    }

    @Test
    void returnDoesNotPullTheVehicleBackAfterCrossingCenter() {
        assertEquals(-0.35f, MouseSteering.aimReturnStep(-0.35f, 1f, 1.0, 1.0 / 60.0));
        assertEquals(-0.4f, MouseSteering.aimReturnStep(-178f, 1f, 1.0, 1.0 / 60.0));
        assertEquals(0.35f, MouseSteering.aimReturnStep(0.35f, 0f, 1.0, 1.0 / 60.0));
        assertEquals(0.04f, MouseSteering.aimReturnStep(0.04f, 1f, 0.0, 1.0 / 60.0));
        assertEquals(0f, MouseSteering.aimReturnStep(90f, 1f, 0.0, 0.0));
    }

    @Test
    void returnUsesElapsedTimeRatherThanFrameCount() {
        float slow = 5f;
        float fast = slow;
        for (int frame = 0; frame < 36; frame++) {
            slow -= MouseSteering.aimReturnStep(slow, 1f, frame / 30.0, 1.0 / 30.0);
        }
        for (int frame = 0; frame < 144; frame++) {
            fast -= MouseSteering.aimReturnStep(fast, 1f, frame / 120.0, 1.0 / 120.0);
        }
        assertEquals(slow, fast, 1e-5f);
        assertEquals(5f * (float) Math.exp(-2.8), slow, 1e-5f);
    }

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