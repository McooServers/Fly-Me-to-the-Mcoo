package dev.flymetothemcoo.core.physics;

import dev.flymetothemcoo.core.ia.VehicleProperties;
import dev.flymetothemcoo.core.ia.VehicleStat;

/** Attitude rate and braking assistance for ordinary, powered helicopter flight. */
final class HelicopterAssist {
    private static final float HELD_DAMPING = 0.9f;
    private static final float YAW_FOLLOW = 0.35f;
    private static final double VERTICAL_ACCELERATION_MPS2 = 12.0;

    private static final float MAX_RATE = 3.45f; // degrees per tick
    private static final float MAX_ACCELERATION = 0.90f; // degrees per tick squared
    private static final float RELEASE_FREQUENCY = 0.18f; // per tick
    private static final float REFERENCE_MAX_RATE = 3.0f;
    private static final float REFERENCE_MAX_ACCELERATION = 0.60f;
    private static final float RELEASE_ANGLE_GAIN = 0.35f;
    private static final float SETTLE_ANGLE = 0.05f;
    private static final float SETTLE_RATE = 0.0005f;

    private final double climbMps;
    private final double descentMps;
    private final double brakeAccelerationMps2;
    private final float releaseDamping;
    private final AttitudeAxis pitch = new AttitudeAxis(0.24f);
    private final AttitudeAxis roll = new AttitudeAxis(0.44f);

    private float yawRate;

    HelicopterAssist(VehicleProperties properties) {
        climbMps = bounded(properties, VehicleStat.HELICOPTER_CLIMB_SPEED, 0.5f, 16f);
        descentMps = bounded(properties, VehicleStat.HELICOPTER_DESCENT_SPEED, 0.5f, 16f);
        brakeAccelerationMps2 = bounded(properties, VehicleStat.HELICOPTER_BRAKE_ACCELERATION, 2f, 24f);
        releaseDamping = bounded(properties, VehicleStat.HELICOPTER_ATTITUDE_DAMPING, 0.35f, 0.95f);
    }

    void reset() {
        pitch.reset();
        roll.reset();
        yawRate = 0f;
    }

    float updatePitch(float angle, float target, boolean held) {
        return pitch.step(angle, target, held, releaseDamping);
    }

    float updateRoll(float angle, float target, boolean held) {
        return roll.step(angle, target, held, releaseDamping);
    }

    /** Shaped release command; the solver derives the brake authority from this angle. */
    float pitchReference() {
        return pitch.referenceAngle;
    }

    /** Shaped release command; the solver derives the brake authority from this angle. */
    float rollReference() {
        return roll.referenceAngle;
    }

    float updateYawRate(float target) {
        yawRate += (target - yawRate) * YAW_FOLLOW;
        if (target == 0f && Math.abs(yawRate) < 0.001f) {
            yawRate = 0f;
        }
        return yawRate;
    }

    double verticalStep(double velocity, float input, double authority, double ticksPerSecond) {
        double target = input * (input >= 0f ? climbMps : descentMps) / ticksPerSecond;
        double limit = VERTICAL_ACCELERATION_MPS2 * authority / (ticksPerSecond * ticksPerSecond);
        return velocityStep(velocity, target, limit);
    }

    double brakeStep(double velocity, double tiltAuthority, double ticksPerSecond) {
        double limit = brakeAccelerationMps2 * tiltAuthority / (ticksPerSecond * ticksPerSecond);
        return velocityStep(velocity, 0.0, limit);
    }

    static double velocityStep(double velocity, double target, double limit) {
        return Math.clamp((target - velocity) * 0.30, -limit, limit);
    }

    private static float bounded(VehicleProperties properties, VehicleStat stat, float min, float max) {
        float value = properties.get(stat);
        return Float.isFinite(value) ? Math.clamp(value, min, max) : stat.defaultValue();
    }

    private static final class AttitudeAxis {
        private final float heldFrequency;
        private float rate;
        private float referenceAngle;
        private float referenceRate;
        private boolean releasing;

        AttitudeAxis(float heldFrequency) {
            this.heldFrequency = heldFrequency;
        }

        void reset() {
            rate = 0f;
            referenceAngle = 0f;
            referenceRate = 0f;
            releasing = false;
        }

        float step(float angle, float target, boolean held, float damping) {
            float requestedRate;
            if (held) {
                releasing = false;
                requestedRate = rate + springAcceleration(target - angle, rate, heldFrequency, HELD_DAMPING);
            } else {
                if (!releasing) {
                    referenceAngle = angle;
                    referenceRate = rate;
                    releasing = true;
                }
                advanceReference(target, damping);
                requestedRate = referenceRate + (referenceAngle - angle) * RELEASE_ANGLE_GAIN;
            }

            // Keep the same angular momentum through a press, release or immediate reversal.
            float boundedRate = Math.clamp(requestedRate, -MAX_RATE, MAX_RATE);
            rate += Math.clamp(boundedRate - rate, -MAX_ACCELERATION, MAX_ACCELERATION);
            float nextAngle = Math.clamp(angle + rate, -AdvancedControls.ROTOR_LIMIT, AdvancedControls.ROTOR_LIMIT);
            rate = Math.clamp(nextAngle - angle, -MAX_RATE, MAX_RATE);

            if (!held && target == 0f && Math.abs(referenceAngle) < SETTLE_ANGLE
                    && Math.abs(nextAngle) < SETTLE_ANGLE && Math.abs(referenceRate) < SETTLE_RATE
                    && Math.abs(rate) < SETTLE_RATE) {
                referenceAngle = 0f;
                referenceRate = 0f;
                rate = 0f;
                return 0f;
            }
            return nextAngle;
        }

        private void advanceReference(float target, float damping) {
            float acceleration = springAcceleration(target - referenceAngle, referenceRate, RELEASE_FREQUENCY, damping);
            referenceRate += Math.clamp(acceleration, -REFERENCE_MAX_ACCELERATION, REFERENCE_MAX_ACCELERATION);
            referenceRate = Math.clamp(referenceRate, -REFERENCE_MAX_RATE, REFERENCE_MAX_RATE);
            referenceAngle = Math.clamp(referenceAngle + referenceRate,
                    -AdvancedControls.ROTOR_LIMIT, AdvancedControls.ROTOR_LIMIT);
        }

        private static float springAcceleration(float angleError, float angularRate, float frequency, float damping) {
            return angleError * frequency * frequency - 2f * damping * frequency * angularRate;
        }
    }
}
