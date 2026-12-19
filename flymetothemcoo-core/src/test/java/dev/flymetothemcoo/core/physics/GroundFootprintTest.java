package dev.flymetothemcoo.core.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Regression coverage for the pruned {@link GroundFootprint#escapeDepth} implementation.
 *
 * <p>The direction-major search with a shrinking ladder cap must stay algebraically identical to
 * the old radius-major scan; the cutoff overload must only short-circuit answers that are already
 * too deep to matter. A local-preparation probe also pins the {@code prepareLocal/clearLocal}
 * lifecycle used by the runtime's flat collision cache.</p>
 */
class GroundFootprintTest {

    /** Kept byte-for-byte in sync with {@link GroundFootprint}'s private ladder. */
    private static final double[] RADII = {0.03, 0.06, 0.10, 0.16, 0.25, 0.40, 0.60, 0.85};

    @Test
    void prunedBoxEscapeDepthMatchesTheOldRadiusMajorScan() {
        float[] widths = {1.0f, 2.53f};
        float[] lengths = {1.0f, 3.2f, 5.4f};
        double[] yaws = {0.0, 33.0, 90.0, 151.0};
        double[] maxDistances = {0.2, 0.85};
        List<BoxWorld> worlds = List.of(
                new BoxWorld(),
                new BoxWorld(new double[] {1.0, -2.0, -20.0, 2.0, 4.0, 20.0}),
                new BoxWorld(new double[] {1.0, 0.0, 1.0, 2.0, 4.0, 2.0}),
                new BoxWorld(new double[] {-2.0, 0.0, -3.0, -1.0, 4.0, 3.0},
                        new double[] {1.0, 0.0, -3.0, 2.0, 4.0, 3.0}),
                new BoxWorld(new double[] {-0.4, 0.0, -0.4, 0.4, 4.0, 0.4}));
        for (float width : widths) {
            for (float length : lengths) {
                for (double yaw : yaws) {
                    for (double maxDistance : maxDistances) {
                        for (BoxWorld world : worlds) {
                            double expected = referenceEscapeDepth(world, 0.0, 0.0, yaw,
                                    width, length, 0.15, 1.5, maxDistance);
                            double actual = GroundFootprint.escapeDepth(world, 0.0, 0.0, yaw,
                                    width, length, 0.15, 1.5, maxDistance);
                            assertEquals(expected, actual, 0.0,
                                    "width=" + width + " length=" + length + " yaw=" + yaw
                                            + " max=" + maxDistance);
                        }
                    }
                }
            }
        }
    }

    @Test
    void cutoffReturnsInfinityOnlyWhenTheDepthAlreadyExceedsIt() {
        BoxWorld world = new BoxWorld(new double[] {0.4, 0.0, -2.45, 2.0, 4.0, -1.55});
        double full = GroundFootprint.escapeDepth(world, 0.0, 0.0, 0.0f, 1.0f, 5.0f,
                0.15, 1.5, 0.85);
        assertEquals(0.06, full, 1.0E-9, "the obstacle is one 0.06 step away from the nose box");

        double pruned = GroundFootprint.escapeDepth(world, 0.0, 0.0, 0.0f, 1.0f, 5.0f,
                0.15, 1.5, 0.85, 0.03);
        assertTrue(Double.isInfinite(pruned), "depth 0.06 >= cutoff 0.03 must early-exit");

        double belowCutoff = GroundFootprint.escapeDepth(world, 0.0, 0.0, 0.0f, 1.0f, 5.0f,
                0.15, 1.5, 0.85, 0.10);
        assertEquals(full, belowCutoff, 0.0, "a cutoff above the answer must not change it");
    }

    @Test
    void deepFirstBoxSkipsTheRemainingBoxesWhenCutoffIsReached() {
        // The first (tail) sub-box is completely buried in a solid block, so its depth is 0.85.
        BoxWorld world = new BoxWorld(new double[] {-0.45, 0.0, -2.45, 0.45, 4.0, -1.55});
        CountingProbe counting = new CountingProbe(world);
        double depth = GroundFootprint.escapeDepth(counting, 0.0, 0.0, 0.0f, 1.0f, 5.0f,
                0.15, 1.5, 0.85, 0.10);
        assertTrue(Double.isInfinite(depth), "the burial depth exceeds the cutoff");
        assertTrue(counting.prepareLocalCalls > 0, "the local cache must be narrowed per box");
        assertEquals(counting.prepareLocalCalls, counting.clearLocalCalls,
                "every prepareLocal must be balanced by clearLocal");

        CountingProbe full = new CountingProbe(world);
        GroundFootprint.escapeDepth(full, 0.0, 0.0, 0.0f, 1.0f, 5.0f, 0.15, 1.5, 0.85);
        assertTrue(counting.isFreeCalls < full.isFreeCalls,
                "cutoff must skip the remaining sub-boxes: pruned=" + counting.isFreeCalls
                        + " full=" + full.isFreeCalls);
    }

    @Test
    void localPreparationNarrowsTheProbeWithoutChangingResults() {
        BoxWorld world = new BoxWorld(new double[] {0.4, 0.0, -2.45, 2.0, 4.0, -1.55});
        NarrowingProbe narrowing = new NarrowingProbe(world);
        double expected = GroundFootprint.escapeDepth(world, 0.0, 0.0, 0.0f, 1.0f, 5.0f,
                0.15, 1.5, 0.85);
        double actual = GroundFootprint.escapeDepth(narrowing, 0.0, 0.0, 0.0f, 1.0f, 5.0f,
                0.15, 1.5, 0.85);
        assertEquals(expected, actual, 0.0);
        assertTrue(narrowing.localActiveSeen, "the narrowing window must be active during probes");
        assertFalse(narrowing.localActive, "clearLocal must restore the full cache");
    }

    /**
     * Old implementation, copied verbatim in behaviour: radius-major with 12 directions and the
     * same ladder. This is the oracle for the pruned direction-major search.
     */
    private static double referenceEscapeDepth(SweptBlockCollision.BlockProbe blockProbe,
                                               double centerX, double centerZ, double yawDeg,
                                               float width, float bodyLength,
                                               double boxMinY, double boxMaxY,
                                               double maxDistance) {
        int count = GroundFootprint.boxCount(width, bodyLength);
        double half = GroundFootprint.halfWidth(width);
        double forwardX = GroundFootprint.forwardX(yawDeg);
        double forwardZ = GroundFootprint.forwardZ(yawDeg);
        double total = 0.0;
        for (int index = 0; index < count; index++) {
            double offset = GroundFootprint.offset(index, count, width, bodyLength);
            double boxX = centerX + forwardX * offset;
            double boxZ = centerZ + forwardZ * offset;
            if (blockProbe.isFree(boxX - half, boxMinY, boxZ - half,
                    boxX + half, boxMaxY, boxZ + half)) {
                continue;
            }
            total += referenceBoxDepth(blockProbe, boxX, boxZ, half, boxMinY, boxMaxY, yawDeg,
                    maxDistance);
        }
        return total;
    }

    private static double referenceBoxDepth(SweptBlockCollision.BlockProbe blockProbe,
                                            double boxX, double boxZ, double half,
                                            double boxMinY, double boxMaxY, double yawDeg,
                                            double maxDistance) {
        for (double radius : RADII) {
            if (radius > maxDistance + 1.0E-9) {
                break;
            }
            for (int direction = 0; direction < GroundFootprint.ESCAPE_DIRECTIONS; direction++) {
                double candidateX = boxX + GroundFootprint.directionX(direction, yawDeg) * radius;
                double candidateZ = boxZ + GroundFootprint.directionZ(direction, yawDeg) * radius;
                if (blockProbe.isFree(candidateX - half, boxMinY, candidateZ - half,
                        candidateX + half, boxMaxY, candidateZ + half)) {
                    return radius;
                }
            }
        }
        return maxDistance;
    }

    /** Simple exact-AABB world used as the reference oracle. */
    private static final class BoxWorld implements SweptBlockCollision.BlockProbe {
        private final List<double[]> boxes;

        private BoxWorld(double[]... boxes) {
            this.boxes = new ArrayList<>(List.of(boxes));
        }

        @Override
        public boolean isFree(double minX, double minY, double minZ,
                              double maxX, double maxY, double maxZ) {
            for (double[] box : boxes) {
                if (minX < box[3] && maxX > box[0]
                        && minY < box[4] && maxY > box[1]
                        && minZ < box[5] && maxZ > box[2]) {
                    return false;
                }
            }
            return true;
        }
    }

    /** Counts {@link #prepareLocal}/{@link #clearLocal} so the lifecycle can be asserted. */
    private static final class CountingProbe implements SweptBlockCollision.BlockProbe {
        private final SweptBlockCollision.BlockProbe delegate;
        private int prepareLocalCalls;
        private int clearLocalCalls;
        private int isFreeCalls;

        private CountingProbe(SweptBlockCollision.BlockProbe delegate) {
            this.delegate = delegate;
        }

        @Override
        public void prepareLocal(double minX, double minY, double minZ,
                                 double maxX, double maxY, double maxZ) {
            prepareLocalCalls++;
        }

        @Override
        public void clearLocal() {
            clearLocalCalls++;
        }

        @Override
        public boolean isFree(double minX, double minY, double minZ,
                              double maxX, double maxY, double maxZ) {
            isFreeCalls++;
            return delegate.isFree(minX, minY, minZ, maxX, maxY, maxZ);
        }
    }

    /** Simulates the runtime's local index narrowing without allocation. */
    private static final class NarrowingProbe implements SweptBlockCollision.BlockProbe {
        private final SweptBlockCollision.BlockProbe delegate;
        private boolean localActive;
        private boolean localActiveSeen;

        private NarrowingProbe(SweptBlockCollision.BlockProbe delegate) {
            this.delegate = delegate;
        }

        @Override
        public void prepareLocal(double minX, double minY, double minZ,
                                 double maxX, double maxY, double maxZ) {
            localActive = true;
            localActiveSeen = true;
        }

        @Override
        public void clearLocal() {
            localActive = false;
        }

        @Override
        public boolean isFree(double minX, double minY, double minZ,
                              double maxX, double maxY, double maxZ) {
            return delegate.isFree(minX, minY, minZ, maxX, maxY, maxZ);
        }
    }
}
