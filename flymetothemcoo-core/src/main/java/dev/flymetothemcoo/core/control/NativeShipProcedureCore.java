package dev.flymetothemcoo.core.control;

import dev.flymetothemcoo.core.VehicleInput;

/**
 * Pure, unit-testable state machine for the <em>native</em> (non-aerobatic) spaceship takeoff and
 * landing confirmation procedure.
 *
 * <p>This is the authoritative server-side logic that decides whether a normal spaceship may lift
 * off or begin a descent. It owns nothing but a {@link Mode} and a per-procedure tick counter; the
 * caller feeds it the current input, power/lifecycle flags and the above-ground level, then maps
 * the returned {@link Stage} to the public API {@code ShipProgram}. Keeping it free of Minecraft
 * and API types makes every transition directly testable on the core source set.</p>
 *
 * <p>Key contract (see {@code REQUIREMENTS.md} FR / the {@code fix(pr8)} brief):</p>
 * <ul>
 *   <li>Takeoff: a ground spaceship must hold the ascend key for {@link #CONFIRM_TICKS} ticks; ticks
 *       {@code 1..9} block thrust (holding the channel flags) and report {@code TAKEOFF_CONFIRM}; the
 *       {@code 10}th tick latches {@code LIFT_OFF(1.0)} and releases ascend.</li>
 *   <li>Landing: an airborne spaceship within {@link #LANDING_AGL} blocks of real support must hold
 *       descend for {@link #CONFIRM_TICKS} ticks; ticks {@code 1..9} block thrust and report
 *       {@code LANDING_CONFIRM}; the {@code 10}th tick enters {@code DESCENDING} and releases
 *       descend, with progress driven by the remaining above-ground height.</li>
 *   <li>Takeoff and landing use <b>separate</b> modes, so a landing tick can never zero the takeoff
 *       counter (the original {@code P0-2} bug) and vice versa.</li>
 *   <li>Releasing the key mid-confirmation aborts back to {@code IDLE} (ground) or {@code CRUISE}
 *       (air); touching down always resets to {@code IDLE} even while descend is still held.</li>
 *   <li>No control, no fuel/health power, or an {@code ACTIVE_DISABLED} instance resets to
 *       {@code IDLE} and lets the sample through untouched.</li>
 * </ul>
 */
public final class NativeShipProcedureCore {

    /** Ticks the ascend/descend key must be held before a procedure commits. */
    public static final int CONFIRM_TICKS = 10;

    /** Maximum above-ground level (inclusive) that still allows a landing confirmation. */
    public static final float LANDING_AGL = 10.0f;

    /** Which native procedure currently owns the counter; takeoff and landing never share one. */
    public enum Mode {
        /** No native procedure is running. */
        NONE,
        /** Takeoff confirmation or automatic lift-off. */
        TAKEOFF,
        /** Landing confirmation or automatic descent. */
        LANDING
    }

    /** Stage reported to the adapter, which maps it to the public {@code ShipProgram.Phase}. */
    public enum Stage {
        /** On the ground with no procedure running. */
        IDLE,
        /** Takeoff has been requested and the pilot is confirming it. */
        TAKEOFF_CONFIRM,
        /** Automatic lift-off is progressing. */
        LIFT_OFF,
        /** Landing has been requested and the pilot is confirming it. */
        LANDING_CONFIRM,
        /** The ship is descending towards the ground. */
        DESCENDING,
        /** Airborne cruise or hover without an active takeoff or landing procedure. */
        CRUISE
    }

    /**
     * Immutable result of one simulation step.
     *
     * @param input                the effective input to feed the solver (a held/zeroed copy while
     *                             the vehicle is pinned during confirmation)
     * @param stage                the native stage snapshot to publish
     * @param progress             normalized progress for the stage (0 outside an active stage)
     * @param ticks                the new per-procedure tick counter
     * @param mode                 the new mode
     * @param suppressAfterburner  whether the afterburner must be forced off this tick
     */
    public record Result(VehicleInput input, Stage stage, float progress, int ticks, Mode mode,
                         boolean suppressAfterburner) {
    }

    private NativeShipProcedureCore() {
    }

    /**
     * Advances the native procedure one server tick.
     *
     * @param prevMode    mode from the previous tick
     * @param prevTicks   tick counter from the previous tick
     * @param input       raw (already validated) samples for this tick
     * @param hasControl  whether a live owner pilot (or debug driver) controls the ship
     * @param powered     {@code solver.isPowered()} — has health and, if fuel is enabled, fuel
     * @param disabled    {@code instance.state() == ACTIVE_DISABLED}
     * @param onGround    {@code solver.onGround()}
     * @param agl         above-ground level to real support, or {@link Double#NaN} when the column
     *                    below the ship has no solid support (e.g. the End void)
     * @return the effective input, stage snapshot, new counter and mode
     */
    public static Result apply(Mode prevMode, int prevTicks, VehicleInput input,
                               boolean hasControl, boolean powered, boolean disabled,
                               boolean onGround, double agl) {
        // P1-1: no authority or no power means we cannot run any procedure. Reset and pass through.
        if (!hasControl || !powered || disabled) {
            return new Result(input, Stage.IDLE, 0f, 0, Mode.NONE, false);
        }

        boolean rise = input.throttle() > 0.5f;
        boolean descend = input.throttle() < -0.5f;

        if (onGround) {
            return groundedStep(prevMode, prevTicks, input, rise);
        }
        return airborneStep(prevMode, prevTicks, input, descend, agl);
    }

    private static Result groundedStep(Mode prevMode, int prevTicks, VehicleInput input,
                                       boolean rise) {
        // LIFT_OFF already latched: keep releasing ascend while rise stays held until the ship
        // actually leaves the ground; releasing rise while still grounded resets cleanly to IDLE.
        if (rise && prevMode == Mode.TAKEOFF && prevTicks >= CONFIRM_TICKS) {
            return new Result(input, Stage.LIFT_OFF, 1f, CONFIRM_TICKS, Mode.TAKEOFF, false);
        }
        if (rise) {
            int ticks = prevMode == Mode.TAKEOFF ? prevTicks : 0;
            ticks = Math.min(CONFIRM_TICKS, ticks + 1);
            if (ticks >= CONFIRM_TICKS) {
                // Tenth tick: commit lift-off and release ascend so the ship climbs.
                return new Result(input, Stage.LIFT_OFF, 1f, CONFIRM_TICKS, Mode.TAKEOFF, false);
            }
            // Ticks 1..9: pin the ship, keep the channel flags, report confirmation progress.
            return new Result(input.holdAxes(), Stage.TAKEOFF_CONFIRM,
                    0.4f * ticks / CONFIRM_TICKS, ticks, Mode.TAKEOFF, true);
        }
        // P1-3: on the ground with the ascend key released — unconditionally reset to IDLE,
        // whether this was a takeoff confirmation or a just-landed descent (even if descend held).
        return new Result(input, Stage.IDLE, 0f, 0, Mode.NONE, false);
    }

    private static Result airborneStep(Mode prevMode, int prevTicks, VehicleInput input,
                                       boolean descend, double agl) {
        // Left the ground after a takeoff confirmation / lift-off: hand back to cruise.
        if (prevMode == Mode.TAKEOFF) {
            return new Result(input, Stage.CRUISE, 0f, 0, Mode.NONE, false);
        }
        boolean validGround = Double.isFinite(agl) && agl <= LANDING_AGL;
        if (descend && validGround) {
            if (prevMode == Mode.LANDING && prevTicks >= CONFIRM_TICKS) {
                // Already descending: release the input, keep reporting descent progress.
                return new Result(input, Stage.DESCENDING, descendingProgress(agl),
                        CONFIRM_TICKS, Mode.LANDING, false);
            }
            int ticks = prevMode == Mode.LANDING ? prevTicks : 0;
            ticks = Math.min(CONFIRM_TICKS, ticks + 1);
            if (ticks >= CONFIRM_TICKS) {
                return new Result(input, Stage.DESCENDING, descendingProgress(agl),
                        CONFIRM_TICKS, Mode.LANDING, false);
            }
            // Ticks 1..9: pin the ship and report landing confirmation progress. Crucially this is
            // never zeroed by "not rising" — the P0-2 stall-at-one-tick bug.
            return new Result(input.holdAxes(), Stage.LANDING_CONFIRM,
                    0.2f * ticks / CONFIRM_TICKS, ticks, Mode.LANDING, true);
        }
        // Not descending, too high, no valid support, or released mid-confirmation: abort/keep
        // cruising. This also lets a re-ascend or key-release break out of a descent immediately.
        return new Result(input, Stage.CRUISE, 0f, 0, Mode.NONE, false);
    }

    private static float descendingProgress(double agl) {
        int blocks = (int) Math.ceil(agl);
        if (blocks < 0) {
            blocks = 0;
        } else if (blocks > CONFIRM_TICKS) {
            blocks = CONFIRM_TICKS;
        }
        return 0.2f + 0.8f * (1f - (float) blocks / CONFIRM_TICKS);
    }
}
