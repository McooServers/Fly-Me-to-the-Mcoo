package dev.flymetothemcoo.core.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Regression coverage for the three-stage swept collision resolver used by the server runtime.
 *
 * <p>These tests drive the real geometry and state machine through probe doubles, so the exact
 * axis order, overlap escape and slam damage contract are verified without a live level.</p>
 */
class SweptBlockCollisionTest {

    private static final SweptBlockCollision.SweepProbe NEVER_CLEAR =
            (minX, minY, minZ, maxX, maxY, maxZ) -> false;
    private static final SweptBlockCollision.SweepProbe ALWAYS_CLEAR =
            (minX, minY, minZ, maxX, maxY, maxZ) -> true;

    @Test
    void highAltitudeAirSweepSkipsTheBlockScanButKeepsSlamDamage() {
        SweptBlockCollision.BlockProbe blocks = (minX, minY, minZ, maxX, maxY, maxZ) -> {
            throw new AssertionError("Stage 0 clear must not run the vanilla block scan");
        };
        SweptBlockCollision.Result result = new SweptBlockCollision.Result();
        SweptBlockCollision.resolve(ALWAYS_CLEAR, blocks,
                0.0, 120.0, 0.0, 4.0, 122.0, 1.0,
                2.0f, 2.0f, false, result);
        assertEquals(SweptBlockCollision.OUTCOME_CLEAR, result.outcome);
        assertEquals(4.0, result.resolvedX, 1.0E-9);
        assertEquals(122.0, result.resolvedY, 1.0E-9);
        assertEquals(1.0, result.resolvedZ, 1.0E-9);

        // No block was hit, but landing from a fast descent must still feed the damage path.
        double slam = SweptBlockCollision.verticalSlamMps(false, true, -1.5);
        double impact = SweptBlockCollision.impactSpeedMps(false, result.blockedSpeedMps, slam);
        assertEquals(30.0, slam, 1.0E-9);
        assertEquals(30.0, impact, 1.0E-9);
        assertTrue(impact > 10.0f);
    }

    @Test
    void freeUnionSkipsAllFourExactProbes() {
        int[] calls = {0};
        boolean[] sawUnion = {false};
        SweptBlockCollision.BlockProbe probe = (minX, minY, minZ, maxX, maxY, maxZ) -> {
            calls[0]++;
            if (maxX - minX >= 2.0) {
                sawUnion[0] = true;
            }
            return true;
        };
        SweptBlockCollision.Result result = new SweptBlockCollision.Result();
        SweptBlockCollision.resolve(NEVER_CLEAR, probe,
                0.0, 100.0, 0.0, 4.0, 100.0, 0.0,
                1.0f, 1.0f, false, result);
        assertEquals(SweptBlockCollision.OUTCOME_CLEAR, result.outcome);
        assertEquals(4.0, result.resolvedX, 1.0E-9);
        assertEquals(0.0, result.blockedSpeedMps, 1.0E-9);
        assertTrue(sawUnion[0], "the swept union must be probed");
        assertEquals(2, calls[0], "only prev + union may be probed, never the four axis boxes");
    }

    @Test
    void wallBlocksXAndLaterAxesUseTheResolvedX() {
        // Wall at x=[3,5]; Z must be tested at resolvedX (previous x = 0), not next x = 4.
        SweptBlockCollision.BlockProbe wall = new SolidBox(3.0, -64.0, -64.0, 5.0, 320.0, 320.0);
        SweptBlockCollision.Result result = new SweptBlockCollision.Result();
        SweptBlockCollision.resolve(NEVER_CLEAR, wall,
                0.0, 100.0, 0.0, 4.0, 100.5, 0.0,
                1.0f, 1.0f, false, result);
        assertEquals(SweptBlockCollision.OUTCOME_BLOCKED, result.outcome);
        assertTrue(result.blockedX);
        assertFalse(result.blockedY);
        assertFalse(result.blockedZ);
        assertEquals(0.0, result.resolvedX, 1.0E-9);
        assertEquals(100.5, result.resolvedY, 1.0E-9);
        assertEquals(0.0, result.resolvedZ, 1.0E-9);
        assertEquals(80.0, result.blockedSpeedMps, 1.0E-9);
        assertFalse(result.grounded);
    }

    @Test
    void verticalBlockClampsYAndReportsGrounded() {
        // Floor at y=[94,96]; descending from 100 to 95 hits it.
        SweptBlockCollision.BlockProbe floor = new SolidBox(-64.0, 94.0, -64.0, 64.0, 96.0, 64.0);
        SweptBlockCollision.Result result = new SweptBlockCollision.Result();
        SweptBlockCollision.resolve(NEVER_CLEAR, floor,
                0.0, 100.0, 0.0, 0.0, 95.0, 0.0,
                2.0f, 2.0f, false, result);
        assertEquals(SweptBlockCollision.OUTCOME_BLOCKED, result.outcome);
        assertFalse(result.blockedX);
        assertTrue(result.blockedY);
        assertFalse(result.blockedZ);
        assertEquals(100.0, result.resolvedY, 1.0E-9);
        assertTrue(result.grounded);
        assertEquals(100.0, result.blockedSpeedMps, 1.0E-9);
    }

    @Test
    void alreadyOverlappingPreviousBodyEscapesWithoutClamp() {
        // Previous body already intersects the wall: the solver must slide out, not lock it.
        SweptBlockCollision.BlockProbe wall = new SolidBox(3.0, -64.0, -64.0, 5.0, 320.0, 320.0);
        SweptBlockCollision.Result result = new SweptBlockCollision.Result();
        SweptBlockCollision.resolve(NEVER_CLEAR, wall,
                4.0, 100.0, 0.0, 6.0, 100.0, 0.0,
                1.0f, 1.0f, true, result);
        assertEquals(SweptBlockCollision.OUTCOME_OVERLAPPING, result.outcome);
        assertFalse(result.blockedX);
        assertFalse(result.blockedY);
        assertFalse(result.blockedZ);
        assertEquals(0.0, result.blockedSpeedMps, 1.0E-9);
    }

    @Test
    void noMoveKeepsTheOldEarlyExit() {
        SweptBlockCollision.Result result = new SweptBlockCollision.Result();
        SweptBlockCollision.resolve(ALWAYS_CLEAR,
                (minX, minY, minZ, maxX, maxY, maxZ) -> true,
                1.0, 100.0, 1.0, 1.0 + 1.0E-9, 100.0, 1.0,
                1.0f, 1.0f, true, result);
        assertEquals(SweptBlockCollision.OUTCOME_NO_MOVE, result.outcome);
    }

    @Test
    void fenceTopIsNeverSkippedByTheHeightmapMargin() {
        int fenceBaseY = 64;
        double fenceCollisionTop = fenceBaseY + 1.5;
        assertFalse(SweptBlockCollision.aboveSurface(fenceCollisionTop, fenceBaseY));
        assertFalse(SweptBlockCollision.aboveSurface(fenceBaseY + 1.999, fenceBaseY));
        assertTrue(SweptBlockCollision.aboveSurface(fenceBaseY + 2.0, fenceBaseY));
        assertTrue(SweptBlockCollision.aboveSurface(fenceBaseY + 2.5, fenceBaseY));
    }

    @Test
    void exclusiveMaxBoundaryDoesNotGrowTheSweep() {
        assertEquals(0, SweptBlockCollision.blockMin(0.0));
        assertEquals(0, SweptBlockCollision.blockMax(1.0));
        assertEquals(1, SweptBlockCollision.blockMin(1.0));
        assertEquals(-1, SweptBlockCollision.blockMin(-0.0001));
        assertEquals(-1, SweptBlockCollision.blockMax(0.0));
        assertEquals(1, SweptBlockCollision.blockMax(1.0 + 1.0E-6));
    }

    /**
     * The {@code prepareLocal/clearLocal} hooks were added for the runtime's flat collision cache;
     * probes that keep the default no-op implementation must retain full-cache semantics.
     */
    @Test
    void defaultLocalPreparationKeepsSimpleProbesWorking() {
        SweptBlockCollision.BlockProbe wall =
                new SolidBox(3.0, -64.0, -64.0, 5.0, 320.0, 320.0);
        wall.prepareLocal(-100.0, -100.0, -100.0, 100.0, 100.0, 100.0);
        assertFalse(wall.isFree(3.5, 100.0, 0.0, 4.5, 101.0, 1.0),
                "the default prepareLocal must not hide the cached wall");
        assertTrue(wall.isFree(0.0, 100.0, 0.0, 1.0, 101.0, 1.0));
        wall.clearLocal();
        assertFalse(wall.isFree(3.5, 100.0, 0.0, 4.5, 101.0, 1.0),
                "the default clearLocal must keep the full cached set");
    }

    /** Exact AABB intersection probe with a single solid box. */
    private static final class SolidBox implements SweptBlockCollision.BlockProbe {
        private final double minX;
        private final double minY;
        private final double minZ;
        private final double maxX;
        private final double maxY;
        private final double maxZ;

        private SolidBox(double minX, double minY, double minZ,
                         double maxX, double maxY, double maxZ) {
            this.minX = minX;
            this.minY = minY;
            this.minZ = minZ;
            this.maxX = maxX;
            this.maxY = maxY;
            this.maxZ = maxZ;
        }

        @Override
        public boolean isFree(double boxMinX, double boxMinY, double boxMinZ,
                              double boxMaxX, double boxMaxY, double boxMaxZ) {
            return boxMaxX <= minX || boxMinX >= maxX
                    || boxMaxY <= minY || boxMinY >= maxY
                    || boxMaxZ <= minZ || boxMinZ >= maxZ;
        }
    }
}