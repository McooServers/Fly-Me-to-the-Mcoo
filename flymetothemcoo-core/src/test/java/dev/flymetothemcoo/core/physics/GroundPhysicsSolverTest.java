package dev.flymetothemcoo.core.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.core.VehicleInput;
import dev.flymetothemcoo.core.ia.VehicleProperties;
import org.junit.jupiter.api.Test;

class GroundPhysicsSolverTest {
    private static final double GROUND_Y = 64.0;

    @Test
    void eachProfileReachesItsConfiguredTopSpeed() {
        for (GroundProfile profile : GroundProfile.values()) {
            GroundPhysicsConfig config = GroundPhysicsConfig.defaultsFor(profile);
            GroundPhysicsSolver solver = solver(config, 0f);
            for (int tick = 0; tick < 900; tick++) {
                solver.step(input(1f, 0f, false, false));
            }
            assertEquals(config.maxForwardSpeed(), solver.groundState().forwardSpeedMps(), 0.6f,
                    profile.name() + " forward speed");
            for (int tick = 0; tick < 500; tick++) {
                solver.step(input(-1f, 0f, false, false));
            }
            assertEquals(-config.maxReverseSpeed(), solver.groundState().forwardSpeedMps(), 0.6f,
                    profile.name() + " reverse speed");
        }
    }

    @Test
    void raceAcceleratesFasterThanStreetWhichBeatsOffroad() {
        float race = speedAfterThrottle(GroundProfile.RACE, 60);
        float street = speedAfterThrottle(GroundProfile.STREET, 60);
        float offroad = speedAfterThrottle(GroundProfile.OFFROAD, 60);
        assertTrue(race > street + 2f, "race=" + race + " street=" + street);
        assertTrue(street > offroad + 2f, "street=" + street + " offroad=" + offroad);
    }

    @Test
    void footBrakeStopsAndStationaryReversePedalEntersReverse() {
        GroundPhysicsSolver solver = solver(GroundPhysicsConfig.defaultsFor(GroundProfile.STREET), 0f);
        for (int tick = 0; tick < 120; tick++) {
            solver.step(input(1f, 0f, false, false));
        }
        assertTrue(solver.groundState().forwardSpeedMps() > 20f);
        solver.step(input(-1f, 0f, false, false));
        assertTrue(solver.groundState().braking(), "moving forward with reverse pedal is a foot brake");
        assertFalse(solver.groundState().reversing());
        for (int tick = 0; tick < 120; tick++) {
            solver.step(input(-1f, 0f, false, false));
        }
        assertTrue(solver.groundState().forwardSpeedMps() < -6f,
                "after stopping, holding reverse must enter reverse: "
                        + solver.groundState().forwardSpeedMps());
        assertTrue(solver.groundState().reversing());
    }

    @Test
    void brakePedalStopsAForwardVehicle() {
        GroundPhysicsSolver solver = solver(GroundPhysicsConfig.defaultsFor(GroundProfile.RACE), 0f);
        for (int tick = 0; tick < 120; tick++) {
            solver.step(input(1f, 0f, false, false));
        }
        assertTrue(solver.groundState().forwardSpeedMps() > 25f);
        for (int tick = 0; tick < 80; tick++) {
            solver.step(input(0f, 0f, true, false));
        }
        assertTrue(solver.groundState().forwardSpeedMps() < 0.5f);
        assertTrue(solver.groundState().braking());
    }

    @Test
    void steeringSignFollowsTheRepositoryLeftPositiveConvention() {
        GroundPhysicsSolver left = solver(GroundPhysicsConfig.defaultsFor(GroundProfile.STREET), 0f);
        for (int tick = 0; tick < 80; tick++) {
            left.step(input(0.7f, 0f, false, false));
        }
        float yawBefore = left.yaw();
        for (int tick = 0; tick < 20; tick++) {
            left.step(input(0.5f, 1f, false, false));
        }
        assertTrue(left.yaw() < yawBefore, "positive steer is a left turn and must decrease yaw");

        GroundPhysicsSolver forward = solver(GroundPhysicsConfig.defaultsFor(GroundProfile.STREET), 0f);
        GroundPhysicsSolver reverse = solver(GroundPhysicsConfig.defaultsFor(GroundProfile.STREET), 0f);
        for (int tick = 0; tick < 80; tick++) {
            forward.step(input(0.7f, 0f, false, false));
            reverse.step(input(-1f, 0f, false, false));
        }
        for (int tick = 0; tick < 30; tick++) {
            forward.step(input(0.5f, 1f, false, false));
            reverse.step(input(-0.7f, 1f, false, false));
        }
        assertTrue(forward.yaw() < 0f, "forward left turn yaw=" + forward.yaw());
        assertTrue(reverse.yaw() > 0f, "reverse left steer must yaw the opposite way: " + reverse.yaw());
    }

    @Test
    void handbrakeProducesDriftAndReleaseNeverBoostsSpeed() {
        GroundPhysicsSolver drift = solver(GroundPhysicsConfig.defaultsFor(GroundProfile.STREET), 0f);
        GroundPhysicsSolver normal = solver(GroundPhysicsConfig.defaultsFor(GroundProfile.STREET), 0f);
        for (int tick = 0; tick < 120; tick++) {
            drift.step(input(1f, 0f, false, false));
            normal.step(input(1f, 0f, false, false));
        }
        float driftYawStart = drift.yaw();
        float normalYawStart = normal.yaw();
        for (int tick = 0; tick < 25; tick++) {
            drift.step(input(0f, 1f, false, true));
            normal.step(input(0f, 1f, false, false));
        }
        assertTrue(drift.groundState().drifting(), "handbrake turn must report drifting");
        assertTrue(Math.abs(drift.groundState().driftAngleDeg()) > 2f,
                "drift angle=" + drift.groundState().driftAngleDeg());
        float driftYawDelta = Math.abs(drift.yaw() - driftYawStart);
        float normalYawDelta = Math.abs(normal.yaw() - normalYawStart);
        assertTrue(driftYawDelta > normalYawDelta + 3f,
                "drift yaw gain missing: drift=" + driftYawDelta + " normal=" + normalYawDelta);

        float speedBeforeRelease = Math.abs(drift.groundState().forwardSpeedMps());
        for (int tick = 0; tick < 30; tick++) {
            float before = Math.abs(drift.groundState().forwardSpeedMps());
            drift.step(input(0f, 0f, false, false));
            assertTrue(Math.abs(drift.groundState().forwardSpeedMps()) <= before + 1.0E-3f,
                    "releasing the handbrake must never add speed");
        }
        assertTrue(Math.abs(drift.groundState().forwardSpeedMps()) <= speedBeforeRelease + 1.0E-3f);
        assertFalse(drift.groundState().drifting());
    }

    @Test
    void iceReducesGripAndOffroadIsLessSensitiveThanRace() {
        GroundTerrainSample stone = GroundTerrainSample.fourWheel(0.6f, 64f, 64f, 64f, 64f, false);
        GroundTerrainSample ice = GroundTerrainSample.fourWheel(0.98f, 64f, 64f, 64f, 64f, false);

        float stoneAngle = turnDriftAngle(GroundProfile.RACE, stone);
        float iceAngle = turnDriftAngle(GroundProfile.RACE, ice);
        assertTrue(iceAngle > stoneAngle + 1.5f,
                "ice must slide more than stone: ice=" + iceAngle + " stone=" + stoneAngle);

        float raceIceAngle = turnDriftAngle(GroundProfile.RACE, ice);
        float offroadIceAngle = turnDriftAngle(GroundProfile.OFFROAD, ice);
        assertTrue(offroadIceAngle < raceIceAngle - 0.5f,
                "OFFROAD must be less friction-sensitive than RACE: offroad=" + offroadIceAngle
                        + " race=" + raceIceAngle);
    }

    @Test
    void fourWheelHeightsDriveTerrainPitchAndRollWithSevenDegreeLimit() {
        GroundPhysicsSolver pitchSolver = solver(GroundPhysicsConfig.defaultsFor(GroundProfile.STREET), 0f);
        GroundTerrainSample frontHigh = GroundTerrainSample.fourWheel(0.6f,
                64.5f, 64.5f, 64.0f, 64.0f, false);
        pitchSolver.step(input(0f, 0f, false, false, frontHigh));
        float firstPitch = pitchSolver.pitch();
        assertTrue(firstPitch < -0.1f, "front-high slope must pitch the nose up: " + firstPitch);
        assertTrue(Math.abs(firstPitch) <= 7.01f, "terrain pitch step must stay <= 7 deg: " + firstPitch);
        pitchSolver.step(input(0f, 0f, false, false, frontHigh));
        pitchSolver.step(input(0f, 0f, false, false, frontHigh));
        assertEquals(-10.88f, pitchSolver.pitch(), 0.6f);

        GroundPhysicsSolver rollSolver = solver(GroundPhysicsConfig.defaultsFor(GroundProfile.STREET), 0f);
        GroundTerrainSample rightHigh = GroundTerrainSample.fourWheel(0.6f,
                64.0f, 64.5f, 64.0f, 64.5f, false);
        rollSolver.step(input(0f, 0f, false, false, rightHigh));
        float firstRoll = rollSolver.roll();
        assertTrue(firstRoll > 0.1f, "right-high slope must roll right-positive: " + firstRoll);
        assertTrue(Math.abs(firstRoll) <= 7.01f, "terrain roll step must stay <= 7 deg: " + firstRoll);
        rollSolver.step(input(0f, 0f, false, false, rightHigh));
        rollSolver.step(input(0f, 0f, false, false, rightHigh));
        assertEquals(18.43f, rollSolver.roll(), 0.8f);
    }

    @Test
    void dynamicLoadPitchAndRollHaveTheCorrectSigns() {
        GroundPhysicsSolver solver = solver(GroundPhysicsConfig.defaultsFor(GroundProfile.STREET), 0f);
        for (int tick = 0; tick < 30; tick++) {
            solver.step(input(1f, 0f, false, false));
        }
        assertTrue(solver.groundState().bodyPitchDynDeg() < -0.2f,
                "acceleration must lift the nose: " + solver.groundState().bodyPitchDynDeg());
        float peakBrakePitch = Float.NEGATIVE_INFINITY;
        for (int tick = 0; tick < 20; tick++) {
            solver.step(input(0f, 0f, true, false));
            peakBrakePitch = Math.max(peakBrakePitch, solver.groundState().bodyPitchDynDeg());
        }
        assertTrue(peakBrakePitch > 0.5f, "braking must dip the nose: " + peakBrakePitch);

        GroundPhysicsSolver turning = solver(GroundPhysicsConfig.defaultsFor(GroundProfile.STREET), 0f);
        for (int tick = 0; tick < 90; tick++) {
            turning.step(input(1f, 0f, false, false));
        }
        for (int tick = 0; tick < 20; tick++) {
            turning.step(input(0.6f, 1f, false, false));
        }
        assertTrue(turning.groundState().bodyRollDynDeg() < -0.2f,
                "left turn must lean right-negative: " + turning.groundState().bodyRollDynDeg());
    }

    @Test
    void leavingACliffUsesRealGravityAndLandsSafely() {
        GroundPhysicsSolver solver = new GroundPhysicsSolver(
                GroundPhysicsConfig.defaultsFor(GroundProfile.STREET), 0.0, 70.0, 0.0, 0f);
        solver.step(input(0f, 0f, false, false));
        assertFalse(solver.onGround(), "vehicle above the surface must be airborne");
        assertTrue(solver.vy() < 0.0, "airborne vehicle must fall");
        assertTrue(solver.y() > GROUND_Y, "must not teleport down in one tick");
        for (int tick = 0; tick < 120; tick++) {
            solver.step(input(0f, 0f, false, false));
        }
        assertEquals(GROUND_Y, solver.y(), 1.0E-6);
        assertTrue(solver.onGround());
        assertEquals(0.0, solver.vy(), 1.0E-9);
    }

    @Test
    void wheelSpinIntegratesWhileDrivingAndStopsAtRest() {
        GroundPhysicsSolver solver = solver(GroundPhysicsConfig.defaultsFor(GroundProfile.STREET), 0f);
        for (int tick = 0; tick < 40; tick++) {
            solver.step(input(1f, 0f, false, false));
        }
        assertTrue(solver.groundState().wheelSpinDeg() > 0f);
        for (int tick = 0; tick < 400; tick++) {
            solver.step(input(0f, 0f, false, false));
        }
        assertEquals(0.0, solver.groundState().forwardSpeedMps(), 0.01);
        float parkedSpin = solver.groundState().wheelSpinDeg();
        for (int tick = 0; tick < 20; tick++) {
            solver.step(input(0f, 0f, false, false));
        }
        assertEquals(parkedSpin, solver.groundState().wheelSpinDeg(), 1.0E-3f);
    }

    @Test
    void missingDriverOrFuelCutsDriveAndNeverSlidesAway() {
        GroundPhysicsSolver noDriver = solver(GroundPhysicsConfig.defaultsFor(GroundProfile.STREET), 0f);
        for (int tick = 0; tick < 100; tick++) {
            noDriver.step(new VehiclePhysicsInput(new VehicleInput(0, 1f, 0f, 0f, false), false,
                    false, false, GROUND_Y, false, 0f));
        }
        assertEquals(0.0, noDriver.speedBlocksPerTick(), 1.0E-9);
        assertEquals(0f, noDriver.engineTarget(), 1.0e-6f);

        GroundPhysicsSolver emptyTank = new GroundPhysicsSolver(
                GroundPhysicsConfig.defaultsFor(GroundProfile.STREET),
                new VehicleProperties(null), 100f, 1f, true, 100f, 1f, 4096.0,
                0.0, GROUND_Y, 0.0, 0f, 0f, 0f, 100f);
        for (int tick = 0; tick < 100; tick++) {
            emptyTank.step(input(1f, 0f, false, false));
        }
        assertEquals(0.0, emptyTank.speedBlocksPerTick(), 1.0E-9);
        assertEquals(0f, emptyTank.engineTarget(), 1.0e-6f);
    }

    @Test
    void handbrakeStopsAndParksAVehicle() {
        GroundPhysicsSolver solver = solver(GroundPhysicsConfig.defaultsFor(GroundProfile.STREET), 0f);
        for (int tick = 0; tick < 60; tick++) {
            solver.step(input(1f, 0f, false, false));
        }
        for (int tick = 0; tick < 200; tick++) {
            solver.step(input(0f, 0f, false, true));
        }
        assertEquals(0.0, solver.groundState().forwardSpeedMps(), 0.01);
        assertTrue(solver.groundState().handbraking());
    }

    private static float speedAfterThrottle(GroundProfile profile, int ticks) {
        GroundPhysicsSolver solver = solver(GroundPhysicsConfig.defaultsFor(profile), 0f);
        for (int tick = 0; tick < ticks; tick++) {
            solver.step(input(1f, 0f, false, false));
        }
        return solver.groundState().forwardSpeedMps();
    }

    private static float turnDriftAngle(GroundProfile profile, GroundTerrainSample sample) {
        GroundPhysicsSolver solver = solver(GroundPhysicsConfig.defaultsFor(profile), 0f);
        for (int tick = 0; tick < 400; tick++) {
            solver.step(input(1f, 0f, false, false, sample));
            if (solver.groundState().forwardSpeedMps() >= 15f) {
                break;
            }
        }
        for (int tick = 0; tick < 20; tick++) {
            solver.step(input(0.4f, 1f, false, false, sample));
        }
        return Math.abs(solver.groundState().driftAngleDeg());
    }

    private static GroundPhysicsSolver solver(GroundPhysicsConfig config, float yaw) {
        return new GroundPhysicsSolver(config, 0.0, GROUND_Y, 0.0, yaw);
    }

    private static VehiclePhysicsInput input(float throttle, float steer, boolean brake,
                                             boolean handbrake) {
        return input(throttle, steer, brake, handbrake, null);
    }

    private static VehiclePhysicsInput input(float throttle, float steer, boolean brake,
                                             boolean handbrake, GroundTerrainSample sample) {
        double groundY = sample == null ? GROUND_Y : sample.averageHeight();
        return new VehiclePhysicsInput(new VehicleInput(0, throttle, steer, 0f, brake, handbrake),
                true, false, false, groundY, false, 0f, sample);
    }
}
