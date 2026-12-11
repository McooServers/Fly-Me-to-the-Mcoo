package dev.flymetothemcoo.core.actuator;

/**
 * Smoothing helper for one door's open/closed progress. Direction-change detection is kept here so
 * door audio and model variables use exactly the same notion of "opening"/"closing".
 */
public final class DoorAnimator {
    public static final int NONE = 0;
    public static final int OPENING = 1;
    public static final int CLOSING = 2;

    private DoorAnimator() {
    }

    /** Moves {@code progress} toward the target by one frame/tick step. */
    public static float approach(float progress, boolean open, int moveTicks) {
        float target = open ? 1f : 0f;
        float step = 1f / Math.max(DoorConfig.MIN_MOVE_TICKS, moveTicks);
        return LandingGearAnimator.approach(progress, target, step);
    }

    /**
     * Compares the previous and current authoritative flags and reports a direction change.
     * No event fires for the first sample that seeds the client state.
     */
    public static int directionChange(boolean wasOpen, boolean isOpen, boolean initialized) {
        if (!initialized || wasOpen == isOpen) {
            return NONE;
        }
        return isOpen ? OPENING : CLOSING;
    }
}