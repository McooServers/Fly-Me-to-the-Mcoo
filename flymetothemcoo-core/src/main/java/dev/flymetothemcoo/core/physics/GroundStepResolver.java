package dev.flymetothemcoo.core.physics;

/**
 * Pure-Java step climbing for {@code GROUND} vehicles ({@code VEHICLE_PACK_SPEC.md} §9.3).
 *
 * <p>When the swept block collision reports a horizontal block, the runtime asks this helper
 * whether the obstacle is a low step that the configured {@code stepHeight} may climb. The helper
 * only reads probes supplied by the caller, so it is fully unit-testable without a live level.</p>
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
     * Attempts to climb one step.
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
     * @param out           reusable result; {@code allowed=false} keeps the original block hit
     */
    public static void resolve(SweptBlockCollision.BlockProbe blockProbe,
                               SupportSurfaceProbe surfaceProbe,
                               double currentX, double currentY, double currentZ,
                               double desiredX, double desiredZ,
                               float width, float height, float stepHeight, float climbSpeed,
                               Result out) {
        out.reset();
        if (blockProbe == null || surfaceProbe == null) {
            return;
        }
        if (!(stepHeight > 0f) || !Double.isFinite(currentX) || !Double.isFinite(currentY)
                || !Double.isFinite(currentZ) || !Double.isFinite(desiredX)
                || !Double.isFinite(desiredZ)) {
            return;
        }
        double half = Math.max(SweptBlockCollision.MIN_HALF_WIDTH,
                width * 0.5 - SweptBlockCollision.BODY_DEFLATE);
        double topOffset = Math.max(SweptBlockCollision.MIN_BODY_TOP,
                height - SweptBlockCollision.BODY_DEFLATE);
        double minX = desiredX - half;
        double maxX = desiredX + half;
        double minZ = desiredZ - half;
        double maxZ = desiredZ + half;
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
        if (!blockProbe.isFree(minX, boxMinY, minZ, maxX, boxMaxY, maxZ)) {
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
