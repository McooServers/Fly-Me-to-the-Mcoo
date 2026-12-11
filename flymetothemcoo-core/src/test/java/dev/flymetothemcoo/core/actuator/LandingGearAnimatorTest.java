package dev.flymetothemcoo.core.actuator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LandingGearAnimatorTest {
    private static final float EPSILON = 1.0E-4f;

    @Test
    void snapUsesTheAuthoritativeSettledPose() {
        LandingGearAnimator.State state = new LandingGearAnimator.State();
        state.snap(true);
        assertEquals(0f, state.gear, EPSILON);
        assertEquals(0f, state.hatch, EPSILON);
        assertFalse(state.moving);

        state.snap(false);
        assertEquals(1f, state.gear, EPSILON);
        assertEquals(1f, state.hatch, EPSILON);
        assertFalse(state.moving);
    }

    @Test
    void retractionClosesHatchOnlyAfterTheGearIsFullyFolded() {
        LandingGearAnimator.State state = new LandingGearAnimator.State();
        state.snap(true);

        state.advance(false, 0.5f);
        assertEquals(0.5f, state.gear, EPSILON);
        assertEquals(0f, state.hatch, EPSILON);
        assertTrue(state.moving);

        state.advance(false, 0.5f);
        assertEquals(1f, state.gear, EPSILON);
        assertEquals(0f, state.hatch, EPSILON, "hatch waits for the gear");
        assertTrue(state.moving);

        state.advance(false, 0.5f);
        assertEquals(1f, state.gear, EPSILON);
        assertEquals(0.5f, state.hatch, EPSILON);
        assertTrue(state.moving);

        state.advance(false, 0.5f);
        assertEquals(1f, state.hatch, EPSILON);
        assertFalse(state.moving);
    }

    @Test
    void extensionOpensHatchOnlyAfterItIsFullyClosed() {
        LandingGearAnimator.State state = new LandingGearAnimator.State();
        state.snap(false);

        state.advance(true, 0.5f);
        assertEquals(1f, state.gear, EPSILON);
        assertEquals(0.5f, state.hatch, EPSILON);
        assertTrue(state.moving);

        state.advance(true, 0.5f);
        assertEquals(1f, state.gear, EPSILON);
        assertEquals(0f, state.hatch, EPSILON, "hatch finishes before the gear moves");
        assertTrue(state.moving);

        state.advance(true, 0.5f);
        assertEquals(0.5f, state.gear, EPSILON);
        assertEquals(0f, state.hatch, EPSILON);
        assertTrue(state.moving);

        state.advance(true, 0.5f);
        assertEquals(0f, state.gear, EPSILON);
        assertFalse(state.moving);
    }

    @Test
    void stepIsClampedToTheTarget() {
        LandingGearAnimator.State state = new LandingGearAnimator.State();
        state.snap(true);
        state.advance(false, 10f);
        assertEquals(1f, state.gear, EPSILON);
        assertEquals(0f, state.hatch, EPSILON, "stage two waits for the next tick");
        assertTrue(state.moving);
        state.advance(false, 10f);
        assertEquals(1f, state.gear, EPSILON);
        assertEquals(1f, state.hatch, EPSILON);
        assertFalse(state.moving);
    }

    @Test
    void doorProgressApproachesBothDirections() {
        float opening = 0f;
        for (int i = 0; i < 5; i++) {
            opening = DoorAnimator.approach(opening, true, 10);
        }
        assertEquals(0.5f, opening, EPSILON);
        float closing = DoorAnimator.approach(opening, false, 10);
        assertEquals(0.4f, closing, EPSILON);
        assertEquals(DoorAnimator.OPENING, DoorAnimator.directionChange(false, true, true));
        assertEquals(DoorAnimator.CLOSING, DoorAnimator.directionChange(true, false, true));
        assertEquals(DoorAnimator.NONE, DoorAnimator.directionChange(false, true, false));
        assertEquals(DoorAnimator.NONE, DoorAnimator.directionChange(true, true, true));
    }
}