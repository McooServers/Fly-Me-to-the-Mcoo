package dev.flymetothemcoo.adapter262.server;

import dev.flymetothemcoo.api.ShipProgram;
import dev.flymetothemcoo.core.VehicleInput;

/**
 * Pure, unit-testable state machine for the <em>native</em> (non-aerobatic) spaceship takeoff and
 * landing confirmation procedure.
 *
 * <p>This is the authoritative server-side logic that decides whether a normal spaceship may lift
 * off or begin a descent. It owns nothing but a {@link Mode} and a per-procedure tick counter; the
 * caller ({@link VehicleRuntime}) feeds it the current input, power/lifecycle flags and the
 * above-ground level, then applies the returned {@link Result} to the control buffer and physics
 * input. Keeping it free of Minecraft types makes every transition directly testable.</p>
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
final class NativeShipProcedure {

    /** Ticks the ascend/descend key must be held before a procedure commits. */
    static final int CONFIRM_TICKS = 10;

    /** Maximum above-ground level (inclusive) that still allows a landing confirmation. */
    static final float LANDING_AGL = 10.0f;

    /** Which native procedure currently owns the counter; takeoff and landing never share one. */
    enum Mode {
        /** No native procedure is running. */
        NONE,
        /** Takeoff confirmation or automatic lift-off. */
        TAKEOFF,
        /** Landing confirmation or automatic descent. */
        LANDING
    }

    /**
     * Immutable result of one simulation step.
     *
     * @param input                the effective input to feed the solver (a held/zeroed copy while
     *                             the vehicle is pinned during confirmation)
     * @param program              the {@link ShipProgram} snapshot to publish
     * @param ticks                the new per-procedure tick counter
     * @param mode                 the new mode
     * @param suppressAfterburner  whether the afterburner must be forced off this tick
     */
    record Result(VehicleInput input, ShipProgram program, int ticks, Mode mode,
                  boolean suppressAfterburner) {
    }

    // Confirmation frames are pre-allocated once so the 1..9 confirmation ticks never allocate on
    // the hot path (P2-4). Index is ticks-1, i.e. [0] = tick 1 ... [8] = tick 9.
    private static final ShipProgram[] TAKEOFF_CONFIRM = new ShipProgram[CONFIRM_TICKS - 1];
    private static final ShipProgram[] LANDING_CONFIRM = new ShipProgram[CONFIRM_TICKS - 1];
    // Descent frames keyed by whole blocks remaining above ground: [0] = touched down (1.0) ...
    // [10] = still ten blocks up (0.2). Progress rises monotonically as the ship descends.
    private static final ShipProgram[] DESCENDING = new ShipProgram[CONFIRM_TICKS + 1];
    private static final ShipProgram LIFT_OFF = new ShipProgram(ShipProgram.Phase.LIFT_OFF, 1f);

    static {
        for (int ticks = 1; ticks < CONFIRM_TICKS; ticks++) {
            TAKEOFF_CONFIRM[ticks - 1] =
                    new ShipProgram(ShipProgram.Phase.TAKEOFF_CONFIRM, 0.4f * ticks / CONFIRM_TICKS);
            LANDING_CONFIRM[ticks - 1] =
                    new ShipProgram(ShipProgram.Phase.LANDING_CONFIRM, 0.2f * ticks / CONFIRM_TICKS);
        }
        for (int blocks = 0; blocks <= CONFIRM_TICKS; blocks++) {
            float progress = 0.2f + 0.8f * (1f - (float) blocks / CONFIRM_TICKS);
            DESCENDING[blocks] = new ShipProgram(ShipProgram.Phase.DESCENDING, progress);
        }
    }

    private NativeShipProcedure() {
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
     * @return the effective input, program snapshot, new counter and mode
     */
    static Result apply(Mode prevMode, int prevTicks, VehicleInput input,
                        boolean hasControl, boolean powered, boolean disabled,
                        boolean onGround, double agl) {
        // P1-1: no authority or no power means we cannot run any procedure. Reset and pass through.
        if (!hasControl || !powered || disabled) {
            return new Result(input, ShipProgram.IDLE, 0, Mode.NONE, false);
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
            return new Result(input, LIFT_OFF, CONFIRM_TICKS, Mode.TAKEOFF, false);
        }
        if (rise) {
            int ticks = prevMode == Mode.TAKEOFF ? prevTicks : 0;
            ticks = Math.min(CONFIRM_TICKS, ticks + 1);
            if (ticks >= CONFIRM_TICKS) {
                // Tenth tick: commit lift-off and release ascend so the ship climbs.
                return new Result(input, LIFT_OFF, CONFIRM_TICKS, Mode.TAKEOFF, false);
            }
            // Ticks 1..9: pin the ship, keep the channel flags, report confirmation progress.
            return new Result(input.holdAxes(), TAKEOFF_CONFIRM[ticks - 1], ticks, Mode.TAKEOFF, true);
        }
        // P1-3: on the ground with the ascend key released — unconditionally reset to IDLE,
        // whether this was a takeoff confirmation or a just-landed descent (even if descend held).
        return new Result(input, ShipProgram.IDLE, 0, Mode.NONE, false);
    }

    private static Result airborneStep(Mode prevMode, int prevTicks, VehicleInput input,
                                       boolean descend, double agl) {
        // Left the ground after a takeoff confirmation / lift-off: hand back to cruise.
        if (prevMode == Mode.TAKEOFF) {
            return new Result(input, ShipProgram.CRUISE, 0, Mode.NONE, false);
        }
        boolean validGround = Double.isFinite(agl) && agl <= LANDING_AGL;
        if (descend && validGround) {
            if (prevMode == Mode.LANDING && prevTicks >= CONFIRM_TICKS) {
                // Already descending: release the input, keep reporting descent progress.
                return new Result(input, descendingFrame(agl), CONFIRM_TICKS, Mode.LANDING, false);
            }
            int ticks = prevMode == Mode.LANDING ? prevTicks : 0;
            ticks = Math.min(CONFIRM_TICKS, ticks + 1);
            if (ticks >= CONFIRM_TICKS) {
                return new Result(input, descendingFrame(agl), CONFIRM_TICKS, Mode.LANDING, false);
            }
            // Ticks 1..9: pin the ship and report landing confirmation progress. Crucially this is
            // never zeroed by "not rising" — the P0-2 stall-at-one-tick bug.
            return new Result(input.holdAxes(), LANDING_CONFIRM[ticks - 1], ticks, Mode.LANDING, true);
        }
        // Not descending, too high, no valid support, or released mid-confirmation: abort/keep
        // cruising. This also lets a re-ascend or key-release break out of a descent immediately.
        return new Result(input, ShipProgram.CRUISE, 0, Mode.NONE, false);
    }

    private static ShipProgram descendingFrame(double agl) {
        int blocks = (int) Math.ceil(agl);
        if (blocks < 0) {
            blocks = 0;
        } else if (blocks > CONFIRM_TICKS) {
            blocks = CONFIRM_TICKS;
        }
        return DESCENDING[blocks];
    }
}
