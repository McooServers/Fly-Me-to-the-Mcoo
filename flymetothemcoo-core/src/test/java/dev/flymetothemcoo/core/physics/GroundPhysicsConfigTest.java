package dev.flymetothemcoo.core.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class GroundPhysicsConfigTest {

    @Test
    void profileDefaultsMatchTheSpecifiedThreeWayTemplates() {
        GroundPhysicsConfig street = GroundPhysicsConfig.defaultsFor(GroundProfile.STREET);
        assertEquals(0.5f, street.stepHeight(), 1.0e-6f);
        assertEquals(28.0f, street.maxForwardSpeed(), 1.0e-6f);
        assertEquals(8.0f, street.maxReverseSpeed(), 1.0e-6f);
        assertEquals(7.5f, street.acceleration(), 1.0e-6f);
        assertEquals(14.0f, street.braking(), 1.0e-6f);
        assertEquals(1.6f, street.engineBraking(), 1.0e-6f);
        assertEquals(11.0f, street.handbrakeDecel(), 1.0e-6f);
        assertEquals(90.0f, street.turnRateMax(), 1.0e-6f);
        assertEquals(0.55f, street.turnRateHighSpeedFactor(), 1.0e-6f);
        assertEquals(0.35f, street.steeringSmoothing(), 1.0e-6f);
        assertEquals(0.90f, street.grip(), 1.0e-6f);
        assertEquals(0.52f, street.driftGrip(), 1.0e-6f);
        assertEquals(1.25f, street.driftYawGain(), 1.0e-6f);
        assertEquals(0.85f, street.surfaceFrictionSensitivity(), 1.0e-6f);
        assertEquals(0.14f, street.suspensionTravel(), 1.0e-6f);
        assertEquals(0.55f, street.suspensionStiffness(), 1.0e-6f);
        assertEquals(0.78f, street.suspensionDamping(), 1.0e-6f);
        assertEquals(0.45f, street.bodyPitchFactor(), 1.0e-6f);
        assertEquals(0.55f, street.bodyRollFactor(), 1.0e-6f);
        assertEquals(1300f, street.massKg(), 1.0e-6f);
        assertEquals(0.018f, street.rollingResistance(), 1.0e-6f);
        assertEquals(0.42f, street.dragCoefficient(), 1.0e-6f);

        GroundPhysicsConfig race = GroundPhysicsConfig.defaultsFor(GroundProfile.RACE);
        assertEquals(0.0f, race.stepHeight(), 1.0e-6f);
        assertEquals(36.0f, race.maxForwardSpeed(), 1.0e-6f);
        assertEquals(9.0f, race.maxReverseSpeed(), 1.0e-6f);
        assertEquals(9.5f, race.acceleration(), 1.0e-6f);
        assertEquals(17.0f, race.braking(), 1.0e-6f);
        assertEquals(2.0f, race.engineBraking(), 1.0e-6f);
        assertEquals(10.0f, race.handbrakeDecel(), 1.0e-6f);
        assertEquals(105.0f, race.turnRateMax(), 1.0e-6f);
        assertEquals(0.60f, race.turnRateHighSpeedFactor(), 1.0e-6f);
        assertEquals(0.42f, race.steeringSmoothing(), 1.0e-6f);
        assertEquals(0.88f, race.grip(), 1.0e-6f);
        assertEquals(0.34f, race.driftGrip(), 1.0e-6f);
        assertEquals(1.45f, race.driftYawGain(), 1.0e-6f);
        assertEquals(1.0f, race.surfaceFrictionSensitivity(), 1.0e-6f);
        assertEquals(0.08f, race.suspensionTravel(), 1.0e-6f);
        assertEquals(0.85f, race.suspensionStiffness(), 1.0e-6f);
        assertEquals(0.92f, race.suspensionDamping(), 1.0e-6f);
        assertEquals(0.35f, race.bodyPitchFactor(), 1.0e-6f);
        assertEquals(0.40f, race.bodyRollFactor(), 1.0e-6f);
        assertEquals(1150f, race.massKg(), 1.0e-6f);
        assertEquals(0.015f, race.rollingResistance(), 1.0e-6f);
        assertEquals(0.35f, race.dragCoefficient(), 1.0e-6f);

        GroundPhysicsConfig offroad = GroundPhysicsConfig.defaultsFor(GroundProfile.OFFROAD);
        assertEquals(1.0f, offroad.stepHeight(), 1.0e-6f);
        assertEquals(21.0f, offroad.maxForwardSpeed(), 1.0e-6f);
        assertEquals(7.5f, offroad.maxReverseSpeed(), 1.0e-6f);
        assertEquals(5.8f, offroad.acceleration(), 1.0e-6f);
        assertEquals(12.5f, offroad.braking(), 1.0e-6f);
        assertEquals(1.8f, offroad.engineBraking(), 1.0e-6f);
        assertEquals(12.0f, offroad.handbrakeDecel(), 1.0e-6f);
        assertEquals(78.0f, offroad.turnRateMax(), 1.0e-6f);
        assertEquals(0.48f, offroad.turnRateHighSpeedFactor(), 1.0e-6f);
        assertEquals(0.28f, offroad.steeringSmoothing(), 1.0e-6f);
        assertEquals(0.82f, offroad.grip(), 1.0e-6f);
        assertEquals(0.48f, offroad.driftGrip(), 1.0e-6f);
        assertEquals(1.18f, offroad.driftYawGain(), 1.0e-6f);
        assertEquals(0.45f, offroad.surfaceFrictionSensitivity(), 1.0e-6f);
        assertEquals(0.36f, offroad.suspensionTravel(), 1.0e-6f);
        assertEquals(0.28f, offroad.suspensionStiffness(), 1.0e-6f);
        assertEquals(0.66f, offroad.suspensionDamping(), 1.0e-6f);
        assertEquals(0.36f, offroad.bodyPitchFactor(), 1.0e-6f);
        assertEquals(0.42f, offroad.bodyRollFactor(), 1.0e-6f);
        assertEquals(1650f, offroad.massKg(), 1.0e-6f);
        assertEquals(0.025f, offroad.rollingResistance(), 1.0e-6f);
        assertEquals(0.55f, offroad.dragCoefficient(), 1.0e-6f);

        assertTrue(street.launchControlEnabled());
        assertEquals(1.5f, street.launchChargeSeconds(), 1.0e-6f);
        assertEquals(0.38f, street.launchSpeedRatio(), 1.0e-6f);
        assertEquals(0.48f, race.launchSpeedRatio(), 1.0e-6f);
        assertEquals(0.30f, offroad.launchSpeedRatio(), 1.0e-6f);
    }

    @Test
    void wheelPositionsDefaultToFlFrRlRrAroundTheWheelbase() {
        GroundPhysicsConfig config = GroundPhysicsConfig.defaultsFor(GroundProfile.STREET);
        List<GroundPhysicsConfig.WheelPosition> wheels = config.wheelPositions();
        assertEquals(4, wheels.size());
        assertEquals(-0.75f, wheels.get(0).x(), 1.0e-6f);
        assertEquals(0.0f, wheels.get(0).y(), 1.0e-6f);
        assertEquals(1.3f, wheels.get(0).z(), 1.0e-6f);
        assertEquals(0.75f, wheels.get(1).x(), 1.0e-6f);
        assertEquals(1.3f, wheels.get(1).z(), 1.0e-6f);
        assertEquals(-0.75f, wheels.get(2).x(), 1.0e-6f);
        assertEquals(-1.3f, wheels.get(2).z(), 1.0e-6f);
        assertEquals(0.75f, wheels.get(3).x(), 1.0e-6f);
        assertEquals(-1.3f, wheels.get(3).z(), 1.0e-6f);
    }

    @Test
    void customOverridesAreValidatedAndPreserved() {
        GroundPhysicsConfig base = GroundPhysicsConfig.defaultsFor(GroundProfile.STREET);
        GroundPhysicsConfig custom = new GroundPhysicsConfig(GroundProfile.OFFROAD, 0.7f, 30.0f,
                6.0f, 8.0f, 15.0f, 2.0f, 9.0f, 80.0f, 0.5f, 0.3f, 0.8f, 0.4f, 1.3f, 0.6f,
                0.2f, 0.5f, 0.8f, 0.5f, 0.6f, 1400f, 0.02f, 0.4f, 0.04f, 0.3f, 0.5f, 2.4f, 1.4f, 30f,
                24f,
                List.of(new GroundPhysicsConfig.WheelPosition(-0.7f, 0f, 1.2f),
                        new GroundPhysicsConfig.WheelPosition(0.7f, 0f, 1.2f),
                        new GroundPhysicsConfig.WheelPosition(-0.7f, 0f, -1.2f),
                        new GroundPhysicsConfig.WheelPosition(0.7f, 0f, -1.2f)),
                5.1f, true, 1.5f, 0.38f);
        assertEquals(GroundProfile.OFFROAD, custom.profile());
        assertEquals(0.7f, custom.stepHeight(), 1.0e-6f);
        assertEquals(30.0f, custom.maxForwardSpeed(), 1.0e-6f);
        assertEquals(5.1f, custom.bodyLength(), 1.0e-6f);
        assertEquals(0.7f, custom.wheelPositions().get(1).x(), 1.0e-6f);
        assertEquals(0.5f, custom.suspensionStiffness(), 1.0e-6f);
        assertEquals(0.8f, custom.suspensionDamping(), 1.0e-6f);
        assertEquals(base.profile(), GroundProfile.STREET);
    }

    @Test
    void bodyLengthIsDerivedFromWheelExtentsWhenNotAuthored() {
        assertEquals(3.5f, GroundPhysicsConfig.defaultsFor(GroundProfile.STREET).bodyLength(),
                1.0e-6f,
                "default wheels z=+/-1.3 and radius 0.45 give 2.6 + 0.9 = 3.5");

        GroundPhysicsConfig street = GroundPhysicsConfig.defaultsFor(GroundProfile.STREET);
        List<GroundPhysicsConfig.WheelPosition> longWheels = List.of(
                new GroundPhysicsConfig.WheelPosition(-0.8f, 0f, 1.4f),
                new GroundPhysicsConfig.WheelPosition(0.8f, 0f, 1.4f),
                new GroundPhysicsConfig.WheelPosition(-0.8f, 0f, -1.4f),
                new GroundPhysicsConfig.WheelPosition(0.8f, 0f, -1.4f));
        assertEquals(3.7f, copy(street, longWheels, 0f).bodyLength(), 1.0e-6f,
                "auto bodyLength = 2 * max|wheel.z| + 2 * default wheelRadius (0.45)");
        assertEquals(5.4f, copy(street, longWheels, 5.4f).bodyLength(), 1.0e-6f,
                "an authored body_length must be preserved");
    }

    @Test
    void bodyLengthOutOfRangeIsRejected() {
        GroundPhysicsConfig d = GroundPhysicsConfig.defaultsFor(GroundProfile.STREET);
        IllegalArgumentException tooLong = assertThrows(IllegalArgumentException.class,
                () -> copy(d, d.wheelPositions(), 16.1f));
        assertTrue(tooLong.getMessage().contains("bodyLength"), tooLong.getMessage());
    }

    private static GroundPhysicsConfig copy(GroundPhysicsConfig d,
                                            List<GroundPhysicsConfig.WheelPosition> wheels,
                                            float bodyLength) {
        return new GroundPhysicsConfig(d.profile(), d.stepHeight(), d.maxForwardSpeed(),
                d.maxReverseSpeed(), d.acceleration(), d.braking(), d.engineBraking(),
                d.handbrakeDecel(), d.turnRateMax(), d.turnRateHighSpeedFactor(),
                d.steeringSmoothing(), d.grip(), d.driftGrip(), d.driftYawGain(),
                d.surfaceFrictionSensitivity(), d.suspensionTravel(), d.suspensionStiffness(),
                d.suspensionDamping(), d.bodyPitchFactor(),
                d.bodyRollFactor(), d.massKg(), d.rollingResistance(), d.dragCoefficient(),
                d.steeringDeadzone(), d.climbSpeed(), d.wheelRadius(), d.wheelbase(),
                d.trackWidth(), d.maxPitchDeg(), d.maxRollDeg(), wheels, bodyLength,
                d.launchControlEnabled(), d.launchChargeSeconds(), d.launchSpeedRatio());
    }

    @Test
    void nanInfinityAndOutOfRangeValuesAreRejected() {
        GroundPhysicsConfig d = GroundPhysicsConfig.defaultsFor(GroundProfile.STREET);
        IllegalArgumentException nanStep = assertThrows(IllegalArgumentException.class,
                () -> new GroundPhysicsConfig(d.profile(), Float.NaN, d.maxForwardSpeed(),
                        d.maxReverseSpeed(), d.acceleration(), d.braking(), d.engineBraking(),
                        d.handbrakeDecel(), d.turnRateMax(), d.turnRateHighSpeedFactor(),
                        d.steeringSmoothing(), d.grip(), d.driftGrip(), d.driftYawGain(),
                        d.surfaceFrictionSensitivity(), d.suspensionTravel(), d.suspensionStiffness(),
                d.suspensionDamping(), d.bodyPitchFactor(),
                        d.bodyRollFactor(), d.massKg(), d.rollingResistance(), d.dragCoefficient(),
                        d.steeringDeadzone(), d.climbSpeed(), d.wheelRadius(), d.wheelbase(),
                        d.trackWidth(), d.maxPitchDeg(), d.maxRollDeg(), d.wheelPositions(), d.bodyLength(),
                        d.launchControlEnabled(), d.launchChargeSeconds(), d.launchSpeedRatio()));
        assertTrue(nanStep.getMessage().contains("stepHeight"), nanStep.getMessage());

        IllegalArgumentException infiniteGrip = assertThrows(IllegalArgumentException.class,
                () -> new GroundPhysicsConfig(d.profile(), d.stepHeight(), d.maxForwardSpeed(),
                        d.maxReverseSpeed(), d.acceleration(), d.braking(), d.engineBraking(),
                        d.handbrakeDecel(), d.turnRateMax(), d.turnRateHighSpeedFactor(),
                        d.steeringSmoothing(), Float.POSITIVE_INFINITY, d.driftGrip(),
                        d.driftYawGain(), d.surfaceFrictionSensitivity(), d.suspensionTravel(),
                        d.suspensionStiffness(), d.suspensionDamping(),
                        d.bodyPitchFactor(), d.bodyRollFactor(), d.massKg(),
                        d.rollingResistance(), d.dragCoefficient(), d.steeringDeadzone(),
                        d.climbSpeed(), d.wheelRadius(), d.wheelbase(), d.trackWidth(),
                        d.maxPitchDeg(), d.maxRollDeg(), d.wheelPositions(), d.bodyLength(),
                        d.launchControlEnabled(), d.launchChargeSeconds(), d.launchSpeedRatio()));
        assertTrue(infiniteGrip.getMessage().contains("grip"), infiniteGrip.getMessage());

        IllegalArgumentException badWheels = assertThrows(IllegalArgumentException.class,
                () -> new GroundPhysicsConfig(d.profile(), d.stepHeight(), d.maxForwardSpeed(),
                        d.maxReverseSpeed(), d.acceleration(), d.braking(), d.engineBraking(),
                        d.handbrakeDecel(), d.turnRateMax(), d.turnRateHighSpeedFactor(),
                        d.steeringSmoothing(), d.grip(), d.driftGrip(), d.driftYawGain(),
                        d.surfaceFrictionSensitivity(), d.suspensionTravel(), d.suspensionStiffness(),
                d.suspensionDamping(), d.bodyPitchFactor(),
                        d.bodyRollFactor(), d.massKg(), d.rollingResistance(), d.dragCoefficient(),
                        d.steeringDeadzone(), d.climbSpeed(), d.wheelRadius(), d.wheelbase(),
                        d.trackWidth(), d.maxPitchDeg(), d.maxRollDeg(), List.of(), d.bodyLength(),
                        d.launchControlEnabled(), d.launchChargeSeconds(), d.launchSpeedRatio()));
        assertTrue(badWheels.getMessage().contains("wheelPositions"), badWheels.getMessage());

        IllegalArgumentException badLaunch = assertThrows(IllegalArgumentException.class,
                () -> new GroundPhysicsConfig(d.profile(), d.stepHeight(), d.maxForwardSpeed(),
                        d.maxReverseSpeed(), d.acceleration(), d.braking(), d.engineBraking(),
                        d.handbrakeDecel(), d.turnRateMax(), d.turnRateHighSpeedFactor(),
                        d.steeringSmoothing(), d.grip(), d.driftGrip(), d.driftYawGain(),
                        d.surfaceFrictionSensitivity(), d.suspensionTravel(), d.suspensionStiffness(),
                d.suspensionDamping(), d.bodyPitchFactor(),
                        d.bodyRollFactor(), d.massKg(), d.rollingResistance(), d.dragCoefficient(),
                        d.steeringDeadzone(), d.climbSpeed(), d.wheelRadius(), d.wheelbase(),
                        d.trackWidth(), d.maxPitchDeg(), d.maxRollDeg(), d.wheelPositions(), d.bodyLength(),
                        true, 1.5f, 0.9f));
        assertTrue(badLaunch.getMessage().contains("launchSpeedRatio"), badLaunch.getMessage());

        assertThrows(IllegalArgumentException.class,
                () -> GroundPhysicsConfig.defaultsFor(null));
        assertThrows(IllegalArgumentException.class, () -> GroundProfile.parse("FLYING"));
    }
}
