package dev.flymetothemcoo.core;

/**
 * One throttled control sample from the client. Values are always clamped and validated again on
 * the server; the client never sends positions or state.
 */
public record VehicleInput(int seq, float throttle, float steer, float pitch, boolean brake) {
    public static final float MAX_AXIS = 1f;

    public static VehicleInput idle(int seq) {
        return new VehicleInput(seq, 0f, 0f, 0f, false);
    }

    public VehicleInput clamped() {
        return new VehicleInput(seq, clamp(throttle), clamp(steer), clamp(pitch), brake);
    }

    public boolean isIdle() {
        return throttle == 0f && steer == 0f && pitch == 0f && !brake;
    }

    private static float clamp(float value) {
        if (Float.isNaN(value)) {
            return 0f;
        }
        return Math.max(-MAX_AXIS, Math.min(MAX_AXIS, value));
    }
}