package dev.flymetothemcoo.core.physics;

/**
 * Immutable physics snapshot used for diagnostics, restore, and animation telemetry.
 *
 * <p>Velocities are blocks/tick, angles are degrees, and fuel/health use the same platform units as
 * {@code VehicleInstance}. {@code enginePower} is the smoothed engine power; {@code pressing*} are
 * the smoothed control feedback values consumed by BBAnimationVariables in Wave 3B.</p>
 */
public record VehiclePhysicsState(
        double x,
        double y,
        double z,
        double velocityX,
        double velocityY,
        double velocityZ,
        float yaw,
        float pitch,
        float roll,
        float enginePower,
        float engineTarget,
        float engineRotation,
        float fuel,
        float maxFuel,
        float health,
        float maxHealth,
        boolean onGround,
        boolean powered,
        boolean afterburnerActive,
        float pressingX,
        float pressingY,
        float pressingZ) {

    public double speedBlocksPerTick() {
        return Math.sqrt(velocityX * velocityX + velocityY * velocityY + velocityZ * velocityZ);
    }

    public double speedMetersPerSecond() {
        return speedBlocksPerTick() * 20.0;
    }
}