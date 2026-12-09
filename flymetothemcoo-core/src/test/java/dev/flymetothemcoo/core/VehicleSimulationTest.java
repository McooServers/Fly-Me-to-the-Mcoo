package dev.flymetothemcoo.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.core.ia.BoundingBoxDescriptor;
import dev.flymetothemcoo.core.ia.VehicleProperties;
import dev.flymetothemcoo.core.ia.VehicleSimulation;
import dev.flymetothemcoo.core.ia.VehicleStat;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class VehicleSimulationTest {
    @Test
    void fullFlightLifecycleTakeoffCeilingGlideAndLanding() {
        double groundY = 64.0;
        double maxAltitudeY = 80.0;
        VehicleSimulation sim = new VehicleSimulation(
                VehicleProperties.bambooHopperDefaults(),
                100f,
                1.5f,
                true,
                100f,
                1f,
                maxAltitudeY,
                0.0,
                groundY,
                0.0,
                0f,
                0f,
                100f,
                100f);

        // 1. Spool throttle on ground and accelerate down runway to liftoff
        for (int i = 0; i < 160; i++) {
            float pitchInput = sim.onGround() ? 0.0f : -0.35f;
            sim.step(new VehicleInput(i, 1.0f, 0.0f, pitchInput, false), true, false, groundY);
        }
        assertFalse(sim.onGround(), "Aircraft should have lifted off after sustained full throttle");
        assertTrue(sim.y() > groundY + 1.0, "Aircraft should gain altitude above ground");
        assertTrue(sim.speedMetersPerSecond() > 5.0, "Airspeed should exceed 5 m/s");
        assertTrue(sim.engineRotation() > 0f, "Propeller engine_rotation should advance");
        assertTrue(sim.fuel() < 100f, "Fuel should be consumed under engine power");

        // 2. Climb into absolute Y ceiling and confirm clamp holds
        for (int i = 160; i < 400; i++) {
            float pitchInput = sim.pitch() > -22.0f ? -0.35f : 0.0f;
            sim.step(new VehicleInput(i, 1.0f, 0.0f, pitchInput, false), true, false, groundY);
            assertTrue(sim.y() <= maxAltitudeY + 1.0E-4,
                    "Absolute Y ceiling violated at y=" + sim.y());
        }
        assertTrue(sim.y() >= maxAltitudeY - 1.5,
                "Should reach near ceiling during climb, got y=" + sim.y());

        // 3. Cut fuel -> unpowered glide down to ground
        sim.setFuel(0f);
        assertFalse(sim.isPowered());
        double glideStartY = sim.y();
        for (int i = 360; i < 1200 && !sim.onGround(); i++) {
            sim.step(new VehicleInput(i, 1.0f, 0.0f, 0.0f, false), true, false, groundY);
        }
        assertTrue(sim.onGround(), "Unpowered aircraft should glide down and land");
        assertEquals(groundY, sim.y(), 0.05);
        assertTrue(glideStartY > sim.y());
    }

    @Test
    void steerProducesYawAndRollAndPressingInterpolatedFeedback() {
        VehicleSimulation sim = new VehicleSimulation(
                VehicleProperties.biplaneDefaults(),
                120f,
                2.0f,
                true,
                120f,
                1f,
                256.0,
                0.0,
                120.0,
                0.0,
                0f,
                0f,
                120f,
                120f);
        // Step once airborne so onGround becomes false
        sim.step(new VehicleInput(0, 1.0f, 1.0f, 0.0f, false), true, false, 64.0);
        for (int i = 1; i <= 25; i++) {
            sim.step(new VehicleInput(i, 1.0f, 1.0f, -0.5f, false), true, false, 64.0);
        }
        assertTrue(sim.pressingX() > 0.5f, "pressingInterpolatedX should respond to steer");
        assertTrue(sim.pressingZ() < -0.2f, "pressingInterpolatedZ should respond to pitch pull");
        assertTrue(sim.roll() < -5.0f, "Positive steer (left) should bank roll negative");
        assertTrue(sim.yaw() < -5.0f, "Positive steer (left) should turn yaw negative");
    }

    @Test
    void unifiedHitboxComputesFromDescriptorsAndClamps() {
        BoundingBoxDescriptor.UnifiedHitbox explicit = BoundingBoxDescriptor.computeUnified(
                List.of(new BoundingBoxDescriptor(1.1f, 1.0f, 0f, 0f, 2f)),
                3.0f, 1.5f, 1.75f, 0.85f);
        assertEquals(3.0f, explicit.width(), 0.001f);
        assertEquals(1.5f, explicit.height(), 0.001f);

        BoundingBoxDescriptor.UnifiedHitbox computed = BoundingBoxDescriptor.computeUnified(
                List.of(
                        new BoundingBoxDescriptor(1.1f, 0.375f, 6.0f, 1.65f, 1.0f),
                        new BoundingBoxDescriptor(1.1f, 1.0f, 0.0f, 0.0f, 2.0f)),
                0f, 0f, 1.75f, 0.85f);
        assertEquals(4.0f, computed.width(), 0.001f);
        assertTrue(computed.height() > 1.8f && computed.height() <= 4.0f);

        BoundingBoxDescriptor.UnifiedHitbox fallback = BoundingBoxDescriptor.computeUnified(
                List.of(), 0f, 0f, 1.75f, 0.85f);
        assertEquals(1.75f, fallback.width(), 0.001f);
        assertEquals(0.85f, fallback.height(), 0.001f);
    }

    @Test
    void vehiclePropertiesMergesOverridesOverIaDefaults() {
        VehicleProperties props = VehicleProperties.bambooHopperDefaults()
                .withOverrides(Map.of("engineSpeed", 0.05f, "rollFactor", 42.0f));
        assertEquals(0.05f, props.get(VehicleStat.ENGINE_SPEED), 0.0001f);
        assertEquals(42.0f, props.get(VehicleStat.ROLL_FACTOR), 0.0001f);
        assertEquals(0.075f, props.get(VehicleStat.GLIDE_FACTOR), 0.0001f);
    }
}
