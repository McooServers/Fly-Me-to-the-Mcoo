package dev.flymetothemcoo.core.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * P6-14 follow-up: the purely visual heave absorber must leave flat ground exactly on the
 * authoritative feet, absorb a 1.0 step within one frame, converge smoothly, and expose the
 * OFFROAD &gt; STREET &gt; RACE softness ordering without ever diverging.
 */
class GroundVisualSuspensionTest {
    private static final double EPSILON = 1.0E-6;
    private static final double GROUND = 64.0;

    @Test
    void flatGroundRendersExactlyOnTheAuthoritativeFeet() {
        GroundVisualSuspension suspension = new GroundVisualSuspension();
        for (int tick = 0; tick < 60; tick++) {
            suspension.update(GROUND, GroundProfile.OFFROAD);
            assertEquals(0.0, suspension.currentOffset(), 0.0,
                    "flat ground must keep an exact zero offset, tick=" + tick);
            assertEquals(0f, suspension.offset(0.5f), 0f);
        }
    }

    @Test
    void oneBlockStepIsAbsorbedWithinOneFrameThenConverges() {
        GroundVisualSuspension suspension = new GroundVisualSuspension();
        suspension.update(GROUND, GroundProfile.OFFROAD);
        suspension.update(GROUND + 1.0, GroundProfile.OFFROAD);
        double firstOffset = suspension.currentOffset();
        assertTrue(firstOffset < -0.60,
                "the offroad absorber must take most of a 1.0 step, offset=" + firstOffset);
        double visualJump = 1.0 + firstOffset;
        assertTrue(visualJump < 0.50,
                "the rendered model must jump far less than a full block, jump=" + visualJump);

        for (int tick = 0; tick < 60; tick++) {
            suspension.update(GROUND + 1.0, GroundProfile.OFFROAD);
            assertTrue(Math.abs(suspension.currentOffset()) <= 0.65 + EPSILON,
                    "the visual offset must stay inside the authored travel, tick=" + tick);
        }
        assertEquals(0.0, suspension.currentOffset(), 0.01,
                "the heave must settle back onto the authoritative feet");
    }

    @Test
    void offroadAbsorbsLongerThanStreetAndRace() {
        double offroad = firstStepOffset(GroundProfile.OFFROAD);
        double street = firstStepOffset(GroundProfile.STREET);
        double race = firstStepOffset(GroundProfile.RACE);
        assertTrue(offroad < street - 0.20,
                "OFFROAD must take a larger share of the step than STREET: " + offroad
                        + " vs " + street);
        assertTrue(street < race - 0.10,
                "STREET must take a larger share than RACE: " + street + " vs " + race);

        int offroadTicks = ticksToRest(GroundProfile.OFFROAD);
        int streetTicks = ticksToRest(GroundProfile.STREET);
        int raceTicks = ticksToRest(GroundProfile.RACE);
        assertTrue(offroadTicks > streetTicks,
                "the offroad heave must rebound slower: " + offroadTicks + " vs " + streetTicks);
        assertTrue(streetTicks > raceTicks,
                "the race heave must settle fastest: " + streetTicks + " vs " + raceTicks);
    }

    @Test
    void landingIsCushionedWithTheUpwardTravelCap() {
        GroundVisualSuspension suspension = new GroundVisualSuspension();
        suspension.update(GROUND + 1.0, GroundProfile.OFFROAD);
        suspension.update(GROUND + 2.0, GroundProfile.OFFROAD);
        suspension.update(GROUND + 1.0, GroundProfile.OFFROAD);
        assertEquals(0.35, suspension.currentOffset(), 0.01,
                "a drop must lift the visual body by the upward travel cap before settling");
    }

    @Test
    void teleportSizedJumpResetsTheOffsetImmediately() {
        GroundVisualSuspension suspension = new GroundVisualSuspension();
        suspension.update(GROUND, GroundProfile.OFFROAD);
        suspension.update(GROUND + 1.0, GroundProfile.OFFROAD);
        assertTrue(Math.abs(suspension.currentOffset()) > 0.1);
        suspension.update(GROUND + 1.0 + GroundVisualSuspension.TELEPORT_RESET_DELTA + 0.1,
                GroundProfile.OFFROAD);
        assertEquals(0.0, suspension.currentOffset(), 1.0E-9,
                "a rejoin/teleport must not replay a stale heave");
        assertEquals(0f, suspension.offset(1f), 0f);
    }

    @Test
    void partialTickInterpolatesTheOffset() {
        GroundVisualSuspension suspension = new GroundVisualSuspension();
        suspension.update(GROUND, GroundProfile.OFFROAD);
        suspension.update(GROUND + 1.0, GroundProfile.OFFROAD);
        float full = suspension.offset(1f);
        assertEquals(0f, suspension.offset(0f), 1.0E-6f);
        assertEquals(full * 0.5f, suspension.offset(0.5f), 1.0E-6f);
        assertEquals(full, suspension.offset(1f), 1.0E-6f);
    }

    @Test
    void missingProfileFallsBackToStreetAndSwitchingNeverDiverges() {
        GroundVisualSuspension suspension = new GroundVisualSuspension();
        suspension.update(GROUND, GroundProfile.OFFROAD);
        suspension.update(GROUND + 1.0, GroundProfile.OFFROAD);
        suspension.update(GROUND + 1.0, null);
        assertEquals(GroundProfile.STREET, suspension.profile(),
                "a missing synced profile must use the STREET fallback");
        assertTrue(Math.abs(suspension.currentOffset()) <= 0.65 + EPSILON,
                "profile switching must keep the offset inside the previous travel");

        suspension.update(GROUND + 1.0, GroundProfile.RACE);
        assertEquals(GroundProfile.RACE, suspension.profile());
        assertTrue(Math.abs(suspension.currentOffset()) <= 0.65 + EPSILON);
    }

    private static double firstStepOffset(GroundProfile profile) {
        GroundVisualSuspension suspension = new GroundVisualSuspension();
        suspension.update(GROUND, profile);
        suspension.update(GROUND + 1.0, profile);
        return suspension.currentOffset();
    }

    private static int ticksToRest(GroundProfile profile) {
        GroundVisualSuspension suspension = new GroundVisualSuspension();
        suspension.update(GROUND, profile);
        suspension.update(GROUND + 1.0, profile);
        for (int tick = 0; tick < 200; tick++) {
            suspension.update(GROUND + 1.0, profile);
            if (Math.abs(suspension.currentOffset()) < 0.01) {
                return tick;
            }
        }
        return Integer.MAX_VALUE;
    }
}