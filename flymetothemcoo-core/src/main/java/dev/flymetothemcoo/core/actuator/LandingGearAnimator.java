package dev.flymetothemcoo.core.actuator;

/**
 * Two-stage landing-gear animation state machine.
 *
 * <p>Retracting ({@code deployed == false}) first folds the gear, then closes the hatch. Extending
 * ({@code deployed == true}) first opens the hatch, then lowers the gear. The server owns the
 * boolean flag; this class only turns it into smooth client-side progress values.</p>
 */
public final class LandingGearAnimator {
    public static final float EPSILON = 1.0E-4f;

    private LandingGearAnimator() {
    }

    /** Reusable progress pair; owned by one client proxy state. */
    public static final class State {
        public float gear;
        public float hatch;
        public boolean moving;

        public State() {
            snap(true);
        }

        /** Jumps directly to the settled pose, used for the first authoritative state. */
        public void snap(boolean deployed) {
            gear = deployed ? 0f : 1f;
            hatch = deployed ? 0f : 1f;
            moving = false;
        }

        public void advance(boolean deployed, float step) {
            float safeStep = Float.isFinite(step) && step > 0f ? step : 0f;
            if (deployed) {
                if (hatch > EPSILON) {
                    hatch = approach(hatch, 0f, safeStep);
                } else {
                    hatch = 0f;
                    gear = approach(gear, 0f, safeStep);
                }
            } else {
                if (gear < 1f - EPSILON) {
                    gear = approach(gear, 1f, safeStep);
                } else {
                    gear = 1f;
                    hatch = approach(hatch, 1f, safeStep);
                }
            }
            moving = Math.abs(gear - (deployed ? 0f : 1f)) > EPSILON
                    || Math.abs(hatch - (deployed ? 0f : 1f)) > EPSILON;
        }
    }

    public static float approach(float value, float target, float step) {
        float safeValue = Float.isFinite(value) ? value : target;
        if (step <= 0f) {
            return safeValue;
        }
        if (safeValue < target) {
            return Math.min(target, safeValue + step);
        }
        if (safeValue > target) {
            return Math.max(target, safeValue - step);
        }
        return target;
    }
}