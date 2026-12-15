package dev.flymetothemcoo.core.physics;

/**
 * Pure-Java water-intrusion rule for {@code GROUND} vehicles (P6-13 batch 18).
 *
 * <p>A ground vehicle is considered waterlogged the moment real water reaches the lower body:
 * the rule samples a grid inside the chassis footprint (three lateral by three longitudinal
 * points, inset from the edges so a dry bank edge cannot accidentally sample the adjacent water
 * column) and asks an injected {@link WaterSurfaceProbe} for the visible water surface at each
 * point. The probe must only answer for genuine water fluid blocks; rain is never a fluid block
 * and therefore can never trigger damage.</p>
 *
 * <p>The class deliberately contains no Minecraft imports (Iron Law 5): the adapter feeds it a
 * {@code FluidState}-backed probe and owns the actual damage, state switch, telemetry and audio
 * feedback.</p>
 */
public final class GroundWaterProbe {

    /**
     * Water must reach this height above the feet to count as entering the vehicle. It sits above
     * the 0.125-block puddle/flow surface (a mere splash) but below the body's visual underbelly,
     * so driving into a real one-block river or pool triggers immediately while a dry bank edge
     * never does.
     */
    public static final float SUBMERSION_DEPTH = 0.30f;

    /** Samples stay this far inside the body so touching a bank edge is not "in the water". */
    private static final double BODY_INSET = 0.30;

    private static final int LATERAL_SAMPLES = 3;
    private static final int LONGITUDINAL_SAMPLES = 3;

    /** Highest visible water surface at a horizontal position, or {@link Double#NaN}. */
    @FunctionalInterface
    public interface WaterSurfaceProbe {
        /**
         * @param x world X of the sample point
         * @param y world Y of the sample point (the submersion threshold)
         * @param z world Z of the sample point
         * @return the absolute Y of the water surface when the queried position holds real water,
         *         or {@link Double#NaN} otherwise
         */
        double waterSurfaceY(double x, double y, double z);
    }

    private GroundWaterProbe() {
    }

    /**
     * Server-authoritative trigger gate. Only a live {@code GROUND} vehicle already underwater is
     * damaged; a damaged/fuelled-out vehicle is skipped so the log/feedback fires exactly once per
     * damage event. Air vehicles always return {@code false} (their water buoyancy is untouched).
     */
    public static boolean shouldDamage(boolean ground, float health, boolean submerged) {
        return ground && submerged && health > 0f;
    }

    /** True when water reaches the submersion threshold anywhere inside the chassis footprint. */
    public static boolean isSubmerged(double centerX, double feetY, double centerZ,
                                      float width, float bodyLength, float yawDeg,
                                      WaterSurfaceProbe probe) {
        if (probe == null || !Double.isFinite(centerX) || !Double.isFinite(feetY)
                || !Double.isFinite(centerZ) || !Float.isFinite(yawDeg)) {
            return false;
        }
        double threshold = feetY + SUBMERSION_DEPTH;
        double yawRadians = Math.toRadians(yawDeg);
        double forwardX = -Math.sin(yawRadians);
        double forwardZ = Math.cos(yawRadians);
        double rightX = Math.cos(yawRadians);
        double rightZ = Math.sin(yawRadians);
        double halfWidth = Math.max(0.01, width * 0.5) * (1.0 - BODY_INSET);
        double halfLength = Math.max(0.01, bodyLength * 0.5) * (1.0 - BODY_INSET);
        for (int longitudinal = 0; longitudinal < LONGITUDINAL_SAMPLES; longitudinal++) {
            double along = LONGITUDINAL_SAMPLES == 1 ? 0.0
                    : -1.0 + 2.0 * longitudinal / (LONGITUDINAL_SAMPLES - 1);
            for (int lateral = 0; lateral < LATERAL_SAMPLES; lateral++) {
                double across = LATERAL_SAMPLES == 1 ? 0.0
                        : -1.0 + 2.0 * lateral / (LATERAL_SAMPLES - 1);
                double sampleX = centerX + forwardX * halfLength * along
                        + rightX * halfWidth * across;
                double sampleZ = centerZ + forwardZ * halfLength * along
                        + rightZ * halfWidth * across;
                double surface = probe.waterSurfaceY(sampleX, threshold, sampleZ);
                if (Double.isFinite(surface) && surface >= threshold - 1.0E-3) {
                    return true;
                }
            }
        }
        return false;
    }
}