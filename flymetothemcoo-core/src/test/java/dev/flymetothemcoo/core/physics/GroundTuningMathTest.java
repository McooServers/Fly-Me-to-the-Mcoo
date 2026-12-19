package dev.flymetothemcoo.core.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.core.VehicleInput;
import org.junit.jupiter.api.Test;

class GroundTuningMathTest {
    @Test
    void stockReturnsBaseInstanceWithoutAllocation() {
        for (GroundProfile profile : GroundProfile.values()) {
            GroundPhysicsConfig base = GroundPhysicsConfig.defaultsFor(profile);
            assertSame(base, GroundTuningMath.apply(base, 0f, 0f, 0f, 0f, 0f));
            assertSame(base, GroundTuningMath.apply(base, Float.NaN, Float.POSITIVE_INFINITY,
                    Float.NEGATIVE_INFINITY, 0f, 0f));
        }
    }

    @Test
    void everyAxisEnforcesZeroSumTradeOffAcrossAllProfiles() {
        for (GroundProfile profile : GroundProfile.values()) {
            GroundPhysicsConfig base = GroundPhysicsConfig.defaultsFor(profile);

            // Short gears: higher accel, lower top speed; tall gears: inverse.
            GroundPhysicsConfig shortGear = GroundTuningMath.apply(base, -1f, 0f, 0f, 0f, 0f);
            GroundPhysicsConfig tallGear = GroundTuningMath.apply(base, 1f, 0f, 0f, 0f, 0f);
            assertTrue(shortGear.acceleration() > base.acceleration()
                    && shortGear.maxForwardSpeed() < base.maxForwardSpeed());
            assertTrue(tallGear.maxForwardSpeed() > base.maxForwardSpeed()
                    && tallGear.acceleration() < base.acceleration());

            // Drift balance: race (-1) raises grip & lowers yaw gain; drift (+1) reverses it.
            GroundPhysicsConfig race = GroundTuningMath.apply(base, 0f, -1f, 0f, 0f, 0f);
            GroundPhysicsConfig drift = GroundTuningMath.apply(base, 0f, 1f, 0f, 0f, 0f);
            assertTrue(race.grip() >= base.grip() && race.driftGrip() > base.driftGrip()
                    && race.driftYawGain() < base.driftYawGain());
            assertTrue(drift.grip() < base.grip() && drift.driftGrip() < base.driftGrip()
                    && drift.driftYawGain() > base.driftYawGain());

            // Brake bias: stable (-1) raises foot brake & softens handbrake; sharp (+1) reverses it.
            GroundPhysicsConfig stableBrake = GroundTuningMath.apply(base, 0f, 0f, -1f, 0f, 0f);
            GroundPhysicsConfig sharpHand = GroundTuningMath.apply(base, 0f, 0f, 1f, 0f, 0f);
            assertTrue(stableBrake.braking() > base.braking()
                    && stableBrake.handbrakeDecel() < base.handbrakeDecel());
            assertTrue(sharpHand.handbrakeDecel() > base.handbrakeDecel()
                    && sharpHand.braking() < base.braking());

            // Suspension: soft (-1) softens springs & raises pitch/roll; stiff (+1) tightens & flattens.
            GroundPhysicsConfig soft = GroundTuningMath.apply(base, 0f, 0f, 0f, -1f, 0f);
            GroundPhysicsConfig stiff = GroundTuningMath.apply(base, 0f, 0f, 0f, 1f, 0f);
            assertTrue(soft.suspensionStiffness() < base.suspensionStiffness()
                    && soft.bodyRollFactor() > base.bodyRollFactor());
            assertTrue(stiff.suspensionStiffness() >= base.suspensionStiffness()
                    && stiff.bodyRollFactor() < base.bodyRollFactor());

            // Steering ratio: highway (-1) lowers max rate & increases high-speed attenuation; agile (+1) reverses it.
            GroundPhysicsConfig highway = GroundTuningMath.apply(base, 0f, 0f, 0f, 0f, -1f);
            GroundPhysicsConfig agile = GroundTuningMath.apply(base, 0f, 0f, 0f, 0f, 1f);
            assertTrue(highway.turnRateMax() < base.turnRateMax()
                    && highway.turnRateHighSpeedFactor() > base.turnRateHighSpeedFactor()
                    && highway.steeringSmoothing() < base.steeringSmoothing());
            assertTrue(agile.turnRateMax() > base.turnRateMax()
                    && agile.turnRateHighSpeedFactor() < base.turnRateHighSpeedFactor()
                    && agile.steeringSmoothing() > base.steeringSmoothing());
        }
    }

    @Test
    void solverAppliesTuningAndClearsOnControlLoss() {
        GroundPhysicsConfig base = GroundPhysicsConfig.defaultsFor(GroundProfile.STREET);
        GroundPhysicsSolver shortSolver = new GroundPhysicsSolver(base, 0, 64, 0, 0);
        GroundPhysicsSolver tallSolver = new GroundPhysicsSolver(base, 0, 64, 0, 0);
        shortSolver.setTuning(-1f, 0f, 0f, 0f, 0f);
        tallSolver.setTuning(1f, 0f, 0f, 0f, 0f);

        // Short gear launches faster in the first second.
        for (int i = 0; i < 20; i++) {
            var input = new VehiclePhysicsInput(new VehicleInput(i, 1f, 0f, 0f, false),
                    true, false, 64.0, false);
            shortSolver.step(input);
            tallSolver.step(input);
        }
        assertTrue(shortSolver.groundState().forwardSpeedMps() > tallSolver.groundState().forwardSpeedMps(),
                "short gear accelerates faster off the line");

        // Tall gear reaches higher steady top speed.
        for (int i = 20; i < 260; i++) {
            var input = new VehiclePhysicsInput(new VehicleInput(i, 1f, 0f, 0f, false),
                    true, false, 64.0, false);
            shortSolver.step(input);
            tallSolver.step(input);
        }
        assertTrue(tallSolver.groundState().forwardSpeedMps() > shortSolver.groundState().forwardSpeedMps(),
                "tall gear reaches higher top speed");

        // Losing pilot control restores stock config automatically.
        tallSolver.step(new VehiclePhysicsInput(VehicleInput.idle(260), false, false, 64.0, false));
        assertSame(base, tallSolver.effectiveConfig());
        assertEquals(base.maxForwardSpeed(), tallSolver.effectiveConfig().maxForwardSpeed(), 1e-5f);
    }
}
