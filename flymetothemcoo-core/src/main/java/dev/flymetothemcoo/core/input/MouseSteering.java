package dev.flymetothemcoo.core.input;

/**
 * Pure-Java mouse-flight steering math shared by the client controller and unit tests.
 *
 * <p>The response is a continuous linear mapping from the angular error to {@code [-1, 1]}.
 * A tiny dead band (default {@code 0.005} of the axis span) removes hand tremor without creating
 * a visible minimum steering step: just outside the band the per-tick yaw increment is a few
 * hundredths of a degree, far below the vanilla 1.4 degree entity-rotation quantum.</p>
 */
public final class MouseSteering {
    /** Full-deflection error span; at 20 degrees of error the input reaches 1.0. */
    public static final float STEERING_ANGLE_DEGREES = 20.0f;
    /** Existing-input feed-forward horizon used by IA's MouseFlight controller. */
    public static final float LOOK_AHEAD_TICKS = 8.0f;
    /** 0.5 % of the axis span = 0.9 deg yaw / 0.45 deg pitch. */
    public static final float DEFAULT_DEADZONE_FRACTION = 0.005f;
    public static final double AIM_RETURN_RAMP_SECONDS = 0.60;
    private static final double AIM_RETURN_RESPONSE = 4.0;
    private static final double AIM_RETURN_MAX_DEGREES_PER_SECOND = 90.0;
    private static final float AIM_CENTER_EPSILON = 0.05f;

    private MouseSteering() {
    }

    /**
     * Maps an angular error to a normalized steering axis.
     *
     * @param errorDegrees signed error (target minus current), already wrapped to [-180, 180]
     * @param deadzoneFraction dead band as a fraction of {@code deadzoneSpanDegrees}
     * @param deadzoneSpanDegrees 180 for yaw, 90 for pitch
     * @param speed controller authority in degrees per tick
     * @param sensitivity user/pack sensitivity multiplier
     * @param currentInput previously smoothed axis, used as feed-forward
     */
    public static float axisInput(float errorDegrees, float deadzoneFraction,
                                  float deadzoneSpanDegrees, float speed, float sensitivity,
                                  float currentInput) {
        if (!Float.isFinite(errorDegrees)) {
            return 0.0f;
        }
        float deadzone = Math.max(0.0f, deadzoneFraction) * deadzoneSpanDegrees;
        if (Math.abs(errorDegrees) <= deadzone) {
            return 0.0f;
        }
        float effectiveSpeed = Math.max(0.0f, speed) * Math.max(0.0f, sensitivity);
        return steeringInput(errorDegrees, effectiveSpeed, currentInput);
    }

    /**
     * Continuous linear steering law: the residual after subtracting the feed-forward of the
     * already applied input is divided by the full-deflection span and clamped.
     */
    public static float steeringInput(float errorDegrees, float speed, float currentInput) {
        if (!Float.isFinite(errorDegrees)) {
            return 0.0f;
        }
        float residual = errorDegrees
                - currentInput * Math.max(0.0f, speed) * LOOK_AHEAD_TICKS;
        return clamp(residual / STEERING_ANGLE_DEGREES, -1.0f, 1.0f);
    }

    /** Per-tick yaw increment in degrees produced by the solver for a smoothed axis value. */
    public static float yawStepDegrees(float smoothedInput, float yawSpeedDegreesPerTick) {
        return Math.max(0.0f, yawSpeedDegreesPerTick) * clamp(smoothedInput, -1.0f, 1.0f);
    }

    /**
     * Amount to subtract from the aim so it returns smoothly along the original side of the nose.
     * {@code returnAge} is the time since the idle delay ended, at the start of this step.
     */
    public static float aimReturnStep(float errorDegrees, float initialSide, double returnAge, double seconds) {
        if (!Float.isFinite(errorDegrees) || !Double.isFinite(returnAge) || returnAge < 0.0
                || !Double.isFinite(seconds) || seconds <= 0.0) {
            return 0.0f;
        }
        double effectiveSeconds = returnAge >= AIM_RETURN_RAMP_SECONDS ? seconds
                : aimReturnIntegral(returnAge + seconds) - aimReturnIntegral(returnAge);
        float distance = Math.abs(errorDegrees);
        double maxStep = AIM_RETURN_MAX_DEGREES_PER_SECOND * effectiveSeconds;
        // An error also changes sign across the yaw seam, as much as 180 degrees away.
        if (distance <= AIM_CENTER_EPSILON || (initialSide * errorDegrees <= 0f && distance <= maxStep)) {
            return errorDegrees;
        }
        double step = Math.min(distance * -Math.expm1(-AIM_RETURN_RESPONSE * effectiveSeconds), maxStep);
        return Math.copySign((float) step, errorDegrees);
    }

    private static double aimReturnIntegral(double age) {
        double progress = age / AIM_RETURN_RAMP_SECONDS;
        // The integral of smoothstep starts flat, then grows linearly once full strength is reached.
        if (progress >= 1.0) {
            return age - 0.5 * AIM_RETURN_RAMP_SECONDS;
        }
        return age * progress * progress * (1.0 - 0.5 * progress);
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}