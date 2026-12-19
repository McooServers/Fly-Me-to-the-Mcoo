package dev.flymetothemcoo.core.physics;

/**
 * Pure swept-body block collision resolution shared by {@code VehicleRuntime} (Iron Law 11).
 *
 * <p>The authoritative solver moves the vehicle once per tick. Instead of probing the full
 * per-axis bodies first (up to four {@code noBlockCollision} scans), this helper runs the same
 * three-stage decision every tick without changing the collision semantics:</p>
 *
 * <ol>
 *   <li><b>Stage 0</b> — a conservative, allocation-free sweep probe: when the whole swept volume
 *       is provably air, no block scan is needed.</li>
 *   <li><b>Stage 1</b> — the previous-body overlap escape runs first (grounded vehicles normally
 *       intersect their supporting block, and the union cannot be free when prev overlaps), then
 *       one coarse probe against the swept union box. A free union implies the previous/X/Z/Y
 *       sub-boxes are free because they are all subsets.</li>
 *   <li><b>Stage 2</b> — the original exact per-axis probes, only reached when the union really
 *       intersects a block and the previous body was not already overlapping.</li>
 * </ol>
 *
 * <p>{@link Result} is mutable and reusable so the hot path performs no allocation. Slam damage
 * is deliberately kept outside the resolver: a clear sweep must still feed
 * {@link #verticalSlamMps(boolean, boolean, double)} into the damage path.</p>
 */
public final class SweptBlockCollision {

    /** Minimum displacement that still counts as movement (matches the old resolver). */
    public static final double MOVE_EPSILON = 1.0E-7;

    /** Body box is lifted above the feet so flat-ground taxiing never clips the floor. */
    public static final double BODY_LIFT = 0.15;

    /** Body box is deflated so grazing a wall with the visual hull is not a wall hit. */
    public static final double BODY_DEFLATE = 0.05;

    /** Hard lower bound for the deflated half width. */
    public static final double MIN_HALF_WIDTH = 0.05;

    /** Hard lower bound for the body top offset. */
    public static final double MIN_BODY_TOP = 0.2;

    /**
     * Heightmap safety margin. {@code LevelChunk#getHeight(WORLD_SURFACE, x, z)} returns the Y of
     * the highest non-air block, whose vanilla collision top can exceed it by 1.5 (fence/wall),
     * so a box bottom at {@code height + 2.0} is strictly above every covered block.
     */
    public static final double SURFACE_SAFETY_MARGIN = 2.0;

    /** AABB max is exclusive; subtracting this keeps a box ending exactly on a boundary out. */
    public static final double EDGE_EPSILON = 1.0E-7;

    public static final int OUTCOME_NO_MOVE = 0;
    public static final int OUTCOME_CLEAR = 1;
    public static final int OUTCOME_OVERLAPPING = 2;
    public static final int OUTCOME_BLOCKED = 3;

    /** Conservative swept-volume probe used by Stage 0 (may return false when unsure). */
    @FunctionalInterface
    public interface SweepProbe {
        boolean isSweptClear(double minX, double minY, double minZ,
                             double maxX, double maxY, double maxZ);
    }

    /** Exact vanilla block-collision probe used by Stage 1 and Stage 2. */
    @FunctionalInterface
    public interface BlockProbe {
        /**
         * Prepares the probe for this tick's swept union (Stage 1). Implementations may collect
         * the exact collision boxes once so the sub-box queries below are cheap; the default is
         * a no-op for simple test doubles.
         */
        default void prepare(double minX, double minY, double minZ,
                             double maxX, double maxY, double maxZ) {
        }

        /**
         * Narrows subsequent {@link #isFree} calls to the cached boxes intersecting this local
         * envelope. Implementations may use it to avoid scanning every collected box for the
         * hundreds of sub-box probes issued by {@link GroundFootprint#escapeDepth}. The default
         * keeps the full cached set, so simple test doubles stay correct without implementing it.
         */
        default void prepareLocal(double minX, double minY, double minZ,
                                  double maxX, double maxY, double maxZ) {
        }

        /** Restores the full cached box set after {@link #prepareLocal}. */
        default void clearLocal() {
        }

        boolean isFree(double minX, double minY, double minZ,
                       double maxX, double maxY, double maxZ);
    }

    /** Reusable resolver output; never allocate one per tick. */
    public static final class Result {
        public int outcome;
        public double resolvedX;
        public double resolvedY;
        public double resolvedZ;
        public boolean blockedX;
        public boolean blockedY;
        public boolean blockedZ;
        public boolean grounded;
        public double blockedSpeedMps;

        public void reset() {
            outcome = OUTCOME_NO_MOVE;
            resolvedX = 0.0;
            resolvedY = 0.0;
            resolvedZ = 0.0;
            blockedX = false;
            blockedY = false;
            blockedZ = false;
            grounded = false;
            blockedSpeedMps = 0.0;
        }
    }

    private SweptBlockCollision() {
    }

    /**
     * Resolves one tick of movement. The result is exactly the old
     * {@code prev-overlap escape + per-axis clamp} outcome, with the sweep short-circuits added.
     */
    public static void resolve(SweepProbe sweepProbe, BlockProbe blockProbe,
                               double previousX, double previousY, double previousZ,
                               double nextX, double nextY, double nextZ,
                               float width, float height, boolean nowOnGround,
                               Result out) {
        out.reset();
        double dx = nextX - previousX;
        double dy = nextY - previousY;
        double dz = nextZ - previousZ;
        if (Math.abs(dx) + Math.abs(dy) + Math.abs(dz) < MOVE_EPSILON) {
            return;
        }

        double half = Math.max(MIN_HALF_WIDTH, width * 0.5 - BODY_DEFLATE);
        double topOffset = Math.max(MIN_BODY_TOP, height - BODY_DEFLATE);
        double prevBottom = previousY + BODY_LIFT;
        double nextBottom = nextY + BODY_LIFT;
        double prevTop = previousY + topOffset;
        double nextTop = nextY + topOffset;
        double prevMinX = previousX - half;
        double prevMaxX = previousX + half;
        double prevMinZ = previousZ - half;
        double prevMaxZ = previousZ + half;
        double nextMinX = nextX - half;
        double nextMaxX = nextX + half;
        double nextMinZ = nextZ - half;
        double nextMaxZ = nextZ + half;

        double unionMinX = Math.min(prevMinX, nextMinX);
        double unionMinY = Math.min(prevBottom, nextBottom);
        double unionMinZ = Math.min(prevMinZ, nextMinZ);
        double unionMaxX = Math.max(prevMaxX, nextMaxX);
        double unionMaxY = Math.max(prevTop, nextTop);
        double unionMaxZ = Math.max(prevMaxZ, nextMaxZ);

        // Stage 0: a free swept volume makes every sub-box free.
        if (sweepProbe.isSweptClear(unionMinX, unionMinY, unionMinZ,
                unionMaxX, unionMaxY, unionMaxZ)) {
            out.outcome = OUTCOME_CLEAR;
            out.resolvedX = nextX;
            out.resolvedY = nextY;
            out.resolvedZ = nextZ;
            out.grounded = nowOnGround;
            return;
        }

        // Overlap escape before the coarse union probe. A body already intersecting a block is
        // the normal grounded-taxi state; testing it first avoids paying for a second, larger
        // scan every tick. If prev overlaps, the union cannot be free, so the outcome is exactly
        // what the later union probe plus Stage-2 escape would have produced.
        blockProbe.prepare(unionMinX, unionMinY, unionMinZ,
                unionMaxX, unionMaxY, unionMaxZ);
        if (!blockProbe.isFree(prevMinX, prevBottom, prevMinZ,
                prevMaxX, prevTop, prevMaxZ)) {
            out.outcome = OUTCOME_OVERLAPPING;
            return;
        }

        // Stage 1: one coarse probe against the swept union. All four exact sub-boxes are
        // subsets, so a free union lets the tick skip the per-axis work entirely.
        if (blockProbe.isFree(unionMinX, unionMinY, unionMinZ,
                unionMaxX, unionMaxY, unionMaxZ)) {
            out.outcome = OUTCOME_CLEAR;
            out.resolvedX = nextX;
            out.resolvedY = nextY;
            out.resolvedZ = nextZ;
            out.grounded = nowOnGround;
            return;
        }

        // Stage 2: the original exact per-axis clamp.
        boolean blockedX = false;
        boolean blockedY = false;
        boolean blockedZ = false;
        double resolvedX = nextX;
        double resolvedY = nextY;
        double resolvedZ = nextZ;
        if (dx != 0.0 && !blockProbe.isFree(nextMinX, prevBottom, prevMinZ,
                nextMaxX, prevTop, prevMaxZ)) {
            blockedX = true;
            resolvedX = previousX;
        }
        if (dz != 0.0 && !blockProbe.isFree(resolvedX - half, prevBottom, nextMinZ,
                resolvedX + half, prevTop, nextMaxZ)) {
            blockedZ = true;
            resolvedZ = previousZ;
        }
        if (dy != 0.0 && !blockProbe.isFree(resolvedX - half, nextBottom, resolvedZ - half,
                resolvedX + half, nextTop, resolvedZ + half)) {
            blockedY = true;
            resolvedY = previousY;
        }

        boolean blocked = blockedX || blockedY || blockedZ;
        out.outcome = blocked ? OUTCOME_BLOCKED : OUTCOME_CLEAR;
        out.resolvedX = resolvedX;
        out.resolvedY = resolvedY;
        out.resolvedZ = resolvedZ;
        out.blockedX = blockedX;
        out.blockedY = blockedY;
        out.blockedZ = blockedZ;
        out.grounded = nowOnGround || (blockedY && dy < 0.0);
        out.blockedSpeedMps = blocked
                ? Math.sqrt(square(blockedX ? dx : 0.0)
                + square(blockedY ? dy : 0.0)
                + square(blockedZ ? dz : 0.0)) * 20.0
                : 0.0;
    }

    /**
     * Landing impact from downward velocity. This must be evaluated even when Stage 0/1 proved
     * that no block was hit: landing on the solver's ground plane can still damage the vehicle.
     */
    public static double verticalSlamMps(boolean wasOnGround, boolean nowOnGround,
                                         double previousVy) {
        return !wasOnGround && nowOnGround
                ? Math.abs(Math.min(0.0, previousVy)) * 20.0 : 0.0;
    }

    /** Larger of the blocked-axis and vertical slam speeds. */
    public static double impactSpeedMps(boolean blocked, double blockedSpeedMps,
                                        double verticalSlamMps) {
        return Math.max(blocked ? blockedSpeedMps : 0.0, verticalSlamMps);
    }

    /** First block coordinate covered by a box starting at {@code min}. */
    public static int blockMin(double min) {
        return (int) Math.floor(min);
    }

    /** Last block coordinate covered by an exclusive {@code max} boundary. */
    public static int blockMax(double max) {
        return (int) Math.floor(max - EDGE_EPSILON);
    }

    /**
     * True when a box bottom clears the highest non-air block of the column by the safety margin.
     * A 1.5-block fence top is therefore never skipped.
     */
    public static boolean aboveSurface(double boxMinY, int topmostBlockY) {
        return boxMinY >= topmostBlockY + SURFACE_SAFETY_MARGIN;
    }

    private static double square(double value) {
        return value * value;
    }
}