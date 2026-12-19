package dev.flymetothemcoo.core.physics;

/**
 * Server-authoritative zero-sum tuning projection over a pack's {@link GroundPhysicsConfig}.
 *
 * <p>Every axis is clamped to {@code [-1, 1]} and applies a bounded trade-off so tuning reshapes
 * driving character without allowing an all-stats-up vehicle. Stock input (all zeros) returns the
 * original {@code base} instance directly with zero allocation.</p>
 */
public final class GroundTuningMath {
    private GroundTuningMath() {
    }

    public static GroundPhysicsConfig apply(GroundPhysicsConfig base, float gearRatio,
                                            float driftBalance, float brakeBias,
                                            float suspension, float steeringRatio) {
        float g = clampAxis(gearRatio);
        float d = clampAxis(driftBalance);
        float b = clampAxis(brakeBias);
        float s = clampAxis(suspension);
        float t = clampAxis(steeringRatio);
        if (g == 0f && d == 0f && b == 0f && s == 0f && t == 0f) {
            return base;
        }
        // 1. Gear ratio: shorter (-1) boosts acceleration at the cost of top speed; taller (+1) reverses it.
        float maxForwardSpeed = clamp(base.maxForwardSpeed() * (1f + 0.14f * g), 1f, 80f);
        float maxReverseSpeed = clamp(base.maxReverseSpeed() * (1f + 0.10f * g), 0f, 40f);
        float acceleration = clamp(base.acceleration() * (1f - 0.18f * g), 0.5f, 40f);

        // 2. Drift balance: race (-1) adds grip and calms yaw; drift (+1) loosens rear grip and adds yaw authority.
        float grip = clamp(base.grip() * (1f - 0.14f * d), 0.05f, 1f);
        float driftGrip = clamp(base.driftGrip() * (1f - 0.24f * d), 0.05f, 1f);
        float driftYawGain = clamp(base.driftYawGain() * (1f + 0.22f * d), 0.5f, 3f);

        // 3. Brake bias: front/stable (-1) strengthens foot braking; rear/handbrake (+1) sharpens initiation.
        float braking = clamp(base.braking() * (1f - 0.15f * b), 0.5f, 60f);
        float handbrakeDecel = clamp(base.handbrakeDecel() * (1f + 0.22f * b), 0f, 60f);

        // 4. Suspension: soft (-1) softens springs and exaggerates pitch/roll; stiff (+1) tightens and flattens.
        float suspensionStiffness = clamp(base.suspensionStiffness() * (1f + 0.30f * s), 0.05f, 1f);
        float suspensionDamping = clamp(base.suspensionDamping() * (1f + 0.25f * s), 0.05f, 1f);
        float bodyPitchFactor = clamp(base.bodyPitchFactor() * (1f - 0.35f * s), 0f, 2f);
        float bodyRollFactor = clamp(base.bodyRollFactor() * (1f - 0.35f * s), 0f, 2f);

        // 5. Steering ratio: highway (-1) calms high-speed steering; agile (+1) speeds up rack and speed turn rate.
        float turnRateMax = clamp(base.turnRateMax() * (1f + 0.12f * t), 5f, 360f);
        float turnRateHighSpeedFactor = clamp(base.turnRateHighSpeedFactor() - 0.18f * t, 0f, 0.95f);
        float steeringSmoothing = clamp(base.steeringSmoothing() * (1f + 0.25f * t), 0.01f, 1f);

        return new GroundPhysicsConfig(
                base.profile(), base.stepHeight(), maxForwardSpeed, maxReverseSpeed, acceleration,
                braking, base.engineBraking(), handbrakeDecel, turnRateMax, turnRateHighSpeedFactor,
                steeringSmoothing, grip, driftGrip, driftYawGain, base.surfaceFrictionSensitivity(),
                base.suspensionTravel(), suspensionStiffness, suspensionDamping, bodyPitchFactor,
                bodyRollFactor, base.massKg(), base.rollingResistance(), base.dragCoefficient(),
                base.steeringDeadzone(), base.climbSpeed(), base.wheelRadius(), base.wheelbase(),
                base.trackWidth(), base.maxPitchDeg(), base.maxRollDeg(), base.wheelPositions(),
                base.bodyLength(), base.launchControlEnabled(), base.launchChargeSeconds(),
                base.launchSpeedRatio(), base.tireType());
    }

    private static float clampAxis(float value) {
        return Float.isFinite(value) ? Math.max(-1f, Math.min(1f, value)) : 0f;
    }

    private static float clamp(float value, float min, float max) {
        return Float.isFinite(value) ? Math.max(min, Math.min(max, value)) : min;
    }
}
