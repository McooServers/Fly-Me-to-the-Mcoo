package dev.flymetothemcoo.core.physics;

import dev.flymetothemcoo.core.ia.VehicleProperties;
import dev.flymetothemcoo.core.ia.VehicleStat;

/** Rate state for ordinary, powered helicopter flight. The solver owns pose and velocity. */
final class HelicopterAssist {
    private static final float PITCH_FREQUENCY = 0.24f; // radians per tick
    private static final float ROLL_FREQUENCY = 0.44f;
    private static final float HELD_DAMPING = 0.9f;
    private static final float YAW_FOLLOW = 0.35f;
    private static final double VERTICAL_ACCELERATION_MPS2 = 12.0;

    private final double climbMps;
    private final double descentMps;
    private final double brakeAccelerationMps2;
    private final float releaseDamping;

    private float pitchRate;
    private float rollRate;
    private float yawRate;

    HelicopterAssist(VehicleProperties properties) {
        climbMps = bounded(properties, VehicleStat.HELICOPTER_CLIMB_SPEED, 0.5f, 16f);
        descentMps = bounded(properties, VehicleStat.HELICOPTER_DESCENT_SPEED, 0.5f, 16f);
        brakeAccelerationMps2 = bounded(properties, VehicleStat.HELICOPTER_BRAKE_ACCELERATION, 2f, 24f);
        releaseDamping = bounded(properties, VehicleStat.HELICOPTER_ATTITUDE_DAMPING, 0.35f, 0.85f);
    }

    void reset() {
        pitchRate = 0f;
        rollRate = 0f;
        yawRate = 0f;
    }

    float updatePitch(float angle, float target, boolean held) {
        pitchRate = attitudeRate(pitchRate, angle, target, held, PITCH_FREQUENCY);
        return Math.clamp(angle + pitchRate, -AdvancedControls.ROTOR_LIMIT, AdvancedControls.ROTOR_LIMIT);
    }

    float updateRoll(float angle, float target, boolean held) {
        rollRate = attitudeRate(rollRate, angle, target, held, ROLL_FREQUENCY);
        return Math.clamp(angle + rollRate, -AdvancedControls.ROTOR_LIMIT, AdvancedControls.ROTOR_LIMIT);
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

    private float attitudeRate(float rate, float angle, float target, boolean held, float frequency) {
        float damping = held ? HELD_DAMPING : releaseDamping;
        return rate * (1f - 2f * damping * frequency)
                + (target - angle) * frequency * frequency;
    }

    private static float bounded(VehicleProperties properties, VehicleStat stat, float min, float max) {
        float value = properties.get(stat);
        return Float.isFinite(value) ? Math.clamp(value, min, max) : stat.defaultValue();
    }
}
