package dev.flymetothemcoo.core.physics;

/**
 * Sub-stepped horizontal move resolution for {@code GROUND} vehicles (P6-6 batch 12, issue 2;
 * P6-11 batch 16 long-body footprint; P6-12 batch 17 anti-wedge depenetration).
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

    /** Furthest a wedged body may be pushed out in one tick, in blocks. */
    public static final double DEPENETRATION_MAX_RADIUS = 0.85;

    /**
     * Push-out probe radii, smallest first. A slight wall overlap is normally freed by the first
     * 0.04–0.20 candidate, so the wider rings are only paid for by bodies buried by external
     * blocks.
     */
    private static final double[] DEPENETRATION_RADII = {0.04, 0.10, 0.20, 0.35, 0.55, 0.80};

    /** Extra separation added to a free push-out candidate so the next tick starts clear. */
    private static final double DEPENETRATION_MARGIN = 0.01;

    /** Bisection steps used to park a blocked sub-step flush against the obstacle. */
    private static final int WALL_BISECTION_STEPS = 3;

    private static final double DIAGONAL = Math.sqrt(0.5);

    /** Reusable push-out carrier; nested in {@link Result} so the tick path never allocates. */
    private static final class PushOut {
        private double x;
        private double z;

        private void reset() {
            x = 0.0;
            z = 0.0;
        }
    }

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
        private final PushOut pushOut = new PushOut();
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
            pushOut.reset();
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
        float effectiveLength = Float.isFinite(bodyLength) && bodyLength > 0f
                ? bodyLength : width;
        double extentX = GroundFootprint.extentX(width, effectiveLength, yawDeg);
        double extentZ = GroundFootprint.extentZ(width, effectiveLength, yawDeg);
        double topOffset = GroundFootprint.topOffset(height);
        if (horizontalDistance < SweptBlockCollision.MOVE_EPSILON
                && Math.abs(dy) < SweptBlockCollision.MOVE_EPSILON) {
            out.x = previousX;
            out.y = previousY;
            out.z = previousZ;
            out.grounded = nowOnGround;
            // P6-12: a wall hit zeroes the velocity, so a wedged body can become completely
            // static. Probe that state with the allocation-free sweep first; ordinary parked or
            // open-ground idling still pays only this one cheap check and early-returns.
            if (sweepProbe != null && blockProbe != null
                    && !sweepProbe.isSweptClear(previousX - extentX,
                    previousY + SweptBlockCollision.BODY_LIFT, previousZ - extentZ,
                    previousX + extentX, previousY + topOffset, previousZ + extentZ)) {
                pushOutIfWedged(blockProbe, previousX, previousY, previousZ, yawDeg, width,
                        effectiveLength, topOffset, extentX, extentZ, out);
            }
            return;
        }

        int substeps = (int) Math.ceil(horizontalDistance / MAX_SUBSTEP_DISTANCE);
        substeps = Math.max(1, Math.min(MAX_SUBSTEPS, substeps));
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
        double startBoxMinY = cursorY + SweptBlockCollision.BODY_LIFT;
        double startBoxMaxY = cursorY + topOffset;
        double moveOriginX = previousX;
        double moveOriginZ = previousZ;

        // P6-12: steering while parked against a wall sweeps the long body into the block, and a
        // high-speed hit can leave a sub-box embedded by a few centimetres. Such a body must be
        // pushed out before movement resolution, otherwise every axis probe sees the overlap and
        // both X and Z are locked, leaving the player with "dismount and resummon" as the only
        // escape. A body that already reduces its blocked sub-boxes (or backs away) is left to the
        // ordinary path so reversing out stays byte-for-byte the historical clamp.
        if (blockProbe != null
                && !GroundFootprint.allFree(blockProbe, previousX, previousZ, yawDeg, width,
                effectiveLength, startBoxMinY, startBoxMaxY)
                && !escapesOnItsOwn(blockProbe, previousX, previousZ, nextX, nextZ, dx, dz,
                yawDeg, width, effectiveLength, startBoxMinY, startBoxMaxY)) {
            // The push candidate may land up to DEPENETRATION_MAX_RADIUS outside the swept union
            // and the tick then continues from that candidate, so one widened prepare() must
            // cover every reachable origin plus its whole displacement.
            double searchMinX = Math.min(unionMinX,
                    previousX - extentX - DEPENETRATION_MAX_RADIUS + Math.min(0.0, dx));
            double searchMaxX = Math.max(unionMaxX,
                    previousX + extentX + DEPENETRATION_MAX_RADIUS + Math.max(0.0, dx));
            double searchMinZ = Math.min(unionMinZ,
                    previousZ - extentZ - DEPENETRATION_MAX_RADIUS + Math.min(0.0, dz));
            double searchMaxZ = Math.max(unionMaxZ,
                    previousZ + extentZ + DEPENETRATION_MAX_RADIUS + Math.max(0.0, dz));
            blockProbe.prepare(searchMinX, unionMinY, searchMinZ,
                    searchMaxX, unionMaxY, searchMaxZ);
            if (findPushOut(blockProbe, previousX, previousZ, yawDeg, width, effectiveLength,
                    startBoxMinY, startBoxMaxY, out.pushOut)) {
                cursorX = out.pushOut.x;
                cursorZ = out.pushOut.z;
                moveOriginX = cursorX;
                moveOriginZ = cursorZ;
                // Every later restoreUnion() must keep the pushed-out trajectory inside the
                // cached box list; the original union no longer covers the new origin.
                unionMinX = searchMinX;
                unionMaxX = searchMaxX;
                unionMinZ = searchMinZ;
                unionMaxZ = searchMaxZ;
            }
        }

        double steppedTopY = Double.NaN;
        boolean blocked = false;
        boolean blockedX = false;
        boolean blockedZ = false;

        for (int index = 1; index <= substeps; index++) {
            double targetX = moveOriginX + dx * index / substeps;
            double targetZ = moveOriginZ + dz * index / substeps;
            // Recomputed per sub-step: an accepted climb raises cursorY, and the next sub-step
            // must test the raised body or it would keep colliding with the step it just left.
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
                    // P6-12: a low slab beside a real wall must never widen the sweep through the
                    // wall. The old branch accepted any climbable top inside the footprint, so a
                    // snow layer, carpet or half slab at the base of a 1-2 block wall let a
                    // full-speed body advance into the wall. Everything above the climbable band
                    // must be free before the edge sweep is allowed.
                    double clearMinY = cursorY + stepHeight + GroundStepResolver.STEP_TOLERANCE;
                    if (clearMinY >= boxMaxY
                            || GroundFootprint.allFree(blockProbe, targetX, targetZ, yawDeg,
                            width, effectiveLength, clearMinY, boxMaxY)) {
                        cursorX = targetX;
                        cursorZ = targetZ;
                        continue;
                    }
                    // The footprint really contains a taller wall. Stand the body on the low step
                    // and retry the climb once: a full-speed 0.5 -> 1.0 ladder then still climbs
                    // both rungs in one tick, while a real 2-block wall keeps blocking. The Y
                    // raise only affects the collision box; the solver owns the visible feet.
                    cursorY = lowTop;
                    boxMinY = cursorY + SweptBlockCollision.BODY_LIFT;
                    boxMaxY = cursorY + topOffset;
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
                    restoreUnion(blockProbe, unionMinX, unionMinY, unionMinZ,
                            unionMaxX, unionMaxY, unionMaxZ);
                }
            }

            // Escape from a pre-existing slight overlap (steering the nose into a corner while
            // parked against a wall). P6-12: both directions must be free, not only reversing. A
            // front bumper embedded in a wall lets the player back out, a rear bumper lets the
            // player drive forward, and a side overlap lets the body slide sideways; allowing
            // every move that does not increase the number of blocked sub-boxes removes the
            // two-axis deadlock that used to require a resummon.
            int startOverlap = GroundFootprint.blockedBoxCount(blockProbe, cursorX, cursorZ,
                    yawDeg, width, effectiveLength, boxMinY, boxMaxY);
            if (startOverlap > 0) {
                int targetOverlap = GroundFootprint.blockedBoxCount(blockProbe, targetX, targetZ,
                        yawDeg, width, effectiveLength, boxMinY, boxMaxY);
                if (targetOverlap <= startOverlap) {
                    cursorX = targetX;
                    cursorZ = targetZ;
                    continue;
                }
            }

            // P6-12: park the failed sub-step flush against the obstacle. Without this bisection a
            // 36 m/s hit stops up to one whole 0.35-block sub-step short of the wall, and a
            // low-speed creep against a corner could leave the body half a millimetre inside.
            if (GroundFootprint.allFree(blockProbe, cursorX, cursorZ, yawDeg, width,
                    effectiveLength, boxMinY, boxMaxY)) {
                double low = 0.0;
                double high = 1.0;
                for (int attempt = 0; attempt < WALL_BISECTION_STEPS; attempt++) {
                    double mid = (low + high) * 0.5;
                    double midX = cursorX + (targetX - cursorX) * mid;
                    double midZ = cursorZ + (targetZ - cursorZ) * mid;
                    if (GroundFootprint.allFree(blockProbe, midX, midZ, yawDeg, width,
                            effectiveLength, boxMinY, boxMaxY)) {
                        low = mid;
                    } else {
                        high = mid;
                    }
                }
                if (low > 0.0) {
                    cursorX += (targetX - cursorX) * low;
                    cursorZ += (targetZ - cursorZ) * low;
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

    /**
     * True when this tick's own displacement reduces or at least does not worsen the existing
     * overlap, i.e. the historical overlap-escape path can handle it without a push-out.
     */
    private static boolean escapesOnItsOwn(SweptBlockCollision.BlockProbe blockProbe,
                                           double previousX, double previousZ,
                                           double nextX, double nextZ, double dx, double dz,
                                           double yawDeg, float width, float effectiveLength,
                                           double boxMinY, double boxMaxY) {
        int startOverlap = GroundFootprint.blockedBoxCount(blockProbe, previousX, previousZ,
                yawDeg, width, effectiveLength, boxMinY, boxMaxY);
        int targetOverlap = GroundFootprint.blockedBoxCount(blockProbe, nextX, nextZ,
                yawDeg, width, effectiveLength, boxMinY, boxMaxY);
        if (targetOverlap == 0 || targetOverlap < startOverlap) {
            return true;
        }
        // Same blocked-box count: keep the old "reversing away is always free" rule, and let the
        // bidirectional escape below handle the forward case once the push-out has run.
        double forwardDot = dx * GroundFootprint.forwardX(yawDeg)
                + dz * GroundFootprint.forwardZ(yawDeg);
        return targetOverlap == startOverlap && forwardDot <= 0.0;
    }

    /**
     * Static-body push-out: searches the nearest free body position around {@code (centerX,
     * centerZ)} and writes it to {@code out}. Returns true when a free position was found.
     */
    private static boolean pushOutIfWedged(SweptBlockCollision.BlockProbe blockProbe,
                                           double centerX, double centerY, double centerZ,
                                           double yawDeg, float width, float effectiveLength,
                                           double topOffset, double extentX, double extentZ,
                                           Result out) {
        double boxMinY = centerY + SweptBlockCollision.BODY_LIFT;
        double boxMaxY = centerY + topOffset;
        // Exact body box first: a parked car merely touching a wall on its sweep probe is not
        // wedged and must not pay for the widened scan below.
        blockProbe.prepare(centerX - extentX, boxMinY, centerZ - extentZ,
                centerX + extentX, boxMaxY, centerZ + extentZ);
        if (GroundFootprint.allFree(blockProbe, centerX, centerZ, yawDeg, width,
                effectiveLength, boxMinY, boxMaxY)) {
            return false;
        }
        // The widened prepare() covers every push candidate; the cached collision boxes stay a
        // superset of the body box, so the per-candidate queries below are exact.
        blockProbe.prepare(centerX - extentX - DEPENETRATION_MAX_RADIUS, boxMinY,
                centerZ - extentZ - DEPENETRATION_MAX_RADIUS,
                centerX + extentX + DEPENETRATION_MAX_RADIUS, boxMaxY,
                centerZ + extentZ + DEPENETRATION_MAX_RADIUS);
        if (!findPushOut(blockProbe, centerX, centerZ, yawDeg, width, effectiveLength,
                boxMinY, boxMaxY, out.pushOut)) {
            return false;
        }
        out.x = out.pushOut.x;
        out.z = out.pushOut.z;
        out.moved = true;
        return true;
    }

    /**
     * Minimum-translation push-out search: eight world directions plus the body's local forward
     * and right axes, probed on growing radii. The first free candidate is the closest one within
     * probe-order accuracy, so a slight overlap is freed by 0.04–0.20 instead of teleporting.
     */
    private static boolean findPushOut(SweptBlockCollision.BlockProbe blockProbe,
                                       double centerX, double centerZ, double yawDeg,
                                       float width, float effectiveLength,
                                       double boxMinY, double boxMaxY, PushOut out) {
        out.reset();
        double forwardX = GroundFootprint.forwardX(yawDeg);
        double forwardZ = GroundFootprint.forwardZ(yawDeg);
        double rightX = Math.cos(Math.toRadians(yawDeg));
        double rightZ = Math.sin(Math.toRadians(yawDeg));
        for (double radius : DEPENETRATION_RADII) {
            for (int index = 0; index < 12; index++) {
                double dirX;
                double dirZ;
                switch (index) {
                    case 0 -> {
                        dirX = 1.0;
                        dirZ = 0.0;
                    }
                    case 1 -> {
                        dirX = -1.0;
                        dirZ = 0.0;
                    }
                    case 2 -> {
                        dirX = 0.0;
                        dirZ = 1.0;
                    }
                    case 3 -> {
                        dirX = 0.0;
                        dirZ = -1.0;
                    }
                    case 4 -> {
                        dirX = DIAGONAL;
                        dirZ = DIAGONAL;
                    }
                    case 5 -> {
                        dirX = -DIAGONAL;
                        dirZ = DIAGONAL;
                    }
                    case 6 -> {
                        dirX = DIAGONAL;
                        dirZ = -DIAGONAL;
                    }
                    case 7 -> {
                        dirX = -DIAGONAL;
                        dirZ = -DIAGONAL;
                    }
                    case 8 -> {
                        dirX = forwardX;
                        dirZ = forwardZ;
                    }
                    case 9 -> {
                        dirX = -forwardX;
                        dirZ = -forwardZ;
                    }
                    case 10 -> {
                        dirX = rightX;
                        dirZ = rightZ;
                    }
                    default -> {
                        dirX = -rightX;
                        dirZ = -rightZ;
                    }
                }
                double candidateX = centerX + dirX * radius;
                double candidateZ = centerZ + dirZ * radius;
                if (!GroundFootprint.allFree(blockProbe, candidateX, candidateZ, yawDeg, width,
                        effectiveLength, boxMinY, boxMaxY)) {
                    continue;
                }
                // Keep a tiny clear margin so the very next tick does not start overlapping again.
                double marginX = candidateX + dirX * DEPENETRATION_MARGIN;
                double marginZ = candidateZ + dirZ * DEPENETRATION_MARGIN;
                if (GroundFootprint.allFree(blockProbe, marginX, marginZ, yawDeg, width,
                        effectiveLength, boxMinY, boxMaxY)) {
                    candidateX = marginX;
                    candidateZ = marginZ;
                }
                out.x = candidateX;
                out.z = candidateZ;
                return true;
            }
        }
        return false;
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
