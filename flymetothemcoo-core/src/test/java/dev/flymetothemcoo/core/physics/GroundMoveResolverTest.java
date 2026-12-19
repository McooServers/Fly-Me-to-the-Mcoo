package dev.flymetothemcoo.core.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * P6-11 batch 16: oriented multi-box footprint regression tests for {@link GroundMoveResolver}.
 *
 * <p>The Mustang body is 5.40 blocks long but its proxy hitbox is only 2.53 wide. A single centre
 * square lets the nose sink ~1.44 blocks into a wall before the probe reacts. These tests pin the
 * full-body footprint, the safe wall clamp, step climbing over the whole footprint, 45-degree wall
 * sliding and reversing out of a slight pre-existing overlap.</p>
 */
class GroundMoveResolverTest {
    private static final float MUSTANG_WIDTH = 2.53f;
    private static final float MUSTANG_HEIGHT = 1.86f;
    private static final float MUSTANG_LENGTH = 5.40f;
    private static final double HALF = GroundFootprint.halfWidth(MUSTANG_WIDTH);
    /** Rendering nose offset used by the acceptance test. */
    private static final double NOSE = MUSTANG_LENGTH * 0.5;
    private static final double ALLOWED_NOSE_OVERSHOOT =
            SweptBlockCollision.BODY_DEFLATE + 0.05;

    @Test
    void longBodyStopsBeforeTheNoseEntersTheWall() {
        WallWorld wall = new WallWorld(10.0, 1.0);
        GroundMoveResolver.Result out = new GroundMoveResolver.Result();
        double startZ = wall.edgeZ - NOSE - 0.30;
        resolveStraight(wall, startZ, startZ + 0.60, 0.0f, out);

        assertTrue(out.blocked, "a full-block wall must block a 0.5-step car");
        assertTrue(out.blockedZ, "the wall normal lies on Z");
        double noseZ = out.z + NOSE;
        assertTrue(noseZ <= wall.edgeZ + ALLOWED_NOSE_OVERSHOOT,
                "nose must stay outside the wall, nose=" + noseZ + " edge=" + wall.edgeZ);
    }

    @Test
    void legacyOverloadStillUsesOnlyTheSquareHitbox() {
        WallWorld wall = new WallWorld(10.0, 1.0);
        GroundMoveResolver.Result out = new GroundMoveResolver.Result();
        double startZ = wall.edgeZ - HALF - 0.30;
        GroundMoveResolver.resolve(wall, wall, wall, 0.0, 0.0, startZ,
                0.0, 0.0, startZ + 0.60, MUSTANG_WIDTH, MUSTANG_HEIGHT,
                0.5f, 0.28f, true, true, out);

        assertTrue(out.blocked);
        assertEquals(wall.edgeZ - HALF, out.z, 1.0E-9,
                "legacy single-box path clamps at the deflated square hitbox");
    }

    @Test
    void longBodyStreetStepsOntoAHalfSlabWithTheWholeFootprint() {
        WallWorld slab = new WallWorld(3.0, 0.5);
        GroundMoveResolver.Result out = new GroundMoveResolver.Result();
        resolveStraight(slab, 0.0, 1.4, 0.5f, out);

        assertTrue(out.stepped, "a 0.5 slab is exactly the STREET step height");
        assertFalse(out.blocked, "a legal step must not report a wall hit");
        assertEquals(0.5, out.y, 1.0E-6, "feet must end on the slab top");
        assertEquals(1.4, out.z, 1.0E-6, "the full tick displacement must be accepted");
    }

    @Test
    void longBodyStreetCannotStepOntoAFullBlock() {
        WallWorld wall = new WallWorld(3.0, 1.0);
        GroundMoveResolver.Result out = new GroundMoveResolver.Result();
        resolveStraight(wall, 0.0, 1.4, 0.5f, out);

        assertTrue(out.blocked, "1.0 > stepHeight 0.5 must block");
        assertFalse(out.stepped);
        assertEquals(0.0, out.y, 1.0E-6, "the car must stay at ground level");
        double noseZ = out.z + NOSE;
        assertTrue(noseZ <= wall.edgeZ + ALLOWED_NOSE_OVERSHOOT,
                "nose must not enter the full block, nose=" + noseZ);
    }

    @Test
    void longBodyOffroadStepsOntoAFullBlock() {
        WallWorld block = new WallWorld(3.0, 1.0);
        GroundMoveResolver.Result out = new GroundMoveResolver.Result();
        resolveStraight(block, 0.0, 1.4, 1.0f, out);

        assertTrue(out.stepped, "OFFROAD stepHeight=1.0 must climb a full block");
        assertFalse(out.blocked);
        assertEquals(1.0, out.y, 1.0E-6);
    }

    @Test
    void longBodySlidesAlongAWallAtFortyFiveDegrees() {
        WallWorld wall = new WallWorld(10.0, 1.0);
        float yaw = 45.0f;
        double extentZ = GroundFootprint.extentZ(MUSTANG_WIDTH, MUSTANG_LENGTH, yaw);
        double startZ = wall.edgeZ - extentZ;
        double dx = -Math.sin(Math.toRadians(yaw)) * 0.30;
        double dz = Math.cos(Math.toRadians(yaw)) * 0.30;
        GroundMoveResolver.Result out = new GroundMoveResolver.Result();
        resolveYaw(wall, 0.0, startZ, dx, startZ + dz, yaw, 0.5f, out);

        assertTrue(out.blocked, "the diagonal target digs into the wall");
        assertTrue(out.blockedZ, "only the Z axis is blocked");
        assertFalse(out.blockedX, "the tangential X axis must stay free");
        assertEquals(dx, out.x, 1.0E-9, "the car must slide along X by the full tangential step");
        assertEquals(startZ, out.z, 1.0E-9, "Z must stay clamped at the wall");
    }

    @Test
    void longBodyReversesOutOfASlightOverlap() {
        WallWorld wall = new WallWorld(10.0, 0.5);
        GroundMoveResolver.Result out = new GroundMoveResolver.Result();
        double startZ = wall.edgeZ - NOSE + 0.05;
        resolveStraight(wall, startZ, startZ - 0.02, 0.5f, out);

        assertFalse(out.blocked, "reversing away must never be treated as a wall impact");
        assertEquals(startZ - 0.02, out.z, 1.0E-9,
                "the escaped body must move backwards even while slightly overlapping");
    }

    /**
     * P6-12: a snow layer at the foot of a 1-2 block wall used to let the low-step branch sweep
     * the whole body through the wall. The branch now requires everything above the climbable
     * band to be free.
     */
    @Test
    void lowStepBranchNeverSweepsThroughARealWall() {
        for (double wallTop : new double[] {1.0, 2.0}) {
            LedgeWallWorld world = new LedgeWallWorld(3.0, 3.2, 0.125, wallTop);
            GroundMoveResolver.Result out = new GroundMoveResolver.Result();
            resolveStraight(world, 0.25, 1.65, 0.5f, out);

            assertTrue(out.blocked, "the wall must report a hit, top=" + wallTop);
            assertEquals(0.0, out.y, 1.0E-6,
                    "a 0.125 snow layer is not a stair onto a wall, top=" + wallTop);
            double noseZ = out.z + NOSE;
            assertTrue(noseZ <= world.wallStartZ + ALLOWED_NOSE_OVERSHOOT,
                    "nose must stay outside the wall, nose=" + noseZ + " top=" + wallTop);
        }
    }

    /** P6-12: a half slab directly in front of a 1.0 wall is still a legal 0.5 -> 1.0 rung. */
    @Test
    void halfSlabLadderStillClimbsTheWallOneStepAbove() {
        LedgeWallWorld world = new LedgeWallWorld(2.0, 3.0, 0.5, 1.0);
        GroundMoveResolver.Result out = new GroundMoveResolver.Result();
        resolveStraight(world, -0.70, 0.70, 0.5f, out);

        assertTrue(out.stepped, "0.5 -> 1.0 must stay climbable for STREET");
        assertFalse(out.blocked, "a legal ladder rung must not report a wall impact");
        assertEquals(1.0, out.y, 1.0E-6, "feet must end on the 1.0 top");
        assertEquals(0.70, out.z, 1.0E-6, "the full displacement must be accepted");
    }

    /**
     * P6-12: a body left embedded by a fast hit (or a wall-hugging steering sweep) must be pushed
     * to the nearest free position without damage, whatever the embedded depth.
     */
    @Test
    void minimumPushOutFreesAnEmbeddedNoseAtEveryDepth() {
        for (double embed : new double[] {0.08, 0.25, 0.50}) {
            WallWorld wall = new WallWorld(10.0, 1.0);
            GroundMoveResolver.Result out = new GroundMoveResolver.Result();
            double startZ = wall.edgeZ - NOSE + embed;
            resolveStraight(wall, startZ, startZ, 0.5f, out);

            assertTrue(out.moved, "an embedded body must be pushed out, embed=" + embed);
            assertFalse(out.blocked, "a push-out must never count as a collision, embed=" + embed);
            assertEquals(0.0, out.blockedSpeedMps, 1.0E-9,
                    "push-out must not feed crash damage, embed=" + embed);
            assertTrue(out.z < startZ - embed + 0.1,
                    "the nose must leave the wall, out.z=" + out.z);
            assertTrue(GroundFootprint.allFree(wall, out.x, out.z, 0.0, MUSTANG_WIDTH,
                            MUSTANG_LENGTH, SweptBlockCollision.BODY_LIFT,
                            GroundFootprint.topOffset(MUSTANG_HEIGHT)),
                    "the pushed body must be completely free, embed=" + embed);

            // The next tick's own input must be resolved from the freed position.
            GroundMoveResolver.Result reverse = new GroundMoveResolver.Result();
            resolveStraight(wall, out.z, out.z - 0.4, 0.5f, reverse);
            assertTrue(reverse.moved && !reverse.blocked,
                    "the car must be able to reverse away after the push-out, embed=" + embed);
        }
    }

    /** P6-12: tail and side embeddings must free themselves in either driving direction. */
    @Test
    void minimumPushOutFreesEmbeddedTailAndSide() {
        BackWallWorld back = new BackWallWorld(10.0, 1.0);
        GroundMoveResolver.Result tail = new GroundMoveResolver.Result();
        double tailZ = back.edgeZ + NOSE - 0.25;
        resolveStraight(back, tailZ, tailZ, 0.5f, tail);
        assertTrue(tail.moved && !tail.blocked, "an embedded tail must be pushed clear");
        assertTrue(tail.z > back.edgeZ + NOSE - 0.1, "the tail must leave the back wall");

        GroundMoveResolver.Result forward = new GroundMoveResolver.Result();
        resolveStraight(back, tail.z, tail.z + 0.4, 0.5f, forward);
        assertTrue(forward.moved && !forward.blocked,
                "a freed tail must let the car drive forward");

        SideWallWorld side = new SideWallWorld(10.0, 1.0);
        GroundMoveResolver.Result flank = new GroundMoveResolver.Result();
        double sideX = side.edgeX - HALF + 0.25;
        resolveYaw(side, sideX, 0.0, sideX, 0.0, 0.0f, 0.5f, flank);
        assertTrue(flank.moved && !flank.blocked, "an embedded side must be pushed clear");
        assertTrue(flank.x < sideX - 0.1, "the flank must leave the side wall");

        GroundMoveResolver.Result slide = new GroundMoveResolver.Result();
        resolveYaw(side, flank.x, 0.0, flank.x, 0.4, 0.0f, 0.5f, slide);
        assertTrue(slide.moved && !slide.blocked,
                "a freed flank must let the car slide forward along the wall");
    }

    /**
     * P6-13: parking a long body with its nose on a wall and holding the steering wheel used to
     * sweep the nose through the wall one tick at a time. The rotation guard must clip every
     * increment that would intersect the block, so the footprint stays free for the whole run.
     */
    @Test
    void parkedLongBodyCannotRatchetItsNoseIntoAWallWithTheSteeringWheel() {
        WallWorld wall = new WallWorld(0.0, 2.0);
        GroundMoveResolver.Result out = new GroundMoveResolver.Result();
        GroundMoveResolver.Context context = new GroundMoveResolver.Context();
        // The body lies parallel to the wall, its flank exactly on the wall face: every steered
        // degree now tries to sweep the nose/tail corners into the block.
        float startYaw = 90f;
        float yaw = startYaw;
        double startZ = -HALF;
        for (int tick = 0; tick < 120; tick++) {
            float targetYaw = yaw - 1.5f;
            context.set(yaw, 0.0, 0.0, 0.0f, false);
            GroundMoveResolver.resolve(wall, wall, wall, 0.0, 0.0, startZ,
                    0.0, 0.0, startZ, MUSTANG_WIDTH, MUSTANG_HEIGHT, 0.5f, 0.28f,
                    targetYaw, MUSTANG_LENGTH, context, true, true, out);
            yaw = out.yaw;
            assertTrue(GroundFootprint.allFree(wall, out.x, out.z, out.yaw, MUSTANG_WIDTH,
                    MUSTANG_LENGTH, SweptBlockCollision.BODY_LIFT,
                    GroundFootprint.topOffset(MUSTANG_HEIGHT)),
                    "tick " + tick + " must never sweep the body into the wall, yaw=" + yaw);
            assertEquals(startZ, out.z, 1.0E-9,
                    "a rotation-only tick must never translate the body");
        }
        assertTrue(Math.abs(yaw - startYaw) < 45f,
                "a blocked rotation must be clipped, not accumulated: yaw=" + yaw);
    }

    /**
     * P6-13: the anti-ratchet rule must reject a forward creep that keeps the same lone blocked
     * sub-box but pushes it deeper. A reverse escape or a full push-out may move the body; a
     * deeper embed may never pass.
     */
    @Test
    void aWedgedBodyCanNeverRatchetDeeperWithTheSameBlockedBoxCount() {
        WallWorld wall = new WallWorld(0.0, 2.0);
        GroundMoveResolver.Result out = new GroundMoveResolver.Result();
        double startZ = wall.edgeZ - NOSE + 0.06;
        double z = startZ;
        for (int tick = 0; tick < 20; tick++) {
            resolveStraight(wall, z, z + 0.30, 0.5f, out);
            if (out.moved) {
                z = out.z;
            }
            double nose = z + 2.65;
            assertTrue(nose <= wall.edgeZ + 1.0E-3,
                    "tick " + tick + " pushed the same nose sub-box deeper, nose=" + nose);
            assertTrue(GroundFootprint.allFree(wall, out.x, out.z, 0.0f, MUSTANG_WIDTH,
                    MUSTANG_LENGTH, SweptBlockCollision.BODY_LIFT,
                    GroundFootprint.topOffset(MUSTANG_HEIGHT)),
                    "tick " + tick + " must end free or be pushed clear");
        }
    }

    /**
     * P6-13: a push-out must not free a body by dropping it into a cave. With no usable floor
     * around the embedding, the resolver freezes instead of moving the vehicle.
     */
    @Test
    void pushOutRefusesToDropTheBodyIntoACaveBelowTheFloor() {
        WallWorld wall = new WallWorld(0.0, 2.0);
        GroundStepResolver.SupportSurfaceProbe noFloor =
                (minX, maxX, minZ, maxZ, minY, maxY) -> Double.NaN;
        GroundMoveResolver.Result out = new GroundMoveResolver.Result();
        double startZ = wall.edgeZ - NOSE + 0.10;
        GroundMoveResolver.resolve(wall, wall, noFloor, 0.0, 0.0, startZ,
                0.0, 0.0, startZ, MUSTANG_WIDTH, MUSTANG_HEIGHT, 0.5f, 0.28f,
                0.0, MUSTANG_LENGTH, true, true, out);
        assertTrue(out.frozen, "no supported free pose exists, so the tick must freeze");
        assertFalse(out.moved);
        assertTrue(out.blockedX && out.blockedZ,
                "a frozen rotation-only tick must zero both horizontal axes like the moving path");
        assertEquals(startZ, out.z, 1.0E-9);
    }

    /** Keeps the test helpers usable with every wall world below. */
    private interface TestWorld extends SweptBlockCollision.SweepProbe,
            SweptBlockCollision.BlockProbe, GroundStepResolver.SupportSurfaceProbe {
    }

    private static void resolveStraight(TestWorld world, double startZ, double targetZ,
                                        float stepHeight, GroundMoveResolver.Result out) {
        GroundMoveResolver.resolve(world, world, world,
                0.0, 0.0, startZ, 0.0, 0.0, targetZ,
                MUSTANG_WIDTH, MUSTANG_HEIGHT, stepHeight, 0.28f,
                0.0, MUSTANG_LENGTH, true, true, out);
    }

    private static void resolveYaw(TestWorld world, double startX, double startZ,
                                   double targetX, double targetZ, float yaw, float stepHeight,
                                   GroundMoveResolver.Result out) {
        GroundMoveResolver.resolve(world, world, world,
                startX, 0.0, startZ, targetX, 0.0, targetZ,
                MUSTANG_WIDTH, MUSTANG_HEIGHT, stepHeight, 0.28f,
                yaw, MUSTANG_LENGTH, true, true, out);
    }

    /**
     * Flat ground before {@code edgeZ}, then a solid wall band from {@code edgeZ} to the horizon
     * with the authored collision top. The wall spans all X.
     */
    private static final class WallWorld implements TestWorld {
        private static final double HALF_X = 64.0;
        private static final double END_Z = 400.0;
        private final double edgeZ;
        private final double top;

        private WallWorld(double edgeZ, double top) {
            this.edgeZ = edgeZ;
            this.top = top;
        }

        private boolean intersects(double minX, double minY, double minZ,
                                   double maxX, double maxY, double maxZ) {
            return maxX > -HALF_X && minX < HALF_X
                    && maxZ > edgeZ && minZ < END_Z
                    && maxY > 0.0 && minY < top;
        }

        @Override
        public boolean isSweptClear(double minX, double minY, double minZ,
                                    double maxX, double maxY, double maxZ) {
            return !intersects(minX, minY, minZ, maxX, maxY, maxZ);
        }

        @Override
        public boolean isFree(double minX, double minY, double minZ,
                              double maxX, double maxY, double maxZ) {
            return !intersects(minX, minY, minZ, maxX, maxY, maxZ);
        }

        @Override
        public double highestSupportTop(double minX, double maxX, double minZ, double maxZ,
                                        double minY, double maxY) {
            double best = Double.NEGATIVE_INFINITY;
            if (0.0 >= minY && 0.0 <= maxY) {
                best = 0.0;
            }
            boolean onWall = maxX > -HALF_X && minX < HALF_X
                    && maxZ > edgeZ && minZ < END_Z;
            if (onWall && top >= minY && top <= maxY) {
                best = Math.max(best, top);
            }
            return best == Double.NEGATIVE_INFINITY ? Double.NaN : best;
        }
    }
    /**
     * Flat ground, a low band (snow layer or half slab) before {@code wallStartZ}, then a solid
     * wall from {@code wallStartZ} to the horizon. This is the "slab/snow at the foot of a real
     * wall" geometry that the old low-step branch swept straight through.
     */
    private static final class LedgeWallWorld implements TestWorld {
        private static final double HALF_X = 64.0;
        private static final double END_Z = 400.0;
        private final double ledgeStartZ;
        private final double wallStartZ;
        private final double ledgeTop;
        private final double wallTop;

        private LedgeWallWorld(double ledgeStartZ, double wallStartZ, double ledgeTop,
                               double wallTop) {
            this.ledgeStartZ = ledgeStartZ;
            this.wallStartZ = wallStartZ;
            this.ledgeTop = ledgeTop;
            this.wallTop = wallTop;
        }

        @Override
        public boolean isSweptClear(double minX, double minY, double minZ,
                                    double maxX, double maxY, double maxZ) {
            return !intersects(minX, minY, minZ, maxX, maxY, maxZ);
        }

        private boolean intersects(double minX, double minY, double minZ,
                                   double maxX, double maxY, double maxZ) {
            if (maxX <= -HALF_X || minX >= HALF_X || maxY <= 0.0) {
                return false;
            }
            if (maxZ > wallStartZ && minY < wallTop) {
                return true;
            }
            return maxZ > ledgeStartZ && minZ < wallStartZ && minY < ledgeTop;
        }

        @Override
        public boolean isFree(double minX, double minY, double minZ,
                              double maxX, double maxY, double maxZ) {
            return !intersects(minX, minY, minZ, maxX, maxY, maxZ);
        }

        @Override
        public double highestSupportTop(double minX, double maxX, double minZ, double maxZ,
                                        double minY, double maxY) {
            if (maxX <= -HALF_X || minX >= HALF_X) {
                return Double.NaN;
            }
            double best = Double.NEGATIVE_INFINITY;
            if (minZ < ledgeStartZ && 0.0 >= minY && 0.0 <= maxY) {
                best = 0.0;
            }
            if (maxZ > ledgeStartZ && minZ < wallStartZ
                    && ledgeTop >= minY && ledgeTop <= maxY) {
                best = Math.max(best, ledgeTop);
            }
            if (maxZ > wallStartZ && minZ < END_Z && wallTop >= minY && wallTop <= maxY) {
                best = Math.max(best, wallTop);
            }
            return best == Double.NEGATIVE_INFINITY ? Double.NaN : best;
        }
    }

    /** Solid wall behind {@code edgeZ}; the free side is {@code z >= edgeZ}. */
    private static final class BackWallWorld implements TestWorld {
        private static final double HALF_X = 64.0;
        private static final double BACK_END_Z = -400.0;
        private final double edgeZ;
        private final double top;

        private BackWallWorld(double edgeZ, double top) {
            this.edgeZ = edgeZ;
            this.top = top;
        }

        @Override
        public boolean isSweptClear(double minX, double minY, double minZ,
                                    double maxX, double maxY, double maxZ) {
            return !intersects(minX, minY, minZ, maxX, maxY, maxZ);
        }

        private boolean intersects(double minX, double minY, double minZ,
                                   double maxX, double maxY, double maxZ) {
            return maxX > -HALF_X && minX < HALF_X
                    && minZ < edgeZ && maxZ > BACK_END_Z
                    && maxY > 0.0 && minY < top;
        }

        @Override
        public boolean isFree(double minX, double minY, double minZ,
                              double maxX, double maxY, double maxZ) {
            return !intersects(minX, minY, minZ, maxX, maxY, maxZ);
        }

        @Override
        public double highestSupportTop(double minX, double maxX, double minZ, double maxZ,
                                        double minY, double maxY) {
            if (maxX <= -HALF_X || minX >= HALF_X) {
                return Double.NaN;
            }
            double best = Double.NEGATIVE_INFINITY;
            if (maxZ > edgeZ && 0.0 >= minY && 0.0 <= maxY) {
                best = 0.0;
            }
            if (minZ < edgeZ && maxZ > BACK_END_Z && top >= minY && top <= maxY) {
                best = Math.max(best, top);
            }
            return best == Double.NEGATIVE_INFINITY ? Double.NaN : best;
        }
    }

    /** Solid wall beyond {@code edgeX} along the whole Z axis. */
    private static final class SideWallWorld implements TestWorld {
        private static final double HALF_Z = 64.0;
        private final double edgeX;
        private final double top;

        private SideWallWorld(double edgeX, double top) {
            this.edgeX = edgeX;
            this.top = top;
        }

        @Override
        public boolean isSweptClear(double minX, double minY, double minZ,
                                    double maxX, double maxY, double maxZ) {
            return !intersects(minX, minY, minZ, maxX, maxY, maxZ);
        }

        private boolean intersects(double minX, double minY, double minZ,
                                   double maxX, double maxY, double maxZ) {
            return maxZ > -HALF_Z && minZ < HALF_Z
                    && maxX > edgeX && minX < edgeX + 400.0
                    && maxY > 0.0 && minY < top;
        }

        @Override
        public boolean isFree(double minX, double minY, double minZ,
                              double maxX, double maxY, double maxZ) {
            return !intersects(minX, minY, minZ, maxX, maxY, maxZ);
        }

        @Override
        public double highestSupportTop(double minX, double maxX, double minZ, double maxZ,
                                        double minY, double maxY) {
            if (maxZ <= -HALF_Z || minZ >= HALF_Z) {
                return Double.NaN;
            }
            double best = Double.NEGATIVE_INFINITY;
            if (minX < edgeX && maxX > edgeX - 400.0 && 0.0 >= minY && 0.0 <= maxY) {
                best = 0.0;
            }
            if (maxX > edgeX && top >= minY && top <= maxY) {
                best = Math.max(best, top);
            }
            return best == Double.NEGATIVE_INFINITY ? Double.NaN : best;
        }
    }

    /**
     * A wedge whose push-out search ran out of all 72 candidates is cached for ten unchanged
     * ticks. The repeat ticks must freeze without any geometry query; the next tick must
     * re-probe so a block removed in the meantime frees the vehicle again.
     */
    @Test
    void failedPushOutIsCachedThenReprobedAfterTheCooldown() {
        MutableSolidWorld world = new MutableSolidWorld(true);
        GroundMoveResolver.Context context = new GroundMoveResolver.Context();
        context.set(0.0f, 0.0, 0.0, 0.0f, false);
        GroundMoveResolver.Result out = new GroundMoveResolver.Result();

        resolveStationary(world, context, out);
        assertTrue(out.frozen, "a body buried on all sides must freeze");
        assertEquals(10, context.pushOutRetryCooldown());

        int queriesAfterFailure = world.freeQueries;
        for (int tick = 0; tick < 10; tick++) {
            resolveStationary(world, context, out);
            assertTrue(out.frozen, "tick " + tick + " inside the cooldown must stay frozen");
        }
        assertEquals(0, context.pushOutRetryCooldown());
        assertEquals(queriesAfterFailure, world.freeQueries,
                "the ten cached ticks must skip every block query");

        world.solid = false;
        resolveStationary(world, context, out);
        assertFalse(out.frozen, "the re-probe must free the vehicle after the block is removed");
        assertTrue(out.safePose, "a now-free pose may become the new last-known-safe pose");
    }

    @Test
    void poseChangeClearsTheFailedPushOutCache() {
        GroundMoveResolver.Context context = new GroundMoveResolver.Context();
        context.recordPushOutFailure(1.0, 2.0, 3.0, 45.0f);
        assertTrue(context.consumePushOutFailureCooldown(1.0, 2.0, 3.0, 45.04f));
        assertEquals(9, context.pushOutRetryCooldown());

        assertFalse(context.consumePushOutFailureCooldown(1.01, 2.0, 3.0, 45.0f),
                "a moved position must clear the stale cache");
        assertEquals(0, context.pushOutRetryCooldown());

        context.recordPushOutFailure(1.0, 2.0, 3.0, 45.0f);
        assertFalse(context.consumePushOutFailureCooldown(1.0, 2.0, 3.0, 46.0f),
                "a rotated pose must clear the stale cache");
        assertEquals(0, context.pushOutRetryCooldown());
    }

    private static void resolveStationary(MutableSolidWorld world,
                                          GroundMoveResolver.Context context,
                                          GroundMoveResolver.Result out) {
        GroundMoveResolver.resolve(world, world, null,
                0.0, 0.0, 0.0, 0.0, 0.0, 0.0,
                MUSTANG_WIDTH, MUSTANG_HEIGHT, 0.0f, 0.28f,
                0.0f, MUSTANG_LENGTH, context, true, true, out);
    }

    /** Toggleable solid world: all push-out candidates fail while solid, all are free after. */
    private static final class MutableSolidWorld implements TestWorld {
        private boolean solid;
        private int freeQueries;

        private MutableSolidWorld(boolean solid) {
            this.solid = solid;
        }

        private boolean intersects(double minX, double minY, double minZ,
                                   double maxX, double maxY, double maxZ) {
            return solid && maxX > -32.0 && minX < 32.0
                    && maxY > -8.0 && minY < 8.0
                    && maxZ > -32.0 && minZ < 32.0;
        }

        @Override
        public boolean isSweptClear(double minX, double minY, double minZ,
                                    double maxX, double maxY, double maxZ) {
            return !intersects(minX, minY, minZ, maxX, maxY, maxZ);
        }

        @Override
        public boolean isFree(double minX, double minY, double minZ,
                              double maxX, double maxY, double maxZ) {
            freeQueries++;
            return !intersects(minX, minY, minZ, maxX, maxY, maxZ);
        }

        @Override
        public double highestSupportTop(double minX, double maxX, double minZ, double maxZ,
                                        double minY, double maxY) {
            return Double.NaN;
        }
    }
}
