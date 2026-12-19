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

            // Drift balance: lower end raises grip & lowers yaw gain; upper end reverses it.
            GroundPhysicsConfig race = GroundTuningMath.apply(base, 0f, -1f, 0f, 0f, 0f);
            GroundPhysicsConfig drift = GroundTuningMath.apply(base, 0f, 1f, 0f, 0f, 0f);
            assertTrue(race.grip() > drift.grip() && race.driftGrip() > drift.driftGrip()
                    && race.driftYawGain() < drift.driftYawGain());

            // Brake bias: lower end raises foot brake & softens handbrake; upper end reverses it.
            GroundPhysicsConfig stableBrake = GroundTuningMath.apply(base, 0f, 0f, -1f, 0f, 0f);
            GroundPhysicsConfig sharpHand = GroundTuningMath.apply(base, 0f, 0f, 1f, 0f, 0f);
            assertTrue(stableBrake.braking() > sharpHand.braking()
                    && stableBrake.handbrakeDecel() < sharpHand.handbrakeDecel());

            // Suspension: lower end softens springs & raises roll; upper end tightens & flattens.
            GroundPhysicsConfig soft = GroundTuningMath.apply(base, 0f, 0f, 0f, -1f, 0f);
            GroundPhysicsConfig stiff = GroundTuningMath.apply(base, 0f, 0f, 0f, 1f, 0f);
            assertTrue(soft.suspensionStiffness() <= stiff.suspensionStiffness()
                    && soft.bodyRollFactor() > stiff.bodyRollFactor());

            // Steering ratio: lower end calms high-speed steering; upper end sharpens response.
            GroundPhysicsConfig highway = GroundTuningMath.apply(base, 0f, 0f, 0f, 0f, -1f);
            GroundPhysicsConfig agile = GroundTuningMath.apply(base, 0f, 0f, 0f, 0f, 1f);
            assertTrue(highway.turnRateMax() < agile.turnRateMax()
                    && highway.turnRateHighSpeedFactor() > agile.turnRateHighSpeedFactor()
                    && highway.steeringSmoothing() < agile.steeringSmoothing());
        }
    }

    @Test
    void formulaAndDriftBoundsConstrainTuningAndAeroGripHoldsHighSpeedCorner() {
        GroundPhysicsConfig f1 = GroundPhysicsConfig.defaultsFor(GroundProfile.FORMULA);
        GroundPhysicsConfig driftCar = GroundPhysicsConfig.defaultsFor(GroundProfile.DRIFT);

        // FORMULA cannot be tuned into drift; DRIFT cannot be tuned into extreme grip.
        GroundPhysicsConfig f1TryDrift = GroundTuningMath.apply(f1, 0f, 1f, 0f, 0f, 0f);
        GroundPhysicsConfig f1MaxDriftAllowed = GroundTuningMath.apply(f1, 0f, -0.35f, 0f, 0f, 0f);
        assertEquals(f1MaxDriftAllowed.grip(), f1TryDrift.grip(), 1e-5f);
        assertTrue(f1TryDrift.grip() > f1.grip());

        GroundPhysicsConfig driftTryGrip = GroundTuningMath.apply(driftCar, 0f, -1f, 0f, 0f, 0f);
        GroundPhysicsConfig driftMinAllowed = GroundTuningMath.apply(driftCar, 0f, 0.15f, 0f, 0f, 0f);
        assertEquals(driftMinAllowed.grip(), driftTryGrip.grip(), 1e-5f);
        assertTrue(driftTryGrip.grip() < driftCar.grip());

        // High-speed cornering: FORMULA with downforce holds a far smaller slip angle than DRIFT.
        double f1Slip = peakHighSpeedSlip(f1);
        double driftSlip = peakHighSpeedSlip(driftCar);
        assertTrue(f1Slip < 8.0, "FORMULA slip should stay minimal at high speed, got " + f1Slip);
        assertTrue(driftSlip > f1Slip * 2.5, "DRIFT slip should greatly exceed FORMULA: " + driftSlip + " vs " + f1Slip);
    }

    private static double peakHighSpeedSlip(GroundPhysicsConfig config) {
        GroundPhysicsSolver solver = new GroundPhysicsSolver(config, 0, 64, 0, 0);
        solver.restore(new VehiclePhysicsState(0, 64, 0, 0, 0, 32.0 / 20.0,
                0, 0, 0, 1, 1, 0, 100, 100, 100, 100, true, true, false, 0, 0, 0));
        double peak = 0;
        for (int i = 0; i < 40; i++) {
            solver.step(new VehiclePhysicsInput(new VehicleInput(i, 1f, -1f, 0f, false, false),
                    true, false, false, 64.0, false, 0f, null, true, true, 0f));
            peak = Math.max(peak, Math.abs(solver.groundState().driftAngleDeg()));
        }
        return peak;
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
