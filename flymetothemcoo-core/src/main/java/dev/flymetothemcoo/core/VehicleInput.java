package dev.flymetothemcoo.core;

/**
 * One throttled control sample from the client. Values are always clamped and validated again on
 * the server; the client never sends positions or state. Legacy steering is left-positive.
 * Advanced yaw and roll are right-positive and never feed the legacy steering channel.
 */
public record VehicleInput(int seq, float throttle, float steer, float pitch, boolean brake,
                           float yaw, float roll, boolean advanced, boolean bodyAxes,
                           boolean rotorAxes, float lateral, boolean spaceshipAxes, float longitudinal) {
    public static final float MAX_AXIS = 1f;

    public VehicleInput(int seq, float throttle, float steer, float pitch, boolean brake) {
        this(seq, throttle, steer, pitch, brake, 0f, 0f, false, false, false, 0f, false, 0f);
    }

    public static VehicleInput axes(int seq, float throttle, float yaw, float pitch, float roll,
                                    boolean brake) {
        return new VehicleInput(seq, throttle, 0f, pitch, brake, yaw, roll, true, false, false, 0f, false, 0f);
    }

    public static VehicleInput rotor(int seq, float throttle, float yaw, float pitch, float roll,
                                     float lateral) {
        return new VehicleInput(seq, throttle, 0f, pitch, false, yaw, roll, true, true, true, lateral, false, 0f);
    }

    public static VehicleInput spaceship(int seq, float throttle, float yaw, float pitch, float roll,
                                          float longitudinal) {
        return spaceship(seq, throttle, yaw, pitch, roll, longitudinal, 0f, true);
    }

    public static VehicleInput spaceship(int seq, float throttle, float yaw, float pitch, float roll,
                                          float longitudinal, float lateral, boolean bodyAxes) {
        return new VehicleInput(seq, throttle, 0f, pitch, false, yaw, roll, true, bodyAxes, false, lateral,
                true, longitudinal);
    }

    /** Apply the per-session interpretation after server validation of the existing axes payload. */
    public VehicleInput withBodyAxes() {
        return advanced && !bodyAxes && !spaceshipAxes
                ? new VehicleInput(seq, throttle, steer, pitch, brake, yaw, roll, true, true, false, 0f, false, 0f)
                : this;
    }

    public static VehicleInput idle(int seq) {
        return new VehicleInput(seq, 0f, 0f, 0f, false);
    }

    public VehicleInput clamped() {
        return advanced
                ? new VehicleInput(seq, clamp(throttle), 0f, clamp(pitch), brake,
                        clamp(yaw), clamp(roll), true, bodyAxes, rotorAxes, clamp(lateral),
                        spaceshipAxes, clamp(longitudinal))
                : new VehicleInput(seq, clamp(throttle), clamp(steer), clamp(pitch), brake);
    }

    public boolean isIdle() {
        return throttle == 0f && steer == 0f && pitch == 0f && yaw == 0f && roll == 0f
                && lateral == 0f && longitudinal == 0f && !brake;
    }

    private static float clamp(float value) {
        if (!Float.isFinite(value)) {
            return 0f;
        }
        return Math.max(-MAX_AXIS, Math.min(MAX_AXIS, value));
    }
}
