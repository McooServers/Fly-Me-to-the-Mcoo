package dev.flymetothemcoo.core.physics;

import dev.flymetothemcoo.core.VehicleDefinition;
import dev.flymetothemcoo.core.VehicleInput;
import dev.flymetothemcoo.core.VehicleInstance;
import dev.flymetothemcoo.core.VehicleState;
import dev.flymetothemcoo.core.VehicleType;
import dev.flymetothemcoo.core.ia.AfterburnerConfig;
import dev.flymetothemcoo.core.ia.InterpolatedFloat;
import dev.flymetothemcoo.core.ia.VehicleProperties;
import dev.flymetothemcoo.core.ia.VehicleStat;

/**
 * Phase 6 placeholder for {@link VehicleType#GROUND} ({@code VEHICLE_PACK_SPEC.md} §9.3).
 *
 * <p>It deliberately implements no lift, glide, wind, or vertical thrust: the vehicle stays on the
 * sampled terrain surface, applies {@code groundFriction}/{@code horizontalDecay}, allows gentle
 * forward/reverse push from {@code pushSpeed}, and respects fuel/health/max altitude. Phase 6 will
 * replace it with the full minecart-backed ground solver without touching the factory or runtime.</p>
 */
public final class GroundPlaceholderSolver implements VehiclePhysicsSolver {
    private static final float ENGINE_REACTION_SPEED = 20.0f;
    private static final float MIN_ACCELERATION = 0.05f;
    private static final float MAX_PITCH_DEGREES = 75.0f;
    private static final float TICKS_PER_SECOND = 20.0f;
    private static final float ENGINE_ACCELERATION_STEP = 0.1f;
    private static final float REVERSE_THROTTLE_SCALE = 0.5f;

    private final VehicleProperties properties;
    private final float fuelCapacity;
    private final float fuelConsumptionPerSecond;
    private final boolean fuelEnabled;
    private final float maxHealth;
    private final float minDurability;
    private final AfterburnerConfig afterburner;

    private double maxAltitudeY;
    private double x;
    private double y;
    private double z;
    private double velocityX;
    private double velocityZ;
    private float yaw;
    private float pitch;

    private float fuel;
    private float health;
    private float engineTarget;
    private boolean afterburnerActive;
    private float lastTickFuelConsumed;
    private double lastTickDistanceMoved;

    private final InterpolatedFloat enginePower = new InterpolatedFloat(20.0f);
    private final InterpolatedFloat engineRotation = new InterpolatedFloat(5.0f);
    private final InterpolatedFloat pressingX = new InterpolatedFloat(10.0f);
    private final InterpolatedFloat pressingY = new InterpolatedFloat(10.0f);
    private final InterpolatedFloat pressingZ = new InterpolatedFloat(10.0f);

    public GroundPlaceholderSolver(VehicleDefinition definition, VehicleInstance instance) {
        this(definition.iaProperties(), definition.fuelCapacity(), definition.fuelConsumption(),
                definition.fuelEnabled(), definition.maxHealth(), definition.minDurability(),
                definition.maxAltitudeY(), instance.x(), instance.y(), instance.z(), instance.yaw(),
                instance.pitch(), instance.fuel(), instance.health(),
                definition.afterburner());
    }

    public GroundPlaceholderSolver(VehicleProperties properties, float fuelCapacity,
                                   float fuelConsumptionPerSecond, boolean fuelEnabled, float maxHealth,
                                   float minDurability, double maxAltitudeY, double x, double y, double z,
                                   float yaw, float pitch, float fuel, float health,
                                   AfterburnerConfig afterburner) {
        this.properties = properties == null ? new VehicleProperties(null) : properties;
        this.fuelCapacity = Math.max(1.0f, fuelCapacity);
        this.fuelConsumptionPerSecond = Math.max(0.0f, fuelConsumptionPerSecond);
        this.fuelEnabled = fuelEnabled;
        this.maxHealth = Math.max(1.0f, maxHealth);
        this.minDurability = Math.min(this.maxHealth, Math.max(0.0f, minDurability));
        this.afterburner = afterburner == null ? AfterburnerConfig.DISABLED : afterburner;
        this.maxAltitudeY = maxAltitudeY;
        this.x = x;
        this.y = y;
        this.z = z;
        this.yaw = wrapDegrees(yaw);
        this.pitch = clamp(pitch, -MAX_PITCH_DEGREES, MAX_PITCH_DEGREES);
        this.fuel = clamp(fuel, 0f, this.fuelCapacity);
        this.health = clamp(health, 0f, this.maxHealth);
    }

    @Override
    public VehicleType type() {
        return VehicleType.GROUND;
    }

    @Override
    public void step(VehiclePhysicsInput input) {
        lastTickFuelConsumed = 0f;
        lastTickDistanceMoved = 0.0;

        VehicleInput control = input.control() == null ? VehicleInput.idle(0) : input.control();
        float throttle = clamp(control.throttle(), -1f, 1f);
        float steer = clamp(control.steer(), -1f, 1f);
        boolean hasControl = input.hasControl() && !control.advanced();
        double groundY = Double.isFinite(input.groundY()) ? input.groundY() : y;

        boolean powered = isPowered();
        if (!hasControl || !powered) {
            engineTarget = 0f;
        }
        float acceleration = Math.max(MIN_ACCELERATION, properties.get(VehicleStat.ACCELERATION));
        enginePower.setSteps(ENGINE_REACTION_SPEED / acceleration);
        enginePower.update(engineTarget);
        float effectivePower = powered ? enginePower.getSmooth() : 0f;
        engineRotation.update((engineRotation.getValue() + effectivePower) % 1000f);

        afterburnerActive = afterburner.enabled() && input.afterburnerActive() && powered
                && effectivePower > 0f;
        float speedMultiplier = afterburnerActive ? afterburner.speedMultiplier() : 1f;
        float fuelMultiplier = afterburnerActive ? afterburner.fuelMultiplier() : 1f;

        if (hasControl && powered && throttle != 0f) {
            engineTarget = clamp(engineTarget + ENGINE_ACCELERATION_STEP * Math.abs(throttle), 0f, 1f);
        }
        if (fuelEnabled && powered && engineTarget > 0f && throttle != 0f) {
            float burnPerTick = engineTarget * (fuelConsumptionPerSecond / TICKS_PER_SECOND)
                    * properties.get(VehicleStat.FUEL) * fuelMultiplier;
            float before = fuel;
            fuel = Math.max(0f, fuel - burnPerTick);
            lastTickFuelConsumed = before - fuel;
        }

        if (hasControl) {
            yaw = wrapDegrees(yaw - properties.get(VehicleStat.YAW_SPEED) * clamp(steer, -1f, 1f));
            float brakeStrength = Math.max(0f, -throttle);
            if (control.brake()) {
                brakeStrength = 1f;
            }
            if (brakeStrength > 0f) {
                velocityX *= 1f + brakeStrength * (properties.get(VehicleStat.BRAKE_FACTOR) - 1f);
                velocityZ *= 1f + brakeStrength * (properties.get(VehicleStat.BRAKE_FACTOR) - 1f);
            }
            float direction = throttle > 0f ? 1f : (throttle < 0f ? -REVERSE_THROTTLE_SCALE : 0f);
            float thrust = properties.get(VehicleStat.PUSH_SPEED) * engineTarget * direction
                    * speedMultiplier;
            float yawRadians = (float) Math.toRadians(yaw);
            velocityX += -Math.sin(yawRadians) * thrust;
            velocityZ += Math.cos(yawRadians) * thrust;
        }

        float decay = Math.max(0f, Math.min(1f,
                properties.get(VehicleStat.GROUND_FRICTION)
                        * properties.get(VehicleStat.HORIZONTAL_DECAY)));
        double previousX = x;
        double previousZ = z;
        velocityX *= decay;
        velocityZ *= decay;

        y = Math.min(groundY, maxAltitudeY);
        x += velocityX;
        z += velocityZ;
        lastTickDistanceMoved = Math.sqrt(
                (x - previousX) * (x - previousX) + (z - previousZ) * (z - previousZ));

        if (hasControl) {
            pressingX.update(steer);
            pressingY.update(throttle);
            pressingZ.update(clamp(control.pitch(), -1f, 1f));
        } else {
            pressingX.update(0f);
            pressingY.update(0f);
            pressingZ.update(0f);
        }
    }

    @Override
    public VehiclePhysicsState state() {
        return new VehiclePhysicsState(x, y, z, velocityX, 0.0, velocityZ, yaw, pitch, 0f,
                enginePower.getSmooth(), engineTarget, engineRotation.getValue(), fuel, fuelCapacity,
                health, maxHealth, true, isPowered(), afterburnerActive,
                pressingX.getSmooth(), pressingY.getSmooth(), pressingZ.getSmooth());
    }

    @Override
    public void restore(VehiclePhysicsState saved) {
        if (saved == null) {
            return;
        }
        x = saved.x();
        y = saved.y();
        z = saved.z();
        velocityX = saved.velocityX();
        velocityZ = saved.velocityZ();
        yaw = wrapDegrees(saved.yaw());
        pitch = clamp(saved.pitch(), -MAX_PITCH_DEGREES, MAX_PITCH_DEGREES);
        fuel = clamp(saved.fuel(), 0f, fuelCapacity);
        health = clamp(saved.health(), 0f, maxHealth);
        engineTarget = clamp(saved.engineTarget(), 0f, 1f);
        enginePower.reset(saved.enginePower());
        engineRotation.reset(saved.engineRotation());
        pressingX.reset(saved.pressingX());
        pressingY.reset(saved.pressingY());
        pressingZ.reset(saved.pressingZ());
    }

    @Override
    public void setMaxAltitudeY(double maxAltitudeY) {
        this.maxAltitudeY = maxAltitudeY;
    }

    @Override
    public void setFuel(float fuel) {
        this.fuel = clamp(fuel, 0f, fuelCapacity);
    }

    @Override
    public void setHealth(float health) {
        this.health = clamp(health, 0f, maxHealth);
    }

    @Override
    public void addFuel(float amount) {
        if (amount > 0f) {
            fuel = Math.min(fuelCapacity, fuel + amount);
        }
    }

    @Override
    public void resolveCollision(double resolvedX, double resolvedY, double resolvedZ,
                                 double dampVx, double dampVy, double dampVz, boolean grounded) {
        if (!Double.isFinite(resolvedX) || !Double.isFinite(resolvedY)
                || !Double.isFinite(resolvedZ)) {
            return;
        }
        x = resolvedX;
        y = resolvedY;
        z = resolvedZ;
        velocityX *= clamp((float) dampVx, 0f, 1f);
        velocityZ *= clamp((float) dampVz, 0f, 1f);
    }

    @Override
    public float applyDamage(float amount) {
        if (!Float.isFinite(amount) || amount <= 0f) {
            return 0f;
        }
        float before = health;
        health = Math.max(minDurability, health - amount);
        return before - health;
    }

    @Override
    public boolean isPowered() {
        boolean healthOk = minDurability <= 0f ? health > 0f : health > minDurability;
        return healthOk && (!fuelEnabled || fuel > 0f);
    }

    @Override
    public boolean afterburnerActive() {
        return afterburnerActive;
    }

    @Override
    public float lastTickFuelConsumed() {
        return lastTickFuelConsumed;
    }

    @Override
    public double lastTickDistanceMoved() {
        return lastTickDistanceMoved;
    }

    @Override
    public double x() {
        return x;
    }

    @Override
    public double y() {
        return y;
    }

    @Override
    public double z() {
        return z;
    }

    @Override
    public double vx() {
        return velocityX;
    }

    @Override
    public double vy() {
        return 0.0;
    }

    @Override
    public double vz() {
        return velocityZ;
    }

    @Override
    public float yaw() {
        return yaw;
    }

    @Override
    public float pitch() {
        return pitch;
    }

    @Override
    public float roll() {
        return 0f;
    }

    @Override
    public float enginePower() {
        return enginePower.getSmooth();
    }

    @Override
    public float engineTarget() {
        return engineTarget;
    }

    @Override
    public float engineRotation() {
        return engineRotation.getValue();
    }

    @Override
    public float pressingX() {
        return pressingX.getSmooth();
    }

    @Override
    public float pressingY() {
        return pressingY.getSmooth();
    }

    @Override
    public float pressingZ() {
        return pressingZ.getSmooth();
    }

    @Override
    public boolean onGround() {
        return true;
    }

    @Override
    public float fuel() {
        return fuel;
    }

    @Override
    public float maxFuel() {
        return fuelCapacity;
    }

    @Override
    public float health() {
        return health;
    }

    @Override
    public float maxHealth() {
        return maxHealth;
    }

    @Override
    public double maxAltitudeY() {
        return maxAltitudeY;
    }

    @Override
    public double speedBlocksPerTick() {
        return Math.sqrt(velocityX * velocityX + velocityZ * velocityZ);
    }

    @Override
    public double speedMetersPerSecond() {
        return speedBlocksPerTick() * 20.0;
    }

    @Override
    public VehicleState snapshot() {
        return new VehicleState(x, y, z, yaw, pitch, 0f, speedMetersPerSecond(), fuel, health,
                fuelCapacity, maxHealth, isPowered());
    }

    private static float clamp(float value, float min, float max) {
        if (!Float.isFinite(value)) {
            return min;
        }
        return Math.max(min, Math.min(max, value));
    }

    private static float wrapDegrees(float value) {
        if (!Float.isFinite(value)) {
            return 0f;
        }
        float wrapped = value % 360.0f;
        if (wrapped >= 180.0f) {
            wrapped -= 360.0f;
        }
        if (wrapped < -180.0f) {
            wrapped += 360.0f;
        }
        return wrapped;
    }
}
