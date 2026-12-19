package dev.flymetothemcoo.core.physics;

/**
 * Per-vehicle allowed tuning bounds inside the global {@code [-1, 1]} zero-sum spectrum.
 *
 * <p>Each vehicle profile defines a default sub-range (for example, {@link GroundProfile#FORMULA}
 * stays in the high-grip end of {@code driftBalance} while {@link GroundProfile#DRIFT} stays in
 * the drift-biased end), and packs may override any axis in {@code ground.tuning_bounds}.</p>
 */
public record GroundTuningBounds(
        float gearMin, float gearMax,
        float driftMin, float driftMax,
        float brakeMin, float brakeMax,
        float suspensionMin, float suspensionMax,
        float steeringMin, float steeringMax) {

    /** Full unconstrained spectrum across all five axes. */
    public static final GroundTuningBounds FULL = new GroundTuningBounds(
            -1f, 1f, -1f, 1f, -1f, 1f, -1f, 1f, -1f, 1f);

    public GroundTuningBounds {
        requireAxis("gear_ratio", gearMin, gearMax);
        requireAxis("drift_balance", driftMin, driftMax);
        requireAxis("brake_bias", brakeMin, brakeMax);
        requireAxis("suspension", suspensionMin, suspensionMax);
        requireAxis("steering_ratio", steeringMin, steeringMax);
    }

    /** Returns the built-in default tuning sub-range for {@code profile}. */
    public static GroundTuningBounds defaultsFor(GroundProfile profile) {
        if (profile == null) {
            return FULL;
        }
        return switch (profile) {
            case STREET -> new GroundTuningBounds(
                    -0.70f, 0.70f,
                    -0.60f, 0.65f,
                    -0.70f, 0.70f,
                    -0.75f, 0.70f,
                    -0.70f, 0.70f);
            case RACE -> new GroundTuningBounds(
                    -0.60f, 0.90f,
                    -0.90f, 0.25f,
                    -0.90f, 0.30f,
                    0.00f, 0.95f,
                    -0.60f, 0.80f);
            case FORMULA -> new GroundTuningBounds(
                    -0.50f, 1.00f,
                    -1.00f, -0.35f,
                    -1.00f, 0.05f,
                    0.35f, 1.00f,
                    -0.40f, 0.90f);
            case DRIFT -> new GroundTuningBounds(
                    -0.85f, 0.35f,
                    0.15f, 1.00f,
                    -0.20f, 1.00f,
                    -0.40f, 0.75f,
                    0.00f, 1.00f);
            case OFFROAD -> new GroundTuningBounds(
                    -1.00f, 0.25f,
                    -0.40f, 0.50f,
                    -0.60f, 0.60f,
                    -1.00f, 0.20f,
                    -0.60f, 0.50f);
        };
    }

    public float clampGear(float value) { return clamp(value, gearMin, gearMax); }
    public float clampDrift(float value) { return clamp(value, driftMin, driftMax); }
    public float clampBrake(float value) { return clamp(value, brakeMin, brakeMax); }
    public float clampSuspension(float value) { return clamp(value, suspensionMin, suspensionMax); }
    public float clampSteering(float value) { return clamp(value, steeringMin, steeringMax); }

    private static float clamp(float value, float min, float max) {
        if (!Float.isFinite(value)) {
            return Math.max(min, Math.min(max, 0f));
        }
        return Math.max(min, Math.min(max, value));
    }

    private static void requireAxis(String name, float min, float max) {
        if (!Float.isFinite(min) || !Float.isFinite(max)
                || min < -1f || max > 1f || min > max) {
            throw new IllegalArgumentException("GROUND_INVALID: tuning_bounds." + name
                    + " must be finite with -1 <= min <= max <= 1, got [" + min + ", " + max + "]");
        }
    }
}
