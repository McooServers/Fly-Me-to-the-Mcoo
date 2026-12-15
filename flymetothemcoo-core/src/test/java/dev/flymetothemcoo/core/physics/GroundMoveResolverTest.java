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

    private static void resolveStraight(WallWorld world, double startZ, double targetZ,
                                        float stepHeight, GroundMoveResolver.Result out) {
        GroundMoveResolver.resolve(world, world, world,
                0.0, 0.0, startZ, 0.0, 0.0, targetZ,
                MUSTANG_WIDTH, MUSTANG_HEIGHT, stepHeight, 0.28f,
                0.0, MUSTANG_LENGTH, true, true, out);
    }

    private static void resolveYaw(WallWorld world, double startX, double startZ,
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
    private static final class WallWorld implements SweptBlockCollision.SweepProbe,
            SweptBlockCollision.BlockProbe, GroundStepResolver.SupportSurfaceProbe {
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
}
