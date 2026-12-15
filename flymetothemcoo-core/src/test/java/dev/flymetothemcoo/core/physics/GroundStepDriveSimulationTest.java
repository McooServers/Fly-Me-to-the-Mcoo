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

    private record Outcome(double z, double y) {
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

            if (collision.outcome == SweptBlockCollision.OUTCOME_BLOCKED
                    && (collision.blockedX || collision.blockedZ)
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
}