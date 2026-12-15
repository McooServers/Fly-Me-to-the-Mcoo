package dev.flymetothemcoo.core.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * P6-14 soft-suspension contract: wheel springs absorb a vertical snap and rebound without
 * diverging, OFFROAD is softest, STREET is balanced and RACE is stiff, and the terrain attitude
 * spring settles on its target with no visible overshoot.
 */
class GroundSuspensionDynamicsTest {

    @Test
    void offroadWheelSpringAbsorbsAStepThenReboundsWithoutDiverging() {
        GroundPhysicsConfig config = GroundPhysicsConfig.defaultsFor(GroundProfile.OFFROAD);
        GroundSuspensionDynamics dynamics = new GroundSuspensionDynamics(config);
        double[] heights = {64.0, 64.0, 64.0, 64.0};
        dynamics.seed(heights, 64.0, config.wheelPositions());

        // The authoritative feet snap up one block while the four wheels still sample the old
        // ground: the springs must visibly compress, never beyond their authored travel.
        double lowest = 0.0;
        for (int tick = 0; tick < 6; tick++) {
            dynamics.applyVerticalImpulse(0.0);
            dynamics.updateWheels(heights, 65.0, config.wheelPositions());
            lowest = Math.min(lowest, dynamics.offset(0));
            assertTrue(dynamics.offset(0) >= -dynamics.travel() - 1.0E-6,
                    "spring must stay inside travel, tick=" + tick + " offset="
                            + dynamics.offset(0));
        }
        assertTrue(lowest < -0.10,
                "a 1.0 step must visibly compress the offroad spring, lowest=" + lowest);

        // The wheels reach the step top: the spring must rebound smoothly and settle at zero.
        for (int tick = 0; tick < 40; tick++) {
            dynamics.updateWheels(new double[] {65.0, 65.0, 65.0, 65.0}, 65.0,
                    config.wheelPositions());
            assertTrue(Math.abs(dynamics.offset(0)) <= dynamics.travel() + 1.0E-6,
                    "spring must never diverge, tick=" + tick);
        }
        assertEquals(0.0, dynamics.offset(0), 0.01,
                "the offroad spring must settle back to its neutral travel");
    }

    @Test
    void offroadIsSofterAndHasMoreTravelThanRaceWhileStreetIsInBetween() {
        double offroadPeakRatio = peakStepRatio(GroundProfile.OFFROAD);
        double streetPeakRatio = peakStepRatio(GroundProfile.STREET);
        double racePeakRatio = peakStepRatio(GroundProfile.RACE);
        assertTrue(offroadPeakRatio < streetPeakRatio - 0.02,
                "OFFROAD must move a smaller fraction of its travel per tick than STREET: "
                        + offroadPeakRatio + " vs " + streetPeakRatio);
        assertTrue(streetPeakRatio < racePeakRatio - 0.02,
                "STREET must move a smaller fraction of its travel per tick than RACE: "
                        + streetPeakRatio + " vs " + racePeakRatio);
        assertTrue(GroundPhysicsConfig.defaultsFor(GroundProfile.OFFROAD).suspensionTravel()
                        > GroundPhysicsConfig.defaultsFor(GroundProfile.STREET).suspensionTravel(),
                "OFFROAD must keep the longest suspension travel");
        assertTrue(GroundPhysicsConfig.defaultsFor(GroundProfile.STREET).suspensionTravel()
                        > GroundPhysicsConfig.defaultsFor(GroundProfile.RACE).suspensionTravel(),
                "STREET travel must stay ahead of RACE");
    }

    @Test
    void terrainAttitudeSpringSettlesWithoutOvershootOrDivergence() {
        GroundPhysicsConfig config = GroundPhysicsConfig.defaultsFor(GroundProfile.OFFROAD);
        GroundSuspensionDynamics dynamics = new GroundSuspensionDynamics(config);
        float highest = 0f;
        float previous = 0f;
        for (int tick = 0; tick < 40; tick++) {
            dynamics.updateAttitude(10.0, 0.0, config.maxPitchDeg(), config.maxRollDeg());
            float pitch = dynamics.pitchDeg();
            assertTrue(pitch >= previous - 0.05f,
                    "the filter must not oscillate backwards, tick=" + tick + " pitch=" + pitch);
            assertTrue(pitch - previous <= GroundSuspensionDynamics.MAX_ATTITUDE_STEP_DEG + 1.0E-4f,
                    "the 7 deg/tick hard cap must hold, tick=" + tick);
            previous = pitch;
            highest = Math.max(highest, pitch);
        }
        assertEquals(10.0, dynamics.pitchDeg(), 0.15,
                "the attitude spring must settle on the sampled slope");
        assertTrue(highest <= 10.3, "no visible overshoot, highest=" + highest);
    }

    @Test
    void ordinarySettlingBelowTheDeadbandNeverHitsTheSprings() {
        GroundPhysicsConfig config = GroundPhysicsConfig.defaultsFor(GroundProfile.OFFROAD);
        GroundSuspensionDynamics dynamics = new GroundSuspensionDynamics(config);
        double[] flat = {64.0, 64.0, 64.0, 64.0};
        dynamics.seed(flat, 64.0, config.wheelPositions());
        dynamics.applyVerticalImpulse(0.03);
        dynamics.updateWheels(flat, 64.0, config.wheelPositions());
        assertEquals(0.0, dynamics.offset(0), 1.0E-9,
                "a 3 cm settling motion must not play a suspension impulse");
    }

    /** Largest per-tick spring movement, normalized to the profile's own travel. */
    private static double peakStepRatio(GroundProfile profile) {
        GroundPhysicsConfig config = GroundPhysicsConfig.defaultsFor(profile);
        GroundSuspensionDynamics dynamics = new GroundSuspensionDynamics(config);
        double[] ground = new double[GroundSuspensionDynamics.WHEEL_COUNT];
        double[] step = new double[GroundSuspensionDynamics.WHEEL_COUNT];
        for (int index = 0; index < GroundSuspensionDynamics.WHEEL_COUNT; index++) {
            ground[index] = 64.0;
            step[index] = 65.0;
        }
        dynamics.seed(ground, 64.0, config.wheelPositions());
        double previous = dynamics.offset(0);
        double peak = 0.0;
        for (int tick = 0; tick < 10; tick++) {
            dynamics.updateWheels(step, 64.0, config.wheelPositions());
            double offset = dynamics.offset(0);
            peak = Math.max(peak, Math.abs(offset - previous));
            assertTrue(Math.abs(offset) <= dynamics.travel() + 1.0E-6,
                    profile + " spring must stay inside travel, tick=" + tick);
            previous = offset;
        }
        return peak / Math.max(0.001, dynamics.travel());
    }
}