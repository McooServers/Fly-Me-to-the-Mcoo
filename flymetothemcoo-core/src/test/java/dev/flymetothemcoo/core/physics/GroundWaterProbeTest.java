package dev.flymetothemcoo.core.physics;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * P6-13 batch 18: server-side water-intrusion rules for {@code GROUND} vehicles.
 *
 * <p>The probe answers with real water fluid blocks only; the tests pin the submersion threshold,
 * the bank-edge inset, the rain false-positive guard and the one-shot trigger gate.</p>
 */
class GroundWaterProbeTest {
    private static final float WIDTH = 2.53f;
    private static final float LENGTH = 5.40f;
    private static final double FEET = 64.0;
    private static final double WATER_TOP = FEET + 1.0;

    @Test
    void dryLandNeverTriggers() {
        assertFalse(GroundWaterProbe.isSubmerged(0.0, FEET, 0.0, WIDTH, LENGTH, 0f,
                (x, y, z) -> Double.NaN));
    }

    @Test
    void rainNeverTriggersBecauseItIsNotAWaterBlock() {
        // The adapter only answers for level.getFluidState(pos) == WATER; a rainy sky has no
        // fluid block, so every sample must stay NaN even though the ground is wet.
        GroundWaterProbe.WaterSurfaceProbe rainy = (x, y, z) -> Double.NaN;
        for (float yaw : new float[] {0f, 45f, 90f, -135f}) {
            assertFalse(GroundWaterProbe.isSubmerged(0.0, FEET, 0.0, WIDTH, LENGTH, yaw, rainy));
        }
    }

    @Test
    void enteringAOneBlockDeepRiverTriggersImmediately() {
        GroundWaterProbe.WaterSurfaceProbe river = (x, y, z) ->
                z >= 0.0 && y < WATER_TOP ? WATER_TOP : Double.NaN;
        assertTrue(GroundWaterProbe.isSubmerged(0.0, FEET, 0.5, WIDTH, LENGTH, 0f, river));
        assertTrue(GroundWaterProbe.isSubmerged(0.0, FEET, -1.0, WIDTH, LENGTH, 0f, river),
                "the river column ahead of the centre must trigger when the chassis reaches it");
    }

    @Test
    void shallowPuddleBelowTheSubmersionThresholdDoesNotTrigger() {
        GroundWaterProbe.WaterSurfaceProbe puddle = (x, y, z) ->
                z >= 0.0 ? FEET + 0.10 : Double.NaN;
        assertFalse(GroundWaterProbe.isSubmerged(0.0, FEET, 0.0, WIDTH, LENGTH, 0f, puddle));
    }

    @Test
    void waterBesideADryBankNeverTriggers() {
        // The whole chassis stays on the bank: water only exists from x = 2.0 outwards.
        GroundWaterProbe.WaterSurfaceProbe bankSideWater = (x, y, z) ->
                x >= 2.0 ? WATER_TOP : Double.NaN;
        assertFalse(GroundWaterProbe.isSubmerged(0.0, FEET, 0.0, WIDTH, LENGTH, 0f, bankSideWater));
    }

    @Test
    void overlappingTheWaterCellEdgeTriggers() {
        // Half of the chassis over the water column is already "in the water".
        GroundWaterProbe.WaterSurfaceProbe edge = (x, y, z) ->
                x >= 0.5 ? WATER_TOP : Double.NaN;
        assertTrue(GroundWaterProbe.isSubmerged(0.0, FEET, 0.0, WIDTH, LENGTH, 0f, edge));
    }

    @Test
    void rotatedLongBodyStillSamplesItsWholeFootprint() {
        GroundWaterProbe.WaterSurfaceProbe waterAhead = (x, y, z) ->
                z <= -1.5 ? WATER_TOP : Double.NaN;
        // yaw 180 faces -Z, so the nose reaches z = -1.89 and finds the water column.
        assertTrue(GroundWaterProbe.isSubmerged(0.0, FEET, 0.0, WIDTH, LENGTH, 180f, waterAhead));
    }

    @Test
    void onlyALiveGroundVehicleIsDamaged() {
        assertTrue(GroundWaterProbe.shouldDamage(true, 50f, true));
        assertFalse(GroundWaterProbe.shouldDamage(false, 50f, true),
                "air vehicles keep their original buoyancy and must never take water damage");
        assertFalse(GroundWaterProbe.shouldDamage(true, 0f, true),
                "an already damaged vehicle must not re-fire the damage/log");
        assertFalse(GroundWaterProbe.shouldDamage(true, 50f, false));
    }
}