package dev.flymetothemcoo.core.physics;

/**
 * Sub-stepped horizontal move resolution for {@code GROUND} vehicles (P6-6 batch 12, issue 2;
 * P6-11 batch 16 long-body footprint; P6-12 batch 17 anti-wedge depenetration; P6-13 batch 18
 * corner anti-clip guard).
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
 * <p>Batch 18 closes the corner ratchet:</p>
 * <ul>
 *   <li>the tick's yaw is validated before any translation. A rotation that would newly touch a
 *       wall (free start) or bury a wedged body deeper (overlapping start) is clipped to the
 *       largest safe increment, so a long body parked against a corner cannot sweep its nose or
 *       tail into the block by alternating A/D;</li>
 *   <li>an already overlapping body may only move to a pose whose {@link GroundFootprint#escapeDepth}
 *       is strictly smaller (or completely free). The old "same number of blocked sub-boxes is
 *       fine" rule let a five-centimetre overlap ratchet ten centimetres deeper every tick;</li>
 *   <li>the minimum-translation push-out is path-checked and support-checked: it never teleports
 *       through a thin wall, never drops the body into a cave below the floor, and prefers the
 *       last-known-safe pose direction. When no legal free pose exists the tick is frozen instead
 *       of accepting a deeper embedding.</li>
 * </ul>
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

    /** Bisection steps used to clip a rotation that would sweep the body into a solid. */
    private static final int YAW_BISECTION_STEPS = 5;

    /** Minimum strictly shallower improvement that still counts as escaping (blocks). */
    private static final double ESCAPE_IMPROVEMENT = 1.0E-3;

    /** Furthest drop a push-out candidate may have below the current feet, in blocks. */
    private static final double PUSH_SUPPORT_DROP = 0.5;

    /** Path sampling distance for the push-out anti-teleport check, in blocks. */
    private static final double PUSH_PATH_SAMPLE = 0.08;

    /** Ticks a failed push-out search is cached before the wedge is probed again (0.5 s). */
    private static final int PUSH_OUT_RETRY_COOLDOWN_TICKS = 10;

    /** Position tolerance for "the vehicle has not moved since the failed push-out". */
    private static final double PUSH_OUT_FAIL_POS_EPSILON = 1.0E-4;

    /** Yaw tolerance (degrees) for "the vehicle has not rotated since the failed push-out". */
    private static final float PUSH_OUT_FAIL_YAW_EPSILON = 0.05f;

    /** Reusable push-out carrier; nested in {@link Result} so the tick path never allocates. */
    private static final class PushOut {
        private double x;
        private double z;

        private void reset() {
            x = 0.0;
            z = 0.0;
        }
    }

    /**
     * Per-tick steering and last-known-safe context (P6-13).
     *
     * <p>{@code previousYaw} is the authoritative yaw before the solver integrated this tick's
     * steering; when it differs from the resolver's {@code yawDeg} argument the rotation is
     * validated against the footprint. {@code safeX/safeZ/safeYaw} describe the most recent pose
     * that was proven completely free and are used as the preferred push-out direction.</p>
     *
     * <p>The runtime reuses one mutable instance per vehicle so the hot path never allocates.</p>
     */
    public static final class Context {
        /** Legacy behaviour: no rotation guard, no last-known-safe preference, no failure cache. */
        public static final Context NONE = new Context(false);

        private final boolean cachePushOutFailures;
        private float previousYaw = Float.NaN;
        private double safeX;
        private double safeZ;
        private float safeYaw;
        private boolean hasSafePose;
        private double pushOutFailX;
        private double pushOutFailY;
        private double pushOutFailZ;
        private float pushOutFailYaw;
        private int pushOutRetryCooldown;
        private boolean hasPushOutFailure;

        public Context() {
            this(true);
        }

        private Context(boolean cachePushOutFailures) {
            this.cachePushOutFailures = cachePushOutFailures;
        }

        public void set(float previousYaw, double safeX, double safeZ, float safeYaw,
                        boolean hasSafePose) {
            this.previousYaw = previousYaw;
            this.safeX = safeX;
            this.safeZ = safeZ;
            this.safeYaw = safeYaw;
            this.hasSafePose = hasSafePose;
        }

        public void clear() {
            set(Float.NaN, 0.0, 0.0, 0.0f, false);
            clearPushOutFailure();
        }

        public float previousYaw() {
            return previousYaw;
        }

        public double safeX() {
            return safeX;
        }

        public double safeZ() {
            return safeZ;
        }

        public float safeYaw() {
            return safeYaw;
        }

        public boolean hasSafePose() {
            return hasSafePose;
        }

        public boolean hasPreviousYaw() {
            return Float.isFinite(previousYaw);
        }

        /**
         * Consumes one tick of a failed push-out cache when the vehicle is still at the exact pose
         * whose 72-candidate search failed. A frozen, unrecoverable wedge used to re-run the whole
         * search every tick; this returns {@code true} for the next ten unchanged ticks so the
         * caller can freeze immediately. A moved/rotated pose clears the stale cache and returns
         * {@code false}, and the cooldown reaching zero re-probes once every 0.5 s so a removed
         * block can free the vehicle again.
         */
        public boolean consumePushOutFailureCooldown(double x, double y, double z, float yawDeg) {
            if (!cachePushOutFailures || !hasPushOutFailure || pushOutRetryCooldown <= 0) {
                return false;
            }
            if (Math.abs(x - pushOutFailX) < PUSH_OUT_FAIL_POS_EPSILON
                    && Math.abs(y - pushOutFailY) < PUSH_OUT_FAIL_POS_EPSILON
                    && Math.abs(z - pushOutFailZ) < PUSH_OUT_FAIL_POS_EPSILON
                    && Math.abs(wrapDegrees(yawDeg - pushOutFailYaw)) < PUSH_OUT_FAIL_YAW_EPSILON) {
                pushOutRetryCooldown--;
                return true;
            }
            clearPushOutFailure();
            return false;
        }

        /** Remembers the exact pose whose push-out search failed, starting the retry cooldown. */
        public void recordPushOutFailure(double x, double y, double z, float yawDeg) {
            if (!cachePushOutFailures) {
                return;
            }
            pushOutFailX = x;
            pushOutFailY = y;
            pushOutFailZ = z;
            pushOutFailYaw = wrapDegrees(yawDeg);
            pushOutRetryCooldown = PUSH_OUT_RETRY_COOLDOWN_TICKS;
            hasPushOutFailure = true;
        }

        /** Clears the cache after any successful movement, push-out or pose change. */
        public void clearPushOutFailure() {
            hasPushOutFailure = false;
            pushOutRetryCooldown = 0;
        }

        /** Remaining frozen ticks before the next push-out re-probe; 0 when none is cached. */
        public int pushOutRetryCooldown() {
            return pushOutRetryCooldown;
        }
    }

    /** Reusable resolver output; the tick path never allocates one per tick. */
    public static final class Result {
        public double x;
        public double y;
        public double z;
        /** Rotation actually accepted for this tick; the runtime writes it back to the solver. */
        public float yaw;
        public boolean moved;
        public boolean blocked;
        public boolean blockedX;
        public boolean blockedZ;
        public boolean stepped;
        public boolean grounded;
        /** No legal displacement/rotation existed around a wedged body; the tick is frozen. */
        public boolean frozen;
        /** The resolved pose is completely free and may become the new last-known-safe pose. */
        public boolean safePose;
        public double blockedSpeedMps;
        private final PushOut pushOut = new PushOut();
        public final SweptBlockCollision.Result collision = new SweptBlockCollision.Result();
        public final GroundStepResolver.Result step = new GroundStepResolver.Result();

        public void reset() {
            x = 0.0;
            y = 0.0;
            z = 0.0;
            yaw = 0.0f;
            moved = false;
            blocked = false;
            blockedX = false;
            blockedZ = false;
            stepped = false;
            grounded = false;
            frozen = false;
            safePose = false;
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
     * <p>This overload keeps the pre-P6-13 contract: no rotation guard and no last-known-safe
     * preference.</p>
     */
    public static void resolve(SweptBlockCollision.SweepProbe sweepProbe,
                               SweptBlockCollision.BlockProbe blockProbe,
                               GroundStepResolver.SupportSurfaceProbe surfaceProbe,
                               double previousX, double previousY, double previousZ,
                               double nextX, double nextY, double nextZ,
                               float width, float height, float stepHeight, float climbSpeed,
                               double yawDeg, float bodyLength,
                               boolean wasOnGround, boolean nowOnGround, Result out) {
        resolve(sweepProbe, blockProbe, surfaceProbe, previousX, previousY, previousZ,
                nextX, nextY, nextZ, width, height, stepHeight, climbSpeed, yawDeg, bodyLength,
                Context.NONE, wasOnGround, nowOnGround, out);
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
     * @param yawDeg          solver yaw after this tick's steering; local {@code +Z} forward
     * @param bodyLength      full collision-body length; {@code <= width + 0.05} is a single box
     * @param context         previous yaw plus last-known-safe pose for the rotation/push guard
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
                               double yawDeg, float bodyLength, Context context,
                               boolean wasOnGround, boolean nowOnGround, Result out) {
        out.reset();
        float targetYaw = Float.isFinite((float) yawDeg) ? wrapDegrees((float) yawDeg) : 0.0f;
        out.yaw = targetYaw;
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
        float startYaw = context != null && context.hasPreviousYaw()
                ? wrapDegrees(context.previousYaw()) : targetYaw;
        // P6-13: the swept envelope must cover the old yaw and the requested yaw (plus the last
        // safe yaw the guard may snap back to). Each axis extent is monotone between the two
        // endpoints, so the largest endpoint envelope covers every intermediate angle too.
        double extentX = Math.max(GroundFootprint.extentX(width, effectiveLength, startYaw),
                GroundFootprint.extentX(width, effectiveLength, targetYaw));
        double extentZ = Math.max(GroundFootprint.extentZ(width, effectiveLength, startYaw),
                GroundFootprint.extentZ(width, effectiveLength, targetYaw));
        if (context != null && context.hasSafePose() && Float.isFinite(context.safeYaw())) {
            extentX = Math.max(extentX, GroundFootprint.extentX(width, effectiveLength,
                    context.safeYaw()));
            extentZ = Math.max(extentZ, GroundFootprint.extentZ(width, effectiveLength,
                    context.safeYaw()));
        }
        double topOffset = GroundFootprint.topOffset(height);
        if (horizontalDistance < SweptBlockCollision.MOVE_EPSILON
                && Math.abs(dy) < SweptBlockCollision.MOVE_EPSILON) {
            out.x = previousX;
            out.y = previousY;
            out.z = previousZ;
            out.grounded = nowOnGround;
            if (blockProbe == null) {
                out.yaw = targetYaw;
                out.safePose = true;
                return;
            }
            double bodyMinY = previousY + SweptBlockCollision.BODY_LIFT;
            double bodyMaxY = previousY + topOffset;
            double searchExtentX = extentX + DEPENETRATION_MAX_RADIUS;
            double searchExtentZ = extentZ + DEPENETRATION_MAX_RADIUS;
            // P6-12: a wall hit zeroes the velocity, so a wedged body can become completely
            // static. Probe that state with the allocation-free sweep first; ordinary parked or
            // open-ground idling still pays only this one cheap check and early-returns.
            if (sweepProbe != null
                    && sweepProbe.isSweptClear(previousX - searchExtentX, bodyMinY,
                    previousZ - searchExtentZ, previousX + searchExtentX, bodyMaxY,
                    previousZ + searchExtentZ)) {
                out.yaw = targetYaw;
                out.safePose = true;
                return;
            }
            // A failed 72-candidate push-out is cached for ten unchanged ticks: re-running the
            // identical search every tick cannot succeed until the surrounding blocks change.
            if (context != null && blockProbe != null
                    && context.consumePushOutFailureCooldown(previousX, previousY, previousZ,
                    startYaw)) {
                out.yaw = startYaw;
                out.frozen = true;
                out.blockedX = true;
                out.blockedZ = true;
                return;
            }
            blockProbe.prepare(previousX - searchExtentX, bodyMinY, previousZ - searchExtentZ,
                    previousX + searchExtentX, bodyMaxY, previousZ + searchExtentZ);
            // P6-13: rotation-only ticks must pass the same yaw guard as moving ticks. Parking
            // against a corner and wiggling A/D used to sweep the long body into the wall one
            // tick at a time even though the centre never translated.
            float guardedYaw = guardYaw(blockProbe, previousX, previousZ, startYaw, targetYaw,
                    width, effectiveLength, bodyMinY, bodyMaxY, context);
            out.yaw = guardedYaw;
            if (GroundFootprint.allFree(blockProbe, previousX, previousZ, guardedYaw, width,
                    effectiveLength, bodyMinY, bodyMaxY)) {
                out.safePose = true;
                return;
            }
            if (findPushOut(blockProbe, previousX, previousZ, guardedYaw, width, effectiveLength,
                    bodyMinY, bodyMaxY, surfaceProbe, stepHeight, previousY,
                    wasOnGround || nowOnGround, context, out.pushOut)) {
                if (context != null) {
                    context.clearPushOutFailure();
                }
                out.x = out.pushOut.x;
                out.z = out.pushOut.z;
                out.moved = true;
                out.safePose = true;
            } else {
                // No legal free pose around the body: keep the last legal orientation and freeze
                // this tick instead of accepting a deeper embedding. Both horizontal axes are
                // reported as blocked so the runtime zeroes the velocity exactly like the moving
                // frozen path.
                if (context != null) {
                    context.recordPushOutFailure(previousX, previousY, previousZ, startYaw);
                }
                out.yaw = startYaw;
                out.frozen = true;
                out.blockedX = true;
                out.blockedZ = true;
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
            out.yaw = targetYaw;
            out.moved = horizontalDistance > SweptBlockCollision.MOVE_EPSILON
                    || Math.abs(dy) > SweptBlockCollision.MOVE_EPSILON;
            out.grounded = nowOnGround;
            out.safePose = true;
            return;
        }
        // P6-13: the rotation guard, the penetration-depth metric and the push-out path all look
        // up to DEPENETRATION_MAX_RADIUS outside the swept union, so one widened prepare() must
        // cover that whole search envelope before any of them queries the cached box list.
        double searchMinX = unionMinX - DEPENETRATION_MAX_RADIUS;
        double searchMaxX = unionMaxX + DEPENETRATION_MAX_RADIUS;
        double searchMinZ = unionMinZ - DEPENETRATION_MAX_RADIUS;
        double searchMaxZ = unionMaxZ + DEPENETRATION_MAX_RADIUS;
        // Same failed-push-out cache as the rotation-only path: an unchanged wedge skips the
        // guard/penetration/push-out search entirely for ten ticks, then re-probes once.
        if (blockProbe != null && context != null
                && context.consumePushOutFailureCooldown(previousX, previousY, previousZ,
                startYaw)) {
            out.x = previousX;
            out.y = previousY;
            out.z = previousZ;
            out.yaw = startYaw;
            out.frozen = true;
            out.grounded = nowOnGround;
            out.blockedX = true;
            out.blockedZ = true;
            return;
        }
        if (blockProbe != null) {
            blockProbe.prepare(searchMinX, unionMinY, searchMinZ, searchMaxX, unionMaxY,
                    searchMaxZ);
        }

        double cursorX = previousX;
        // Horizontal collision runs at the solver's already-resolved feet height for this tick.
        // The four-wheel sampler may have snapped the authoritative Y onto a climbable rise
        // before this resolver runs; using previousY would then reject the next rung (0.5 -> 1.0)
        // even though the body already stands on the lower step top.
        double cursorY = nextY;
        double cursorZ = previousZ;
        // Downhill ticks can predict a feet Y below the current support surface by up to a full
        // block. The body box must never dip under the start-of-tick feet plane: those blocks are
        // the floor the car is driving off, not a wall. Using the higher of the two feet planes
        // keeps the same obstacle coverage on climbs while removing phantom floor overlaps on
        // descents (the solver's ground-contact pass owns the vertical drop).
        double startBoxMinY = Math.max(cursorY, previousY) + SweptBlockCollision.BODY_LIFT;
        double startBoxMaxY = cursorY + topOffset;
        double moveOriginX = previousX;
        double moveOriginZ = previousZ;

        // P6-13: validate the steered footprint before any translation. A target yaw that newly
        // intersects a wall (free start) or buries an already wedged body deeper is clipped to the
        // largest safe increment; clipped steering is reported back so the solver can converge.
        float workingYaw = guardYaw(blockProbe, previousX, previousZ, startYaw, targetYaw,
                width, effectiveLength, startBoxMinY, startBoxMaxY, context);
        out.yaw = workingYaw;

        // P6-13: an already overlapping body may only move to a pose that is completely free or
        // strictly shallower. The old "same number of blocked sub-boxes" test let a 5 cm overlap
        // ratchet 30 cm deeper without ever adding a second box.
        if (blockProbe != null
                && !GroundFootprint.allFree(blockProbe, previousX, previousZ, workingYaw, width,
                effectiveLength, startBoxMinY, startBoxMaxY)) {
            double startDepth = GroundFootprint.escapeDepth(blockProbe, previousX, previousZ,
                    workingYaw, width, effectiveLength, startBoxMinY, startBoxMaxY,
                    DEPENETRATION_MAX_RADIUS);
            double targetDepth = GroundFootprint.escapeDepth(blockProbe, nextX, nextZ,
                    workingYaw, width, effectiveLength, startBoxMinY, startBoxMaxY,
                    DEPENETRATION_MAX_RADIUS, startDepth - ESCAPE_IMPROVEMENT);
            boolean escapes = targetDepth <= 0.0
                    || targetDepth < startDepth - ESCAPE_IMPROVEMENT
                    || isClimbableTransition(surfaceProbe, blockProbe, nextX, nextZ, workingYaw,
                    width, effectiveLength, cursorY, startBoxMaxY, extentX, extentZ, stepHeight);
            if (!escapes) {
                if (findPushOut(blockProbe, previousX, previousZ, workingYaw, width,
                        effectiveLength, startBoxMinY, startBoxMaxY, surfaceProbe, stepHeight,
                        previousY, wasOnGround || nowOnGround, context, out.pushOut)) {
                    if (context != null) {
                        context.clearPushOutFailure();
                    }
                    cursorX = out.pushOut.x;
                    cursorZ = out.pushOut.z;
                    moveOriginX = cursorX;
                    moveOriginZ = cursorZ;
                } else {
                    if (context != null) {
                        context.recordPushOutFailure(previousX, previousY, previousZ, startYaw);
                    }
                    // Corner deadlock without a legal free pose: freeze the tick where it stands
                    // rather than accepting a deeper embedding or dropping through the floor.
                    out.x = previousX;
                    out.y = previousY;
                    out.z = previousZ;
                    out.yaw = startYaw;
                    out.frozen = true;
                    out.grounded = nowOnGround;
                    out.blockedX = true;
                    out.blockedZ = true;
                    return;
                }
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
            double boxMinY = Math.max(cursorY, previousY) + SweptBlockCollision.BODY_LIFT;
            double boxMaxY = cursorY + topOffset;

            if (GroundFootprint.allFree(blockProbe, targetX, targetZ, workingYaw, width,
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
                        workingYaw, effectiveLength, out.step);
                if (out.step.allowed) {
                    cursorX = out.step.nextX;
                    cursorY = out.step.stepTopY;
                    cursorZ = out.step.nextZ;
                    steppedTopY = cursorY;
                    out.stepped = true;
                    restoreUnion(blockProbe, searchMinX, unionMinY, searchMinZ,
                            searchMaxX, unionMaxY, searchMaxZ);
                    continue;
                }
                // GroundStepResolver prepares its raised union; restore the moving union before
                // any sliding query or the cached collision boxes would belong to a different box.
                restoreUnion(blockProbe, searchMinX, unionMinY, searchMinZ,
                        searchMaxX, unionMaxY, searchMaxZ);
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
                            || GroundFootprint.allFree(blockProbe, targetX, targetZ, workingYaw,
                            width, effectiveLength, clearMinY, boxMaxY)) {
                        cursorX = targetX;
                        cursorZ = targetZ;
                        continue;
                    }
                    // The footprint really contains a taller wall. Stand the body on the low step
                    // and retry the climb once: a full-speed 0.5 -> 1.0 ladder then still climbs
                    // both rungs in one tick, while a real 2-block wall keeps blocking. The Y
                    // raise only affects the collision box; the solver owns the visible feet.
                    double previousCursorY = cursorY;
                    double previousBoxMinY = boxMinY;
                    double previousBoxMaxY = boxMaxY;
                    cursorY = lowTop;
                    boxMinY = cursorY + SweptBlockCollision.BODY_LIFT;
                    boxMaxY = cursorY + topOffset;
                    out.step.reset();
                    GroundStepResolver.resolve(blockProbe, surfaceProbe, cursorX, cursorY, cursorZ,
                            targetX, targetZ, width, height, stepHeight, climbSpeed,
                            workingYaw, effectiveLength, out.step);
                    if (out.step.allowed) {
                        cursorX = out.step.nextX;
                        cursorY = out.step.stepTopY;
                        cursorZ = out.step.nextZ;
                        steppedTopY = cursorY;
                        out.stepped = true;
                        restoreUnion(blockProbe, searchMinX, unionMinY, searchMinZ,
                                searchMaxX, unionMaxY, searchMaxZ);
                        continue;
                    }
                    // The speculative stand-on-low-step retry failed: restore the pre-attempt
                    // height, otherwise the later overlap/bisection/per-axis checks would run with
                    // a phantom +stepHeight body.
                    cursorY = previousCursorY;
                    boxMinY = previousBoxMinY;
                    boxMaxY = previousBoxMaxY;
                    restoreUnion(blockProbe, searchMinX, unionMinY, searchMinZ,
                            searchMaxX, unionMaxY, searchMaxZ);
                }
            }

            // Escape from a pre-existing slight overlap (steering the nose into a corner while
            // parked against a wall). P6-13: the escape must be strictly shallower; merely keeping
            // the same number of blocked sub-boxes while pushing those boxes further into the
            // solid is the corner ratchet that used to bury the whole car.
            int startOverlap = GroundFootprint.blockedBoxCount(blockProbe, cursorX, cursorZ,
                    workingYaw, width, effectiveLength, boxMinY, boxMaxY);
            if (startOverlap > 0) {
                double cursorDepth = GroundFootprint.escapeDepth(blockProbe, cursorX, cursorZ,
                        workingYaw, width, effectiveLength, boxMinY, boxMaxY,
                        DEPENETRATION_MAX_RADIUS);
                double targetDepth = GroundFootprint.escapeDepth(blockProbe, targetX, targetZ,
                        workingYaw, width, effectiveLength, boxMinY, boxMaxY,
                        DEPENETRATION_MAX_RADIUS, cursorDepth - ESCAPE_IMPROVEMENT);
                if (targetDepth <= 0.0
                        || targetDepth < cursorDepth - ESCAPE_IMPROVEMENT
                        || isClimbableTransition(surfaceProbe, blockProbe, targetX, targetZ,
                        workingYaw, width, effectiveLength, cursorY, boxMaxY, extentX, extentZ,
                        stepHeight)) {
                    cursorX = targetX;
                    cursorZ = targetZ;
                    continue;
                }
                // Stop at the last legal sub-step and zero both axes: the player is pushing
                // deeper into a corner the body already occupies, not crashing into it.
                out.frozen = true;
                blockedX = true;
                blockedZ = true;
                break;
            }

            // P6-12: park the failed sub-step flush against the obstacle. Without this bisection a
            // 36 m/s hit stops up to one whole 0.35-block sub-step short of the wall, and a
            // low-speed creep against a corner could leave the body half a millimetre inside.
            if (GroundFootprint.allFree(blockProbe, cursorX, cursorZ, workingYaw, width,
                    effectiveLength, boxMinY, boxMaxY)) {
                double low = 0.0;
                double high = 1.0;
                for (int attempt = 0; attempt < WALL_BISECTION_STEPS; attempt++) {
                    double mid = (low + high) * 0.5;
                    double midX = cursorX + (targetX - cursorX) * mid;
                    double midZ = cursorZ + (targetZ - cursorZ) * mid;
                    if (GroundFootprint.allFree(blockProbe, midX, midZ, workingYaw, width,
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
            boolean xFree = GroundFootprint.allFree(blockProbe, targetX, cursorZ, workingYaw, width,
                    effectiveLength, boxMinY, boxMaxY);
            if (xFree) {
                cursorX = targetX;
            } else {
                blockedX = true;
                blocked = true;
            }
            boolean zFree = GroundFootprint.allFree(blockProbe, cursorX, targetZ, workingYaw, width,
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
        if (out.frozen) {
            // A frozen tick must not accept the solver's vertical displacement either: a drop
            // through the floor is exactly how a corner wedge used to become an underground car.
            out.y = previousY;
        }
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
        if (!out.frozen) {
            // Report every completely free resolved pose so the runtime can remember it as the
            // last-known-safe pose (preferred push-out direction on the next wedge).
            out.safePose = GroundFootprint.allFree(blockProbe, out.x, out.z, out.yaw, width,
                    effectiveLength, out.y + SweptBlockCollision.BODY_LIFT, out.y + topOffset);
        }
    }

    /**
     * Clips this tick's rotation so the long body never sweeps into a solid (P6-13).
     *
     * <p>A free start may rotate to any increment that keeps the whole footprint free; the
     * largest such increment is found by bisection. An already overlapping start (a body parked
     * flush against a wall) may only rotate when the total {@link GroundFootprint#escapeDepth}
     * strictly decreases, which lets the player steer out of a wedge but never ratchet deeper by
     * alternating A/D. Otherwise the last legal yaw - or the last-known-safe yaw when it is
     * shallower - is returned.</p>
     */
    private static float guardYaw(SweptBlockCollision.BlockProbe blockProbe,
                                  double centerX, double centerZ, float startYaw, float targetYaw,
                                  float width, float effectiveLength,
                                  double boxMinY, double boxMaxY, Context context) {
        float delta = wrapDegrees(targetYaw - startYaw);
        if (blockProbe == null || Math.abs(delta) < 1.0E-4f) {
            return targetYaw;
        }
        if (GroundFootprint.allFree(blockProbe, centerX, centerZ, startYaw, width,
                effectiveLength, boxMinY, boxMaxY)) {
            if (GroundFootprint.allFree(blockProbe, centerX, centerZ, targetYaw, width,
                    effectiveLength, boxMinY, boxMaxY)) {
                return targetYaw;
            }
            double low = 0.0;
            double high = 1.0;
            for (int attempt = 0; attempt < YAW_BISECTION_STEPS; attempt++) {
                double mid = (low + high) * 0.5;
                float midYaw = wrapDegrees(startYaw + delta * (float) mid);
                if (GroundFootprint.allFree(blockProbe, centerX, centerZ, midYaw, width,
                        effectiveLength, boxMinY, boxMaxY)) {
                    low = mid;
                } else {
                    high = mid;
                }
            }
            return wrapDegrees(startYaw + delta * (float) low);
        }
        double startDepth = GroundFootprint.escapeDepth(blockProbe, centerX, centerZ, startYaw,
                width, effectiveLength, boxMinY, boxMaxY, DEPENETRATION_MAX_RADIUS);
        double targetDepth = GroundFootprint.escapeDepth(blockProbe, centerX, centerZ, targetYaw,
                width, effectiveLength, boxMinY, boxMaxY, DEPENETRATION_MAX_RADIUS,
                startDepth - ESCAPE_IMPROVEMENT);
        if (targetDepth <= 0.0 || targetDepth < startDepth - ESCAPE_IMPROVEMENT) {
            return targetYaw;
        }
        if (context != null && context.hasSafePose() && Float.isFinite(context.safeYaw())
                && Math.abs(wrapDegrees(context.safeYaw() - startYaw)) > 1.0E-3f) {
            float safeYaw = wrapDegrees(context.safeYaw());
            double safeDepth = GroundFootprint.escapeDepth(blockProbe, centerX, centerZ, safeYaw,
                    width, effectiveLength, boxMinY, boxMaxY, DEPENETRATION_MAX_RADIUS,
                    startDepth - ESCAPE_IMPROVEMENT);
            if (safeDepth < startDepth - ESCAPE_IMPROVEMENT) {
                return safeYaw;
            }
        }
        return startYaw;
    }

    /**
     * True when the overlapping target is a long body transitioning onto a climbable step
     * (P6-13 carve-out).
     *
     * <p>A 5.4-block car whose front bumper just entered a 0.5 slab overlaps the slab side for a
     * few ticks until its wheels reach the top; the strict anti-ratchet rule would freeze that
     * legal climb and regress the P6-11/P6-12 ladder tests. Such a transition is allowed only when
     * the target footprint contains a rise inside the configured step band <b>and</b> everything
     * above that band is free, so a low slab at the foot of a real wall still blocks.</p>
     */
    private static boolean isClimbableTransition(
            GroundStepResolver.SupportSurfaceProbe surfaceProbe,
            SweptBlockCollision.BlockProbe blockProbe,
            double targetX, double targetZ, double yawDeg, float width, float effectiveLength,
            double cursorY, double boxMaxY, double extentX, double extentZ, float stepHeight) {
        if (stepHeight <= 0f || surfaceProbe == null) {
            return false;
        }
        double low = cursorY - stepHeight - GroundStepResolver.STEP_TOLERANCE;
        double high = cursorY + stepHeight + GroundStepResolver.STEP_TOLERANCE;
        double top = surfaceProbe.highestSupportTop(targetX - extentX, targetX + extentX,
                targetZ - extentZ, targetZ + extentZ, low, high);
        if (!Double.isFinite(top) || top - cursorY <= GroundStepResolver.MIN_RISE
                || top - cursorY > stepHeight + GroundStepResolver.STEP_TOLERANCE) {
            return false;
        }
        double clearMinY = cursorY + stepHeight + GroundStepResolver.STEP_TOLERANCE;
        return clearMinY >= boxMaxY
                || GroundFootprint.allFree(blockProbe, targetX, targetZ, yawDeg, width,
                effectiveLength, clearMinY, boxMaxY);
    }

    /**
     * Minimum-translation push-out search (P6-13): the last-known-safe direction is probed first,
     * then the twelve shared escape directions on growing radii. Every candidate must be
     * completely free, keep its whole path free of "leave then re-enter a solid" teleports, and
     * (while grounded) keep its feet over the floor with at most {@link #PUSH_SUPPORT_DROP} of
     * drop, so a wedge can never be "freed" into a solid block, through a thin wall, or into a
     * cave below the floor.
     */
    private static boolean findPushOut(SweptBlockCollision.BlockProbe blockProbe,
                                       double centerX, double centerZ, double yawDeg,
                                       float width, float effectiveLength,
                                       double boxMinY, double boxMaxY,
                                       GroundStepResolver.SupportSurfaceProbe surfaceProbe,
                                       float stepHeight, double feetY, boolean grounded,
                                       Context context, PushOut out) {
        out.reset();
        double safeDirX = 0.0;
        double safeDirZ = 0.0;
        boolean hasSafeDirection = false;
        if (context != null && context.hasSafePose()) {
            double offsetX = context.safeX() - centerX;
            double offsetZ = context.safeZ() - centerZ;
            double distance = Math.hypot(offsetX, offsetZ);
            if (Double.isFinite(distance) && distance > 1.0E-3) {
                safeDirX = offsetX / distance;
                safeDirZ = offsetZ / distance;
                hasSafeDirection = true;
            }
        }
        for (double radius : DEPENETRATION_RADII) {
            if (hasSafeDirection && tryPushOutCandidate(blockProbe, centerX, centerZ,
                    centerX + safeDirX * radius, centerZ + safeDirZ * radius, safeDirX, safeDirZ,
                    yawDeg, width, effectiveLength, boxMinY, boxMaxY, surfaceProbe, stepHeight,
                    feetY, grounded, out)) {
                return true;
            }
            for (int index = 0; index < GroundFootprint.ESCAPE_DIRECTIONS; index++) {
                double dirX = GroundFootprint.directionX(index, yawDeg);
                double dirZ = GroundFootprint.directionZ(index, yawDeg);
                if (tryPushOutCandidate(blockProbe, centerX, centerZ,
                        centerX + dirX * radius, centerZ + dirZ * radius, dirX, dirZ,
                        yawDeg, width, effectiveLength, boxMinY, boxMaxY, surfaceProbe, stepHeight,
                        feetY, grounded, out)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean tryPushOutCandidate(SweptBlockCollision.BlockProbe blockProbe,
                                               double centerX, double centerZ,
                                               double candidateX, double candidateZ,
                                               double dirX, double dirZ, double yawDeg,
                                               float width, float effectiveLength,
                                               double boxMinY, double boxMaxY,
                                               GroundStepResolver.SupportSurfaceProbe surfaceProbe,
                                               float stepHeight, double feetY, boolean grounded,
                                               PushOut out) {
        if (!GroundFootprint.allFree(blockProbe, candidateX, candidateZ, yawDeg, width,
                effectiveLength, boxMinY, boxMaxY)) {
            return false;
        }
        if (grounded && !hasPushSupport(surfaceProbe, candidateX, candidateZ, yawDeg, width,
                effectiveLength, feetY, stepHeight)) {
            return false;
        }
        if (!pushPathClear(blockProbe, centerX, centerZ, candidateX, candidateZ, yawDeg,
                width, effectiveLength, boxMinY, boxMaxY)) {
            return false;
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

    /**
     * True when the candidate keeps a usable floor under the whole footprint. A push-out that
     * lands over a cave or below the sampled ground would let the solver's gravity path drop the
     * body through the floor, which is exactly the underground-drive failure P6-13 forbids.
     */
    private static boolean hasPushSupport(GroundStepResolver.SupportSurfaceProbe surfaceProbe,
                                          double candidateX, double candidateZ, double yawDeg,
                                          float width, float effectiveLength,
                                          double feetY, float stepHeight) {
        if (surfaceProbe == null) {
            return true;
        }
        double extentX = GroundFootprint.extentX(width, effectiveLength, yawDeg);
        double extentZ = GroundFootprint.extentZ(width, effectiveLength, yawDeg);
        double lowest = feetY - PUSH_SUPPORT_DROP;
        double highest = feetY + Math.max(0f, stepHeight) + GroundStepResolver.STEP_TOLERANCE;
        double top = surfaceProbe.highestSupportTop(candidateX - extentX, candidateX + extentX,
                candidateZ - extentZ, candidateZ + extentZ, lowest, highest);
        return Double.isFinite(top) && top >= lowest;
    }

    /**
     * Samples the straight push-out path and rejects candidates that leave the solid and then
     * re-enter another one: that shape is a teleport through a thin wall rather than a local
     * depenetration. A path that stays blocked until it finally clears (a body leaving the wall
     * it is embedded in) is allowed.
     */
    private static boolean pushPathClear(SweptBlockCollision.BlockProbe blockProbe,
                                         double centerX, double centerZ,
                                         double candidateX, double candidateZ, double yawDeg,
                                         float width, float effectiveLength,
                                         double boxMinY, double boxMaxY) {
        double dx = candidateX - centerX;
        double dz = candidateZ - centerZ;
        double distance = Math.hypot(dx, dz);
        if (distance < 1.0E-6) {
            return true;
        }
        int samples = Math.max(1, (int) Math.ceil(distance / PUSH_PATH_SAMPLE));
        boolean sawFree = false;
        for (int index = 1; index < samples; index++) {
            double ratio = index / (double) samples;
            boolean free = GroundFootprint.allFree(blockProbe, centerX + dx * ratio,
                    centerZ + dz * ratio, yawDeg, width, effectiveLength, boxMinY, boxMaxY);
            if (free) {
                sawFree = true;
            } else if (sawFree) {
                return false;
            }
        }
        return true;
    }

    private static void restoreUnion(SweptBlockCollision.BlockProbe blockProbe,
                                     double minX, double minY, double minZ,
                                     double maxX, double maxY, double maxZ) {
        if (blockProbe != null) {
            blockProbe.prepare(minX, minY, minZ, maxX, maxY, maxZ);
        }
    }

    private static float wrapDegrees(float value) {
        if (!Float.isFinite(value)) {
            return 0f;
        }
        float wrapped = value % 360.0f;
        if (wrapped >= 180.0f) {
            wrapped -= 360.0f;
        }
        if (wrapped < -180.0f) {
            wrapped += 360.0f;
        }
        return wrapped;
    }

    private static double square(double value) {
        return value * value;
    }
}
