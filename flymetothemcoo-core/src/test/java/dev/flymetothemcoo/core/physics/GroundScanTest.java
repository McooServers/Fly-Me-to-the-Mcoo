package dev.flymetothemcoo.core.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import org.junit.jupiter.api.Test;

/** Verifies the roof-safe downward support scan used by the authoritative vehicle physics. */
class GroundScanTest {

    @Test
    void openSkyReturnsHeightmapInOneStep() {
        double top = GroundScan.findSupportTop(128.0, -64, 64, y -> {
            throw new AssertionError("open sky must not scan downward");
        });
        assertEquals(64.0, top, 1.0E-9);
    }

    @Test
    void exactScanProbesSlabTopInsteadOfTheRawIntegerHeightmap() {
        // A half slab in block y=63 has its collision top at 63.5 while the heightmap reports 64.
        double top = GroundScan.findExactSupportTop(63.0, -64, 64,
                y -> y == 63 ? 63.5 : Double.NaN, 1.1);
        assertEquals(63.5, top, 1.0E-9,
                "a 0.5 step must stay a 0.5 step and never become a full block");
    }

    @Test
    void exactScanKeepsFullBlocksAndRoofSafety() {
        assertEquals(64.0, GroundScan.findExactSupportTop(128.0, -64, 64,
                y -> y == 63 ? 64.0 : Double.NaN, 1.1), 1.0E-9);
        Map<Integer, Double> tops = Map.of(63, 64.0, 84, 85.0, 85, 86.0);
        assertEquals(64.0, GroundScan.findExactSupportTop(70.0, -64, 88,
                y -> tops.getOrDefault(y, Double.NaN), 1.1), 1.0E-9,
                "a roof above the ceiling must never become the wheel support");
    }

    @Test
    void overheadRoofIsNeverSelectedAsGround() {
        // Feet at 70, a roof at 85..86 overhead, real floor top at 64.
        Map<Integer, Double> tops = Map.of(63, 64.0, 84, 85.0, 85, 86.0);
        double top = GroundScan.findSupportTop(70.0, -64, 88,
                y -> tops.getOrDefault(y, Double.NaN));
        assertEquals(64.0, top, 1.0E-9);
    }

    @Test
    void firstSupportingSurfaceWinsAndWallsAreSkipped() {
        // A bridge deck at 80 is above the feet and must be ignored; the floor is 65.
        Map<Integer, Double> tops = Map.of(79, 80.0, 64, 65.0);
        double top = GroundScan.findSupportTop(66.0, -64, 90,
                y -> tops.getOrDefault(y, Double.NaN));
        assertEquals(65.0, top, 1.0E-9);
    }

    @Test
    void emptyColumnBelowFallsBackToMinY() {
        double top = GroundScan.findSupportTop(30.0, -64, 90, y -> Double.NaN);
        assertEquals(-64.0, top, 1.0E-9);
    }

    @Test
    void standingOnBlockTopReturnsThatTop() {
        Map<Integer, Double> tops = Map.of(63, 64.0);
        double top = GroundScan.findSupportTop(64.0, -64, 70,
                y -> tops.getOrDefault(y, Double.NaN));
        assertEquals(64.0, top, 1.0E-9);
    }
}