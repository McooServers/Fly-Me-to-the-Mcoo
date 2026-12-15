package dev.flymetothemcoo.core.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.core.VehicleDefinition;
import org.junit.jupiter.api.Test;

/** Ground-only short-drop damage suppression (P6-5 batch 11, issue 5a). */
class GroundImpactRulesTest {

    @Test
    void streetCurbsAndHalfStepsNeverDamage() {
        float step = 0.5f;
        for (double fall : new double[] {0.5, 1.0, 2.0, 2.5}) {
            for (double slam : new double[] {5.6, 8.0, 10.9}) {
                assertTrue(GroundImpactRules.isSafeGroundFall(step, fall, slam),
                        "STREET fall=" + fall + " slam=" + slam);
                assertEquals(0.0, GroundImpactRules.verticalSlamForDamage(
                        true, step, fall, slam), 1.0E-9);
            }
        }
    }

    @Test
    void offroadStepHeightExtendsTheSafeDropToTwoAndAHalfBlocks() {
        float step = 1.0f;
        assertTrue(GroundImpactRules.isSafeGroundFall(step, 2.0, 11.3),
                "a 2.0-block drop is a normal OFFROAD descent");
        assertTrue(GroundImpactRules.isSafeGroundFall(step, 2.5, 12.6));
        assertEquals(0.0, GroundImpactRules.verticalSlamForDamage(true, step, 2.0, 11.3), 1.0E-9);
    }

    @Test
    void realCliffsStillDamage() {
        assertEquals(24.0, GroundImpactRules.verticalSlamForDamage(true, 1.0f, 10.0, 24.0),
                1.0E-9, "a 10-block drop must keep its terminal slam");
        assertFalse(GroundImpactRules.isSafeGroundFall(1.0f, 10.0, 24.0));
        assertFalse(GroundImpactRules.isSafeGroundFall(0.5f, 3.0, 14.0));
    }

    @Test
    void airVehiclesAreNeverSuppressed() {
        assertEquals(5.6, GroundImpactRules.verticalSlamForDamage(false, 0.5f, 0.5, 5.6),
                1.0E-9);
    }

    @Test
    void unknownFallHeightFallsBackToTheVelocityThreshold() {
        assertTrue(GroundImpactRules.isSafeGroundFall(0.5f, Double.NaN, 10.9),
                "a slow unknown-height landing stays safe");
        assertFalse(GroundImpactRules.isSafeGroundFall(0.5f, Double.NaN, 24.0),
                "terminal velocity must still damage");
    }

    /**
     * P6-6 batch 12 issue 2: the sub-stepped resolver only reports a blocked axis for a real
     * wall. A successful full-speed step-up keeps the horizontal velocity, so the impact gate
     * must stay at zero for the same 28 m/s that would otherwise damage a wall hit.
     */
    @Test
    void climbableFullSpeedStepsDealZeroDamageWhileRealWallsStillDo() {
        float safe = VehicleDefinition.DEFAULT_COLLISION_SAFE_SPEED;
        assertEquals(0.0, SweptBlockCollision.impactSpeedMps(false, 0.0, 0.0), 1.0E-9,
                "an accepted step-up reports no blocked axis");
        assertTrue(VehicleDefinition.computeCollisionDamage(0.0, safe,
                VehicleDefinition.DEFAULT_COLLISION_DAMAGE_SCALE) <= 0f,
                "a clean step-up must never damage");

        double wallImpact = SweptBlockCollision.impactSpeedMps(true, 28.0, 0.0);
        assertTrue(wallImpact > safe, "a real 28 m/s wall hit exceeds the safe speed");
        assertTrue(VehicleDefinition.computeCollisionDamage(wallImpact, safe,
                VehicleDefinition.DEFAULT_COLLISION_DAMAGE_SCALE) > 0f,
                "a real wall hit must still damage");

        double offroadWall = SweptBlockCollision.impactSpeedMps(true, 21.0, 0.0);
        assertTrue(VehicleDefinition.computeCollisionDamage(offroadWall, safe,
                VehicleDefinition.DEFAULT_COLLISION_DAMAGE_SCALE) > 0f,
                "a real 21 m/s OFFROAD wall hit must still damage");
    }
}