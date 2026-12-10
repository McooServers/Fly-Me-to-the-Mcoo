package dev.flymetothemcoo.api;

/**
 * Read-only snapshot handed to an external flight-simulation mod once per client tick.
 *
 * <p>Positions are world coordinates, velocities are blocks/tick, and angles are degrees. The
 * platform never lets a provider write any of these values: a provider may only generate control
 * input through {@link VehicleInputSink}, and the server remains authoritative.</p>
 */
public record FlightSimContext(
        String definitionId,
        String instanceId,
        double x,
        double y,
        double z,
        double velocityX,
        double velocityY,
        double velocityZ,
        float yaw,
        float pitch,
        float roll,
        float fuel,
        float maxFuel,
        float health,
        float maxHealth,
        boolean onGround,
        float partialTick,
        boolean mouseFlightEnabled) {

    public float fuelRatio() {
        return maxFuel <= 0f ? 0f : Math.max(0f, Math.min(1f, fuel / maxFuel));
    }

    public float healthRatio() {
        return maxHealth <= 0f ? 0f : Math.max(0f, Math.min(1f, health / maxHealth));
    }
}