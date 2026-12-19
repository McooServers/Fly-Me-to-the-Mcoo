package dev.flymetothemcoo.adapter262.server;

import dev.flymetothemcoo.api.ShipProgram;
import dev.flymetothemcoo.core.VehicleInput;
import dev.flymetothemcoo.core.control.NativeShipProcedureCore;

/**
 * Thin adapter bridge from the pure core state machine to the public {@link ShipProgram} API.
 *
 * <p>All takeoff/landing confirmation counters, mode switches, void-support protection, touchdown
 * resets and thrust gating live in {@link NativeShipProcedureCore}; this class only maps the core
 * stage/progress pair onto the wire/model snapshot and keeps the per-frame instances cached.</p>
 */
final class NativeShipProcedure {

    /** Ticks the ascend/descend key must be held before a procedure commits. */
    static final int CONFIRM_TICKS = NativeShipProcedureCore.CONFIRM_TICKS;

    /** Maximum above-ground level (inclusive) that still allows a landing confirmation. */
    static final float LANDING_AGL = NativeShipProcedureCore.LANDING_AGL;

    /**
     * Immutable result of one adapter step.
     *
     * @param input                the effective input to feed the solver
     * @param program              the public {@link ShipProgram} snapshot to publish
     * @param ticks                the new per-procedure tick counter
     * @param mode                 the new core mode
     * @param suppressAfterburner  whether the afterburner must be forced off this tick
     */
    record Result(VehicleInput input, ShipProgram program, int ticks,
                  NativeShipProcedureCore.Mode mode, boolean suppressAfterburner) {
    }

    // Confirmation frames are pre-allocated once so the 1..9 confirmation ticks never allocate on
    // the hot path (P2-4). Index is ticks-1, i.e. [0] = tick 1 ... [8] = tick 9.
    private static final ShipProgram[] TAKEOFF_CONFIRM = new ShipProgram[CONFIRM_TICKS - 1];
    private static final ShipProgram[] LANDING_CONFIRM = new ShipProgram[CONFIRM_TICKS - 1];
    // Descent frames keyed by whole blocks remaining above ground: [0] = touched down (1.0) ...
    // [10] = still ten blocks up (0.2).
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

    static Result apply(NativeShipProcedureCore.Mode prevMode, int prevTicks, VehicleInput input,
                        boolean hasControl, boolean powered, boolean disabled,
                        boolean onGround, double agl) {
        NativeShipProcedureCore.Result core = NativeShipProcedureCore.apply(prevMode, prevTicks,
                input, hasControl, powered, disabled, onGround, agl);
        return new Result(core.input(), program(core), core.ticks(), core.mode(),
                core.suppressAfterburner());
    }

    private static ShipProgram program(NativeShipProcedureCore.Result result) {
        return switch (result.stage()) {
            case IDLE -> ShipProgram.IDLE;
            case CRUISE -> ShipProgram.CRUISE;
            case LIFT_OFF -> LIFT_OFF;
            case TAKEOFF_CONFIRM -> TAKEOFF_CONFIRM[result.ticks() - 1];
            case LANDING_CONFIRM -> LANDING_CONFIRM[result.ticks() - 1];
            case DESCENDING -> descendingFrame(result.progress());
        };
    }

    private static ShipProgram descendingFrame(float progress) {
        for (ShipProgram frame : DESCENDING) {
            if (Math.abs(frame.progress() - progress) <= 1.0E-6f) {
                return frame;
            }
        }
        return new ShipProgram(ShipProgram.Phase.DESCENDING, progress);
    }
}
