package dev.flymetothemcoo.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.core.ia.AfterburnerConfig;
import dev.flymetothemcoo.core.ia.VehicleProperties;
import dev.flymetothemcoo.core.physics.AirPhysicsSolver;
import dev.flymetothemcoo.core.physics.VehiclePhysicsInput;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SpaceshipPhysicsTest {
    private static final double GROUND = 64;

    @Test
    void groundDriveDoesNotLaunchAndVerticalInputCanReturnToTheSameSurface() {
        var ship = solver(true, 100);
        step(ship, 80, nativeInput(0, 0, 1), false);
        assertEquals(GROUND, ship.y());
        assertEquals(0, ship.z());
        step(ship, 40, nativeInput(1, 0, 0), false);
        assertFalse(ship.onGround());
        step(ship, 40, VehicleInput.idle(0), false);
        double holdY = ship.y();
        step(ship, 80, VehicleInput.idle(0), false);
        assertEquals(holdY, ship.y(), 1e-9);
        step(ship, 120, nativeInput(-1, 0, 0), false);
        assertTrue(ship.onGround());
        assertEquals(GROUND, ship.y());
    }

    @Test
    void ordinaryAndBoostedSpeedsBrakeWithoutReversal() {
        var ship = solver(false, 100);
        step(ship, 38, nativeInput(1, 0, 0), false);
        step(ship, 160, nativeInput(0, 0, 1), false);
        assertEquals(45, ship.speedMetersPerSecond(), .02);
        step(ship, 28, VehicleInput.idle(0), false);
        assertEquals(0, ship.speedMetersPerSecond(), 1e-5);
        step(ship, 40, nativeInput(0, 0, -1), true);
        assertEquals(-.5, ship.vz(), .001);
        step(ship, 100, nativeInput(0, 0, 1), true);
        assertEquals(55, ship.speedMetersPerSecond(), .02);
        step(ship, 30, nativeInput(0, 1, 0), false);
        assertTrue(ship.yaw() < -20);
        assertEquals(0, ship.roll(), 1e-6);
    }

    @Test
    void independentPitchDoesNotCommandThrustAndUnpoweredShipFalls() {
        var ship = solver(true, 100);
        step(ship, 60, nativeInput(1, 0, 0), false);
        step(ship, 55, VehicleInput.spaceship(0, 0, 0, -1, 0, 0), false);
        assertTrue(ship.pitch() < -90);
        assertEquals(0, ship.z(), 1e-6);
        double height = ship.y();
        step(ship, 10, VehicleInput.spaceship(0, 0, 0, 0, 0, 1), false);
        assertTrue(ship.y() > height);
        var empty = solver(true, 0);
        step(empty, 60, nativeInput(1, 0, 0), false);
        assertTrue(empty.onGround());
    }

    @Test
    void normalStrafeIsPlanarAndBodyStrafeFollowsBank() {
        var ship = solver(false, 100);
        step(ship, 60, nativeInput(1, 0, 0), false);
        step(ship, 30, VehicleInput.spaceship(0, 0, 0, 0, 0, 0, 1, false), false);
        assertEquals(-.5, ship.vx(), .006);
        assertEquals(0, ship.vy(), 1e-6);
        assertEquals(0, ship.yaw(), 1e-6);
        step(ship, 15, VehicleInput.spaceship(0, 0, 0, 0, 1, 0), false);
        assertTrue(ship.roll() > 12);
        step(ship, 30, VehicleInput.spaceship(0, 0, 0, 0, 0, 0, 1, true), false);
        assertTrue(ship.vy() < -.1);
    }

    @Test
    void forwardLimitAndBoostDoNotChangeOtherAxisTargets() {
        for (boolean boosted : new boolean[] {false, true}) {
            var ship = solver(false, 100, Map.of("spaceshipForwardSpeed", 2f));
            step(ship, 160, nativeInput(1, 0, 0), boosted);
            assertEquals(8, ship.vy() * 20, .02);
            step(ship, 80, VehicleInput.spaceship(0, 0, 0, 0, 0, 0, 1, false), boosted);
            assertEquals(-10, ship.vx() * 20, .02);
            step(ship, 80, nativeInput(0, 0, -1), boosted);
            assertEquals(-10, ship.vz() * 20, .02);
        }
    }

    private static AirPhysicsSolver solver(boolean fuelEnabled, float fuel) {
        return solver(fuelEnabled, fuel, Map.of());
    }

    private static AirPhysicsSolver solver(boolean fuelEnabled, float fuel, Map<String, Float> overrides) {
        var properties = VehicleProperties.biplaneDefaults()
                .withOverrides(Map.of("pitchSpeed", 2f, "yawSpeed", 2f, "engineSpeed", .04f))
                .withOverrides(overrides);
        return new AirPhysicsSolver(properties, VehicleDefinition.FLIGHT_PROFILE_SPACESHIP,
                100, 0, fuelEnabled, 100, 1, 300, 0, GROUND, 0, 0, 0, fuel, 100,
                new AfterburnerConfig(true, 55f / 45, 2f, 0));
    }

    private static VehicleInput nativeInput(float vertical, float steer, float drive) {
        return new VehicleInput(0, vertical, steer, drive, false);
    }

    private static void step(AirPhysicsSolver ship, int ticks, VehicleInput input, boolean boosted) {
        for (int tick = 0; tick < ticks; tick++) {
            ship.step(new VehiclePhysicsInput(input, true, false, GROUND, boosted));
        }
    }
}
