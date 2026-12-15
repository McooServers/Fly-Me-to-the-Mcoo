package dev.flymetothemcoo.core.physics;

/**
 * Read-only ground telemetry snapshot for animation, lights and HUD consumers (P6-2).
 *
 * <p>Angles are degrees, speeds are metres per second ({@code forwardSpeedMps} keeps the sign,
 * negative while reversing). Suspension values are relative travel in blocks, clamped to the
 * configured travel. This record is intentionally separate from {@link VehiclePhysicsState} so the
 * existing wire/save surface stays untouched.</p>
 */
public record GroundStateSnapshot(
        float wheelSpinDeg,
        float wheelSteerDeg,
        float steeringWheelNorm,
        float forwardSpeedMps,
        float speedMps,
        float driftAngleDeg,
        float bodyPitchDynDeg,
        float bodyRollDynDeg,
        float suspensionFl,
        float suspensionFr,
        float suspensionRl,
        float suspensionRr,
        boolean braking,
        boolean reversing,
        boolean handbraking,
        boolean drifting,
        boolean onGround,
        float launchCharge,
        boolean turnLeft,
        boolean turnRight,
        boolean hazard) {
}
