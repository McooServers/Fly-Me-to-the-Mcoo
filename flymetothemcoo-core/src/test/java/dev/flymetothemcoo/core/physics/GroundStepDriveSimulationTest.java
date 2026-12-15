package dev.flymetothemcoo.core.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
            double maxRise = config.stepHeight() + 0.6;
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

    /** Runs the exact {@code VehicleRuntime} ground path at a preset full speed. */
    private static HighSpeedOutcome driveHighSpeed(GroundProfile profile, double speedMps,
                                                    float yawDeg, BandedWorld world, int ticks) {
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
            if (move.moved) {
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

    private static final double SECONDS_PER_TICK = 0.05;

    private record HighSpeedOutcome(double z, double y, double maxY, double minForwardMps,
                                    int damageTicks, int blockedTicks) {
    }

    /**
     * Banded terrain for the full-speed tests: each z band of {@code bandWidth} blocks has the
     * authored collision top, and terrain beyond the last band returns to flat ground. Unlike
     * {@link LadderWorld} the last rung does not extend to the horizon, so a one-block-wide slab
     * is modelled literally.
     */
    private static final class BandedWorld implements SweptBlockCollision.SweepProbe,
            SweptBlockCollision.BlockProbe, GroundStepResolver.SupportSurfaceProbe {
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

        private GroundTerrainSample sample(GroundPhysicsSolver solver, GroundPhysicsConfig config) {
            double yaw = Math.toRadians(solver.yaw());
            double cos = Math.cos(yaw);
            double sin = Math.sin(yaw);
            List<GroundPhysicsConfig.WheelPosition> wheels = config.wheelPositions();
            double maxRise = config.stepHeight() + 0.6;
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
            double maxRise = config.stepHeight() + 0.6;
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