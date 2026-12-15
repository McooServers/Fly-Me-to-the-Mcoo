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
}
