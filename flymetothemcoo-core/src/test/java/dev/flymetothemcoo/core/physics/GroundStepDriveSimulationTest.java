package dev.flymetothemcoo.core.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.core.VehicleInput;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * End-to-end, 40-tick drive simulation over a real (analytically modelled) step wall.
 *
 * <p>Three collaborators are chained exactly like {@code VehicleRuntime}: the authoritative
 * {@link GroundPhysicsSolver} advances one tick, {@link SweptBlockCollision} resolves the swept
 * body, and {@link GroundStepResolver} decides whether the hit is a climbable step. Accepting a
 * step snaps the authoritative feet to {@code stepTopY} in the same tick (vanilla step-up); the
 * previous cosine-only path left the body inside the block for several ticks, so the next
 * tick's overlap escape pushed it back and a 1.0-block obstacle could never be crossed.</p>
 */
class GroundStepDriveSimulationTest {
    private static final double PLATFORM_EDGE_Z = 3.0;
    private static final double PLATFORM_END_Z = 40.0;
    private static final double HALF_X = 8.0;
    private static final double NO_SUPPORT_Y = -64.0;
    private static final int TICKS = 40;
    private static final float WIDTH = 1.8f;
    private static final float HEIGHT = 1.6f;
    /** P6-13 corner scenario: a long STREET body reversing into a right-angle wall. */
    private static final float CORNER_WIDTH = 2.53f;
    private static final float CORNER_HEIGHT = 1.86f;
    private static final float CORNER_LENGTH = 5.40f;
    private static final double CORNER_WALL_TOP = 2.0;
    private static final double CORNER_CAVE_FLOOR = -8.0;
    private static final double CORNER_START_X = 1.6;
    private static final double CORNER_START_Z = 7.0;

    @Test
    void raceProfileIsStoppedByAHalfBlockStep() {
        Outcome outcome = drive(GroundProfile.RACE, 0.5);
        assertTrue(outcome.z < PLATFORM_EDGE_Z - 0.3,
                "RACE (step_height=0) must stay in front of the step, z=" + outcome.z);
        assertEquals(0.0, outcome.y, 0.08, "RACE must not climb, y=" + outcome.y);
    }

    @Test
    void streetProfileClimbsAHalfBlockAndCrossesIt() {
        Outcome outcome = drive(GroundProfile.STREET, 0.5);
        assertTrue(outcome.z > PLATFORM_EDGE_Z + 1.5,
                "STREET must drive across a half-block step, z=" + outcome.z);
        assertEquals(0.5, outcome.y, 0.08, "STREET must finish on the step top, y=" + outcome.y);
    }

    @Test
    void streetProfileIsStoppedByAFullBlock() {
        Outcome outcome = drive(GroundProfile.STREET, 1.0);
        assertTrue(outcome.z < PLATFORM_EDGE_Z - 0.3,
                "STREET cannot climb a full block, z=" + outcome.z);
        assertEquals(0.0, outcome.y, 0.08, "STREET must stay on the ground, y=" + outcome.y);
    }

    @Test
    void offroadProfileClimbsHalfAndFullBlocks() {
        Outcome half = drive(GroundProfile.OFFROAD, 0.5);
        assertTrue(half.z > PLATFORM_EDGE_Z + 1.5, "OFFROAD must cross a half block, z=" + half.z);
        assertEquals(0.5, half.y, 0.08, "OFFROAD must finish on the half block, y=" + half.y);

        Outcome full = drive(GroundProfile.OFFROAD, 1.0);
        assertTrue(full.z > PLATFORM_EDGE_Z + 1.5, "OFFROAD must cross a full block, z=" + full.z);
        assertEquals(1.0, full.y, 0.08, "OFFROAD must finish on the full block, y=" + full.y);
    }

    @Test
    void offroadProfileIsStoppedByATwoBlockWall() {
        Outcome outcome = drive(GroundProfile.OFFROAD, 2.0);
        assertTrue(outcome.z < PLATFORM_EDGE_Z - 0.3,
                "OFFROAD cannot climb a two-block wall, z=" + outcome.z);
        assertEquals(0.0, outcome.y, 0.08, "OFFROAD must stay on the ground, y=" + outcome.y);
    }

    @Test
    void streetClimbsAContinuousHalfBlockLadderAtEveryBandWidth() {
        for (double bandWidth : new double[] {1.0, 2.0, 4.0}) {
            LadderOutcome outcome = driveLadder(GroundProfile.STREET, bandWidth, 140,
                    0.5, 1.0, 1.5, 2.0);
            assertTrue(outcome.z > PLATFORM_EDGE_Z + bandWidth * 4.0 - 0.5,
                    "STREET must cross the complete half-step ladder (band=" + bandWidth
                            + "), z=" + outcome.z);
            assertEquals(2.0, outcome.y, 0.08,
                    "STREET must finish on the 2.0 top (band=" + bandWidth + ")");
        }
    }

    @Test
    void streetIsStoppedByADirectFullBlockAtTheLadderStart() {
        LadderOutcome outcome = driveLadder(GroundProfile.STREET, 2.0, 60, 1.0);
        assertTrue(outcome.z < PLATFORM_EDGE_Z - 0.3,
                "a direct 0.0→1.0 rise exceeds STREET step_height=0.5, z=" + outcome.z);
        assertEquals(0.0, outcome.y, 0.08);
    }

    @Test
    void offroadClimbsAContinuousFullBlockLadder() {
        LadderOutcome outcome = driveLadder(GroundProfile.OFFROAD, 2.0, 140, 1.0, 2.0);
        assertTrue(outcome.z > PLATFORM_EDGE_Z + 3.0, "OFFROAD must cross both full steps, z="
                + outcome.z);
        assertEquals(2.0, outcome.y, 0.08);
    }

    @Test
    void shortDropsDealNoFallDamage() {
        LadderOutcome half = driveLadder(GroundProfile.STREET, 4.0, 100, 0.5, 0.0);
        assertTrue(half.maxFallHeight <= 0.51,
                "a 0.5 curb must leave at most a 0.5 fall, got " + half.maxFallHeight);
        assertEquals(0.0, GroundImpactRules.verticalSlamForDamage(true, 0.5f,
                half.maxFallHeight, half.maxSlamMps), 1.0E-9);

        LadderOutcome full = driveLadder(GroundProfile.OFFROAD, 4.0, 100, 1.0, 0.0);
        assertTrue(full.maxFallHeight <= 1.01, "a 1.0 drop stays a short fall");
        assertEquals(0.0, GroundImpactRules.verticalSlamForDamage(true, 1.0f,
                full.maxFallHeight, full.maxSlamMps), 1.0E-9);

        LadderOutcome two = driveLadder(GroundProfile.OFFROAD, 4.0, 100, 2.0, 0.0);
        assertTrue(two.maxFallHeight <= 2.01, "a 2.0 drop stays a short fall");
        assertEquals(0.0, GroundImpactRules.verticalSlamForDamage(true, 1.0f,
                two.maxFallHeight, two.maxSlamMps), 1.0E-9);
    }

    @Test
    void tenBlockCliffStillDamages() {
        DropOutcome drop = dropFrom(10.0);
        assertEquals(10.0, drop.fallHeight, 0.3, "the full cliff height must be measured");
        assertEquals(24.0, drop.slamMps, 1.0, "terminal fall speed is 1.2 blocks/tick");
        assertEquals(24.0, GroundImpactRules.verticalSlamForDamage(true, 1.0f,
                drop.fallHeight, drop.slamMps), 1.0E-3,
                "a real cliff must keep its damage");
    }

    /**
     * Drives the real solver over a banded ladder: each z band is a solid column from y=0 to its
     * authored top. Tracks the largest measured fall and the landing speed for issue 5a.
     */
    private static LadderOutcome driveLadder(GroundProfile profile, double bandWidth, int ticks,
                                             double... tops) {
        GroundPhysicsConfig config = GroundPhysicsConfig.defaultsFor(profile);
        GroundPhysicsSolver solver = new GroundPhysicsSolver(config, 0.0, 0.0, 0.0, 0.0f);
        LadderWorld world = new LadderWorld(bandWidth, tops);
        VehicleInput control = new VehicleInput(0, 1.0f, 0.0f, 0.0f, false);
        SweptBlockCollision.Result collision = new SweptBlockCollision.Result();
        GroundStepResolver.Result step = new GroundStepResolver.Result();
        double maxSlam = 0.0;
        double maxFall = 0.0;
        double fallStart = 0.0;

        for (int tick = 0; tick < ticks; tick++) {
            GroundTerrainSample sample = world.sample(solver, config);
            VehiclePhysicsInput input = new VehiclePhysicsInput(control, true, false, false,
                    0.0, false, 0.0f, sample);
            double previousX = solver.x();
            double previousY = solver.y();
            double previousZ = solver.z();
            double previousVy = solver.vy();
            boolean wasOnGround = solver.onGround();
            if (wasOnGround) {
                fallStart = previousY;
            }

            solver.step(input);

            if (!wasOnGround && solver.onGround()) {
                maxFall = Math.max(maxFall, Math.max(0.0, fallStart - solver.y()));
                maxSlam = Math.max(maxSlam, Math.abs(Math.min(0.0, previousVy)) * 20.0);
            }

            SweptBlockCollision.resolve(world, world, previousX, previousY, previousZ,
                    solver.x(), solver.y(), solver.z(), WIDTH, HEIGHT, solver.onGround(),
                    collision);

            boolean horizontalMove = Math.abs(solver.x() - previousX)
                    + Math.abs(solver.z() - previousZ) > 1.0E-7;
            boolean stepped = collision.outcome == SweptBlockCollision.OUTCOME_BLOCKED
                    && (collision.blockedX || collision.blockedZ);
            boolean overlapStep = collision.outcome == SweptBlockCollision.OUTCOME_OVERLAPPING
                    && horizontalMove;
            if ((stepped || overlapStep)
                    && config.stepHeight() > 0f
                    && (solver.onGround() || wasOnGround)) {
                GroundStepResolver.resolve(world, world, previousX, solver.y(), previousZ,
                        solver.x(), solver.z(), WIDTH, HEIGHT, config.stepHeight(),
                        config.climbSpeed(), step);
                if (step.allowed) {
                    solver.snapToStepTop(step.stepTopY);
                    solver.resolveCollision(step.nextX, step.stepTopY, step.nextZ,
                            1.0, 1.0, 1.0, true);
                    continue;
                }
            }
            if (collision.outcome == SweptBlockCollision.OUTCOME_BLOCKED) {
                solver.resolveCollision(collision.resolvedX, collision.resolvedY,
                        collision.resolvedZ,
                        collision.blockedX ? 0.0 : 1.0,
                        collision.blockedY ? 0.0 : 1.0,
                        collision.blockedZ ? 0.0 : 1.0,
                        collision.grounded);
            }
        }
        return new LadderOutcome(solver.z(), solver.y(), maxSlam, maxFall);
    }

    /** Free-falls from {@code startY} onto flat ground and reports the landing impulse. */
    private static DropOutcome dropFrom(double startY) {
        GroundPhysicsConfig config = GroundPhysicsConfig.defaultsFor(GroundProfile.OFFROAD);
        GroundPhysicsSolver solver = new GroundPhysicsSolver(config, 0.0, startY, 0.0, 0.0f);
        LadderWorld world = new LadderWorld(4.0);
        VehicleInput control = new VehicleInput(0, 0.0f, 0.0f, 0.0f, false);
        double fallStart = startY;
        double slam = 0.0;
        double fallHeight = 0.0;
        for (int tick = 0; tick < 260; tick++) {
            GroundTerrainSample sample = world.sample(solver, config);
            VehiclePhysicsInput input = new VehiclePhysicsInput(control, false, false, false,
                    0.0, false, 0.0f, sample);
            double previousVy = solver.vy();
            boolean wasOnGround = solver.onGround();
            solver.step(input);
            if (!wasOnGround && solver.onGround()) {
                fallHeight = Math.max(0.0, fallStart - solver.y());
                slam = Math.abs(Math.min(0.0, previousVy)) * 20.0;
                break;
            }
        }
        return new DropOutcome(slam, fallHeight);
    }

    private record Outcome(double z, double y) {
    }

    private record LadderOutcome(double z, double y, double maxSlamMps, double maxFallHeight) {
    }

    private record DropOutcome(double slamMps, double fallHeight) {
    }

    private static Outcome drive(GroundProfile profile, double stepHeight) {
        GroundPhysicsConfig config = GroundPhysicsConfig.defaultsFor(profile);
        GroundPhysicsSolver solver = new GroundPhysicsSolver(config, 0.0, 0.0, 0.0, 0.0f);
        World world = new World(stepHeight);
        VehicleInput control = new VehicleInput(0, 1.0f, 0.0f, 0.0f, false);
        SweptBlockCollision.Result collision = new SweptBlockCollision.Result();
        GroundStepResolver.Result step = new GroundStepResolver.Result();

        for (int tick = 0; tick < TICKS; tick++) {
            GroundTerrainSample sample = world.sample(solver, config);
            VehiclePhysicsInput input = new VehiclePhysicsInput(control, true, false, false,
                    0.0, false, 0.0f, sample);
            double previousX = solver.x();
            double previousY = solver.y();
            double previousZ = solver.z();
            boolean wasOnGround = solver.onGround();

            solver.step(input);

            SweptBlockCollision.resolve(world, world, previousX, previousY, previousZ,
                    solver.x(), solver.y(), solver.z(), WIDTH, HEIGHT, solver.onGround(),
                    collision);

            boolean horizontalMove = Math.abs(solver.x() - previousX)
                    + Math.abs(solver.z() - previousZ) > 1.0E-7;
            boolean stepped = collision.outcome == SweptBlockCollision.OUTCOME_BLOCKED
                    && (collision.blockedX || collision.blockedZ);
            boolean overlapStep = collision.outcome == SweptBlockCollision.OUTCOME_OVERLAPPING
                    && horizontalMove;
            if ((stepped || overlapStep)
                    && config.stepHeight() > 0f
                    && (solver.onGround() || wasOnGround)) {
                GroundStepResolver.resolve(world, world, previousX, solver.y(), previousZ,
                        solver.x(), solver.z(), WIDTH, HEIGHT, config.stepHeight(),
                        config.climbSpeed(), step);
                if (step.allowed) {
                    solver.snapToStepTop(step.stepTopY);
                    solver.resolveCollision(step.nextX, step.stepTopY, step.nextZ,
                            1.0, 1.0, 1.0, true);
                    continue;
                }
            }
            if (collision.outcome == SweptBlockCollision.OUTCOME_BLOCKED) {
                solver.resolveCollision(collision.resolvedX, collision.resolvedY,
                        collision.resolvedZ,
                        collision.blockedX ? 0.0 : 1.0,
                        collision.blockedY ? 0.0 : 1.0,
                        collision.blockedZ ? 0.0 : 1.0,
                        collision.grounded);
            }
        }
        return new Outcome(solver.z(), solver.y());
    }

    /** Flat ground before {@link #PLATFORM_EDGE_Z}; a solid platform of {@code height} after it. */
    private static final class World implements SweptBlockCollision.SweepProbe,
            SweptBlockCollision.BlockProbe, GroundStepResolver.SupportSurfaceProbe {
        private final double height;

        private World(double height) {
            this.height = height;
        }

        private boolean intersectsPlatform(double minX, double minY, double minZ,
                                           double maxX, double maxY, double maxZ) {
            return maxX > -HALF_X && minX < HALF_X
                    && maxZ > PLATFORM_EDGE_Z && minZ < PLATFORM_END_Z
                    && maxY > 0.0 && minY < height;
        }

        @Override
        public boolean isSweptClear(double minX, double minY, double minZ,
                                    double maxX, double maxY, double maxZ) {
            return !intersectsPlatform(minX, minY, minZ, maxX, maxY, maxZ);
        }

        @Override
        public boolean isFree(double minX, double minY, double minZ,
                              double maxX, double maxY, double maxZ) {
            return !intersectsPlatform(minX, minY, minZ, maxX, maxY, maxZ);
        }

        @Override
        public double highestSupportTop(double minX, double maxX, double minZ, double maxZ,
                                        double minY, double maxY) {
            boolean onPlatform = maxZ > PLATFORM_EDGE_Z && minZ < PLATFORM_END_Z
                    && maxX > -HALF_X && minX < HALF_X;
            double top = onPlatform ? height : 0.0;
            return top >= minY && top <= maxY ? top : Double.NaN;
        }

        private GroundTerrainSample sample(GroundPhysicsSolver solver, GroundPhysicsConfig config) {
            double yaw = Math.toRadians(solver.yaw());
            double cos = Math.cos(yaw);
            double sin = Math.sin(yaw);
            List<GroundPhysicsConfig.WheelPosition> wheels = config.wheelPositions();
            double maxRise = config.stepHeight() + 0.05;
            float[] heights = new float[4];
            for (int index = 0; index < 4; index++) {
                GroundPhysicsConfig.WheelPosition wheel = wheels.get(index);
                double worldX = solver.x() + wheel.x() * cos - wheel.z() * sin;
                double worldZ = solver.z() + wheel.x() * sin + wheel.z() * cos;
                heights[index] = (float) columnTop(worldX, worldZ, solver.y(), maxRise);
            }
            // The runtime centre sample is separate from the four wheel columns; the solver only
            // uses wheel heights, so a matching flat sample keeps diagnostics consistent.
            return GroundTerrainSample.fourWheel(GroundTerrainSample.DEFAULT_SURFACE_FRICTION,
                    heights[0], heights[1], heights[2], heights[3], false);
        }

        private double columnTop(double worldX, double worldZ, double feetY, double maxRise) {
            if (worldX < -HALF_X || worldX >= HALF_X
                    || worldZ < PLATFORM_EDGE_Z || worldZ >= PLATFORM_END_Z) {
                return 0.0;
            }
            // Mirrors GroundScan#findSupportTop: a support above the allowed rise is not a floor,
            // and an all-too-high column reports the level minimum so the solver's median filter
            // rejects it instead of treating the wall as ground.
            return height <= feetY + maxRise ? height : NO_SUPPORT_Y;
        }
    }

    /**
     * P6-6 batch 12 issue 2: a full-speed STREET Mustang (28 m/s = 1.4 blocks/tick) must climb a
     * one-block-wide half slab instead of reporting a wall hit. The pre-fix single sweep skipped
     * the slab entirely, clamped the vehicle back and charged the whole velocity as a crash.
     */
    @Test
    void streetFullSpeedClimbsASingleLaneHalfSlab() {
        HighSpeedOutcome outcome = driveHighSpeed(GroundProfile.STREET, 28.0, 0f,
                new BandedWorld(1.0, 6.0, 0.5), 12);
        assertEquals(0, outcome.damageTicks,
                "a climbable half slab must deal zero collision damage, z=" + outcome.z);
        assertTrue(outcome.maxY >= 0.49, "the vehicle must reach the slab top, maxY="
                + outcome.maxY);
        assertTrue(outcome.z > 7.2, "the vehicle must cross the slab, z=" + outcome.z);
        assertTrue(outcome.minForwardMps > 27.0,
                "the climb must keep the full horizontal speed, min=" + outcome.minForwardMps);
    }

    @Test
    void streetFullSpeedClimbsASingleLaneHalfSlabAtThirtyDegrees() {
        HighSpeedOutcome outcome = driveHighSpeed(GroundProfile.STREET, 28.0, 30f,
                new BandedWorld(1.0, 6.0, 0.5), 12);
        assertEquals(0, outcome.damageTicks,
                "an angled full-speed slab hit must never damage, z=" + outcome.z);
        assertTrue(outcome.maxY >= 0.49, "angled climb must reach the slab top, maxY="
                + outcome.maxY);
        assertTrue(outcome.minForwardMps > 27.0,
                "angled climb must keep speed, min=" + outcome.minForwardMps);
    }

    @Test
    void streetFullSpeedClimbsAWideHalfSlab() {
        HighSpeedOutcome outcome = driveHighSpeed(GroundProfile.STREET, 28.0, 0f,
                new BandedWorld(1.0, 6.0, 0.5, 0.5, 0.5, 0.5), 10);
        assertEquals(0, outcome.damageTicks, "a wide half slab is ordinary driving");
        assertEquals(0.5, outcome.y, 0.08, "the vehicle must ride the wide slab top");
        assertTrue(outcome.minForwardMps > 27.0, "min=" + outcome.minForwardMps);
    }

    @Test
    void streetFullSpeedClimbsAContinuousHalfBlockLadder() {
        HighSpeedOutcome outcome = driveHighSpeed(GroundProfile.STREET, 28.0, 0f,
                new BandedWorld(2.0, 6.0, 0.5, 1.0, 1.5, 2.0), 16);
        assertEquals(0, outcome.damageTicks,
                "every 0.5 rung is climbable at full speed, z=" + outcome.z);
        assertTrue(outcome.maxY >= 1.99, "the vehicle must reach the 2.0 top, maxY="
                + outcome.maxY);
        assertTrue(outcome.minForwardMps > 27.0, "min=" + outcome.minForwardMps);
    }

    @Test
    void offroadFullSpeedClimbsAFullBlock() {
        HighSpeedOutcome outcome = driveHighSpeed(GroundProfile.OFFROAD, 21.0, 0f,
                new BandedWorld(1.0, 6.0, 1.0), 12);
        assertEquals(0, outcome.damageTicks,
                "a full block inside stepHeight=1.0 must not damage, z=" + outcome.z);
        assertTrue(outcome.maxY >= 0.99, "the vehicle must reach the block top, maxY="
                + outcome.maxY);
        assertTrue(outcome.minForwardMps > 20.0, "min=" + outcome.minForwardMps);
    }

    @Test
    void offroadFullSpeedClimbsAFullBlockAtThirtyDegrees() {
        HighSpeedOutcome outcome = driveHighSpeed(GroundProfile.OFFROAD, 21.0, 30f,
                new BandedWorld(1.0, 6.0, 1.0), 12);
        assertEquals(0, outcome.damageTicks, "angled full block climb must not damage");
        assertTrue(outcome.maxY >= 0.99, "maxY=" + outcome.maxY);
        assertTrue(outcome.minForwardMps > 20.0, "min=" + outcome.minForwardMps);
    }

    @Test
    void offroadFullSpeedClimbsAContinuousFullBlockLadder() {
        HighSpeedOutcome outcome = driveHighSpeed(GroundProfile.OFFROAD, 21.0, 0f,
                new BandedWorld(2.0, 6.0, 1.0, 2.0), 16);
        assertEquals(0, outcome.damageTicks,
                "0.0->1.0->2.0 is two climbable OFFROAD rungs, z=" + outcome.z);
        assertTrue(outcome.maxY >= 1.99, "maxY=" + outcome.maxY);
        assertTrue(outcome.minForwardMps > 20.0, "min=" + outcome.minForwardMps);
    }

    @Test
    void fullSpeedWallsStillBlockAndDamage() {
        HighSpeedOutcome street = driveHighSpeed(GroundProfile.STREET, 28.0, 0f,
                new BandedWorld(4.0, 6.0, 2.0), 12);
        assertTrue(street.blockedTicks > 0, "a 2.0 wall must block STREET");
        assertTrue(street.damageTicks > 0, "a 28 m/s wall hit must damage STREET");

        HighSpeedOutcome offroad = driveHighSpeed(GroundProfile.OFFROAD, 21.0, 0f,
                new BandedWorld(4.0, 6.0, 2.0), 12);
        assertTrue(offroad.blockedTicks > 0, "a 2.0 wall exceeds OFFROAD stepHeight=1.0");
        assertTrue(offroad.damageTicks > 0, "a 21 m/s wall hit must damage OFFROAD");

        HighSpeedOutcome race = driveHighSpeed(GroundProfile.RACE, 36.0, 0f,
                new BandedWorld(1.0, 6.0, 0.5), 10);
        assertTrue(race.blockedTicks > 0, "RACE stepHeight=0 cannot climb a half slab");
        assertTrue(race.damageTicks > 0, "a 36 m/s RACE wall hit must damage");
    }

    /**
     * P6-11 batch 16: the RACE body is 5.40 long. Its render nose reaches 2.70 ahead of the
     * centre while the deflated collision front is 2.65, so the whole body must stop outside a
     * 1.0 wall and a 0.5 slab instead of letting the nose sink into the block.
     */
    @Test
    void raceLongBodyIsStoppedOutsideAOneBlockWallAndAHalfSlab() {
        for (double top : new double[] {1.0, 0.5}) {
            LongOutcome outcome = driveLong(GroundProfile.RACE, 5.40f, 0.0, 0f,
                    new BandedWorld(1.0, 6.0, top), 40, 2.53f, 1.86f);
            assertTrue(outcome.maxNoseZ <= 6.0 + 0.10,
                    "RACE nose must stay outside a " + top + " obstacle, nose="
                            + outcome.maxNoseZ);
            assertEquals(0.0, outcome.y, 0.03,
                    "RACE must stay at ground level, y=" + outcome.y);
            assertEquals(0.0, outcome.maxY, 0.03,
                    "RACE must never climb, maxY=" + outcome.maxY);
        }
    }

    /**
     * P6-11 batch 16: a 0.5-step STREET car must never be pulled onto a full 1.0 block by the
     * four-wheel sampler, at crawl or full speed, regardless of its 5.40-block body.
     */
    @Test
    void streetLongBodyNeverClimbsAOneBlockWallAtLowOrFullSpeed() {
        for (double speed : new double[] {2.0, 28.0}) {
            LongOutcome outcome = driveLong(GroundProfile.STREET, 5.40f, speed, 0f,
                    new BandedWorld(4.0, 6.0, 1.0), 40, 2.53f, 1.86f);
            assertTrue(outcome.maxNoseZ <= 6.0 + 0.10,
                    "STREET nose must never enter the 1.0 wall at " + speed + " m/s, nose="
                            + outcome.maxNoseZ);
            assertEquals(0.0, outcome.maxY, 0.03,
                    "STREET must stay at ground level, maxY=" + outcome.maxY);
        }
    }

    /** P6-11 batch 16: half slabs stay fluid for a long-bodied STREET car. */
    @Test
    void streetLongBodyClimbsAHalfSlabAndTheHalfBlockLadderWithoutDamage() {
        for (double speed : new double[] {2.0, 28.0}) {
            LongOutcome half = driveLong(GroundProfile.STREET, 5.40f, speed, 0f,
                    new BandedWorld(1.0, 6.0, 0.5), speed < 5.0 ? 40 : 16, 2.53f, 1.86f);
            assertEquals(0, half.damageTicks, "a 0.5 slab must never damage at " + speed
                    + " m/s, z=" + half.z);
            assertTrue(half.maxY >= 0.49, "the body must reach the slab top, maxY="
                    + half.maxY);

            LongOutcome ladder = driveLong(GroundProfile.STREET, 5.40f, speed, 0f,
                    new BandedWorld(2.0, 6.0, 0.5, 1.0, 1.5, 2.0),
                    speed < 5.0 ? 100 : 20, 2.53f, 1.86f);
            assertEquals(0, ladder.damageTicks,
                    "a continuous half-block ladder must never damage at " + speed + " m/s, z="
                            + ladder.z);
            assertTrue(ladder.maxY >= 1.99, "the body must reach the 2.0 top, maxY="
                    + ladder.maxY);
        }
    }

    /** P6-11 batch 16: OFFROAD keeps its 1.0 full-block capability but not a 2.0 wall. */
    @Test
    void offroadLongBodyClimbsAFullBlockButNotATwoBlockWall() {
        LongOutcome full = driveLong(GroundProfile.OFFROAD, 4.55f, 21.0, 0f,
                new BandedWorld(2.0, 6.0, 1.0), 16, 2.26f, 2.44f);
        assertEquals(0, full.damageTicks, "a full block inside the step must not damage");
        assertTrue(full.maxY >= 0.99, "OFFROAD must reach the block top, maxY=" + full.maxY);

        LongOutcome wall = driveLong(GroundProfile.OFFROAD, 4.55f, 21.0, 0f,
                new BandedWorld(4.0, 6.0, 2.0), 20, 2.26f, 2.44f);
        assertTrue(wall.blockedTicks > 0, "a 2.0 wall must block OFFROAD");
        assertTrue(wall.maxNoseZ <= 6.0 + 0.10,
                "OFFROAD nose must stay outside the 2.0 wall, nose=" + wall.maxNoseZ);
        assertEquals(0.0, wall.maxY, 0.03, "OFFROAD must never climb the 2.0 wall");
    }

    /**
     * P6-14: the live 2-block wall bug reproduced at low, medium and full speed, head-on and at
     * 30 degrees, for the exact OFFROAD profile ({@code step_height=1.0}). The buried lower face
     * of a stacked column must never act as a 1.0 step, so the nose stays outside and the feet
     * never rise above the 1.02 tolerance.
     */
    @Test
    void offroadIsBlockedByOneAndAHalfAndTwoBlockWallsAtEverySpeedAndAngle() {
        for (double wallTop : new double[] {1.5, 2.0}) {
            for (double speed : new double[] {2.0, 10.0, 21.0}) {
                for (float yaw : new float[] {0f, 30f}) {
                    float throttle = speed <= 2.0 ? 0.10f : speed <= 10.0 ? 0.50f : 1.0f;
                    int ticks = speed <= 2.0 ? 140 : speed <= 10.0 ? 45 : 25;
                    LongOutcome outcome = driveLong(GroundProfile.OFFROAD, 4.55f, speed, yaw,
                            new BandedWorld(4.0, 6.0, wallTop), ticks, 2.26f, 2.44f, throttle);
                    assertTrue(outcome.blockedTicks > 0,
                            "a " + wallTop + " wall must block OFFROAD at " + speed + " m/s, yaw "
                                    + yaw);
                    assertTrue(outcome.maxY <= 1.02,
                            "OFFROAD must never climb a " + wallTop + " wall, maxY="
                                    + outcome.maxY + " speed=" + speed + " yaw=" + yaw);
                    assertTrue(outcome.maxNoseZ <= 6.0 + 0.10,
                            "the nose must stay outside the " + wallTop + " wall, nose="
                                    + outcome.maxNoseZ + " speed=" + speed + " yaw=" + yaw);
                }
            }
        }
    }

    /**
     * P6-14: a snow layer, carpet or half slab at the foot of a 2.0 wall is a legitimate small
     * ledge, not a stair onto the wall. The body may stand on the ledge but must never top out.
     */
    @Test
    void offroadIsBlockedByATwoBlockWallBehindSnowCarpetOrHalfSlab() {
        for (double footTop : new double[] {0.0625, 0.125, 0.5}) {
            for (double speed : new double[] {2.0, 10.0, 21.0}) {
                float throttle = speed <= 2.0 ? 0.10f : speed <= 10.0 ? 0.50f : 1.0f;
                int ticks = speed <= 2.0 ? 140 : speed <= 10.0 ? 45 : 25;
                SnowWallWorld world = new SnowWallWorld(6.0, 6.4, footTop, 2.0);
                LongOutcome outcome = driveLong(GroundProfile.OFFROAD, 4.55f, speed, 0f,
                        world, ticks, 2.26f, 2.44f, throttle);
                assertTrue(outcome.blockedTicks > 0,
                        "the 2.0 wall must block OFFROAD behind a " + footTop + " ledge");
                assertTrue(outcome.maxY <= 1.02,
                        "the " + footTop + " ledge must never become a stair onto the 2.0 wall, "
                                + "maxY=" + outcome.maxY + " speed=" + speed);
                assertTrue(outcome.maxNoseZ <= world.wallStartZ + 0.10,
                        "the nose must stay outside the wall, nose=" + outcome.maxNoseZ);
            }
        }
    }

    /** P6-14: the legal 1.0 step and the real 1.0 → 2.0 ladder stay fully climbable. */
    @Test
    void offroadStillClimbsAOneBlockStepAndARealOneToTwoLadderAtLowAndFullSpeed() {
        for (double speed : new double[] {2.0, 21.0}) {
            float throttle = speed <= 2.0 ? 0.10f : 1.0f;
            int ticks = speed <= 2.0 ? 160 : 24;
            LongOutcome step = driveLong(GroundProfile.OFFROAD, 4.55f, speed, 0f,
                    new BandedWorld(2.0, 6.0, 1.0), ticks, 2.26f, 2.44f, throttle);
            assertEquals(0, step.damageTicks,
                    "a 1.0 step is a legal OFFROAD rung at " + speed + " m/s");
            assertTrue(step.maxY >= 0.99, "OFFROAD must reach the 1.0 step top, maxY="
                    + step.maxY);

            LongOutcome ladder = driveLong(GroundProfile.OFFROAD, 4.55f, speed, 0f,
                    new BandedWorld(4.0, 6.0, 1.0, 2.0), ticks, 2.26f, 2.44f, throttle);
            assertEquals(0, ladder.damageTicks,
                    "the real 1.0 -> 2.0 ladder is two legal rungs at " + speed + " m/s");
            assertTrue(ladder.maxY >= 1.99, "OFFROAD must reach the 2.0 ladder top, maxY="
                    + ladder.maxY);
        }
    }

    /** P6-11 batch 16: a long body slides tangentially along a 45-degree wall hit. */
    @Test
    void longBodySlidesAlongAOneBlockWallAtFortyFiveDegrees() {
        LongOutcome outcome = driveLong(GroundProfile.STREET, 5.40f, 28.0, 45f,
                new BandedWorld(1.0, 6.0, 1.0), 16, 2.53f, 1.86f);
        assertTrue(outcome.blockedTicks > 0, "the diagonal approach must hit the wall");
        assertTrue(outcome.maxNoseZ <= 6.0 + 0.10,
                "the rotated nose must stay outside the wall, nose=" + outcome.maxNoseZ);
        assertTrue(outcome.x < -3.0,
                "the free tangential axis must keep sliding, x=" + outcome.x);
    }

    /** P6-11 batch 16: reversing must always free a long body stopped against a wall. */
    @Test
    void longBodyReversesAwayAfterBeingStoppedByAWall() {
        for (GroundProfile profile : new GroundProfile[] {GroundProfile.RACE,
                GroundProfile.STREET}) {
            GroundPhysicsConfig config = withBodyLength(
                    GroundPhysicsConfig.defaultsFor(profile), 5.40f);
            GroundPhysicsSolver solver = new GroundPhysicsSolver(config, 0.0, 0.0, 0.0, 0f);
            // RACE cannot climb even a 0.5 slab; STREET cannot climb the 1.0 full block.
            BandedWorld wall = new BandedWorld(4.0, 6.0,
                    profile == GroundProfile.RACE ? 0.5 : 1.0);
            GroundMoveResolver.Result move = new GroundMoveResolver.Result();
            VehicleInput forward = new VehicleInput(0, 1.0f, 0.0f, 0.0f, false);
            for (int tick = 0; tick < 60; tick++) {
                stepLong(solver, config, wall, forward, 2.53f, 1.86f, move);
            }
            double blockedZ = solver.z();
            assertTrue(blockedZ > 2.0, profile + " must drive up to the wall, z=" + blockedZ);
            assertTrue(move.blocked, profile + " last forward tick must report the wall");

            VehicleInput reverse = new VehicleInput(0, -1.0f, 0.0f, 0.0f, false);
            for (int tick = 0; tick < 40; tick++) {
                stepLong(solver, config, wall, reverse, 2.53f, 1.86f, move);
            }
            assertTrue(solver.z() < blockedZ - 0.5,
                    profile + " reversing must move the car away, blockedZ=" + blockedZ
                            + " z=" + solver.z());
        }
    }

    /**
     * P6-12 batch 17: a full-speed hit on a 1-2 block wall must park the whole body flush outside
     * the block, and the very next ticks must reverse (also while steering) out of the wall.
     */
    @Test
    void fullSpeedWallHitsStopFlushAndReverseAway() {
        for (GroundProfile profile : new GroundProfile[] {GroundProfile.RACE,
                GroundProfile.STREET}) {
            double speed = profile == GroundProfile.RACE ? 36.0 : 28.0;
            for (double wallTop : new double[] {1.0, 2.0}) {
                for (float yaw : new float[] {0f, 30f}) {
                    ReversalOutcome outcome = slamAndReverse(profile, 5.40f, speed, yaw,
                            new BandedWorld(4.0, 6.0, wallTop), 20, 15, 2.53f, 1.86f);
                    assertTrue(outcome.maxNoseZ <= 6.0 + 0.10,
                            profile + " nose must stay outside the " + wallTop + " wall at yaw "
                                    + yaw + ", nose=" + outcome.maxNoseZ);
                    assertTrue(outcome.blockedZ > 2.0,
                            profile + " must reach the wall, blockedZ=" + outcome.blockedZ);
                    assertTrue(outcome.damageTicks > 0,
                            profile + " must register the full-speed impact, top=" + wallTop);
                    assertTrue(outcome.finalZ < outcome.blockedZ - 0.5,
                            profile + " must reverse away at yaw " + yaw + ", blockedZ="
                                    + outcome.blockedZ + " finalZ=" + outcome.finalZ);
                }
            }
        }
    }

    /**
     * P6-12 batch 17: a snow layer at the foot of a 1-2 block wall must never let the low-step
     * branch carry the body inside the wall at full speed.
     */
    @Test
    void streetFullSpeedNeverSweepsThroughAWallBehindASnowLayer() {
        for (double wallTop : new double[] {1.0, 2.0}) {
            SnowWallWorld world = new SnowWallWorld(6.0, 6.4, 0.125, wallTop);
            HighSpeedOutcome outcome = driveHighSpeed(GroundProfile.STREET, 28.0, 0f, world, 14);
            assertTrue(outcome.z <= world.wallStartZ - GroundFootprint.halfWidth(WIDTH) + 0.10,
                    "the body must stay in front of the " + wallTop + " wall, z=" + outcome.z);
            assertTrue(outcome.maxY <= 0.14,
                    "a snow layer is not a stair onto a wall, maxY=" + outcome.maxY);
            assertTrue(outcome.blockedTicks > 0,
                    "the wall must block the body, top=" + wallTop);
        }
    }

    /**
     * P6-13 batch 18: reversing a long body into a 90-degree corner while alternating A/D must
     * never squeeze a sub-box through either wall. The test mirrors the runtime tick exactly
     * (solver step, rotation guard context, yaw write-back, frozen write-back) for both the
     * "hold reverse + wiggle the wheel" and the "no throttle, only wiggle the wheel" inputs.
     */
    @Test
    void cornerReverseWithAlternatingSteeringNeverClipsIntoTheWalls() {
        for (boolean reverse : new boolean[] {true, false}) {
            CornerOutcome outcome = driveCorner(GroundProfile.STREET, reverse, false, 160);
            assertTrue(outcome.maxEmbed <= 0.001,
                    "reverse=" + reverse + " must never embed the body, maxEmbed="
                            + outcome.maxEmbed);
            assertTrue(outcome.minY >= -0.02,
                    "reverse=" + reverse + " must never sink below the floor, minY="
                            + outcome.minY);
            assertTrue(outcome.minX > 0.0 && outcome.minZ > 0.0,
                    "reverse=" + reverse + " must never cross into the corner walls, minX="
                            + outcome.minX + " minZ=" + outcome.minZ);
            assertTrue(outcome.minCornerDistance < 4.0,
                    "reverse=" + reverse + " must actually reach the corner before wiggling, "
                            + "minCornerDistance=" + outcome.minCornerDistance);
        }
    }

    /**
     * P6-13 batch 18: the same corner over a one-block floor shell with an air cave underneath.
     * A wedged body that pierced the shell would fall into the cave; the assertions require the
     * chassis to stay on top of the floor for the whole run.
     */
    @Test
    void cornerWithAnUndergroundCaveNeverDropsTheBodyThroughTheFloor() {
        for (boolean reverse : new boolean[] {true, false}) {
            CornerOutcome outcome = driveCorner(GroundProfile.STREET, reverse, true, 160);
            assertTrue(outcome.maxEmbed <= 0.001,
                    "reverse=" + reverse + " must keep the body outside the walls, maxEmbed="
                            + outcome.maxEmbed);
            assertTrue(outcome.minY >= -0.02,
                    "reverse=" + reverse + " must never fall into the cave, minY=" + outcome.minY);
            assertTrue(outcome.minCornerDistance < 4.0,
                    "reverse=" + reverse + " must actually reach the corner, minCornerDistance="
                            + outcome.minCornerDistance);
        }
    }

    /**
     * P6-12 batch 17: full-speed impact, then 15 ticks of reverse with steering. Mirrors the
     * {@code VehicleRuntime} write-back so a stuck body would show up as a finalZ that never
     * leaves its blocked position.
     */
    private static ReversalOutcome slamAndReverse(GroundProfile profile, float bodyLength,
                                                  double speedMps, float yawDeg,
                                                  BandedTestWorld world, int forwardTicks,
                                                  int reverseTicks, float width, float height) {
        GroundPhysicsConfig config = withBodyLength(
                GroundPhysicsConfig.defaultsFor(profile), bodyLength);
        GroundPhysicsSolver solver = new GroundPhysicsSolver(config, 0.0, 0.0, 0.0, yawDeg);
        double yawRadians = Math.toRadians(yawDeg);
        double forwardVelocity = speedMps * SECONDS_PER_TICK;
        solver.restore(new VehiclePhysicsState(0.0, 0.0, 0.0,
                -Math.sin(yawRadians) * forwardVelocity, 0.0,
                Math.cos(yawRadians) * forwardVelocity,
                yawDeg, 0f, 0f, 1f, 1f, 0f, 100f, 100f, 100f, 100f,
                true, true, false, 0f, 1f, 0f));
        GroundMoveResolver.Result move = new GroundMoveResolver.Result();
        double maxNoseZ = Double.NEGATIVE_INFINITY;
        int damageTicks = 0;
        VehicleInput forward = new VehicleInput(0, 1.0f, 0.0f, 0.0f, false);
        for (int tick = 0; tick < forwardTicks; tick++) {
            double impact = stepLong(solver, config, world, forward, width, height, move);
            if (impact > 5.0) {
                damageTicks++;
            }
            maxNoseZ = Math.max(maxNoseZ, noseZ(solver, bodyLength));
        }
        double blockedZ = solver.z();
        VehicleInput reverse = new VehicleInput(0, -1.0f, 0.5f, 0.0f, false);
        for (int tick = 0; tick < reverseTicks; tick++) {
            stepLong(solver, config, world, reverse, width, height, move);
            maxNoseZ = Math.max(maxNoseZ, noseZ(solver, bodyLength));
        }
        return new ReversalOutcome(blockedZ, solver.z(), solver.x(), maxNoseZ, damageTicks);
    }

    private static double noseZ(GroundPhysicsSolver solver, float bodyLength) {
        return solver.z() + Math.cos(Math.toRadians(solver.yaw())) * bodyLength * 0.5;
    }

    private record ReversalOutcome(double blockedZ, double finalZ, double finalX,
                                   double maxNoseZ, int damageTicks) {
    }

    /**
     * Runs the exact {@code VehicleRuntime} long-body ground path: solver step, multi-box
     * {@link GroundMoveResolver}, and the same write-back condition (including the batch-16 fix
     * that a first-sub-step block with {@code moved=false} is still written back).
     */
    private static LongOutcome driveLong(GroundProfile profile, float bodyLength, double speedMps,
                                         float yawDeg, BandedTestWorld world, int ticks,
                                         float width, float height) {
        return driveLong(profile, bodyLength, speedMps, yawDeg, world, ticks, width, height, 1.0f);
    }

    private static LongOutcome driveLong(GroundProfile profile, float bodyLength, double speedMps,
                                         float yawDeg, BandedTestWorld world, int ticks,
                                         float width, float height, float throttle) {
        GroundPhysicsConfig config = withBodyLength(
                GroundPhysicsConfig.defaultsFor(profile), bodyLength);
        GroundPhysicsSolver solver = new GroundPhysicsSolver(config, 0.0, 0.0, 0.0, yawDeg);
        double yawRadians = Math.toRadians(yawDeg);
        if (speedMps > 0.0) {
            double forwardVelocity = speedMps * SECONDS_PER_TICK;
            solver.restore(new VehiclePhysicsState(0.0, 0.0, 0.0,
                    -Math.sin(yawRadians) * forwardVelocity, 0.0,
                    Math.cos(yawRadians) * forwardVelocity,
                    yawDeg, 0f, 0f, 1f, 1f, 0f, 100f, 100f, 100f, 100f,
                    true, true, false, 0f, 1f, 0f));
        }
        VehicleInput control = new VehicleInput(0, throttle, 0.0f, 0.0f, false);
        GroundMoveResolver.Result move = new GroundMoveResolver.Result();
        double maxY = 0.0;
        double minForward = speedMps;
        double maxNoseZ = Double.NEGATIVE_INFINITY;
        int damageTicks = 0;
        int blockedTicks = 0;

        for (int tick = 0; tick < ticks; tick++) {
            double impact = stepLong(solver, config, world, control, width, height, move);
            if (move.blocked) {
                blockedTicks++;
            }
            if (impact > 5.0) {
                damageTicks++;
            }
            maxY = Math.max(maxY, solver.y());
            minForward = Math.min(minForward,
                    (-Math.sin(yawRadians) * solver.vx()
                            + Math.cos(yawRadians) * solver.vz()) * 20.0);
            maxNoseZ = Math.max(maxNoseZ,
                    solver.z() + Math.cos(yawRadians) * bodyLength * 0.5);
        }
        return new LongOutcome(solver.z(), solver.x(), solver.y(), maxY, minForward,
                damageTicks, blockedTicks, maxNoseZ);
    }

    /** One runtime-equivalent long-body tick; returns the collision impact speed in m/s. */
    private static double stepLong(GroundPhysicsSolver solver, GroundPhysicsConfig config,
                                   BandedTestWorld world, VehicleInput control,
                                   float width, float height, GroundMoveResolver.Result move) {
        GroundTerrainSample sample = world.sample(solver, config);
        VehiclePhysicsInput input = new VehiclePhysicsInput(control, true, false, false,
                0.0, false, solver.yaw(), sample);
        double previousX = solver.x();
        double previousY = solver.y();
        double previousZ = solver.z();
        double previousVy = solver.vy();
        boolean wasOnGround = solver.onGround();

        solver.step(input);

        GroundMoveResolver.resolve(world, world, world, previousX, previousY, previousZ,
                solver.x(), solver.y(), solver.z(), width, height, config.stepHeight(),
                config.climbSpeed(), solver.yaw(), config.bodyLength(),
                wasOnGround, solver.onGround(), move);
        boolean positionDiffers = Math.abs(move.x - solver.x()) > 1.0E-9
                || Math.abs(move.y - solver.y()) > 1.0E-9
                || Math.abs(move.z - solver.z()) > 1.0E-9;
        if (move.moved || move.blocked || move.stepped || positionDiffers) {
            solver.resolveCollision(move.x, move.y, move.z,
                    move.blockedX ? 0.0 : 1.0, 1.0, move.blockedZ ? 0.0 : 1.0,
                    move.grounded);
        }
        double slam = SweptBlockCollision.verticalSlamMps(wasOnGround,
                solver.onGround() || move.grounded, previousVy);
        slam = GroundImpactRules.verticalSlamForDamage(true, config.stepHeight(), 0.0, slam);
        return SweptBlockCollision.impactSpeedMps(move.blocked, move.blockedSpeedMps, slam);
    }

    private static GroundPhysicsConfig withBodyLength(GroundPhysicsConfig d, float bodyLength) {
        return new GroundPhysicsConfig(d.profile(), d.stepHeight(), d.maxForwardSpeed(),
                d.maxReverseSpeed(), d.acceleration(), d.braking(), d.engineBraking(),
                d.handbrakeDecel(), d.turnRateMax(), d.turnRateHighSpeedFactor(),
                d.steeringSmoothing(), d.grip(), d.driftGrip(), d.driftYawGain(),
                d.surfaceFrictionSensitivity(), d.suspensionTravel(), d.suspensionStiffness(),
                d.suspensionDamping(), d.bodyPitchFactor(),
                d.bodyRollFactor(), d.massKg(), d.rollingResistance(), d.dragCoefficient(),
                d.steeringDeadzone(), d.climbSpeed(), d.wheelRadius(), d.wheelbase(),
                d.trackWidth(), d.maxPitchDeg(), d.maxRollDeg(), d.wheelPositions(),
                bodyLength, d.launchControlEnabled(), d.launchChargeSeconds(),
                d.launchSpeedRatio());
    }

    private record LongOutcome(double z, double x, double y, double maxY, double minForwardMps,
                               int damageTicks, int blockedTicks, double maxNoseZ) {
    }

    /** Runs the exact {@code VehicleRuntime} ground path at a preset full speed. */
    private static HighSpeedOutcome driveHighSpeed(GroundProfile profile, double speedMps,
                                                    float yawDeg, BandedTestWorld world, int ticks) {
        GroundPhysicsConfig config = GroundPhysicsConfig.defaultsFor(profile);
        GroundPhysicsSolver solver = new GroundPhysicsSolver(config, 0.0, 0.0, 0.0, yawDeg);
        double forwardVelocity = speedMps * SECONDS_PER_TICK;
        double yawRadians = Math.toRadians(yawDeg);
        solver.restore(new VehiclePhysicsState(0.0, 0.0, 0.0,
                -Math.sin(yawRadians) * forwardVelocity, 0.0,
                Math.cos(yawRadians) * forwardVelocity,
                yawDeg, 0f, 0f, 1f, 1f, 0f, 100f, 100f, 100f, 100f,
                true, true, false, 0f, 1f, 0f));
        VehicleInput control = new VehicleInput(0, 1.0f, 0.0f, 0.0f, false);
        GroundMoveResolver.Result move = new GroundMoveResolver.Result();
        double maxY = 0.0;
        double minForward = speedMps;
        int damageTicks = 0;
        int blockedTicks = 0;

        for (int tick = 0; tick < ticks; tick++) {
            GroundTerrainSample sample = world.sample(solver, config);
            VehiclePhysicsInput input = new VehiclePhysicsInput(control, true, false, false,
                    0.0, false, yawDeg, sample);
            double previousX = solver.x();
            double previousY = solver.y();
            double previousZ = solver.z();
            double previousVy = solver.vy();
            boolean wasOnGround = solver.onGround();

            solver.step(input);

            GroundMoveResolver.resolve(world, world, world, previousX, previousY, previousZ,
                    solver.x(), solver.y(), solver.z(), WIDTH, HEIGHT, config.stepHeight(),
                    config.climbSpeed(), wasOnGround, solver.onGround(), move);
            boolean positionDiffers = Math.abs(move.x - solver.x()) > 1.0E-9
                    || Math.abs(move.y - solver.y()) > 1.0E-9
                    || Math.abs(move.z - solver.z()) > 1.0E-9;
            if (move.moved || move.blocked || move.stepped || positionDiffers) {
                solver.resolveCollision(move.x, move.y, move.z,
                        move.blockedX ? 0.0 : 1.0, 1.0, move.blockedZ ? 0.0 : 1.0,
                        move.grounded);
            }
            double slam = SweptBlockCollision.verticalSlamMps(wasOnGround,
                    solver.onGround() || move.grounded, previousVy);
            slam = GroundImpactRules.verticalSlamForDamage(true, config.stepHeight(), 0.0, slam);
            double impact = SweptBlockCollision.impactSpeedMps(move.blocked,
                    move.blockedSpeedMps, slam);
            if (impact > 5.0) {
                damageTicks++;
            }
            if (move.blocked) {
                blockedTicks++;
            }
            maxY = Math.max(maxY, solver.y());
            double forward = (-Math.sin(yawRadians) * solver.vx()
                    + Math.cos(yawRadians) * solver.vz()) * 20.0;
            minForward = Math.min(minForward, forward);
        }
        return new HighSpeedOutcome(solver.z(), solver.y(), maxY, minForward,
                damageTicks, blockedTicks);
    }

    /**
     * P6-13: exact runtime-equivalent ground tick against a right-angle corner. The rotation
     * guard context, accepted-yaw write-back, safe-pose memory and frozen write-back all match
     * {@code VehicleRuntime}.
     */
    private static CornerOutcome driveCorner(GroundProfile profile, boolean reverse, boolean cave,
                                             int ticks) {
        GroundPhysicsConfig config = withBodyLength(
                GroundPhysicsConfig.defaultsFor(profile), CORNER_LENGTH);
        GroundPhysicsSolver solver = new GroundPhysicsSolver(config, CORNER_START_X, 0.0,
                CORNER_START_Z, 0.0f);
        CornerWorld world = new CornerWorld(cave);
        GroundMoveResolver.Result move = new GroundMoveResolver.Result();
        GroundMoveResolver.Context context = new GroundMoveResolver.Context();
        double safeX = solver.x();
        double safeZ = solver.z();
        float safeYaw = solver.yaw();
        boolean hasSafePose = false;
        double minY = Double.POSITIVE_INFINITY;
        double minX = Double.POSITIVE_INFINITY;
        double minZ = Double.POSITIVE_INFINITY;
        double maxEmbed = 0.0;
        double minCornerDistance = Double.POSITIVE_INFINITY;
        int approachTicks = ticks / 2;
        for (int tick = 0; tick < ticks; tick++) {
            float lateral = ((tick / 7) % 2 == 0) ? 1.0f : -1.0f;
            // Both modes first reverse into the corner; the second half either keeps reversing
            // while alternating A/D or switches to pure wheel wiggling while parked against it.
            boolean reversingNow = tick < approachTicks || reverse;
            VehicleInput control = reversingNow
                    ? new VehicleInput(0, -1.0f, lateral, 0.0f, false)
                    : new VehicleInput(0, 0.0f, lateral, 0.0f, false);
            GroundTerrainSample sample = world.sample(solver, config);
            VehiclePhysicsInput input = new VehiclePhysicsInput(control, true, false, false,
                    0.0, false, solver.yaw(), sample);
            double previousX = solver.x();
            double previousY = solver.y();
            double previousZ = solver.z();
            float previousYaw = solver.yaw();
            boolean wasOnGround = solver.onGround();
            solver.step(input);
            context.set(previousYaw, safeX, safeZ, safeYaw, hasSafePose);
            GroundMoveResolver.resolve(world, world, world,
                    previousX, previousY, previousZ, solver.x(), solver.y(), solver.z(),
                    CORNER_WIDTH, CORNER_HEIGHT, config.stepHeight(), config.climbSpeed(),
                    solver.yaw(), config.bodyLength(), context,
                    wasOnGround, solver.onGround(), move);
            if (Math.abs(move.yaw - solver.yaw()) > 1.0E-4f) {
                solver.setYaw(move.yaw);
            }
            if (move.safePose) {
                safeX = move.x;
                safeZ = move.z;
                safeYaw = move.yaw;
                hasSafePose = true;
            }
            boolean positionDiffers = Math.abs(move.x - solver.x()) > 1.0E-9
                    || Math.abs(move.y - solver.y()) > 1.0E-9
                    || Math.abs(move.z - solver.z()) > 1.0E-9;
            if (move.moved || move.blocked || move.stepped || move.frozen || positionDiffers) {
                solver.resolveCollision(move.x, move.y, move.z,
                        move.blockedX ? 0.0 : 1.0, 1.0, move.blockedZ ? 0.0 : 1.0,
                        move.grounded);
            }
            minY = Math.min(minY, solver.y());
            minX = Math.min(minX, solver.x());
            minZ = Math.min(minZ, solver.z());
            minCornerDistance = Math.min(minCornerDistance,
                    Math.hypot(solver.x(), solver.z()));
            maxEmbed = Math.max(maxEmbed, world.maxEmbed(solver));
        }
        return new CornerOutcome(minY, minX, minZ, maxEmbed, minCornerDistance);
    }

    private static final double SECONDS_PER_TICK = 0.05;

    private record HighSpeedOutcome(double z, double y, double maxY, double minForwardMps,
                                    int damageTicks, int blockedTicks) {
    }

    /** P6-13 corner run summary: lowest feet, closest corner approach and deepest embedding. */
    private record CornerOutcome(double minY, double minX, double minZ, double maxEmbed,
                                 double minCornerDistance) {
    }

    /** Banded terrain that can also produce a four-wheel terrain sample for the solver. */
    private interface BandedTestWorld extends SweptBlockCollision.SweepProbe,
            SweptBlockCollision.BlockProbe, GroundStepResolver.SupportSurfaceProbe {
        GroundTerrainSample sample(GroundPhysicsSolver solver, GroundPhysicsConfig config);
    }

    /**
     * Banded terrain for the full-speed tests: each z band of {@code bandWidth} blocks has the
     * authored collision top, and terrain beyond the last band returns to flat ground. Unlike
     * {@link LadderWorld} the last rung does not extend to the horizon, so a one-block-wide slab
     * is modelled literally.
     */
    private static final class BandedWorld implements BandedTestWorld {
        private static final double HALF_X = 32.0;
        private static final double END_Z = 240.0;
        private final double bandWidth;
        private final double startZ;
        private final double[] tops;

        private BandedWorld(double bandWidth, double startZ, double... tops) {
            this.bandWidth = Math.max(0.25, bandWidth);
            this.startZ = startZ;
            this.tops = tops == null ? new double[0] : tops.clone();
        }

        private int bandIndex(double z) {
            if (z < startZ || tops.length == 0) {
                return -1;
            }
            int index = (int) Math.floor((z - startZ) / bandWidth);
            return index >= 0 && index < tops.length ? index : -1;
        }

        private double heightAt(double z) {
            int index = bandIndex(z);
            return index < 0 ? 0.0 : tops[index];
        }

        private void bandRange(double minZ, double maxZ, int[] out) {
            double from = Math.max(minZ, startZ);
            double to = Math.min(maxZ, startZ + tops.length * bandWidth);
            if (to <= from || tops.length == 0) {
                out[0] = 1;
                out[1] = 0;
                return;
            }
            out[0] = Math.max(0, (int) Math.floor((from - startZ) / bandWidth));
            out[1] = Math.min(tops.length - 1,
                    (int) Math.floor((to - 1.0E-7 - startZ) / bandWidth));
        }

        private double maxTopIn(double minZ, double maxZ) {
            int[] range = new int[2];
            bandRange(minZ, maxZ, range);
            double best = 0.0;
            for (int index = range[0]; index <= range[1]; index++) {
                best = Math.max(best, tops[index]);
            }
            return best;
        }

        private boolean intersects(double minX, double minY, double minZ,
                                   double maxX, double maxY, double maxZ) {
            if (maxX <= -HALF_X || minX >= HALF_X || maxZ <= startZ || maxZ <= 0.0) {
                return false;
            }
            return maxY > 0.0 && minY < maxTopIn(minZ, Math.min(maxZ, END_Z));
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
            if (maxX <= -HALF_X || minX >= HALF_X) {
                return Double.NaN;
            }
            double best = Double.NEGATIVE_INFINITY;
            if (minZ < startZ && 0.0 >= minY && 0.0 <= maxY) {
                best = 0.0;
            }
            int[] range = new int[2];
            bandRange(Math.max(minZ, 0.0), Math.min(maxZ, END_Z), range);
            for (int index = range[0]; index <= range[1]; index++) {
                double top = tops[index];
                if (top >= minY && top <= maxY) {
                    best = Math.max(best, top);
                }
            }
            return best == Double.NEGATIVE_INFINITY ? Double.NaN : best;
        }

        @Override
        public GroundTerrainSample sample(GroundPhysicsSolver solver,
                                          GroundPhysicsConfig config) {
            double yaw = Math.toRadians(solver.yaw());
            double cos = Math.cos(yaw);
            double sin = Math.sin(yaw);
            List<GroundPhysicsConfig.WheelPosition> wheels = config.wheelPositions();
            double maxRise = config.stepHeight() + 0.05;
            float[] heights = new float[4];
            for (int index = 0; index < 4; index++) {
                GroundPhysicsConfig.WheelPosition wheel = wheels.get(index);
                double worldX = solver.x() + wheel.x() * cos - wheel.z() * sin;
                double worldZ = solver.z() + wheel.x() * sin + wheel.z() * cos;
                heights[index] = (float) columnTop(worldX, worldZ, solver.y(), maxRise);
            }
            return GroundTerrainSample.fourWheel(GroundTerrainSample.DEFAULT_SURFACE_FRICTION,
                    heights[0], heights[1], heights[2], heights[3], false);
        }

        private double columnTop(double worldX, double worldZ, double feetY, double maxRise) {
            if (worldX < -HALF_X || worldX >= HALF_X) {
                return 0.0;
            }
            double top = heightAt(worldZ);
            return top <= feetY + maxRise ? top : NO_SUPPORT_Y;
        }
    }

    /**
     * P6-12 batch 17: flat ground, a snow-layer band, then a solid wall. Models a snow layer or
     * carpet at the foot of a 1-2 block wall, the exact geometry that let the old low-step branch
     * sweep a full-speed body into the wall.
     */
    private static final class SnowWallWorld implements BandedTestWorld {
        private static final double HALF_X = 32.0;
        private final double snowStartZ;
        private final double wallStartZ;
        private final double snowTop;
        private final double wallTop;

        private SnowWallWorld(double snowStartZ, double wallStartZ, double snowTop,
                              double wallTop) {
            this.snowStartZ = snowStartZ;
            this.wallStartZ = wallStartZ;
            this.snowTop = snowTop;
            this.wallTop = wallTop;
        }

        private boolean intersects(double minX, double minY, double minZ,
                                   double maxX, double maxY, double maxZ) {
            if (maxX <= -HALF_X || minX >= HALF_X || maxY <= 0.0) {
                return false;
            }
            if (maxZ > wallStartZ && minY < wallTop) {
                return true;
            }
            return maxZ > snowStartZ && minZ < wallStartZ && minY < snowTop;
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
            if (maxX <= -HALF_X || minX >= HALF_X) {
                return Double.NaN;
            }
            double best = Double.NEGATIVE_INFINITY;
            if (minZ < snowStartZ && 0.0 >= minY && 0.0 <= maxY) {
                best = 0.0;
            }
            if (maxZ > snowStartZ && minZ < wallStartZ
                    && snowTop >= minY && snowTop <= maxY) {
                best = Math.max(best, snowTop);
            }
            if (maxZ > wallStartZ && wallTop >= minY && wallTop <= maxY) {
                best = Math.max(best, wallTop);
            }
            return best == Double.NEGATIVE_INFINITY ? Double.NaN : best;
        }

        @Override
        public GroundTerrainSample sample(GroundPhysicsSolver solver,
                                          GroundPhysicsConfig config) {
            double yaw = Math.toRadians(solver.yaw());
            double cos = Math.cos(yaw);
            double sin = Math.sin(yaw);
            List<GroundPhysicsConfig.WheelPosition> wheels = config.wheelPositions();
            double maxRise = config.stepHeight() + 0.05;
            float[] heights = new float[4];
            for (int index = 0; index < 4; index++) {
                GroundPhysicsConfig.WheelPosition wheel = wheels.get(index);
                double worldX = solver.x() + wheel.x() * cos - wheel.z() * sin;
                double worldZ = solver.z() + wheel.x() * sin + wheel.z() * cos;
                heights[index] = (float) columnTop(worldX, worldZ, solver.y(), maxRise);
            }
            return GroundTerrainSample.fourWheel(GroundTerrainSample.DEFAULT_SURFACE_FRICTION,
                    heights[0], heights[1], heights[2], heights[3], false);
        }

        private double columnTop(double worldX, double worldZ, double feetY, double maxRise) {
            if (worldX < -HALF_X || worldX >= HALF_X) {
                return 0.0;
            }
            double top = 0.0;
            if (worldZ >= wallStartZ) {
                top = wallTop;
            } else if (worldZ >= snowStartZ) {
                top = snowTop;
            }
            return top <= feetY + maxRise ? top : NO_SUPPORT_Y;
        }
    }

    /**
     * P6-13: a right-angle corner with solid walls in the {@code x < 0} and {@code z < 0}
     * half-spaces (top {@link #CORNER_WALL_TOP}) and a flat floor at y=0 elsewhere. When
     * {@code cave} is true, wheel columns that have entered the wall footprint report an air
     * pocket far below the floor, so a body that pierces the corner falls into the cave and the
     * regression test sees the descent.
     */
    private static final class CornerWorld implements BandedTestWorld {
        private final boolean cave;

        private CornerWorld(boolean cave) {
            this.cave = cave;
        }

        private boolean intersects(double minX, double minY, double minZ,
                                   double maxX, double maxY, double maxZ) {
            if (maxY <= 0.0 || minY >= CORNER_WALL_TOP) {
                return false;
            }
            return minX < 0.0 || minZ < 0.0;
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
            if (minX < 0.0 || minZ < 0.0) {
                if (CORNER_WALL_TOP >= minY && CORNER_WALL_TOP <= maxY) {
                    best = CORNER_WALL_TOP;
                }
            }
            if (maxX > 0.0 && maxZ > 0.0 && 0.0 >= minY && 0.0 <= maxY) {
                best = Math.max(best, 0.0);
            }
            return best == Double.NEGATIVE_INFINITY ? Double.NaN : best;
        }

        @Override
        public GroundTerrainSample sample(GroundPhysicsSolver solver,
                                          GroundPhysicsConfig config) {
            double yaw = Math.toRadians(solver.yaw());
            double cos = Math.cos(yaw);
            double sin = Math.sin(yaw);
            List<GroundPhysicsConfig.WheelPosition> wheels = config.wheelPositions();
            double maxRise = config.stepHeight() + 0.05;
            float[] heights = new float[4];
            for (int index = 0; index < 4; index++) {
                GroundPhysicsConfig.WheelPosition wheel = wheels.get(index);
                double worldX = solver.x() + wheel.x() * cos - wheel.z() * sin;
                double worldZ = solver.z() + wheel.x() * sin + wheel.z() * cos;
                heights[index] = (float) columnTop(worldX, worldZ, solver.y(), maxRise);
            }
            return GroundTerrainSample.fourWheel(GroundTerrainSample.DEFAULT_SURFACE_FRICTION,
                    heights[0], heights[1], heights[2], heights[3], false);
        }

        private double columnTop(double worldX, double worldZ, double feetY, double maxRise) {
            if (worldX < 0.0 || worldZ < 0.0) {
                if (cave) {
                    return CORNER_CAVE_FLOOR;
                }
                return CORNER_WALL_TOP <= feetY + maxRise ? CORNER_WALL_TOP : NO_SUPPORT_Y;
            }
            return 0.0 <= feetY + maxRise ? 0.0 : NO_SUPPORT_Y;
        }

        /** Deepest deflated sub-box intrusion past either corner wall face. */
        private double maxEmbed(GroundPhysicsSolver solver) {
            double half = GroundFootprint.halfWidth(CORNER_WIDTH);
            double boxMinY = solver.y() + SweptBlockCollision.BODY_LIFT;
            double boxMaxY = solver.y() + GroundFootprint.topOffset(CORNER_HEIGHT);
            if (boxMaxY <= 0.0 || boxMinY >= CORNER_WALL_TOP) {
                return 0.0;
            }
            int count = GroundFootprint.boxCount(CORNER_WIDTH, CORNER_LENGTH);
            double forwardX = GroundFootprint.forwardX(solver.yaw());
            double forwardZ = GroundFootprint.forwardZ(solver.yaw());
            double embed = 0.0;
            for (int index = 0; index < count; index++) {
                double offset = GroundFootprint.offset(index, count, CORNER_WIDTH,
                        CORNER_LENGTH);
                double boxX = solver.x() + forwardX * offset;
                double boxZ = solver.z() + forwardZ * offset;
                if (boxX - half < 0.0) {
                    embed = Math.max(embed, half - boxX);
                }
                if (boxZ - half < 0.0) {
                    embed = Math.max(embed, half - boxZ);
                }
            }
            return embed;
        }
    }

    /**
     * Banded solid terrain used by the continuous-ladder and drop tests. Every z band is a full
     * column from y=0 to its authored top; the last band extends to the platform end, which lets
     * the vehicle come to rest on the final rung. This models the live geometry (slab or full
     * block) by its actual collision top, never by the integer heightmap value.
     */
    private static final class LadderWorld implements SweptBlockCollision.SweepProbe,
            SweptBlockCollision.BlockProbe, GroundStepResolver.SupportSurfaceProbe {
        private final double bandWidth;
        private final double[] tops;

        private LadderWorld(double bandWidth, double... tops) {
            this.bandWidth = Math.max(0.25, bandWidth);
            this.tops = tops == null ? new double[0] : tops.clone();
        }

        private int bandIndex(double z) {
            if (z < PLATFORM_EDGE_Z || tops.length == 0) {
                return -1;
            }
            int index = (int) Math.floor((z - PLATFORM_EDGE_Z) / bandWidth);
            return Math.min(index, tops.length - 1);
        }

        private double heightAt(double z) {
            int index = bandIndex(z);
            return index < 0 ? 0.0 : tops[index];
        }

        private double maxTopIn(double minZ, double maxZ) {
            double best = 0.0;
            int first = bandIndex(minZ);
            int last = bandIndex(maxZ - 1.0E-7);
            if (first < 0) {
                first = 0;
            }
            if (tops.length > 0) {
                for (int index = Math.max(0, first);
                     index <= Math.min(Math.max(first, last), tops.length - 1); index++) {
                    best = Math.max(best, tops[index]);
                }
            }
            return best;
        }

        private boolean intersects(double minX, double minY, double minZ,
                                   double maxX, double maxY, double maxZ) {
            if (maxX <= -HALF_X || minX >= HALF_X || maxZ <= PLATFORM_EDGE_Z) {
                return false;
            }
            return maxY > 0.0 && minY < maxTopIn(minZ, maxZ);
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
            if (maxX <= -HALF_X || minX >= HALF_X) {
                return Double.NaN;
            }
            double best = Double.NEGATIVE_INFINITY;
            if (minZ < PLATFORM_EDGE_Z && 0.0 >= minY && 0.0 <= maxY) {
                best = 0.0;
            }
            int first = bandIndex(Math.max(minZ, PLATFORM_EDGE_Z));
            int last = bandIndex(maxZ - 1.0E-7);
            if (tops.length > 0) {
                for (int index = Math.max(0, first);
                     index <= Math.min(Math.max(first, last), tops.length - 1); index++) {
                    double top = tops[index];
                    if (top >= minY && top <= maxY) {
                        best = Math.max(best, top);
                    }
                }
            }
            return best == Double.NEGATIVE_INFINITY ? Double.NaN : best;
        }

        private GroundTerrainSample sample(GroundPhysicsSolver solver, GroundPhysicsConfig config) {
            double yaw = Math.toRadians(solver.yaw());
            double cos = Math.cos(yaw);
            double sin = Math.sin(yaw);
            List<GroundPhysicsConfig.WheelPosition> wheels = config.wheelPositions();
            double maxRise = config.stepHeight() + 0.05;
            float[] heights = new float[4];
            for (int index = 0; index < 4; index++) {
                GroundPhysicsConfig.WheelPosition wheel = wheels.get(index);
                double worldX = solver.x() + wheel.x() * cos - wheel.z() * sin;
                double worldZ = solver.z() + wheel.x() * sin + wheel.z() * cos;
                heights[index] = (float) columnTop(worldX, worldZ, solver.y(), maxRise);
            }
            return GroundTerrainSample.fourWheel(GroundTerrainSample.DEFAULT_SURFACE_FRICTION,
                    heights[0], heights[1], heights[2], heights[3], false);
        }

        private double columnTop(double worldX, double worldZ, double feetY, double maxRise) {
            if (worldX < -HALF_X || worldX >= HALF_X) {
                return 0.0;
            }
            double top = heightAt(worldZ);
            return top <= feetY + maxRise ? top : NO_SUPPORT_Y;
        }
    }
}