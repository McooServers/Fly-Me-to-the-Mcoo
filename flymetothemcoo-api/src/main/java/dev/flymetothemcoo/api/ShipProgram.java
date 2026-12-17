package dev.flymetothemcoo.api;

/**
 * Immutable visual flight procedure snapshot reported by a spaceship pilot. It describes what the
 * model animation should display and never grants any control authority.
 *
 * <p>The snapshot follows the same 10 Hz replay clock as {@link VehicleAttitude}. Use
 * {@link FlyMeApi#currentShipProgram()} for the local pilot or
 * {@link FlyMeApi#shipProgram(String)} for any tracked instance.</p>
 *
 * @param phase current stage
 * @param progress normalized progress of the whole active procedure
 * @since 1.6
 */
public record ShipProgram(Phase phase, float progress) {
    /**
     * Stable model and wire identifiers. Ordinals are part of the {@code control_ship_program}
     * protocol and must never be reordered.
     *
     * @since 1.6
     */
    public enum Phase {
        /** On the ground with no procedure running. */
        IDLE,
        /** Takeoff has been requested and the pilot is confirming it. */
        TAKEOFF_CONFIRM,
        /** Automatic lift-off is progressing. */
        LIFT_OFF,
        /** Landing has been requested and the pilot is confirming it. */
        LANDING_CONFIRM,
        /** The ship is leveling its attitude before descent. */
        LEVELING,
        /** The ship is holding altitude while the landing sequence prepares. */
        HOLDING,
        /** The ship is descending towards the ground. */
        DESCENDING,
        /** Airborne cruise or hover without an active takeoff or landing procedure. */
        CRUISE;

        private static final Phase[] ALL = values();
    }

    /** Idle snapshot with zero progress. */
    public static final ShipProgram IDLE = new ShipProgram(Phase.IDLE, 0);

    /** Airborne cruise snapshot with zero progress. */
    public static final ShipProgram CRUISE = new ShipProgram(Phase.CRUISE, 0);

    /**
     * Normalizes a snapshot: a missing phase or non-finite progress falls back to {@link #IDLE},
     * cruise progress is always zero and every other progress value is clamped to {@code [0, 1]}.
     */
    public ShipProgram {
        if (phase == null || phase == Phase.IDLE || !Float.isFinite(progress)) {
            phase = Phase.IDLE;
            progress = 0;
        } else progress = phase == Phase.CRUISE ? 0 : Math.clamp(progress, 0f, 1f);
    }

    /**
     * Decodes the wire representation used by the optional ship program channel.
     *
     * @param phase wire phase ordinal, where {@code 1..7} map to {@link Phase#TAKEOFF_CONFIRM}
     *              through {@link Phase#CRUISE}
     * @param percent wire progress percentage in {@code [0, 100]}
     * @return the decoded snapshot, or {@link #IDLE} for out-of-range values
     * @since 1.6
     */
    public static ShipProgram decode(int phase, int percent) {
        if (phase <= 0 || phase >= Phase.ALL.length || percent < 0 || percent > 100) return IDLE;
        return new ShipProgram(Phase.ALL[phase], percent / 100f);
    }

    /** {@return true during takeoff confirmation or automatic lift-off} @since 1.6 */
    public boolean isTakingOff() { return phase == Phase.TAKEOFF_CONFIRM || phase == Phase.LIFT_OFF; }

    /** {@return true during any landing procedure stage} @since 1.6 */
    public boolean isLanding() { return phase != Phase.IDLE && phase != Phase.CRUISE && !isTakingOff(); }

    /**
     * Resolves the procedure for the current ground contact state.
     *
     * @param onGround whether the ship is resting on the ground
     * @return the active procedure, {@link #IDLE} on the ground or {@link #CRUISE} in the air
     * @since 1.6
     */
    public ShipProgram resolved(boolean onGround) {
        if (isTakingOff() || isLanding()) return this;
        return onGround ? IDLE : CRUISE;
    }

    /** {@return the takeoff animation progress in {@code [0, 1]}, or zero outside takeoff} @since 1.6 */
    public float takeoffProgress() { return isTakingOff() ? progress : 0; }

    /** {@return the landing animation progress in {@code [0, 1]}, or zero outside landing} @since 1.6 */
    public float landingProgress() { return isLanding() ? progress : 0; }
}
