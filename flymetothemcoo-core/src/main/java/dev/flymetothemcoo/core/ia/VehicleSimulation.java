package dev.flymetothemcoo.core.ia;

import dev.flymetothemcoo.core.VehicleDefinition;
import dev.flymetothemcoo.core.VehicleInput;
import dev.flymetothemcoo.core.VehicleState;
import dev.flymetothemcoo.core.physics.AirPhysicsSolver;
import dev.flymetothemcoo.core.physics.VehiclePhysicsInput;

/**
 * Backwards-compatible PoC facade for the full {@link AirPhysicsSolver}.
 *
 * <p>The physics equations live exclusively in {@code core.physics.AirPhysicsSolver}; this class
 * keeps the original {@code VehicleSimulation} constructor and accessor surface so existing
 * callers/tests remain source-compatible while {@code VehicleRuntime} migrates to the strategy
 * interface. It always uses the {@code AIRPLANE} profile and a disabled afterburner.</p>
 */
public final class VehicleSimulation {
    private final AirPhysicsSolver solver;

    public VehicleSimulation(
            VehicleProperties properties,
            float fuelCapacity,
            float fuelConsumptionPerSec,
            boolean fuelEnabled,
            float maxHealth,
            float minDurability,
            double maxAltitudeY) {
        this.solver = new AirPhysicsSolver(properties,
                VehicleDefinition.FLIGHT_PROFILE_AIRPLANE,
                fuelCapacity, fuelConsumptionPerSec, fuelEnabled, maxHealth, minDurability,
                maxAltitudeY, 0.0, 0.0, 0.0, 0f, 0f, fuelCapacity, maxHealth,
                AfterburnerConfig.DISABLED);
    }

    public VehicleSimulation(
            VehicleProperties properties,
            float fuelCapacity,
            float fuelConsumptionPerSec,
            boolean fuelEnabled,
            float maxHealth,
            float minDurability,
            double maxAltitudeY,
            double x,
            double y,
            double z,
            float yaw,
            float pitch,
            float fuel,
            float health) {
        this.solver = new AirPhysicsSolver(properties,
                VehicleDefinition.FLIGHT_PROFILE_AIRPLANE,
                fuelCapacity, fuelConsumptionPerSec, fuelEnabled, maxHealth, minDurability,
                maxAltitudeY, x, y, z, yaw, pitch, fuel, health, AfterburnerConfig.DISABLED);
    }

    public void step(VehicleInput rawInput, boolean hasPilot, boolean inWater, double groundY) {
        step(rawInput, hasPilot, inWater, false, groundY);
    }

    public void step(VehicleInput rawInput, boolean hasPilot, boolean inWater, boolean inLava,
                     double groundY) {
        solver.step(new VehiclePhysicsInput(rawInput, hasPilot, inWater, inLava, groundY, false,
                solver.yaw()));
    }

    public boolean isPowered() {
        return solver.isPowered();
    }

    public void addFuel(float amount) {
        solver.addFuel(amount);
    }

    public void setFuel(float value) {
        solver.setFuel(value);
    }

    public void setHealth(float value) {
        solver.setHealth(value);
    }

    public void setPosition(double x, double y, double z) {
        solver.setPosition(x, y, z);
    }

    public void setMaxAltitudeY(double maxAltitudeY) {
        solver.setMaxAltitudeY(maxAltitudeY);
    }

    public void stop() {
        solver.stop();
    }

    public double x() {
        return solver.x();
    }

    public double y() {
        return solver.y();
    }

    public double z() {
        return solver.z();
    }

    public double vx() {
        return solver.vx();
    }

    public double vy() {
        return solver.vy();
    }

    public double vz() {
        return solver.vz();
    }

    public double speedBlocksPerTick() {
        return solver.speedBlocksPerTick();
    }

    public double speedMetersPerSecond() {
        return solver.speedMetersPerSecond();
    }

    public float yaw() {
        return solver.yaw();
    }

    public float pitch() {
        return solver.pitch();
    }

    public float roll() {
        return solver.roll();
    }

    public float enginePower() {
        return solver.enginePower();
    }

    public float engineTarget() {
        return solver.engineTarget();
    }

    public float engineRotation() {
        return solver.engineRotation();
    }

    public float pressingX() {
        return solver.pressingX();
    }

    public float pressingY() {
        return solver.pressingY();
    }

    public float pressingZ() {
        return solver.pressingZ();
    }

    public boolean onGround() {
        return solver.onGround();
    }

    public float fuel() {
        return solver.fuel();
    }

    public float maxFuel() {
        return solver.maxFuel();
    }

    public float health() {
        return solver.health();
    }

    public double maxAltitudeY() {
        return solver.maxAltitudeY();
    }

    public VehicleState snapshot() {
        return solver.snapshot();
    }

    /** Compatibility helper retained for old diagnostics; not used by the tick path. */
    public double[] forwardDirection() {
        double yawRadians = Math.toRadians(solver.yaw());
        double pitchRadians = Math.toRadians(solver.pitch());
        double cosPitch = Math.cos(pitchRadians);
        return new double[] {
                -Math.sin(yawRadians) * cosPitch,
                -Math.sin(pitchRadians),
                Math.cos(yawRadians) * cosPitch
        };
    }
}