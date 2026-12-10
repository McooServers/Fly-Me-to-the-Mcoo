package dev.flymetothemcoo.core.physics;

import dev.flymetothemcoo.core.VehicleState;
import dev.flymetothemcoo.core.VehicleType;

/**
 * Strategy contract for server-authoritative vehicle physics ({@code VEHICLE_PACK_SPEC.md} §9.1).
 *
 * <p>Implementations run on the server main thread only. The solver owns position, velocity,
 * attitude, fuel, and health; callers must never write those values directly. Selection is by
 * {@link VehicleType} followed by the definition's {@code flight_profile}; branching on a concrete
 * definition id is forbidden (Iron Rule 3).</p>
 */
public interface VehiclePhysicsSolver {
    VehicleType type();

    /** Advances one 50 ms server tick. Inputs are clamped internally. */
    void step(VehiclePhysicsInput input);

    VehiclePhysicsState state();

    void restore(VehiclePhysicsState saved);

    void setMaxAltitudeY(double maxAltitudeY);

    void setFuel(float fuel);

    void setHealth(float health);

    void addFuel(float amount);

    boolean isPowered();

    boolean afterburnerActive();

    /** Fuel consumed during the most recent {@link #step(VehiclePhysicsInput)}. */
    float lastTickFuelConsumed();

    /** Actual displacement during the most recent {@link #step(VehiclePhysicsInput)}, in blocks. */
    double lastTickDistanceMoved();

    double x();

    double y();

    double z();

    double vx();

    double vy();

    double vz();

    float yaw();

    float pitch();

    float roll();

    float enginePower();

    float engineTarget();

    float engineRotation();

    float pressingX();

    float pressingY();

    float pressingZ();

    boolean onGround();

    float fuel();

    float maxFuel();

    float health();

    float maxHealth();

    double maxAltitudeY();

    double speedBlocksPerTick();

    double speedMetersPerSecond();

    VehicleState snapshot();
}