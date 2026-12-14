package dev.flymetothemcoo.core.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.core.VehicleInput;
import dev.flymetothemcoo.core.ia.AfterburnerConfig;
import dev.flymetothemcoo.core.ia.VehicleProperties;
import dev.flymetothemcoo.core.ia.VehicleStat;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Baseline regression coverage for the Phase 6 GROUND placeholder physics. */
class GroundPlaceholderSolverTest {
    private static final double EPSILON = 1.0e-6;

    @Test
    void throttleAcceleratesForwardAndHalvesInReverse() {
        GroundPlaceholderSolver forward = solver(properties(1f, 0.2f, 0.5f, 1f, 1f, 0f, 1f));
        GroundPlaceholderSolver reverse = solver(properties(1f, 0.2f, 0.5f, 1f, 1f, 0f, 1f));

        for (int tick = 0; tick < 10; tick++) {
            forward.step(input(1f, 0f, 0f, false));
            reverse.step(input(-1f, 0f, 0f, false));
        }

        assertTrue(forward.z() > 1.0, "forward throttle must move +Z");
        assertTrue(reverse.z() < 0.0, "reverse throttle must move -Z");
        assertTrue(Math.abs(reverse.z()) < Math.abs(forward.z()),
                "reverse thrust is 0.5x forward thrust");
        assertEquals(1f, forward.engineTarget(), EPSILON);
        assertEquals(1f, reverse.engineTarget(), EPSILON);
    }

    @Test
    void brakeMultipliesExistingVelocityByBrakeFactor() {
        GroundPlaceholderSolver solver = solver(properties(1f, 0.2f, 0.5f, 1f, 1f, 0f, 1f));
        for (int tick = 0; tick < 10; tick++) {
            solver.step(input(1f, 0f, 0f, false));
        }
        double before = solver.vz();
        assertTrue(before > 0.0);

        solver.step(input(0f, 0f, 0f, true));

        assertEquals(before * 0.5, solver.vz(), EPSILON);
        assertTrue(solver.lastTickDistanceMoved() < before);
    }

    @Test
    void steeringYawsAndWrapsAtHalfTurn() {
        GroundPlaceholderSolver solver = solverWithYaw(
                properties(1f, 0f, 0.5f, 1f, 1f, 5f, 1f), 0f);

        solver.step(input(0f, 1f, 0f, false));
        assertEquals(-5f, solver.yaw(), EPSILON);
        for (int tick = 0; tick < 3; tick++) {
            solver.step(input(0f, -1f, 0f, false));
        }
        assertEquals(10f, solver.yaw(), EPSILON);

        GroundPlaceholderSolver wrapped = solverWithYaw(
                properties(1f, 0f, 0.5f, 1f, 1f, 5f, 1f), 175f);
        wrapped.step(input(0f, -1f, 0f, false));
        assertEquals(-180f, wrapped.yaw(), EPSILON);
        wrapped.step(input(0f, 1f, 0f, false));
        assertEquals(175f, wrapped.yaw(), EPSILON);
    }

    @Test
    void vehicleStaysOnGroundAndRespectsMaxAltitude() {
        GroundPlaceholderSolver grounded = solver(properties(1f, 0.2f, 0.5f, 1f, 1f, 0f, 1f));
        grounded.step(new VehiclePhysicsInput(VehicleInput.idle(0), true, false, false, 70.0, false, 0f));
        assertEquals(70.0, grounded.y(), EPSILON);
        assertTrue(grounded.onGround());
        assertEquals(0.0, grounded.vy(), EPSILON);
        assertTrue(grounded.state().onGround());

        GroundPlaceholderSolver capped = new GroundPlaceholderSolver(
                properties(1f, 0.2f, 0.5f, 1f, 1f, 0f, 1f), 100f, 1f, true, 100f, 1f,
                65.0, 0.0, 60.0, 0.0, 0f, 0f, 50f, 100f, AfterburnerConfig.DISABLED);
        capped.step(new VehiclePhysicsInput(VehicleInput.idle(0), true, false, false, 70.0, false, 0f));
        assertEquals(65.0, capped.y(), EPSILON);
    }

    @Test
    void throttleBurnsFuelPerTickAndEmptyTankCoasts() {
        GroundPlaceholderSolver solver = new GroundPlaceholderSolver(
                properties(1f, 0.2f, 0.5f, 1f, 1f, 0f, 1f), 100f, 1.0f, true,
                100f, 1f, 256.0, 0.0, 60.0, 0.0, 0f, 0f, 10f, 100f,
                AfterburnerConfig.DISABLED);
        solver.step(input(1f, 0f, 0f, false));
        // engineTarget grows by 0.1 before the burn: 0.1 * (1.0 / 20) * fuelStat.
        assertEquals(0.005f, solver.lastTickFuelConsumed(), 1.0e-5f);
        assertEquals(9.995f, solver.fuel(), 1.0e-4f);

        solver.step(input(1f, 0f, 0f, false));
        assertEquals(0.010f, solver.lastTickFuelConsumed(), 1.0e-5f);

        for (int tick = 0; tick < 20; tick++) {
            solver.step(input(1f, 0f, 0f, false));
        }
        assertTrue(solver.isPowered());
        double speedBefore = solver.speedBlocksPerTick();
        solver.setFuel(0f);
        assertFalse(solver.isPowered());
        solver.step(input(1f, 0f, 0f, false));
        assertEquals(0f, solver.engineTarget(), EPSILON);
        assertEquals(0f, solver.lastTickFuelConsumed(), EPSILON);
        // This fixture has groundFriction = horizontalDecay = 1, so a dead engine coasts unchanged.
        assertEquals(speedBefore, solver.speedBlocksPerTick(), EPSILON);
    }

    @Test
    void damageStopsAtMinDurabilityAndDisablesPower() {
        GroundPlaceholderSolver solver = new GroundPlaceholderSolver(
                properties(1f, 0.2f, 0.5f, 1f, 1f, 0f, 1f), 100f, 1.0f, true,
                100f, 20f, 256.0, 0.0, 60.0, 0.0, 0f, 0f, 100f, 50f,
                AfterburnerConfig.DISABLED);

        assertEquals(30f, solver.applyDamage(1000f), EPSILON);
        assertEquals(20f, solver.health(), EPSILON);
        assertFalse(solver.isPowered(), "health equal to min durability cannot power the vehicle");
        assertEquals(0f, solver.applyDamage(5f), EPSILON);
        assertEquals(0f, solver.applyDamage(-1f), EPSILON);
        assertEquals(0f, solver.applyDamage(Float.NaN), EPSILON);
    }

    @Test
    void zeroInputDeceleratesToRestWithoutMovingFar() {
        GroundPlaceholderSolver solver = solver(properties(1f, 0.2f, 0.5f, 1f, 0.9f, 0f, 1f));
        for (int tick = 0; tick < 10; tick++) {
            solver.step(input(1f, 0f, 0f, false));
        }
        assertTrue(solver.speedBlocksPerTick() > 0.5);

        for (int tick = 0; tick < 300; tick++) {
            solver.step(new VehiclePhysicsInput(VehicleInput.idle(tick), false, false, false,
                    solver.y(), false, 0f));
        }

        assertTrue(solver.speedBlocksPerTick() < 1.0e-6);
        assertEquals(0f, solver.engineTarget(), EPSILON);
        assertEquals(0f, solver.pressingY(), EPSILON);
    }

    @Test
    void forwardSpeedConvergesToFrictionLimitedSteadyState() {
        GroundPlaceholderSolver solver = solver(properties(1f, 0.2f, 0.5f, 0.95f, 0.95f, 0f, 1f));
        double decay = 0.95 * 0.95;
        double expected = 0.2 * decay / (1.0 - decay);

        for (int tick = 0; tick < 500; tick++) {
            solver.step(input(1f, 0f, 0f, false));
        }

        assertTrue(solver.speedBlocksPerTick() > expected - 0.01,
                "actual=" + solver.speedBlocksPerTick() + " expected=" + expected);
        assertTrue(solver.speedBlocksPerTick() < expected + 0.01,
                "speed must stop growing once thrust equals friction, actual="
                        + solver.speedBlocksPerTick() + " expected=" + expected);
        assertEquals(expected * 20.0, solver.speedMetersPerSecond(), 0.2);
    }

    private static VehicleProperties properties(float acceleration, float pushSpeed, float brakeFactor,
                                                float groundFriction, float horizontalDecay,
                                                float yawSpeed, float fuel) {
        return new VehicleProperties(Map.of(
                VehicleStat.ACCELERATION, acceleration,
                VehicleStat.PUSH_SPEED, pushSpeed,
                VehicleStat.BRAKE_FACTOR, brakeFactor,
                VehicleStat.GROUND_FRICTION, groundFriction,
                VehicleStat.HORIZONTAL_DECAY, horizontalDecay,
                VehicleStat.YAW_SPEED, yawSpeed,
                VehicleStat.FUEL, fuel));
    }

    private static GroundPlaceholderSolver solver(VehicleProperties properties) {
        return new GroundPlaceholderSolver(properties, 100f, 1.0f, true, 100f, 1f, 256.0,
                0.0, 60.0, 0.0, 0f, 0f, 100f, 100f, AfterburnerConfig.DISABLED);
    }

    private static GroundPlaceholderSolver solverWithYaw(VehicleProperties properties, float yaw) {
        return new GroundPlaceholderSolver(properties, 100f, 1.0f, true, 100f, 1f, 256.0,
                0.0, 60.0, 0.0, yaw, 0f, 100f, 100f, AfterburnerConfig.DISABLED);
    }

    private static VehiclePhysicsInput input(float throttle, float steer, float pitch, boolean brake) {
        return new VehiclePhysicsInput(new VehicleInput(0, throttle, steer, pitch, brake),
                true, false, false, 60.0, false, 0f);
    }
}