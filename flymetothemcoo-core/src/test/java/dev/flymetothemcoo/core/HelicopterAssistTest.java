package dev.flymetothemcoo.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.core.ia.AfterburnerConfig;
import dev.flymetothemcoo.core.ia.VehicleProperties;
import dev.flymetothemcoo.core.physics.AirPhysicsSolver;
import dev.flymetothemcoo.core.physics.VehiclePhysicsInput;
import dev.flymetothemcoo.core.physics.VehiclePhysicsState;
import java.util.Map;
import org.junit.jupiter.api.Test;

class HelicopterAssistTest {
    private static final VehicleProperties PROPERTIES = new VehicleProperties(Map.of())
            .withOverrides(Map.of(
                    "engineSpeed", 0.1225f,
                    "yawSpeed", 2.15f,
                    "pitchSpeed", 1.5f,
                    "rollFactor", 25f,
                    "horizontalDecay", 0.9f,
                    "verticalDecay", 0.8f,
                    "verticalSpeed", 0.0325f,
                    "helicopterTiltResponse", 1.35f,
                    "helicopterForwardBoost", 1.2f,
                    "helicopterStrafeSpeed", 0.045f));

    @Test
    void bothLongitudinalReleaseDirectionsBrakeAndSettleWithoutReverseTravel() {
        for (float direction : new float[] {1f, -1f}) {
            var solver = airborne(PROPERTIES, 0f, 0f, 0f, 0.0, 1f);
            hold(solver, 75, 0f, 0f, direction);
            double speed = direction * solver.state().velocityZ() * 20.0;
            assertTrue(speed > 10.0 && speed < 19.0, "retain the pack's forward speed range");
            int recovery = 0;
            for (int tick = 0; tick < 65; tick++) {
                hold(solver, 1, 0f, 0f, 0f);
                double next = direction * solver.state().velocityZ() * 20.0;
                assertTrue(next >= -1.0E-7 && next <= speed + 1.0E-7,
                        "neutral stick must brake without reversing or adding more speed");
                speed = next;
                float pitch = direction * solver.pitch();
                if (tick == 3) {
                    assertTrue(pitch > 5f, "release must ease out of the previous tilt");
                }
                if (tick == 39) {
                    assertTrue(speed > 0.75, "retain a little forward momentum after two seconds");
                }
                if (recovery == 0 && pitch < -5f
                        || recovery == 1 && pitch > 0.12f
                        || recovery == 2 && pitch < -0.01f) {
                    recovery++;
                }
            }
            assertEquals(3, recovery, "expect braking tilt and two diminishing corrections");
            assertTrue(speed < 0.1 && Math.abs(solver.pitch()) < 0.1f);
        }
    }

    @Test
    void lateralTapMovesBothWaysWithLittleYawAndBrakesOnRelease() {
        for (float direction : new float[] {1f, -1f}) {
            var solver = airborne(PROPERTIES, 0f, 0f, 0f, 0.0, 1f);
            hold(solver, 10, 0f, direction, 0f);
            assertTrue(direction * solver.state().velocityX() * 20 > 3.0);
            assertTrue(direction * solver.roll() < -5f);
            assertTrue(Math.abs(solver.yaw()) < 5f);
            hold(solver, 7, 0f, 0f, 0f);
            assertTrue(direction * solver.roll() > 2f, "bank back into the remaining lateral drift");
            hold(solver, 40, 0f, 0f, 0f);
            assertTrue(Math.abs(solver.yaw()) < 7f, "yaw rate should run out on its own");
            assertTrue(solver.speedMetersPerSecond() < 0.2);
        }
        var atSpeed = airborne(PROPERTIES, 0f, 0f, 0f, 23.0, 1f);
        hold(atSpeed, 10, 0f, 1f, 1f);
        assertTrue(atSpeed.yaw() < -12f, "forward flight preserves stronger turning authority");
    }

    @Test
    void configuredClimbAndDescentReachDifferentSpeedsAndArrestVerticalMotion() {
        VehicleProperties tuned = PROPERTIES.withOverrides(Map.of(
                "helicopterClimbSpeed", 7f, "helicopterDescentSpeed", 3f));
        var solver = airborne(tuned, 0f, 0f, 0f, 0.0, 1f);
        hold(solver, 55, 1f, 0f, 0f);
        assertEquals(7.0, solver.state().velocityY() * 20, 0.35);
        hold(solver, 24, 0f, 0f, 0f);
        assertTrue(solver.state().velocityY() >= 0.0);
        assertEquals(0.0, solver.state().velocityY() * 20, 0.04);
        hold(solver, 55, -1f, 0f, 0f);
        assertEquals(-3.0, solver.state().velocityY() * 20, 0.2);
        hold(solver, 24, 0f, 0f, 0f);
        assertTrue(solver.state().velocityY() <= 0.0);
        assertEquals(0.0, solver.state().velocityY() * 20, 0.04);
    }

    @Test
    void verticalResponseAtCombinedTiltDoesNotDependOnHeading() {
        for (float power : new float[] {0.6f, 1f}) {
            var north = airborne(PROPERTIES, 0f, 27f, -22f, 0.0, power);
            var east = airborne(PROPERTIES, 90f, 27f, -22f, 0.0, power);
            var west = airborne(PROPERTIES, -90f, 27f, -22f, 0.0, power);
            hold(north, 1, 1f, 0f, 0f);
            hold(east, 1, 1f, 0f, 0f);
            hold(west, 1, 1f, 0f, 0f);
            assertEquals(north.state().velocityY(), east.state().velocityY(), 1.0E-8);
            assertEquals(north.state().velocityY(), west.state().velocityY(), 1.0E-8);
        }
    }

    @Test
    void nativeAssistTuningDoesNotAffectAdvancedControlOrUnpoweredFlight() {
        var normal = airborne(PROPERTIES, 0f, 0f, 0f, 0.0, 1f);
        var tuned = airborne(PROPERTIES.withOverrides(Map.of(
                "helicopterClimbSpeed", 16f, "helicopterDescentSpeed", 16f,
                "helicopterBrakeAcceleration", 24f, "helicopterAttitudeDamping", 0.85f)),
                0f, 0f, 0f, 0.0, 1f);
        for (int i = 0; i < 30; i++) {
            VehicleInput axes = VehicleInput.axes(i, 1f, 0.25f, 0.15f, -0.25f, false);
            var frame = new VehiclePhysicsInput(axes, true, false, 0.0, false);
            normal.step(frame);
            tuned.step(frame);
            assertEquals(normal.state(), tuned.state());
        }
        tuned.setHealth(0f);
        double initialY = tuned.y();
        hold(tuned, 35, 1f, 0f, 0f);
        assertTrue(tuned.y() < initialY, "climb assist must not lift an unpowered rotorcraft");
    }

    private static AirPhysicsSolver airborne(VehicleProperties props, float yaw, float pitch, float roll,
                                             double forwardMps, float power) {
        var solver = new AirPhysicsSolver(props, VehicleDefinition.FLIGHT_PROFILE_HELICOPTER,
                100f, 0f, false, 100f, 0f, 500.0, 0.0, 150.0, 0.0, yaw, pitch,
                100f, 100f, AfterburnerConfig.DISABLED, 0f, 20f);
        solver.restore(new VehiclePhysicsState(0.0, 150.0, 0.0, 0.0, 0.0, forwardMps / 20.0,
                yaw, pitch, roll, power, power, 0f, 100f, 100f, 100f, 100f,
                false, true, false, 0f, power < 0.8f ? 1f : 0f, 0f));
        return solver;
    }

    private static void hold(AirPhysicsSolver solver, int ticks, float throttle, float steer, float pitch) {
        for (int i = 0; i < ticks; i++) {
            solver.step(new VehiclePhysicsInput(new VehicleInput(i, throttle, steer, pitch, false),
                    true, false, 0.0, false));
        }
    }
}
