package dev.flymetothemcoo.adapter262.client.input;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** P6-2 ground key reinterpretation contract. */
class GroundControlMapperTest {
    private static final float EPSILON = 1.0E-6f;

    @Test
    void wAndSpaceAreAlternateForwardThrottlesAndNeverAddUp() {
        GroundControlMapper.Controls w = GroundControlMapper.map(
                true, false, false, false, false, false);
        assertEquals(1f, w.throttle(), EPSILON);
        assertFalse(w.brake());

        GroundControlMapper.Controls space = GroundControlMapper.map(
                false, true, false, false, false, false);
        assertEquals(1f, space.throttle(), EPSILON);
        assertFalse(space.brake());

        GroundControlMapper.Controls both = GroundControlMapper.map(
                true, true, false, false, false, false);
        assertEquals(1f, both.throttle(), EPSILON,
                "W+Space is still exactly 1.0, never 2.0");
        assertFalse(both.brake());
    }

    @Test
    void sSendsReverseThrottleWithTheBrakePedalReleased() {
        GroundControlMapper.Controls reverse = GroundControlMapper.map(
                false, false, true, false, false, false);
        assertEquals(-1f, reverse.throttle(), EPSILON);
        assertFalse(reverse.brake(),
                "brake=true would stop before the solver's reverse branch could engage");
    }

    @Test
    void wPlusSIsTheEmergencyBothPedalsBrake() {
        GroundControlMapper.Controls both = GroundControlMapper.map(
                true, false, true, false, false, false);
        assertEquals(0f, both.throttle(), EPSILON);
        assertTrue(both.brake());
        GroundControlMapper.Controls bothWithSpace = GroundControlMapper.map(
                false, true, true, false, false, false);
        assertEquals(0f, bothWithSpace.throttle(), EPSILON);
        assertTrue(bothWithSpace.brake());
    }

    @Test
    void steeringKeepsTheLeftPositivePlatformConvention() {
        assertEquals(1f, GroundControlMapper.map(false, false, false, true, false, false)
                .steer(), EPSILON);
        assertEquals(-1f, GroundControlMapper.map(false, false, false, false, true, false)
                .steer(), EPSILON);
        assertEquals(0f, GroundControlMapper.map(false, false, false, true, true, false)
                .steer(), EPSILON);
    }

    @Test
    void shiftIsTheHandbrakeIndependentOfTheThrottleAxes() {
        GroundControlMapper.Controls drifting = GroundControlMapper.map(
                true, false, false, true, false, true);
        assertEquals(1f, drifting.throttle(), EPSILON);
        assertEquals(1f, drifting.steer(), EPSILON);
        assertTrue(drifting.handbrake());
        assertFalse(GroundControlMapper.map(false, false, false, false, false, false)
                .handbrake());
    }

    @Test
    void gTriggersTheHornInsteadOfLandingGearOnlyOnGroundVehicles() {
        assertTrue(GroundControlMapper.hornInsteadOfGear(true));
        assertFalse(GroundControlMapper.hornInsteadOfGear(false));
    }
}
