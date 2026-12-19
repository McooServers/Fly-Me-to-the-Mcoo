package dev.flymetothemcoo.api;

/**
 * Per-vehicle allowed zero-sum tuning bounds within the global {@code [-1, 1]} spectrum.
 *
 * <p>Servers enforce these bounds authoritatively when applying {@link GroundTuning}, and clients
 * may read them from {@link GroundVehicleParams#tuningBounds()} to constrain tuning sliders and
 * presets to the vehicle's intended handling class.</p>
 *
 * @param gearMin       minimum allowed {@code gearRatio} in {@code [-1, gearMax]}
 * @param gearMax       maximum allowed {@code gearRatio} in {@code [gearMin, 1]}
 * @param driftMin      minimum allowed {@code driftBalance} in {@code [-1, driftMax]}
 * @param driftMax      maximum allowed {@code driftBalance} in {@code [driftMin, 1]}
 * @param brakeMin      minimum allowed {@code brakeBias} in {@code [-1, brakeMax]}
 * @param brakeMax      maximum allowed {@code brakeBias} in {@code [brakeMin, 1]}
 * @param suspensionMin minimum allowed {@code suspension} in {@code [-1, suspensionMax]}
 * @param suspensionMax maximum allowed {@code suspension} in {@code [suspensionMin, 1]}
 * @param steeringMin   minimum allowed {@code steeringRatio} in {@code [-1, steeringMax]}
 * @param steeringMax   maximum allowed {@code steeringRatio} in {@code [steeringMin, 1]}
 * @since 1.8
 */
public record GroundTuningBounds(
        float gearMin, float gearMax,
        float driftMin, float driftMax,
        float brakeMin, float brakeMax,
        float suspensionMin, float suspensionMax,
        float steeringMin, float steeringMax) {

    /** Unconstrained bounds covering the full {@code [-1, 1]} range on every axis. */
    public static final GroundTuningBounds FULL = new GroundTuningBounds(
            -1f, 1f, -1f, 1f, -1f, 1f, -1f, 1f, -1f, 1f);

    public GroundTuningBounds {
        gearMin = clampMin(gearMin);
        gearMax = clampMax(gearMax, gearMin);
        driftMin = clampMin(driftMin);
        driftMax = clampMax(driftMax, driftMin);
        brakeMin = clampMin(brakeMin);
        brakeMax = clampMax(brakeMax, brakeMin);
        suspensionMin = clampMin(suspensionMin);
        suspensionMax = clampMax(suspensionMax, suspensionMin);
        steeringMin = clampMin(steeringMin);
        steeringMax = clampMax(steeringMax, steeringMin);
    }

    /** Clamps {@code tuning} to this vehicle's allowed bounds. */
    public GroundTuning clamp(GroundTuning tuning) {
        GroundTuning src = tuning == null ? GroundTuning.STOCK : tuning;
        return new GroundTuning(
                clamp(src.gearRatio(), gearMin, gearMax),
                clamp(src.driftBalance(), driftMin, driftMax),
                clamp(src.brakeBias(), brakeMin, brakeMax),
                clamp(src.suspension(), suspensionMin, suspensionMax),
                clamp(src.steeringRatio(), steeringMin, steeringMax));
    }

    /** {@return true when every axis allows the full {@code [-1, 1]} range} */
    public boolean isFull() {
        return gearMin == -1f && gearMax == 1f
                && driftMin == -1f && driftMax == 1f
                && brakeMin == -1f && brakeMax == 1f
                && suspensionMin == -1f && suspensionMax == 1f
                && steeringMin == -1f && steeringMax == 1f;
    }

    private static float clampMin(float v) {
        return Float.isFinite(v) ? Math.max(-1f, Math.min(1f, v)) : -1f;
    }

    private static float clampMax(float v, float min) {
        float clamped = Float.isFinite(v) ? Math.max(-1f, Math.min(1f, v)) : 1f;
        return Math.max(min, clamped);
    }

    private static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }
}
