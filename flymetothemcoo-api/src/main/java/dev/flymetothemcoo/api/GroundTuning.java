package dev.flymetothemcoo.api;

/**
 * Zero-sum ground vehicle handling tuning in {@code [-1, 1]} per axis.
 *
 * <p>Every axis represents a balanced trade-off enforced by the server: moving a slider in either
 * direction improves one trait at the cost of its counterpart, so tuning changes handling
 * personality without producing an unconditionally superior vehicle. {@link #STOCK} leaves the
 * pack configuration untouched.</p>
 *
 * @param gearRatio     {@code -1} shorter gears (faster acceleration, lower top speed),
 *                      {@code +1} taller gears (higher top speed, softer acceleration)
 * @param driftBalance  {@code -1} race grip (higher adhesion, calmer yaw),
 *                      {@code +1} drift bias (easier rear breakaway, wider drift yaw authority)
 * @param brakeBias     {@code -1} stronger foot braking with softer handbrake,
 *                      {@code +1} sharper handbrake initiation with softer foot braking
 * @param suspension    {@code -1} softer springs and more body pitch/roll,
 *                      {@code +1} stiffer springs and flatter attitude
 * @param steeringRatio {@code -1} calmer high-speed steering,
 *                      {@code +1} quicker steering response and higher speed-linked turn rate
 * @since 1.8
 */
public record GroundTuning(float gearRatio, float driftBalance, float brakeBias,
                           float suspension, float steeringRatio) {
    /** Neutral stock tuning: leaves the pack's ground physics unchanged. */
    public static final GroundTuning STOCK = new GroundTuning(0f, 0f, 0f, 0f, 0f);

    public GroundTuning {
        gearRatio = clampAxis(gearRatio);
        driftBalance = clampAxis(driftBalance);
        brakeBias = clampAxis(brakeBias);
        suspension = clampAxis(suspension);
        steeringRatio = clampAxis(steeringRatio);
    }

    /** {@return true when every slider is at its neutral stock position} */
    public boolean isStock() {
        return gearRatio == 0f && driftBalance == 0f && brakeBias == 0f
                && suspension == 0f && steeringRatio == 0f;
    }

    private static float clampAxis(float value) {
        return Float.isFinite(value) ? Math.max(-1f, Math.min(1f, value)) : 0f;
    }
}
