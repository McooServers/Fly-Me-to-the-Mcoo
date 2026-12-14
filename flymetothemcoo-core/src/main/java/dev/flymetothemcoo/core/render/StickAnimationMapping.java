package dev.flymetothemcoo.core.render;

/**
 * Pure mapping from pilot telemetry to the BlockBench stick variables authored by the Civilian
 * Aviation packs.
 *
 * <p>The telemetry convention is {@code pressingX = left}, {@code pressingZ = push/nose-down};
 * {@code pressingY} is the collective/throttle and never drives the stick. Civilian Aviation
 * feeds {@code lever_stick} from the longitudinal axis and {@code lever_stick_z} from the lateral
 * axis; its models negate the lateral variable themselves ({@code rotation.z = -lever_stick_z *
 * 15}), so a positive lateral value tilts the stick left. The legacy {@code stick} and
 * {@code stick_animation} variables follow the same lateral axis.</p>
 *
 * <p>All methods are allocation-free and saturate to the symmetric {@code [-1, 1]} range, matching
 * the vehicle physics input contract.</p>
 */
public final class StickAnimationMapping {
    private StickAnimationMapping() {
    }

    /** {@code lever_stick} drives {@code stick_l}/{@code stick_r} pitch: positive is push/forward. */
    public static float leverStick(float pressingZ) {
        return clampUnit(pressingZ);
    }

    /** {@code lever_stick_z} drives roll: positive is left, and the model applies the minus sign. */
    public static float leverStickZ(float pressingX) {
        return clampUnit(pressingX);
    }

    /** Legacy Civilian Aviation {@code stick} variable, lateral like {@code lever_stick_z}. */
    public static float stick(float pressingX) {
        return clampUnit(pressingX);
    }

    /** Legacy Civilian Aviation {@code stick_animation} variable, lateral. */
    public static float stickAnimation(float pressingX) {
        return clampUnit(pressingX);
    }

    private static float clampUnit(float value) {
        if (!Float.isFinite(value)) {
            return 0f;
        }
        return Math.max(-1f, Math.min(1f, value));
    }
}