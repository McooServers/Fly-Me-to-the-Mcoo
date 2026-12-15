package dev.flymetothemcoo.core.ia;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Regression coverage for the "engine start plays on every W tap" ground audio bug. */
class GroundEngineSoundStateTest {
    private static final float MOVING = 5.0f;

    @Test
    void coldStartFiresExactlyOnceWhenLeavingStandstill() {
        GroundEngineSoundState state = new GroundEngineSoundState();
        assertTrue(state.tick(true, true, true, 0f), "stationary first throttle must start");
        assertFalse(state.tick(true, true, true, 0.1f), "still stationary, engine already running");
        assertFalse(state.tick(true, true, true, MOVING), "driving must not retrigger");
        assertTrue(state.running());
    }

    @Test
    void tappingThrottleWhileDrivingNeverRetriggers() {
        GroundEngineSoundState state = new GroundEngineSoundState();
        assertTrue(state.tick(true, true, true, 0f));
        for (int tick = 0; tick < 200; tick++) {
            float speed = 1f + tick * 0.05f;
            assertFalse(state.tick(true, true, tick % 4 == 0, speed),
                    "throttle taps while moving must stay silent, tick=" + tick);
        }
    }

    @Test
    void stoppingAndReapplyingThrottleWithinTheGraceWindowIsSilent() {
        GroundEngineSoundState state = new GroundEngineSoundState();
        assertTrue(state.tick(true, true, true, 0f));
        // Decelerate to a full stop, then release the throttle for two seconds.
        assertFalse(state.tick(true, true, false, 3.0f));
        for (int tick = 0; tick < 40; tick++) {
            assertFalse(state.tick(true, true, false, 0f));
        }
        assertTrue(state.running(), "two seconds of idle must not shut the engine off");
        assertFalse(state.tick(true, true, true, 0f),
                "re-applying throttle inside the grace window must not replay the start cue");
        assertTrue(state.running());
    }

    @Test
    void afterThreeSecondsOfIdleTheNextThrottleIsAColdStart() {
        GroundEngineSoundState state = new GroundEngineSoundState();
        assertTrue(state.tick(true, true, true, 0f));
        int fired = 0;
        for (int tick = 0; tick < GroundEngineSoundState.IDLE_SHUTDOWN_TICKS; tick++) {
            if (state.tick(true, true, false, 0f)) {
                fired++;
            }
        }
        assertFalse(state.running(), "engine must shut off after the idle window");
        assertTrue(state.tick(true, true, true, 0f), "a new cold start must play once");
        assertFalse(state.tick(true, true, true, 0f));
        assertTrue(fired == 0);
    }

    @Test
    void dismountingOrLosingPowerShutsTheEngineOffImmediately() {
        GroundEngineSoundState state = new GroundEngineSoundState();
        assertTrue(state.tick(true, true, true, 0f));
        assertFalse(state.tick(false, true, true, 0f));
        assertFalse(state.running(), "no driver means no running engine");
        assertTrue(state.tick(true, true, true, 0f), "remounting and driving starts again");

        assertFalse(state.tick(true, false, true, MOVING));
        assertFalse(state.running(), "an unpowered vehicle cannot keep the engine running");
    }

    @Test
    void nonFiniteSpeedIsTreatedAsStationary() {
        GroundEngineSoundState state = new GroundEngineSoundState();
        assertTrue(state.tick(true, true, true, Float.NaN));
        assertFalse(state.tick(true, true, true, Float.POSITIVE_INFINITY));
    }
}