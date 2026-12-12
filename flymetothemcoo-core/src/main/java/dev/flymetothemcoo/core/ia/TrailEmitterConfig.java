package dev.flymetothemcoo.core.ia;

/**
 * One pack-configured visual trail emitter ({@code VEHICLE_PACK_SPEC.md} §4.5.4).
 *
 * <p>Offsets are local vehicle-space coordinates, rotated by the smoothed yaw/pitch/roll before
 * sampling, so the same schema works for fixed-wing ribbons and vanilla particle trails.</p>
 *
 * @param x        local offset X in blocks
 * @param y        local offset Y in blocks
 * @param z        local offset Z in blocks
 * @param minSpeed minimum speed in blocks/second for this emitter to fire
 * @param interval sample or spawn interval in client ticks (1..20)
 * @param lifetime visual lifetime in ticks (2..100)
 * @param spread   wake perturbation or particle jitter in blocks (0..1)
 */
public record TrailEmitterConfig(float x, float y, float z, float minSpeed, int interval,
                                 int lifetime, float spread) {

    public static final int MAX_TRAILS = 16;
    public static final float DEFAULT_AIR_MIN_SPEED = 4.0f;
    public static final float DEFAULT_GROUND_MIN_SPEED = 2.0f;
    public static final int DEFAULT_INTERVAL = 1;
    public static final int DEFAULT_LIFETIME = 20;
    public static final float DEFAULT_SPREAD = 0.04f;
    public static final int MIN_INTERVAL = 1;
    public static final int MAX_INTERVAL = 20;
    public static final int MIN_LIFETIME = 2;
    public static final int MAX_LIFETIME = 100;
    public static final float MAX_SPREAD = 1.0f;

    public TrailEmitterConfig {
        if (!Float.isFinite(x)) {
            x = 0f;
        }
        if (!Float.isFinite(y)) {
            y = 0f;
        }
        if (!Float.isFinite(z)) {
            z = 0f;
        }
        if (!Float.isFinite(minSpeed) || minSpeed < 0f) {
            minSpeed = 0f;
        }
        interval = Math.max(MIN_INTERVAL, Math.min(MAX_INTERVAL, interval));
        lifetime = Math.max(MIN_LIFETIME, Math.min(MAX_LIFETIME, lifetime));
        if (!Float.isFinite(spread) || spread < 0f) {
            spread = 0f;
        }
        spread = Math.min(MAX_SPREAD, spread);
    }

    /** Default min speed for a vehicle type when the pack omits {@code min_speed}. */
    public static float defaultMinSpeed(boolean air) {
        return air ? DEFAULT_AIR_MIN_SPEED : DEFAULT_GROUND_MIN_SPEED;
    }
}
