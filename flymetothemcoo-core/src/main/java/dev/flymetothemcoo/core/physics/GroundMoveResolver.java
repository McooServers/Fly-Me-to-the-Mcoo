package dev.flymetothemcoo.core.physics;

/**
 * Sub-stepped horizontal move resolution for {@code GROUND} vehicles (P6-6 batch 12, issue 2;
 * P6-11 batch 16 long-body footprint).
 *
 * <p>A ground vehicle at full speed moves up to 1.4 blocks per tick (STREET 28 m/s) or 1.8 blocks
 * (RACE 36 m/s). Resolving that whole displacement as one swept box has two failure modes:</p>
 *
 * <ul>
 *   <li>a one-block-wide half slab is completely skipped: the single-tick target lands behind
 *       the slab, {@link GroundStepResolver} finds no support under the target footprint and
 *       refuses the climb, so the vehicle is clamped back to the previous position and its whole
 *       velocity is reported as a wall impact;</li>
 *   <li>a thin full-block ledge can be tunnelled through when the target box never overlaps it by
 *       more than the deflate margin.</li>
 * </ul>
 *
 * <p>The fix is the same one vanilla {@code Entity#move} uses through its collision sweep: split
 * the tick's horizontal displacement into sub-steps of at most {@link #MAX_SUBSTEP_DISTANCE} and
 * run {@link SweptBlockCollision} + {@link GroundStepResolver} per sub-step. Each accepted step
 * keeps the full horizontal velocity; only a genuinely unclimbable obstacle stops the vehicle and
 * feeds the impact rules.</p>
 *
 * <p>Batch 16 adds an oriented multi-box footprint: a square proxy hitbox is much shorter than the
 * rendered body, so the whole body is covered by up to {@link GroundFootprint#MAX_BOXES}
 * overlapping square sub-boxes laid along the current yaw. Every query is allocation-free and the
 * block probe's exact collision boxes are collected once per tick with a single
 * {@code prepare(union)} scan.</p>
 *
 * <p>The vertical target is owned by {@link GroundPhysicsSolver}; this helper only writes the
 * authoritative feet height when a sub-step snapped onto a climbed step top. Pure Java, fully
 * unit-testable, no Minecraft dependency.</p>
 */
public final class GroundMoveResolver {

    /** Maximum horizontal distance covered by one sub-step, in blocks. */
    public static final double MAX_SUBSTEP_DISTANCE = 0.35;

    /** Hard cap so a malformed teleport can never turn one tick into an unbounded scan. */
    public static final int MAX_SUBSTEPS = 16;

    /** Reusable resolver output; the tick path never allocates one per tick. */
    public static final class Result {
        public double x;
        public double y;
        public double z;
        public boolean moved;
        public boolean blocked;
        public boolean blockedX;
        public boolean blockedZ;
        public boolean stepped;
        public boolean grounded;
        public double blockedSpeedMps;
        public final SweptBlockCollision.Result collision = new SweptBlockCollision.Result();
        public final GroundStepResolver.Result step = new GroundStepResolver.Result();

        public void reset() {
            x = 0.0;
            y = 0.0;
            z = 0.0;
            moved = false;
            blocked = false;
            blockedX = false;
            blockedZ = false;
            stepped = false;
            grounded = false;
            blockedSpeedMps = 0.0;
        }
    }

    private GroundMoveResolver() {
    }

    /**
     * Resolves one authoritative tick of ground movement with the historical square footprint.
     *
     * <p>Kept for all existing callers and unit tests: delegating with {@code bodyLength = width}
     * produces exactly one centre sub-box, which is byte-for-byte the pre-batch-16 behaviour.</p>
     */
    public static void resolve(SweptBlockCollision.SweepProbe sweepProbe,
                               SweptBlockCollision.BlockProbe blockProbe,
                               GroundStepResolver.SupportSurfaceProbe surfaceProbe,
                               double previousX, double previousY, double previousZ,
                               double nextX, double nextY, double nextZ,
                               float width, float height, float stepHeight, float climbSpeed,
                               boolean wasOnGround, boolean nowOnGround, Result out) {
        resolve(sweepProbe, blockProbe, surfaceProbe, previousX, previousY, previousZ,
                nextX, nextY, nextZ, width, height, stepHeight, climbSpeed, 0.0, width,
                wasOnGround, nowOnGround, out);
    }

    /**
     * Resolves one authoritative tick of ground movement over the oriented multi-box footprint.
     *
     * @param sweepProbe      conservative swept-volume probe
     * @param blockProbe      exact block-collision probe
     * @param surfaceProbe    highest support-surface lookup for step climbing
     * @param previousX       authoritative X at the start of the tick
     * @param previousY       authoritative feet Y at the start of the tick
     * @param previousZ       authoritative Z at the start of the tick
     * @param nextX           solver target X for the end of the tick
     * @param nextY           solver target feet Y for the end of the tick
     * @param nextZ           solver target Z for the end of the tick
     * @param width           unified hitbox width
     * @param height          unified hitbox height
     * @param stepHeight      configured maximum step height (0 disables climbing)
     * @param climbSpeed      maximum vertical rise per tick, in blocks
     * @param yawDeg          current vehicle yaw; local {@code +Z} forward is rotated by it
     * @param bodyLength      full collision-body length; {@code <= width + 0.05} is a single box
     * @param wasOnGround     the solver was grounded before this tick
     * @param nowOnGround     the solver reports ground contact after this tick
     * @param out             reusable result
     */
    public static void resolve(SweptBlockCollision.SweepProbe sweepProbe,
                               SweptBlockCollision.BlockProbe blockProbe,
                               GroundStepResolver.SupportSurfaceProbe surfaceProbe,
                               double previousX, double previousY, double previousZ,
                               double nextX, double nextY, double nextZ,
                               float width, float height, float stepHeight, float climbSpeed,
                               double yawDeg, float bodyLength,
                               boolean wasOnGround, boolean nowOnGround, Result out) {
        out.reset();
        if (!Double.isFinite(previousX) || !Double.isFinite(previousY)
                || !Double.isFinite(previousZ) || !Double.isFinite(nextX)
                || !Double.isFinite(nextY) || !Double.isFinite(nextZ)) {
            out.x = previousX;
            out.y = previousY;
            out.z = previousZ;
            out.grounded = nowOnGround;
            return;
        }
        double dx = nextX - previousX;
        double dy = nextY - previousY;
        double dz = nextZ - previousZ;
        double horizontalDistance = Math.hypot(dx, dz);
        if (horizontalDistance < SweptBlockCollision.MOVE_EPSILON
                && Math.abs(dy) < SweptBlockCollision.MOVE_EPSILON) {
            out.x = previousX;
            out.y = previousY;
            out.z = previousZ;
            out.grounded = nowOnGround;
            return;
        }

        int substeps = (int) Math.ceil(horizontalDistance / MAX_SUBSTEP_DISTANCE);
        substeps = Math.max(1, Math.min(MAX_SUBSTEPS, substeps));
        float effectiveLength = Float.isFinite(bodyLength) && bodyLength > 0f
                ? bodyLength : width;
        double extentX = GroundFootprint.extentX(width, effectiveLength, yawDeg);
        double extentZ = GroundFootprint.extentZ(width, effectiveLength, yawDeg);
        double topOffset = GroundFootprint.topOffset(height);
        // Every sub-step may climb once; prepare() must cover the highest possible raised body or
        // a cached collision box list from a lower union would silently miss the step-top blocks.
        double maxRise = stepHeight > 0f
                ? substeps * (stepHeight + GroundStepResolver.STEP_TOLERANCE) : 0.0;
        double unionMinX = Math.min(previousX, nextX) - extentX;
        double unionMaxX = Math.max(previousX, nextX) + extentX;
        double unionMinZ = Math.min(previousZ, nextZ) - extentZ;
        double unionMaxZ = Math.max(previousZ, nextZ) + extentZ;
        double unionMinY = Math.min(previousY, nextY) + SweptBlockCollision.BODY_LIFT;
        double unionMaxY = Math.max(previousY, nextY) + maxRise + topOffset;

        if (sweepProbe != null
                && sweepProbe.isSweptClear(unionMinX, unionMinY, unionMinZ,
                unionMaxX, unionMaxY, unionMaxZ)) {
            out.x = nextX;
            out.y = nextY;
            out.z = nextZ;
            out.moved = horizontalDistance > SweptBlockCollision.MOVE_EPSILON
                    || Math.abs(dy) > SweptBlockCollision.MOVE_EPSILON;
            out.grounded = nowOnGround;
            return;
        }
        if (blockProbe != null) {
            blockProbe.prepare(unionMinX, unionMinY, unionMinZ, unionMaxX, unionMaxY, unionMaxZ);
        }

        double cursorX = previousX;
        // Horizontal collision runs at the solver's already-resolved feet height for this tick.
        // The four-wheel sampler may have snapped the authoritative Y onto a climbable rise
        // before this resolver runs; using previousY would then reject the next rung (0.5 -> 1.0)
        // even though the body already stands on the lower step top.
        double cursorY = nextY;
        double cursorZ = previousZ;
        double steppedTopY = Double.NaN;
        boolean blocked = false;
        boolean blockedX = false;
        boolean blockedZ = false;

        for (int index = 1; index <= substeps; index++) {
            double targetX = previousX + dx * index / substeps;
            double targetZ = previousZ + dz * index / substeps;
            double boxMinY = cursorY + SweptBlockCollision.BODY_LIFT;
            double boxMaxY = cursorY + topOffset;

            if (GroundFootprint.allFree(blockProbe, targetX, targetZ, yawDeg, width,
                    effectiveLength, boxMinY, boxMaxY)) {
                cursorX = targetX;
                cursorZ = targetZ;
                continue;
            }

            boolean horizontalMove = Math.abs(targetX - cursorX) + Math.abs(targetZ - cursorZ)
                    > SweptBlockCollision.MOVE_EPSILON;
            boolean groundContact = wasOnGround || nowOnGround || out.stepped;
            if (stepHeight > 0f && horizontalMove && groundContact) {
                out.step.reset();
                GroundStepResolver.resolve(blockProbe, surfaceProbe, cursorX, cursorY, cursorZ,
                        targetX, targetZ, width, height, stepHeight, climbSpeed,
                        yawDeg, effectiveLength, out.step);
                if (out.step.allowed) {
                    cursorX = out.step.nextX;
                    cursorY = out.step.stepTopY;
                    cursorZ = out.step.nextZ;
                    steppedTopY = cursorY;
                    out.stepped = true;
                    restoreUnion(blockProbe, unionMinX, unionMinY, unionMinZ,
                            unionMaxX, unionMaxY, unionMaxZ);
                    continue;
                }
                // GroundStepResolver prepares its raised union; restore the moving union before
                // any sliding query or the cached collision boxes would belong to a different box.
                restoreUnion(blockProbe, unionMinX, unionMinY, unionMinZ,
                        unionMaxX, unionMaxY, unionMaxZ);
            }

            // A step top just above the feet is the normal "leaving a step top" state: the rear
            // overhang still overlaps the slab while the wheels have already sampled flat ground
            // and the body is dropping. Treating that overlap as a wall would charge a full-speed
            // impact every time a long car drives off a curb, so let the low-step sweep pass
            // without damage; stepHeight=0 profiles never enter this branch.
            if (stepHeight > 0f && surfaceProbe != null) {
                double targetMinX = targetX - extentX;
                double targetMaxX = targetX + extentX;
                double targetMinZ = targetZ - extentZ;
                double targetMaxZ = targetZ + extentZ;
                double lowTop = surfaceProbe.highestSupportTop(targetMinX, targetMaxX,
                        targetMinZ, targetMaxZ,
                        cursorY - stepHeight - GroundStepResolver.STEP_TOLERANCE,
                        cursorY + stepHeight + GroundStepResolver.STEP_TOLERANCE);
                double rise = lowTop - cursorY;
                if (Double.isFinite(lowTop) && rise > GroundStepResolver.MIN_RISE
                        && rise <= stepHeight + GroundStepResolver.STEP_TOLERANCE) {
                    cursorX = targetX;
                    cursorZ = targetZ;
                    continue;
                }
            }

            // Escape from a pre-existing slight overlap (steering the nose into a corner while
            // parked against a wall). Reversing away or reducing the number of blocked sub-boxes
            // is always allowed; pushing further forward into the same obstacle is not.
            int startOverlap = GroundFootprint.blockedBoxCount(blockProbe, cursorX, cursorZ,
                    yawDeg, width, effectiveLength, boxMinY, boxMaxY);
            if (startOverlap > 0) {
                int targetOverlap = GroundFootprint.blockedBoxCount(blockProbe, targetX, targetZ,
                        yawDeg, width, effectiveLength, boxMinY, boxMaxY);
                double forwardDot = (targetX - cursorX) * GroundFootprint.forwardX(yawDeg)
                        + (targetZ - cursorZ) * GroundFootprint.forwardZ(yawDeg);
                if (targetOverlap == 0 || targetOverlap < startOverlap
                        || (targetOverlap == startOverlap && forwardDot <= 0.0)) {
                    cursorX = targetX;
                    cursorZ = targetZ;
                    continue;
                }
            }

            // Per-axis wall slide: X first, then Z measured from the possibly updated X. A blocked
            // axis stays at the cursor and reports its blocked flag so the runtime can zero the
            // corresponding velocity without touching the free axis.
            boolean xFree = GroundFootprint.allFree(blockProbe, targetX, cursorZ, yawDeg, width,
                    effectiveLength, boxMinY, boxMaxY);
            if (xFree) {
                cursorX = targetX;
            } else {
                blockedX = true;
                blocked = true;
            }
            boolean zFree = GroundFootprint.allFree(blockProbe, cursorX, targetZ, yawDeg, width,
                    effectiveLength, boxMinY, boxMaxY);
            if (zFree) {
                cursorZ = targetZ;
            } else {
                blockedZ = true;
                blocked = true;
            }
            break;
        }

        out.x = cursorX;
        out.z = cursorZ;
        out.y = out.stepped ? Math.max(steppedTopY, nextY) : nextY;
        out.blocked = blocked;
        out.blockedX = blockedX;
        out.blockedZ = blockedZ;
        out.grounded = nowOnGround || out.stepped;
        out.moved = Math.abs(out.x - previousX) + Math.abs(out.y - previousY)
                + Math.abs(out.z - previousZ) > SweptBlockCollision.MOVE_EPSILON;
        if (blocked) {
            // The impact belongs to the whole tick: a vehicle stopped after three sub-steps was
            // still travelling at nearly its full tick velocity, so charging only the last
            // sub-step's displacement would under-report the crash.
            out.blockedSpeedMps = Math.sqrt(
                    square(blockedX ? dx : 0.0) + square(blockedZ ? dz : 0.0)) * 20.0;
        }
    }

    private static void restoreUnion(SweptBlockCollision.BlockProbe blockProbe,
                                     double minX, double minY, double minZ,
                                     double maxX, double maxY, double maxZ) {
        if (blockProbe != null) {
            blockProbe.prepare(minX, minY, minZ, maxX, maxY, maxZ);
        }
    }

    private static double square(double value) {
        return value * value;
    }
}
