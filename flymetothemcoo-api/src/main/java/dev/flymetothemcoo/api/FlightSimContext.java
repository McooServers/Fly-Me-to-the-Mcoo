package dev.flymetothemcoo.api;

/**
 * Read-only snapshot handed to an external flight-simulation mod once per client tick.
 *
 * <p>Positions are world coordinates, velocities are blocks/tick, and angles are degrees. The
 * platform never lets a provider write any of these values: a provider may only generate control
 * input through {@link VehicleInputSink}, and the server remains authoritative.</p>
 *
 * @param definitionId vehicle definition identifier
 * @param instanceId server-issued vehicle UUID string
 * @param x world X
 * @param y world Y
 * @param z world Z
 * @param velocityX X velocity in blocks per tick
 * @param velocityY Y velocity in blocks per tick
 * @param velocityZ Z velocity in blocks per tick
 * @param yaw heading in degrees, positive to the right
 * @param pitch pitch in degrees, positive nose down
 * @param roll bank in degrees, positive right wing down
 * @param fuel current fuel
 * @param maxFuel fuel capacity
 * @param health current durability
 * @param maxHealth maximum durability
 * @param onGround whether the vehicle is grounded
 * @param partialTick interpolation fraction
 * @param mouseFlightEnabled effective MouseFlight state before this sample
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

    /** {@return the remaining fuel fraction, or zero without a capacity} */
    public float fuelRatio() {
        return maxFuel <= 0f ? 0f : Math.max(0f, Math.min(1f, fuel / maxFuel));
    }

    /** {@return the remaining durability fraction, or zero without a maximum} */
    public float healthRatio() {
        return maxHealth <= 0f ? 0f : Math.max(0f, Math.min(1f, health / maxHealth));
    }
}
