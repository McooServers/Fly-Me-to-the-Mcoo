package dev.flymetothemcoo.core.physics;

/**
 * Ground-only landing damage gate for {@code VehicleRuntime} (P6-5 batch 11, issue 5a).
 *
 * <p>The generic collision formula treats every vertical slam above the pack's
 * {@code collision_safe_speed} as a crash. For a ground vehicle that made the drop from a curb,
 * half slab or one-block ledge it can already exceed it: a 0.5-block drop lands at roughly
 * 5.6 m/s, a 1.0-block drop at roughly 8.0 m/s, and a two-block drop at roughly 11.3 m/s. Those
 * are normal driving, not crashes, so a short fall (<= max(2.5, stepHeight * 2.5) blocks) or a
 * landing slower than 11 m/s must deal exactly zero damage. Real cliffs still fall through: the
 * vertical slam keeps growing with {@code MAX_FALL_SPEED}, and a 10-block drop reaches the
 * 24 m/s terminal velocity used by the solver.</p>
 *
 * <p>Pure math, no Minecraft dependency; covered by {@code GroundImpactRulesTest} and the
 * continuous-ladder/drop simulation.</p>
 */
public final class GroundImpactRules {
    /** Any ground fall up to this height is ordinary driving, regardless of stepHeight. */
    public static final double MIN_SAFE_FALL_HEIGHT = 2.5;

    /** Larger vehicles (OFFROAD) may also drop their own step height times this factor safely. */
    public static final double SAFE_STEP_FALL_FACTOR = 2.5;

    /** Landings slower than this are never crash damage, even when the fall height is unknown. */
    public static final double MIN_UNSAFE_VERTICAL_MPS = 11.0;

    private GroundImpactRules() {
    }

    /** Safe fall height for one pack-driven step height. */
    public static double safeFallHeight(float stepHeight) {
        return Math.max(MIN_SAFE_FALL_HEIGHT,
                Math.max(0.0f, stepHeight) * SAFE_STEP_FALL_FACTOR);
    }

    /**
     * True when a landing must not damage a ground vehicle.
     *
     * @param fallHeight       measured from leaving the support surface; NaN when unknown
     * @param verticalSlamMps  downward speed at contact (absolute)
     */
    public static boolean isSafeGroundFall(float stepHeight, double fallHeight,
                                           double verticalSlamMps) {
        boolean shortFall = Double.isFinite(fallHeight)
                && fallHeight <= safeFallHeight(stepHeight);
        boolean slowImpact = Double.isFinite(verticalSlamMps)
                && verticalSlamMps < MIN_UNSAFE_VERTICAL_MPS;
        return shortFall || slowImpact;
    }

    /**
     * Zeroes only the vertical component for a safe ground landing. Horizontal wall hits keep
     * their ordinary {@code collision_safe_speed} handling: a deliberate 30 m/s wall impact still
     * damages the vehicle.
     */
    public static double verticalSlamForDamage(boolean ground, float stepHeight,
                                               double fallHeight, double verticalSlamMps) {
        if (!ground || !isSafeGroundFall(stepHeight, fallHeight, verticalSlamMps)) {
            return verticalSlamMps;
        }
        return 0.0;
    }
}