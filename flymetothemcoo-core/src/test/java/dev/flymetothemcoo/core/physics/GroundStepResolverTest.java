package dev.flymetothemcoo.core.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class GroundStepResolverTest {
    private static final float CLIMB_SPEED = 0.28f;

    @Test
    void raceProfileCannotClimbEvenAHalfBlockStep() {
        GroundStepResolver.Result result = resolve(GroundPhysicsConfig.defaultsFor(GroundProfile.RACE),
                64.5, true);
        assertFalse(result.allowed);
    }

    @Test
    void streetClimbsHalfBlockButNotFullBlock() {
        GroundPhysicsConfig street = GroundPhysicsConfig.defaultsFor(GroundProfile.STREET);
        GroundStepResolver.Result half = resolve(street, 64.5, true);
        assertTrue(half.allowed);
        assertEquals(64.5, half.stepTopY, 1.0e-6);
        assertTrue(half.nextY > 64.0 && half.nextY - 64.0 <= CLIMB_SPEED + 1.0e-6);

        GroundStepResolver.Result full = resolve(street, 65.0, true);
        assertFalse(full.allowed);
    }

    @Test
    void offroadClimbsFullBlockButNotTwoBlocks() {
        GroundPhysicsConfig offroad = GroundPhysicsConfig.defaultsFor(GroundProfile.OFFROAD);
        GroundStepResolver.Result full = resolve(offroad, 65.0, true);
        assertTrue(full.allowed);
        assertTrue(full.nextY > 64.0 && full.nextY - 64.0 <= CLIMB_SPEED + 1.0e-6);

        GroundStepResolver.Result wall = resolve(offroad, 66.0, true);
        assertFalse(wall.allowed);
    }

    @Test
    void blockedHeadroomRejectsTheStep() {
        GroundStepResolver.Result result = resolve(GroundPhysicsConfig.defaultsFor(GroundProfile.OFFROAD),
                65.0, false);
        assertFalse(result.allowed);
    }

    @Test
    void multiBoxStepRequiresEverySubBoxToClearTheRaisedStep() {
        GroundStepResolver.Result single = new GroundStepResolver.Result();
        GroundStepResolver.SupportSurfaceProbe surface = (minX, maxX, minZ, maxZ, minY, maxY) ->
                0.5;
        // A low obstruction under the rear box only. It is raised with the body, so the whole
        // footprint must reject the step even though the centre square is clear.
        SweptBlockCollision.BlockProbe rearBlocked = (minX, minY, minZ, maxX, maxY, maxZ) ->
                !(maxY > 0.5 && minY < 1.0 && maxZ > -2.55 && minZ < -2.45);

        GroundStepResolver.resolve(rearBlocked, surface, 0.0, 0.0, 0.0, 0.5, 0.0,
                1.2f, 1.0f, 0.5f, 0.28f, single);
        assertTrue(single.allowed, "the legacy square footprint only checks the centre box");

        GroundStepResolver.Result multi = new GroundStepResolver.Result();
        GroundStepResolver.resolve(rearBlocked, surface, 0.0, 0.0, 0.0, 0.5, 0.0,
                2.53f, 1.86f, 0.5f, 0.28f, 0.0, 5.40f, multi);
        assertFalse(multi.allowed, "one blocked rear sub-box must reject the climb");

        GroundStepResolver.Result clear = new GroundStepResolver.Result();
        SweptBlockCollision.BlockProbe air = (minX, minY, minZ, maxX, maxY, maxZ) -> true;
        GroundStepResolver.resolve(air, surface, 0.0, 0.0, 0.0, 0.5, 0.0,
                2.53f, 1.86f, 0.5f, 0.28f, 0.0, 5.40f, clear);
        assertTrue(clear.allowed, "a fully clear raised footprint may climb the 0.5 step");
    }

    @Test
    void smoothStepArcIsClimbSpeedLimitedAndReachesTheTarget() {
        double y = 64.0;
        double target = 65.0;
        for (int tick = 0; tick < 20; tick++) {
            double next = GroundStepResolver.smoothStepArc(y, target, CLIMB_SPEED);
            double rise = next - y;
            assertTrue(rise > 0.0, "step must rise, tick=" + tick);
            assertTrue(rise <= CLIMB_SPEED + 1.0e-6, "rise exceeds climbSpeed: " + rise);
            y = next;
            if (Math.abs(y - target) <= 1.0e-9) {
                break;
            }
        }
        assertEquals(target, y, 1.0e-6);
        assertEquals(target - 1.0,
                GroundStepResolver.smoothStepArc(target, target - 1.0, CLIMB_SPEED), 1.0e-6);
    }

    private static GroundStepResolver.Result resolve(GroundPhysicsConfig config, double stepTopY,
                                                     boolean clearanceFree) {
        GroundStepResolver.Result result = new GroundStepResolver.Result();
        GroundStepResolver.SupportSurfaceProbe surface = (minX, maxX, minZ, maxZ, minY, maxY) ->
                stepTopY >= minY && stepTopY <= maxY ? stepTopY : Double.NaN;
        SweptBlockCollision.BlockProbe probe = (minX, minY, minZ, maxX, maxY, maxZ) -> clearanceFree;
        GroundStepResolver.resolve(probe, surface, 0.0, 64.0, 0.0, 0.5, 0.5,
                1.2f, 1.0f, config.stepHeight(), config.climbSpeed(), result);
        return result;
    }
}
