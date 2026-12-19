package dev.flymetothemcoo.adapter262.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.api.ShipProgram;
import dev.flymetothemcoo.core.VehicleInput;
import dev.flymetothemcoo.core.control.NativeShipProcedureCore;
import org.junit.jupiter.api.Test;

/** Contract test for the thin core-stage -> public {@link ShipProgram} adapter mapping. */
class NativeShipProcedureMappingTest {
    private static VehicleInput nativeShip(float throttle) {
        return VehicleInput.spaceship(1, throttle, 0f, 0f, 0f, 0f, 0f, false);
    }

    @Test
    void coreStagesMapToThePublicProgramPhases() {
        NativeShipProcedure.Result takeoff = NativeShipProcedure.apply(
                NativeShipProcedureCore.Mode.NONE, 0, nativeShip(1f),
                true, true, false, true, 0);
        assertEquals(ShipProgram.Phase.TAKEOFF_CONFIRM, takeoff.program().phase());
        assertEquals(0.04f, takeoff.program().progress(), 1e-6f);

        NativeShipProcedure.Result landing = NativeShipProcedure.apply(
                NativeShipProcedureCore.Mode.NONE, 0, nativeShip(-1f),
                true, true, false, false, 8);
        assertEquals(ShipProgram.Phase.LANDING_CONFIRM, landing.program().phase());

        NativeShipProcedure.Result descend = NativeShipProcedure.apply(
                NativeShipProcedureCore.Mode.LANDING, 10, nativeShip(-1f),
                true, true, false, false, 4);
        assertEquals(ShipProgram.Phase.DESCENDING, descend.program().phase());

        NativeShipProcedure.Result idle = NativeShipProcedure.apply(
                NativeShipProcedureCore.Mode.NONE, 0, nativeShip(0f),
                true, true, false, true, 0);
        assertEquals(ShipProgram.Phase.IDLE, idle.program().phase());

        NativeShipProcedure.Result cruise = NativeShipProcedure.apply(
                NativeShipProcedureCore.Mode.NONE, 0, nativeShip(0f),
                true, true, false, false, 50);
        assertEquals(ShipProgram.Phase.CRUISE, cruise.program().phase());
    }

    @Test
    void confirmationFramesAreReusedInstances() {
        VehicleInput rise = nativeShip(1f);
        NativeShipProcedure.Result a = NativeShipProcedure.apply(
                NativeShipProcedureCore.Mode.NONE, 0, rise, true, true, false, true, 0);
        NativeShipProcedure.Result b = NativeShipProcedure.apply(
                NativeShipProcedureCore.Mode.NONE, 0, rise, true, true, false, true, 0);
        assertSame(a.program(), b.program(), "takeoff confirm frames are pre-allocated");

        VehicleInput down = nativeShip(-1f);
        NativeShipProcedure.Result c = NativeShipProcedure.apply(
                NativeShipProcedureCore.Mode.NONE, 0, down, true, true, false, false, 8);
        NativeShipProcedure.Result d = NativeShipProcedure.apply(
                NativeShipProcedureCore.Mode.NONE, 0, down, true, true, false, false, 8);
        assertSame(c.program(), d.program(), "landing confirm frames are pre-allocated");
    }

    @Test
    void liftOffUsesTheSingleCachedSnapshot() {
        NativeShipProcedure.Result first = NativeShipProcedure.apply(
                NativeShipProcedureCore.Mode.TAKEOFF, 9, nativeShip(1f),
                true, true, false, true, 0);
        NativeShipProcedure.Result second = NativeShipProcedure.apply(
                NativeShipProcedureCore.Mode.TAKEOFF, 10, nativeShip(1f),
                true, true, false, true, 0);
        assertEquals(ShipProgram.Phase.LIFT_OFF, first.program().phase());
        assertSame(first.program(), second.program());
        assertTrue(first.program().progress() == 1f);
    }
}
