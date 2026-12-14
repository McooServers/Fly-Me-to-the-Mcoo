package dev.flymetothemcoo.core.render;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class StickAnimationMappingTest {
    private static final float EPSILON = 1.0E-4f;

    @Test
    void neutralInputKeepsEveryStickVariableAtZero() {
        assertEquals(0f, StickAnimationMapping.leverStick(0f), EPSILON);
        assertEquals(0f, StickAnimationMapping.leverStickZ(0f), EPSILON);
        assertEquals(0f, StickAnimationMapping.stick(0f), EPSILON);
        assertEquals(0f, StickAnimationMapping.stickAnimation(0f), EPSILON);
    }

    @Test
    void longitudinalAxisDrivesLeverStickOnly() {
        assertEquals(1f, StickAnimationMapping.leverStick(1f), EPSILON,
                "push/nose-down tilts the lever forward");
        assertEquals(-1f, StickAnimationMapping.leverStick(-1f), EPSILON,
                "pull/nose-up tilts the lever backward");
        assertEquals(0.5f, StickAnimationMapping.leverStick(0.5f), EPSILON);
        assertEquals(0f, StickAnimationMapping.leverStickZ(0f), EPSILON);
    }

    @Test
    void lateralAxisDrivesLeverStickZStickAndStickAnimation() {
        for (float lateral : new float[] {-1f, -0.5f, 0.5f, 1f}) {
            assertEquals(lateral, StickAnimationMapping.leverStickZ(lateral), EPSILON,
                    "lever_stick_z must stay symmetric instead of using an asymmetric clamp");
            assertEquals(lateral, StickAnimationMapping.stick(lateral), EPSILON);
            assertEquals(lateral, StickAnimationMapping.stickAnimation(lateral), EPSILON);
        }
    }

    @Test
    void leftAndRightInputsAreMirrored() {
        assertEquals(-StickAnimationMapping.leverStickZ(1f),
                StickAnimationMapping.leverStickZ(-1f), EPSILON,
                "left and right sticks are exact mirrors");
        assertEquals(-StickAnimationMapping.leverStick(1f),
                StickAnimationMapping.leverStick(-1f), EPSILON);
    }

    @Test
    void inputsOutsideTheUnitRangeAndNaNStayBounded() {
        assertEquals(1f, StickAnimationMapping.leverStick(4f), EPSILON);
        assertEquals(-1f, StickAnimationMapping.leverStickZ(-4f), EPSILON);
        assertEquals(0f, StickAnimationMapping.stick(Float.NaN), EPSILON);
        assertEquals(0f, StickAnimationMapping.stickAnimation(Float.POSITIVE_INFINITY), EPSILON);
    }
}