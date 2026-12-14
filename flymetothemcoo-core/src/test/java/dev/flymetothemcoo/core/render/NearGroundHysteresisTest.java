package dev.flymetothemcoo.core.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class NearGroundHysteresisTest {
    private static final float EPSILON = 1.0E-4f;

    @Test
    void defaultsMatchTheAglLightingBands() {
        assertEquals(15f, NearGroundHysteresis.DEFAULT_ENTER_DISTANCE, EPSILON);
        assertEquals(20f, NearGroundHysteresis.DEFAULT_EXIT_DISTANCE, EPSILON);
        assertEquals(10, NearGroundHysteresis.DEFAULT_HOLD_TICKS);
    }

    @Test
    void entersBelowFifteenAndExitsOnlyAfterTenTicksAboveTwenty() {
        NearGroundHysteresis hysteresis = new NearGroundHysteresis();
        assertFalse(hysteresis.update(15.0f), "the boundary itself does not enter the band");
        assertTrue(hysteresis.update(14.99f), "below 15 blocks turns on immediately");
        assertTrue(hysteresis.update(17.0f), "inside the 15..20 band keeps the state");
        assertTrue(hysteresis.update(20.0f), "the exit boundary itself stays in the band");
        for (int tick = 0; tick < 9; tick++) {
            assertTrue(hysteresis.update(20.01f), "exit needs ten continuous ticks");
        }
        assertFalse(hysteresis.update(20.01f), "the tenth tick above 20 turns the band off");
    }

    @Test
    void returningIntoTheBandCancelsTheExitCountdown() {
        NearGroundHysteresis hysteresis = new NearGroundHysteresis();
        assertTrue(hysteresis.update(10f));
        for (int tick = 0; tick < 9; tick++) {
            hysteresis.update(30f);
        }
        assertTrue(hysteresis.update(17f), "dropping into the band cancels the countdown");
        assertTrue(hysteresis.update(30f));
        assertTrue(hysteresis.update(30f), "the countdown restarts from zero after cancellation");
    }

    @Test
    void nonFiniteProbesKeepTheCurrentStateAndResetClearsIt() {
        NearGroundHysteresis hysteresis = new NearGroundHysteresis();
        assertTrue(hysteresis.update(0f));
        assertTrue(hysteresis.update(Float.NaN), "a missing probe must not flip the lamps");
        hysteresis.reset();
        assertFalse(hysteresis.nearGround());
    }

    @Test
    void customThresholdsControlEnterExitAndHold() {
        NearGroundHysteresis hysteresis = new NearGroundHysteresis(5f, 10f, 2);
        assertTrue(hysteresis.update(4.9f), "custom enter distance is 5");
        assertTrue(hysteresis.update(10.0f), "the custom exit boundary stays in the band");
        assertTrue(hysteresis.update(10.1f), "the first tick above exit starts the countdown");
        assertFalse(hysteresis.update(10.1f), "the second tick completes the custom hold");
    }
}