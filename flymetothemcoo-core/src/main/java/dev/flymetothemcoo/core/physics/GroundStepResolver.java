package dev.flymetothemcoo.core.physics;

/**
 * Pure-Java step climbing for {@code GROUND} vehicles ({@code VEHICLE_PACK_SPEC.md} §9.3).
 *
 * <p>When the swept block collision reports a horizontal block, the runtime asks this helper
 * whether the obstacle is a low step that the configured {@code stepHeight} may climb. The helper
 * only reads probes supplied by the caller, so it is fully unit-testable without a live level.</p>
 *
 * <p>Batch 16 adds the oriented multi-box footprint: the support surface is looked up over the
 * union of every body sub-box and the raised clearance check requires <b>all</b> sub-boxes to be
 * free. A long body therefore cannot pivot its nose over a step while the rest of the chassis is
 * still embedded in the wall.</p>
 *
 * <p>The vertical target is raised with a cosine arc capped by {@code climbSpeed} (blocks/tick);
 * the runtime then feeds that target into the solver instead of teleporting the vehicle up.</p>
 */
public final class GroundStepResolver {

    /** Extra tolerance above {@code stepHeight} for floating-point block tops. */
    public static final double STEP_TOLERANCE = 0.02;

    /** Minimum vertical rise that still counts as a step. */
    public static final double MIN_RISE = 1.0E-4;

    /** Highest support surface under the target envelope between {@code minY} and {@code maxY}. */
    @FunctionalInterface
    public interface SupportSurfaceProbe {
        double highestSupportTop(double minX, double maxX, double minZ, double maxZ,
                                 double minY, double maxY);
    }

    /** Reusable resolver output; the tick path never allocates one per tick. */
    public static final class Result {
        public boolean allowed;
        public double stepTopY;
        public double nextX;
        public double nextY;
        public double nextZ;

        public void reset() {
            allowed = false;
            stepTopY = Double.NaN;
            nextX = 0.0;
            nextY = 0.0;
            nextZ = 0.0;
        }
    }

    private GroundStepResolver() {
    }

    /**
     * Attempts to climb one step with the historical single square footprint.
     *
     * <p>Kept for every existing caller and unit test: {@code bodyLength = width} degenerates to
     * one centre sub-box, byte-for-byte the pre-batch-16 behaviour.</p>
     */
    public static void resolve(SweptBlockCollision.BlockProbe blockProbe,
                               SupportSurfaceProbe surfaceProbe,
                               double currentX, double currentY, double currentZ,
                               double desiredX, double desiredZ,
                               float width, float height, float stepHeight, float climbSpeed,
                               Result out) {
        resolve(blockProbe, surfaceProbe, currentX, currentY, currentZ, desiredX, desiredZ,
                width, height, stepHeight, climbSpeed, 0.0, width, out);
    }

    /**
     * Attempts to climb one step over the oriented multi-box footprint.
     *
     * @param blockProbe    exact block-collision probe used for the raised clearance check
     * @param surfaceProbe  highest support-surface lookup under the vehicle's target footprint
     * @param currentX      authoritative X before the horizontal move
     * @param currentY      authoritative Y before the horizontal move
     * @param currentZ      authoritative Z before the horizontal move
     * @param desiredX      horizontal target the solver wanted to move to
     * @param desiredZ      horizontal target the solver wanted to move to
     * @param width         unified hitbox width
     * @param height        unified hitbox height
     * @param stepHeight    configured maximum step height (0 disables climbing)
     * @param climbSpeed    maximum vertical rise per tick, in blocks
     * @param yawDeg        current vehicle yaw; local {@code +Z} forward is rotated by it
     * @param bodyLength    full collision-body length; {@code <= width + 0.05} is a single box
     * @param out           reusable result; {@code allowed=false} keeps the original block hit
     */
    public static void resolve(SweptBlockCollision.BlockProbe blockProbe,
                               SupportSurfaceProbe surfaceProbe,
                               double currentX, double currentY, double currentZ,
                               double desiredX, double desiredZ,
                               float width, float height, float stepHeight, float climbSpeed,
                               double yawDeg, float bodyLength, Result out) {
        out.reset();
        if (blockProbe == null || surfaceProbe == null) {
            return;
        }
        if (!(stepHeight > 0f) || !Double.isFinite(currentX) || !Double.isFinite(currentY)
                || !Double.isFinite(currentZ) || !Double.isFinite(desiredX)
                || !Double.isFinite(desiredZ)) {
            return;
        }
        float effectiveLength = Float.isFinite(bodyLength) && bodyLength > 0f
                ? bodyLength : width;
        double half = GroundFootprint.halfWidth(width);
        double topOffset = GroundFootprint.topOffset(height);
        double extentX = GroundFootprint.extentX(width, effectiveLength, yawDeg);
        double extentZ = GroundFootprint.extentZ(width, effectiveLength, yawDeg);
        double minX = desiredX - extentX;
        double maxX = desiredX + extentX;
        double minZ = desiredZ - extentZ;
        double maxZ = desiredZ + extentZ;
        double maxY = currentY + stepHeight + STEP_TOLERANCE;
        double stepTopY = surfaceProbe.highestSupportTop(minX, maxX, minZ, maxZ,
                currentY - 0.05, maxY);
        if (!Double.isFinite(stepTopY)) {
            return;
        }
        double deltaY = stepTopY - currentY;
        if (deltaY <= MIN_RISE || deltaY > stepHeight + STEP_TOLERANCE) {
            return;
        }
        double boxMinY = stepTopY + SweptBlockCollision.BODY_LIFT;
        double boxMaxY = stepTopY + topOffset;
        blockProbe.prepare(minX, boxMinY, minZ, maxX, boxMaxY, maxZ);
        if (!GroundFootprint.allFree(blockProbe, desiredX, desiredZ, yawDeg, width,
                effectiveLength, boxMinY, boxMaxY)) {
            return;
        }
        out.allowed = true;
        out.stepTopY = stepTopY;
        out.nextX = desiredX;
        out.nextY = smoothStepArc(currentY, stepTopY, climbSpeed);
        out.nextZ = desiredZ;
    }

    /**
     * Cosine-eased vertical step capped by {@code climbSpeed}.
     *
     * <p>The first tick rises at most {@code climbSpeed}; the remaining distance is eased with a
     * half-cosine so the vehicle settles onto the step instead of snapping. Descending targets are
     * returned as-is: falling is handled by the solver's gravity path.</p>
     */
    public static double smoothStepArc(double currentY, double targetY, float climbSpeed) {
        double delta = targetY - currentY;
        if (!(delta > 0.0)) {
            return targetY;
        }
        double maxRise = Math.max(0.01, climbSpeed);
        if (delta <= maxRise) {
            return targetY;
        }
        double ratio = maxRise / delta;
        double eased = delta * 0.5 * (1.0 - Math.cos(Math.PI * ratio));
        double rise = Math.max(0.01, Math.min(maxRise, eased));
        return currentY + rise;
    }
}
