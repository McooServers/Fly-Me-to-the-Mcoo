package dev.flymetothemcoo.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class VehicleMotionTest {
    private static final VehicleProfile PROFILE = VehicleProfile.defaultAir();

    @Test
    void throttleMovesForwardAndConsumesFuel() {
        VehicleMotion motion = new VehicleMotion(PROFILE);
        for (int tick = 0; tick < 20; tick++) {
            motion.step(new VehicleInput(tick, 1f, 0f, 0f, false), 0.05f);
        }

        assertTrue(motion.speed() > 0.5, "throttle should build speed");
        assertTrue(motion.z() > 0.0, "yaw 0 moves toward +Z");
        assertTrue(motion.fuel() < PROFILE.fuelCapacity());
        assertTrue(motion.isPowered());
    }

    @Test
    void exhaustedFuelDisablesThrustAndGlidesDown() {
        VehicleMotion motion = new VehicleMotion(PROFILE, 0, 100, 0, 0f, 0f, 0f,
                0, 0, 0, 0f, PROFILE.maxHealth());

        assertFalse(motion.isPowered());
        motion.step(new VehicleInput(1, 1f, 1f, 1f, false), 0.05f);

        assertFalse(motion.isPowered());
        assertEquals(0f, motion.fuel());
        assertTrue(motion.velocityY() < 0.0, "unpowered vehicle should sink");
        assertEquals(0f, motion.yaw(), "unpowered steering is ignored");
    }

    @Test
    void brakeSlowsVelocity() {
        VehicleMotion motion = new VehicleMotion(PROFILE, 0, 100, 0, 0f, 0f, 0f,
                8, 0, 0, 50f, PROFILE.maxHealth());
        double before = motion.speed();
        for (int tick = 0; tick < 10; tick++) {
            motion.step(new VehicleInput(tick, 0f, 0f, 0f, true), 0.05f);
        }
        assertTrue(motion.speed() < before, "brake should reduce speed");
    }

    @Test
    void inputAndPitchAreClamped() {
        VehicleMotion motion = new VehicleMotion(PROFILE);
        VehicleInput wild = new VehicleInput(0, 99f, -99f, 99f, false);
        motion.step(wild, 0.05f);

        assertEquals(3f, motion.pitch(), 0.001f, "input axis clamps to 1, then pitch integrates");
        assertTrue(motion.speed() <= PROFILE.maxSpeed() + 0.001);

        VehicleInput nan = new VehicleInput(1, Float.NaN, Float.NaN, Float.NaN, false);
        motion.step(nan, 0.05f);
        assertEquals(0f, nan.clamped().throttle());
    }

    @Test
    void fuelIsCapped() {
        VehicleMotion motion = new VehicleMotion(PROFILE);
        motion.setFuel(0f);
        motion.addFuel(PROFILE.fuelCapacity() * 5f);
        assertEquals(PROFILE.fuelCapacity(), motion.fuel());
        motion.addFuel(-10f);
        assertEquals(PROFILE.fuelCapacity(), motion.fuel());
    }
}