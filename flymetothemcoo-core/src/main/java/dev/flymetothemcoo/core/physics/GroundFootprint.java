package dev.flymetothemcoo.core.physics;

/**
 * Axis-aligned multi-box footprint for a long ground vehicle body (P6-11 batch 16).
 *
 * <p>A ground vehicle's vanilla proxy hitbox is square ({@code width × width}), while the rendered
 * body can be much longer (Mustang: {@code width 2.53}, {@code length 5.48}). Testing only the
 * centre square lets the nose and front wheels sink up to {@code (bodyLength - width) / 2} blocks
 * into a wall before the collision probe reacts. This helper spreads up to
 * {@link #MAX_BOXES} overlapping square sub-boxes along the vehicle's local {@code +Z} forward
 * axis, rotated by the current yaw, so the whole body is covered by one allocation-free union.</p>
 *
 * <p>Geometry: {@code span = bodyLength - width} is the extra length beyond the centre square.
 * Every sub-box has the full deflated body width; consecutive boxes overlap heavily so no thin
 * wall can slip between them. When {@code bodyLength <= width + 0.05} the footprint degenerates to
 * the historical single centre box, keeping every existing caller byte-for-byte compatible.</p>
 */
final class GroundFootprint {

    /** Hard cap; a longer body still needs only five overlapping boxes to stay gap-free. */
    static final int MAX_BOXES = 5;

    /** Longest span that still counts as "the body is just the hitbox". */
    private static final double SINGLE_BOX_MARGIN = 0.05;

    private static final double DIAGONAL = Math.sqrt(0.5);

    /** Number of probe directions shared by the push-out and the penetration-depth estimate. */
    static final int ESCAPE_DIRECTIONS = 12;

    /**
     * Penetration probe ladder, smallest first. It deliberately starts below the body deflate
     * margin (0.05) so a five-centimetre ratchet is still visible as a strictly shallower move.
     */
    private static final double[] ESCAPE_RADII = {0.03, 0.06, 0.10, 0.16, 0.25, 0.40, 0.60, 0.85};

    private GroundFootprint() {
    }

    /** Number of square sub-boxes covering the body; always within {@code [1, MAX_BOXES]}. */
    static int boxCount(float width, float bodyLength) {
        double span = (double) bodyLength - width;
        if (!(span > SINGLE_BOX_MARGIN) || !(width > 0f)) {
            return 1;
        }
        double step = Math.max(0.05, width * 0.75);
        int extra = (int) Math.ceil(span / step);
        return Math.min(MAX_BOXES, Math.max(2, extra + 1));
    }

    /** Extra length covered beyond the centre square, in blocks. */
    static double span(float width, float bodyLength) {
        return Math.max(0.0, (double) bodyLength - width);
    }

    /** Deflated half width shared by every sub-box (matches {@link SweptBlockCollision}). */
    static double halfWidth(float width) {
        return Math.max(SweptBlockCollision.MIN_HALF_WIDTH,
                width * 0.5 - SweptBlockCollision.BODY_DEFLATE);
    }

    /** Deflated body top offset shared by every sub-box (matches {@link SweptBlockCollision}). */
    static double topOffset(float height) {
        return Math.max(SweptBlockCollision.MIN_BODY_TOP,
                height - SweptBlockCollision.BODY_DEFLATE);
    }

    /** Local forward offset of sub-box {@code index}; zero for a single-box footprint. */
    static double offset(int index, int count, float width, float bodyLength) {
        if (count <= 1) {
            return 0.0;
        }
        double span = span(width, bodyLength);
        return -span * 0.5 + span * index / (count - 1);
    }

    /** Forward X component for the given yaw (matches {@code GroundPhysicsSolver}). */
    static double forwardX(double yawDeg) {
        return -Math.sin(Math.toRadians(yawDeg));
    }

    /** Forward Z component for the given yaw (matches {@code GroundPhysicsSolver}). */
    static double forwardZ(double yawDeg) {
        return Math.cos(Math.toRadians(yawDeg));
    }

    /** True when every sub-box at {@code (centerX, centerZ)} is free. */
    static boolean allFree(SweptBlockCollision.BlockProbe blockProbe,
                           double centerX, double centerZ, double yawDeg,
                           float width, float bodyLength,
                           double boxMinY, double boxMaxY) {
        if (blockProbe == null) {
            return true;
        }
        int count = boxCount(width, bodyLength);
        double half = halfWidth(width);
        double forwardX = forwardX(yawDeg);
        double forwardZ = forwardZ(yawDeg);
        if (count > 1) {
            // The rotated footprint is contained in its overall AABB, so one free overall box
            // proves every sub-box free. This turns the common open-ground case into a single
            // probe instead of five identical sub-box scans.
            double halfSpan = span(width, bodyLength) * 0.5;
            double extentX = half + Math.abs(forwardX) * halfSpan;
            double extentZ = half + Math.abs(forwardZ) * halfSpan;
            if (blockProbe.isFree(centerX - extentX, boxMinY, centerZ - extentZ,
                    centerX + extentX, boxMaxY, centerZ + extentZ)) {
                return true;
            }
        }
        for (int index = 0; index < count; index++) {
            double offset = offset(index, count, width, bodyLength);
            double boxX = centerX + forwardX * offset;
            double boxZ = centerZ + forwardZ * offset;
            if (!blockProbe.isFree(boxX - half, boxMinY, boxZ - half,
                    boxX + half, boxMaxY, boxZ + half)) {
                return false;
            }
        }
        return true;
    }

    /** Number of sub-boxes blocked at {@code (centerX, centerZ)}; used for escape decisions. */
    static int blockedBoxCount(SweptBlockCollision.BlockProbe blockProbe,
                               double centerX, double centerZ, double yawDeg,
                               float width, float bodyLength,
                               double boxMinY, double boxMaxY) {
        if (blockProbe == null) {
            return 0;
        }
        int count = boxCount(width, bodyLength);
        double half = halfWidth(width);
        double forwardX = forwardX(yawDeg);
        double forwardZ = forwardZ(yawDeg);
        int blocked = 0;
        for (int index = 0; index < count; index++) {
            double offset = offset(index, count, width, bodyLength);
            double boxX = centerX + forwardX * offset;
            double boxZ = centerZ + forwardZ * offset;
            if (!blockProbe.isFree(boxX - half, boxMinY, boxZ - half,
                    boxX + half, boxMaxY, boxZ + half)) {
                blocked++;
            }
        }
        return blocked;
    }

    /** Half extent of the whole rotated footprint along world X. */
    static double extentX(float width, float bodyLength, double yawDeg) {
        return halfWidth(width) + Math.abs(forwardX(yawDeg)) * span(width, bodyLength) * 0.5;
    }

    /** Half extent of the whole rotated footprint along world Z. */
    static double extentZ(float width, float bodyLength, double yawDeg) {
        return halfWidth(width) + Math.abs(forwardZ(yawDeg)) * span(width, bodyLength) * 0.5;
    }

    /**
     * X component of escape direction {@code index}: four world axes, four diagonals, then the
     * body's own forward/back/right/left axes. Shared by the push-out search and the penetration
     * estimate so both always reason about the same twelve ways out of a solid.
     */
    static double directionX(int index, double yawDeg) {
        return switch (index) {
            case 0 -> 1.0;
            case 1 -> -1.0;
            case 2, 3 -> 0.0;
            case 4, 6 -> DIAGONAL;
            case 5, 7 -> -DIAGONAL;
            case 8 -> forwardX(yawDeg);
            case 9 -> -forwardX(yawDeg);
            case 10 -> Math.cos(Math.toRadians(yawDeg));
            default -> -Math.cos(Math.toRadians(yawDeg));
        };
    }

    /** Z component of escape direction {@code index}; see {@link #directionX}. */
    static double directionZ(int index, double yawDeg) {
        return switch (index) {
            case 0, 1 -> 0.0;
            case 2 -> 1.0;
            case 3 -> -1.0;
            case 4, 5 -> DIAGONAL;
            case 6, 7 -> -DIAGONAL;
            case 8 -> forwardZ(yawDeg);
            case 9 -> -forwardZ(yawDeg);
            case 10 -> Math.sin(Math.toRadians(yawDeg));
            default -> -Math.sin(Math.toRadians(yawDeg));
        };
    }

    /**
     * Total remaining penetration of the blocked sub-boxes at a pose (P6-13 anti-ratchet metric).
     *
     * <p>For every blocked sub-box the smallest distance along the shared twelve escape directions
     * that reaches free space is that box's penetration depth; the pose's depth is the sum over
     * all blocked boxes. Zero means the whole footprint is free. Comparing two poses with a strict
     * decrease is the anti-ratchet rule: a move that keeps the same number of blocked boxes but
     * pushes them further into the solid always increases the metric and can never pass.</p>
     *
     * <p>The caller must have prepared the {@link SweptBlockCollision.BlockProbe} over the pose
     * footprint expanded by {@code maxDistance}, otherwise cached collision boxes would silently
     * clip the probe.</p>
     */
    static double escapeDepth(SweptBlockCollision.BlockProbe blockProbe,
                              double centerX, double centerZ, double yawDeg,
                              float width, float bodyLength,
                              double boxMinY, double boxMaxY, double maxDistance) {
        return escapeDepth(blockProbe, centerX, centerZ, yawDeg, width, bodyLength,
                boxMinY, boxMaxY, maxDistance, Double.POSITIVE_INFINITY);
    }

    /**
     * Cutoff-bounded {@link #escapeDepth}: as soon as the running sum reaches {@code cutoff}, the
     * answer is already too deep to be useful, so the remaining sub-boxes are skipped and
     * {@link Double#POSITIVE_INFINITY} is returned.
     *
     * <p>This is a pure early exit for "is the target strictly shallower than the start?" checks.
     * It never changes the numeric answer below the cutoff; callers that need the real depth must
     * pass {@link Double#POSITIVE_INFINITY} or use the overload above.</p>
     */
    static double escapeDepth(SweptBlockCollision.BlockProbe blockProbe,
                              double centerX, double centerZ, double yawDeg,
                              float width, float bodyLength,
                              double boxMinY, double boxMaxY, double maxDistance,
                              double cutoff) {
        if (blockProbe == null || !(maxDistance > 0.0)) {
            return 0.0;
        }
        int count = boxCount(width, bodyLength);
        double half = halfWidth(width);
        double forwardX = forwardX(yawDeg);
        double forwardZ = forwardZ(yawDeg);
        double total = 0.0;
        for (int index = 0; index < count; index++) {
            double offset = offset(index, count, width, bodyLength);
            double boxX = centerX + forwardX * offset;
            double boxZ = centerZ + forwardZ * offset;
            if (blockProbe.isFree(boxX - half, boxMinY, boxZ - half,
                    boxX + half, boxMaxY, boxZ + half)) {
                continue;
            }
            // The depth ladder probes a local envelope of this sub-box only; narrowing the cached
            // set here turns each of the up-to-96 direction/radius probes from a full-map scan
            // into a scan of the handful of boxes actually near this body part.
            blockProbe.prepareLocal(boxX - half - maxDistance, boxMinY, boxZ - half - maxDistance,
                    boxX + half + maxDistance, boxMaxY, boxZ + half + maxDistance);
            try {
                total += boxEscapeDepth(blockProbe, boxX, boxZ, half, boxMinY, boxMaxY, yawDeg,
                        maxDistance);
            } finally {
                blockProbe.clearLocal();
            }
            if (total >= cutoff) {
                return Double.POSITIVE_INFINITY;
            }
        }
        return total;
    }

    /**
     * Smallest escape distance of one sub-box: direction-major search with a shrinking ladder cap.
     *
     * <p>Directions are probed one at a time. Once a direction clears at ladder index {@code k},
     * the best possible depth is {@code ESCAPE_RADII[k]}, so every later direction only needs the
     * strictly smaller indices {@code 0 .. k-1}; index {@code 0} short-circuits the rest. This is
     * algebraically identical to the previous radius-major loop (both return the smallest radius
     * that is free in any direction) but skips the wider rings once a smaller one is known.</p>
     */
    private static double boxEscapeDepth(SweptBlockCollision.BlockProbe blockProbe,
                                         double boxX, double boxZ, double half,
                                         double boxMinY, double boxMaxY, double yawDeg,
                                         double maxDistance) {
        int ladderLimit = 0;
        while (ladderLimit < ESCAPE_RADII.length
                && ESCAPE_RADII[ladderLimit] <= maxDistance + 1.0E-9) {
            ladderLimit++;
        }
        int bestIndex = ladderLimit;
        double bestRadius = maxDistance;
        for (int direction = 0; direction < ESCAPE_DIRECTIONS && bestIndex > 0; direction++) {
            double dirX = directionX(direction, yawDeg);
            double dirZ = directionZ(direction, yawDeg);
            for (int index = 0; index < bestIndex; index++) {
                double radius = ESCAPE_RADII[index];
                double candidateX = boxX + dirX * radius;
                double candidateZ = boxZ + dirZ * radius;
                if (blockProbe.isFree(candidateX - half, boxMinY, candidateZ - half,
                        candidateX + half, boxMaxY, candidateZ + half)) {
                    bestIndex = index;
                    bestRadius = radius;
                    break;
                }
            }
        }
        return bestRadius;
    }
}
