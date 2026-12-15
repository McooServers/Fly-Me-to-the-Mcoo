package dev.flymetothemcoo.core.physics;

/**
 * Sub-stepped horizontal move resolution for {@code GROUND} vehicles (P6-6 batch 12, issue 2).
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
 * <p>The vertical target is owned by {@link GroundPhysicsSolver}; this helper only writes the
 * authoritative feet height when a sub-step snapped onto a climbed step top. Pure Java, fully
 * unit-testable, no Minecraft dependency.</p>
 */
public final class GroundMoveResolver {

    /** Maximum horizontal distance covered by one sub-step, in blocks. */
    public static final double MAX_SUBSTEP_DISTANCE = 0.35;

    /** Hard cap so a malformed teleport can never turn one tick into an unbounded scan. */
    public static final int MAX_SUBSTEPS = 16;

    /** Extra vertical probe range above the body when deciding whether an overlap is a wall. */
    private static final double WALL_PROBE_MARGIN = 2.0;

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
     * Resolves one authoritative tick of ground movement.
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
        double half = Math.max(SweptBlockCollision.MIN_HALF_WIDTH,
                width * 0.5 - SweptBlockCollision.BODY_DEFLATE);

        double cursorX = previousX;
        double cursorY = previousY;
        double cursorZ = previousZ;
        double steppedTopY = Double.NaN;
        boolean blocked = false;
        boolean blockedX = false;
        boolean blockedZ = false;

        for (int index = 1; index <= substeps; index++) {
            double targetX = previousX + dx * index / substeps;
            double targetZ = previousZ + dz * index / substeps;
            out.collision.reset();
            SweptBlockCollision.resolve(sweepProbe, blockProbe, cursorX, cursorY, cursorZ,
                    targetX, cursorY, targetZ, width, height, true, out.collision);
            int outcome = out.collision.outcome;
            if (outcome == SweptBlockCollision.OUTCOME_CLEAR
                    || outcome == SweptBlockCollision.OUTCOME_NO_MOVE) {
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
                        targetX, targetZ, width, height, stepHeight, climbSpeed, out.step);
                if (out.step.allowed) {
                    cursorX = out.step.nextX;
                    cursorY = out.step.stepTopY;
                    cursorZ = out.step.nextZ;
                    steppedTopY = cursorY;
                    out.stepped = true;
                    continue;
                }
            }

            if (outcome == SweptBlockCollision.OUTCOME_BLOCKED) {
                blocked = true;
                blockedX = out.collision.blockedX;
                blockedZ = out.collision.blockedZ;
                break;
            }
            // OVERLAPPING without a climbable step: the body is already touching the obstacle.
            // A short overlap is the normal "leaving a step top" state and must slide free
            // without damage; only a surface taller than stepHeight is a real wall.
            double wallTop = surfaceProbe.highestSupportTop(
                    cursorX - half, cursorX + half, cursorZ - half, cursorZ + half,
                    cursorY - 0.05, cursorY + height + WALL_PROBE_MARGIN);
            if (Double.isFinite(wallTop)
                    && wallTop - cursorY > stepHeight + GroundStepResolver.STEP_TOLERANCE) {
                blocked = true;
                blockedX = horizontalMove;
                blockedZ = horizontalMove;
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

    private static double square(double value) {
        return value * value;
    }
}