package dev.flymetothemcoo.adapter262.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.adapter262.server.NativeShipProcedure.Mode;
import dev.flymetothemcoo.adapter262.server.NativeShipProcedure.Result;
import dev.flymetothemcoo.api.ShipProgram;
import dev.flymetothemcoo.core.VehicleInput;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Covers the {@code fix(pr8)} native spaceship takeoff/landing confirmation state machine, including
 * the P0-1 (native entry / program ownership), P0-2 (landing no longer stalls at one tick), P0-3
 * (mode-flag-preserving hold) and P2-2 (void support = NaN) fixes.
 */
class NativeShipProcedureTest {

    private static Result apply(Mode mode, int ticks, VehicleInput input, boolean hasControl,
                                boolean powered, boolean disabled, boolean onGround, double agl) {
        return NativeShipProcedure.apply(mode, ticks, input, hasControl, powered, disabled,
                onGround, agl);
    }

    private static VehicleInput nativeShip(float throttle) {
        return VehicleInput.spaceship(1, throttle, 0f, 0f, 0f, 0f, 0f, false);
    }

    private static VehicleInput legacyShip(float throttle) {
        return new VehicleInput(1, throttle, 0f, 0f, false);
    }

    @Test
    void nativeShipTakeoffConfirmHoldsThenLiftsOff() {
        VehicleInput input = nativeShip(1f);
        Mode mode = Mode.NONE;
        int ticks = 0;
        for (int t = 1; t <= 9; t++) {
            Result r = apply(mode, ticks, input, true, true, false, true, 0);
            assertEquals(ShipProgram.Phase.TAKEOFF_CONFIRM, r.program().phase(), "tick " + t);
            assertEquals(0.4f * t / 10f, r.program().progress(), 1e-6f);
            assertEquals(t, r.ticks());
            assertEquals(Mode.TAKEOFF, r.mode());
            assertTrue(r.suppressAfterburner(), "thrust must be held while confirming");
            assertEquals(0f, r.input().throttle(), "advance is zeroed while confirming");
            // Channel flags and seq survive the hold so the solver never flips control mode.
            assertTrue(r.input().advanced());
            assertTrue(r.input().spaceshipAxes());
            assertFalse(r.input().bodyAxes());
            assertEquals(input.seq(), r.input().seq());
            mode = r.mode();
            ticks = r.ticks();
        }
        Result lift = apply(mode, ticks, input, true, true, false, true, 0);
        assertEquals(ShipProgram.Phase.LIFT_OFF, lift.program().phase());
        assertEquals(1f, lift.program().progress());
        assertEquals(10, lift.ticks());
        assertFalse(lift.suppressAfterburner());
        assertEquals(input, lift.input(), "ascend is released at lift-off");

        Result cruise = apply(lift.mode(), lift.ticks(), input, true, true, false, false, 5);
        assertEquals(ShipProgram.Phase.CRUISE, cruise.program().phase());
        assertEquals(Mode.NONE, cruise.mode());
        assertEquals(0, cruise.ticks());
    }

    @Test
    void legacyShipTakeoffConfirmMatchesNative() {
        VehicleInput legacy = legacyShip(1f);
        Result first = apply(Mode.NONE, 0, legacy, true, true, false, true, 0);
        assertEquals(ShipProgram.Phase.TAKEOFF_CONFIRM, first.program().phase());
        assertEquals(1, first.ticks());
        assertFalse(first.input().advanced(), "legacy channel stays legacy while held");
        assertEquals(0f, first.input().throttle());
        assertEquals(legacy.seq(), first.input().seq());

        Mode mode = first.mode();
        int ticks = first.ticks();
        for (int t = 2; t <= 9; t++) {
            Result r = apply(mode, ticks, legacy, true, true, false, true, 0);
            assertEquals(ShipProgram.Phase.TAKEOFF_CONFIRM, r.program().phase());
            assertEquals(t, r.ticks());
            mode = r.mode();
            ticks = r.ticks();
        }
        Result lift = apply(mode, ticks, legacy, true, true, false, true, 0);
        assertEquals(ShipProgram.Phase.LIFT_OFF, lift.program().phase());
        assertEquals(10, lift.ticks());
    }

    @Test
    void takeoffReleaseMidConfirmResetsAndRecounts() {
        Result first = apply(Mode.NONE, 0, nativeShip(1f), true, true, false, true, 0);
        assertEquals(1, first.ticks());
        Result abort = apply(Mode.TAKEOFF, 3, nativeShip(0f), true, true, false, true, 0);
        assertEquals(ShipProgram.Phase.IDLE, abort.program().phase());
        assertEquals(Mode.NONE, abort.mode());
        assertEquals(0, abort.ticks());
        Result again = apply(abort.mode(), abort.ticks(), nativeShip(1f), true, true, false, true, 0);
        assertEquals(ShipProgram.Phase.TAKEOFF_CONFIRM, again.program().phase());
        assertEquals(1, again.ticks(), "re-hold restarts at one");
    }

    @Test
    void landingConfirmAccumulatesAndDescends() {
        VehicleInput down = nativeShip(-1f);
        Mode mode = Mode.NONE;
        int ticks = 0;
        for (int t = 1; t <= 9; t++) {
            Result r = apply(mode, ticks, down, true, true, false, false, 8);
            assertEquals(ShipProgram.Phase.LANDING_CONFIRM, r.program().phase(), "tick " + t);
            assertEquals(0.2f * t / 10f, r.program().progress(), 1e-6f);
            assertEquals(t, r.ticks(), "must never stall at one tick");
            assertTrue(r.suppressAfterburner());
            assertEquals(0f, r.input().throttle(), "descend is blocked while confirming");
            mode = r.mode();
            ticks = r.ticks();
        }
        Result begin = apply(mode, ticks, down, true, true, false, false, 8);
        assertEquals(ShipProgram.Phase.DESCENDING, begin.program().phase());
        assertEquals(10, begin.ticks());
        assertFalse(begin.suppressAfterburner());
        assertEquals(down, begin.input(), "descend is released once descending");
        float atEight = begin.program().progress();
        assertTrue(atEight >= 0.2f && atEight <= 1f, "progress within [0.2, 1]");

        Result lower = apply(begin.mode(), begin.ticks(), down, true, true, false, false, 4);
        assertEquals(ShipProgram.Phase.DESCENDING, lower.program().phase());
        assertTrue(lower.program().progress() > atEight, "progress rises as altitude drops");
        Result nearGround = apply(begin.mode(), begin.ticks(), down, true, true, false, false, 0.5);
        assertTrue(nearGround.program().progress() > lower.program().progress());
        assertEquals(1f, apply(begin.mode(), begin.ticks(), down, true, true, false, false, 0)
                .program().progress(), 1e-6f);
    }

    @Test
    void landingAbortAndTouchdownReset() {
        Result confirm = apply(Mode.NONE, 0, nativeShip(-1f), true, true, false, false, 8);
        Result release = apply(confirm.mode(), confirm.ticks(), nativeShip(0f),
                true, true, false, false, 8);
        assertEquals(ShipProgram.Phase.CRUISE, release.program().phase());
        assertEquals(Mode.NONE, release.mode());

        Result descend = apply(Mode.LANDING, 10, nativeShip(-1f), true, true, false, false, 5);
        assertEquals(ShipProgram.Phase.DESCENDING, descend.program().phase());
        Result climb = apply(descend.mode(), descend.ticks(), nativeShip(1f),
                true, true, false, false, 5);
        assertEquals(ShipProgram.Phase.CRUISE, climb.program().phase());
        assertEquals(Mode.NONE, climb.mode());
        assertEquals(0, climb.ticks());

        // Touchdown while descend is still held still resets unconditionally (P1-3).
        Result grounded = apply(Mode.LANDING, 10, nativeShip(-1f), true, true, false, true, 0);
        assertEquals(ShipProgram.Phase.IDLE, grounded.program().phase());
        assertEquals(Mode.NONE, grounded.mode());
        assertEquals(0, grounded.ticks());
    }

    @Test
    void highAltitudeOrVoidDescendDoesNotConfirm() {
        Result high = apply(Mode.NONE, 0, nativeShip(-1f), true, true, false, false, 15);
        assertEquals(ShipProgram.Phase.CRUISE, high.program().phase());
        assertEquals(0, high.ticks());
        assertEquals(-1f, high.input().throttle(), "normal high-altitude descent is not blocked");

        Result voidHeight = apply(Mode.NONE, 0, nativeShip(-1f), true, true, false, false, Double.NaN);
        assertEquals(ShipProgram.Phase.CRUISE, voidHeight.program().phase());
        assertEquals(0, voidHeight.ticks());
        assertEquals(-1f, voidHeight.input().throttle());
    }

    @Test
    void noPowerOrDisabledOrNoControlStaysIdle() {
        VehicleInput rise = nativeShip(1f);
        for (Result r : List.of(
                apply(Mode.NONE, 0, rise, false, true, false, true, 0),
                apply(Mode.NONE, 0, rise, true, false, false, true, 0),
                apply(Mode.NONE, 0, rise, true, true, true, true, 0))) {
            assertEquals(ShipProgram.Phase.IDLE, r.program().phase());
            assertEquals(Mode.NONE, r.mode());
            assertEquals(0, r.ticks());
            assertFalse(r.suppressAfterburner());
        }
    }

    @Test
    void holdAxesPreservesChannelFlagsAndZeroesAxes() {
        VehicleInput ship = VehicleInput.spaceship(7, .9f, .3f, -.2f, .1f, .5f, .4f, false);
        VehicleInput held = ship.holdAxes();
        assertEquals(7, held.seq());
        assertTrue(held.advanced());
        assertTrue(held.spaceshipAxes());
        assertFalse(held.bodyAxes());
        assertEquals(0f, held.throttle());
        assertEquals(0f, held.steer());
        assertEquals(0f, held.pitch());
        assertEquals(0f, held.yaw());
        assertEquals(0f, held.roll());
        assertEquals(0f, held.lateral());
        assertEquals(0f, held.longitudinal());
        assertFalse(held.brake());
        assertFalse(held.handbrake());

        // Aerobatic frames keep bodyAxes even when held; a real switch must not lose the flag.
        VehicleInput aerobatic = VehicleInput.spaceship(9, .9f, .3f, -.2f, .1f, .5f, .4f, true);
        VehicleInput aerobaticHeld = aerobatic.holdAxes();
        assertTrue(aerobaticHeld.bodyAxes());
        assertTrue(aerobaticHeld.spaceshipAxes());
        assertEquals(0f, aerobaticHeld.throttle());
    }

    @Test
    void confirmFramesAreReusedInstances() {
        VehicleInput rise = nativeShip(1f);
        Result a = apply(Mode.NONE, 0, rise, true, true, false, true, 0);
        Result b = apply(Mode.NONE, 0, rise, true, true, false, true, 0);
        assertSame(a.program(), b.program(), "takeoff confirm frames are pre-allocated");

        VehicleInput down = nativeShip(-1f);
        Result c = apply(Mode.NONE, 0, down, true, true, false, false, 8);
        Result d = apply(Mode.NONE, 0, down, true, true, false, false, 8);
        assertSame(c.program(), d.program(), "landing confirm frames are pre-allocated");
    }
}
