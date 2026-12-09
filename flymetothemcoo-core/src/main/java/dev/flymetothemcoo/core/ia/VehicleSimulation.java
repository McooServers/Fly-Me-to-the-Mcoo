package dev.flymetothemcoo.core.ia;

import dev.flymetothemcoo.core.VehicleInput;
import dev.flymetothemcoo.core.VehicleState;

/**
 * Sidecar authoritative flight controller ported directly from ImmersiveAircraft 26.2
 * ({@code VehicleEntity}, {@code InventoryVehicleEntity}, {@code EngineVehicle},
 * {@code AircraftEntity}, {@code AirplaneEntity}, GPL-3.0).
 *
 * <p>Units match IA/MC native per-tick units (1 tick = 1/20s, velocity in blocks/tick).
 */
public final class VehicleSimulation {
    private static final float ENGINE_THRUST_SCALE = 1.25f;
    private static final float ENGINE_SPEED_TO_MAX_SPEED = 500.0f;
    private static final float BASE_GRAVITY = -0.04f;
    private static final float WIND_CLEAR_WEATHER = 0.015f;
    private static final float MAX_PITCH_DEGREES = 75.0f;

    private final VehicleProperties properties;
    private final float fuelCapacity;
    private final float fuelConsumptionPerSec;
    private final boolean fuelEnabled;
    private final float maxHealth;
    private final float minDurability;
    private double maxAltitudeY;

    private double x;
    private double y;
    private double z;
    private double velocityX;
    private double velocityY;
    private double velocityZ;

    private float yaw;
    private float pitch;
    private float roll;
    private float prevRoll;

    private double lastY;
    private boolean lastYInitialized;
    private boolean onGround = true;
    private float inWaterLevel;

    private float engineTarget;
    private final InterpolatedFloat enginePower = new InterpolatedFloat(20.0f);
    private final InterpolatedFloat engineRotation = new InterpolatedFloat(5.0f);
    private final InterpolatedFloat pressingInterpolatedX = new InterpolatedFloat(10.0f);
    private final InterpolatedFloat pressingInterpolatedY = new InterpolatedFloat(10.0f);
    private final InterpolatedFloat pressingInterpolatedZ = new InterpolatedFloat(10.0f);

    private float fuel;
    private float health;
    private int tickCount;

    public VehicleSimulation(
            VehicleProperties properties,
            float fuelCapacity,
            float fuelConsumptionPerSec,
            boolean fuelEnabled,
            float maxHealth,
            float minDurability,
            double maxAltitudeY) {
        this.properties = properties;
        this.fuelCapacity = Math.max(1.0f, fuelCapacity);
        this.fuelConsumptionPerSec = Math.max(0.0f, fuelConsumptionPerSec);
        this.fuelEnabled = fuelEnabled;
        this.maxHealth = Math.max(1.0f, maxHealth);
        this.minDurability = Math.max(0.0f, minDurability);
        this.maxAltitudeY = maxAltitudeY;
        this.fuel = this.fuelCapacity;
        this.health = this.maxHealth;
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
        this(properties, fuelCapacity, fuelConsumptionPerSec, fuelEnabled, maxHealth, minDurability, maxAltitudeY);
        this.x = x;
        this.y = y;
        this.z = z;
        this.yaw = wrapDegrees(yaw);
        this.pitch = clamp(pitch, -MAX_PITCH_DEGREES, MAX_PITCH_DEGREES);
        this.fuel = clamp(fuel, 0f, this.fuelCapacity);
        this.health = clamp(health, 0f, this.maxHealth);
        this.lastY = y;
        this.lastYInitialized = true;
    }

    /**
     * Advances one 50 ms server tick.
     *
     * @param rawInput pilot control sample (throttle/steer/pitch/brake)
     * @param hasPilot whether the owner pilot is currently riding
     * @param inWater whether the proxy entity is in water
     * @param groundY terrain floor height directly beneath the proxy
     */
    public void step(VehicleInput rawInput, boolean hasPilot, boolean inWater, double groundY) {
        VehicleInput input = rawInput == null ? VehicleInput.idle(0) : rawInput.clamped();

        // 1. Roll interpolation & NaN guard (AircraftEntity.tick)
        prevRoll = roll;
        if (onGround) {
            roll *= 0.9f;
        } else {
            roll = -pressingInterpolatedX.getSmooth() * properties.get(VehicleStat.ROLL_FACTOR) * (1.0f - inWaterLevel);
        }

        if (!Double.isFinite(velocityX) || !Double.isFinite(velocityY) || !Double.isFinite(velocityZ)) {
            velocityX = 0.0;
            velocityY = 0.0;
            velocityZ = 0.0;
        }

        if (inWater) {
            inWaterLevel = Math.min(1.0f, inWaterLevel + 0.05f);
        } else {
            inWaterLevel = Math.max(0.0f, inWaterLevel - 0.05f);
        }

        // 2. Engine power, rotation & fuel consumption (EngineVehicle.tick)
        boolean powered = isPowered();
        if (!hasPilot || !powered) {
            engineTarget = 0.0f;
        }
        float accel = Math.max(0.05f, properties.get(VehicleStat.ACCELERATION));
        enginePower.setSteps(20.0f / accel);
        enginePower.update(engineTarget * (inWater ? 0.1f : 1.0f));
        float effectivePower = powered ? enginePower.getSmooth() : 0.0f;
        engineRotation.update((engineRotation.getValue() + effectivePower) % 1000.0f);

        if (fuelEnabled && powered && engineTarget > 0.0f) {
            float burnPerTick = engineTarget * (fuelConsumptionPerSec / 20.0f) * properties.get(VehicleStat.FUEL);
            fuel = Math.max(0.0f, fuel - burnPerTick);
        }

        // 3. Velocity, glide, lift, friction & wind (AircraftEntity + AirplaneEntity + InventoryVehicleEntity)
        updateVelocity(inWater);

        // 4. Pilot controller (AircraftEntity + AirplaneEntity)
        if (hasPilot) {
            updateController(input, powered, effectivePower);
        }

        // 5. Absolute Y ceiling (D17)
        if (y > maxAltitudeY - 1.0 && velocityY > 0.0) {
            velocityY *= Math.max(0.0, maxAltitudeY - y);
        }

        x += velocityX;
        y += velocityY;
        z += velocityZ;

        if (y >= maxAltitudeY) {
            y = maxAltitudeY;
            if (velocityY > 0.0) {
                velocityY = 0.0;
            }
            if (pitch < 0.0f) {
                pitch *= 0.85f;
            }
        }

        // 6. Ground clamp (matches MC verticalCollisionBelow semantics)
        if (y <= groundY) {
            y = groundY;
            if (velocityY < 0.0) {
                velocityY = 0.0;
            }
            onGround = true;
        } else {
            onGround = false;
        }

        // 7. Smooth input feedback for next tick & animations
        if (hasPilot) {
            pressingInterpolatedX.update(input.steer());
            pressingInterpolatedY.update(input.throttle());
            pressingInterpolatedZ.update(input.pitch());
        } else {
            pressingInterpolatedX.update(0.0f);
            pressingInterpolatedY.update(0.0f);
            pressingInterpolatedZ.update(0.0f);
        }

        tickCount++;
    }

    private void updateVelocity(boolean inWater) {
        double[] forward = forwardDirection();

        // Glide bonus from altitude loss (AircraftEntity + AirplaneEntity)
        double diff = lastY - y;
        if (lastYInitialized && properties.get(VehicleStat.GLIDE_FACTOR) > 0.0f && diff != 0.0) {
            double gravity = computeVehicleGravity(forward);
            double limit = Math.max(0.0, -gravity) * Math.abs(forward[1]);
            double rawGlide = diff * properties.get(VehicleStat.GLIDE_FACTOR) * (1.0 - Math.abs(forward[1]));
            double glide = Math.max(-limit, Math.min(limit, rawGlide));
            velocityX += forward[0] * glide;
            velocityY += forward[1] * glide;
            velocityZ += forward[2] * glide;
        }
        lastY = y;
        lastYInitialized = true;

        // Convert power / lift redirection
        double speed = speedBlocksPerTick();
        if (speed > 1.0E-7) {
            double nx = velocityX / speed;
            double ny = velocityY / speed;
            double nz = velocityZ / speed;
            double dragAlign = Math.abs(forward[0] * nx + forward[1] * ny + forward[2] * nz);
            float liftFactor = (float) (properties.get(VehicleStat.LIFT) * liftEfficiency(forward, 1.0));
            double lx = nx + (forward[0] - nx) * liftFactor;
            double ly = ny + (forward[1] - ny) * liftFactor;
            double lz = nz + (forward[2] - nz) * liftFactor;
            float friction = properties.get(VehicleStat.FRICTION);
            double scale = speed * (dragAlign * friction + (1.0 - friction));
            velocityX = lx * scale;
            velocityY = ly * scale;
            velocityZ = lz * scale;
        }

        // Friction & gravity (InventoryVehicleEntity.applyFriction)
        float decay = 1.0f - properties.get(VehicleStat.FRICTION);
        float gravity = computeVehicleGravity(forward);
        if (inWater) {
            gravity *= 0.25f;
            decay = properties.get(VehicleStat.WATER_FRICTION);
        } else if (onGround) {
            decay = computeGroundDecay(gravity);
        }

        float hd = properties.get(VehicleStat.HORIZONTAL_DECAY);
        float vd = properties.get(VehicleStat.VERTICAL_DECAY);
        velocityX = velocityX * decay * hd;
        velocityY = velocityY * decay * vd + gravity;
        velocityZ = velocityZ * decay * hd;

        float rf = decay * properties.get(VehicleStat.ROTATION_DECAY);
        pressingInterpolatedX.decay(0.0f, 1.0f - rf);
        pressingInterpolatedZ.decay(0.0f, 1.0f - rf);

        if (onGround) {
            float groundPitch = properties.get(VehicleStat.GROUND_PITCH);
            pitch = clamp((pitch + groundPitch) * 0.9f - groundPitch, -MAX_PITCH_DEGREES, MAX_PITCH_DEGREES);
        } else if (!inWater) {
            float wind = (float) ((WIND_CLEAR_WEATHER + speedBlocksPerTick()) * properties.get(VehicleStat.WIND));
            float mass = Math.max(0.1f, properties.get(VehicleStat.MASS));
            float windX = (float) (cosNoise(tickCount / 20.0 / mass, 5) * wind);
            float windZ = (float) (cosNoise(tickCount / 21.0 / mass, 5) * wind);
            pitch = clamp(pitch + windX, -MAX_PITCH_DEGREES, MAX_PITCH_DEGREES);
            yaw = wrapDegrees(yaw + windZ);
            float offsetStrength = 0.005f;
            velocityX += windX * offsetStrength;
            velocityZ += windZ * offsetStrength;
        }
    }

    private void updateController(VehicleInput input, boolean powered, float effectivePower) {
        yaw = wrapDegrees(yaw - properties.get(VehicleStat.YAW_SPEED) * pressingInterpolatedX.getSmooth());
        if (!onGround) {
            pitch = clamp(pitch + properties.get(VehicleStat.PITCH_SPEED) * pressingInterpolatedZ.getSmooth(),
                    -MAX_PITCH_DEGREES, MAX_PITCH_DEGREES);
        }
        pitch *= (1.0f - properties.getAdditive(VehicleStat.STABILIZER));

        float movementY = input.throttle();
        float brake = Math.max(0.0f, -movementY);
        if (input.brake()) {
            brake = 1.0f;
        }
        if (powered && movementY != 0.0f) {
            engineTarget = clamp(engineTarget + 0.1f * movementY, 0.0f, 1.0f);
        }
        if (brake > 0.0f) {
            float brakeScale = 1.0f + brake * (properties.get(VehicleStat.BRAKE_FACTOR) - 1.0f);
            velocityX *= brakeScale;
            velocityY *= brakeScale;
            velocityZ *= brakeScale;
        }

        double[] forward = forwardDirection();
        float engineSpeed = properties.get(VehicleStat.ENGINE_SPEED);
        float thrust = (float) (Math.pow(effectivePower, 2.0) * engineSpeed * ENGINE_THRUST_SCALE);
        float maxSpeed = engineSpeed * ENGINE_SPEED_TO_MAX_SPEED;
        if (maxSpeed > 0.0f) {
            double forwardSpeed = Math.max(0.0,
                    velocityX * forward[0] + velocityY * forward[1] + velocityZ * forward[2]) * 20.0;
            double ratio = Math.max(0.0, Math.min(1.0, (1.0 - forwardSpeed / maxSpeed) / 0.25));
            thrust *= (float) ratio;
        }
        if (onGround) {
            thrust *= 0.75f;
        }
        if (onGround && engineTarget < 1.0f) {
            double speed = speedBlocksPerTick();
            thrust = properties.get(VehicleStat.PUSH_SPEED) / (1.0f + (float) speed * 5.0f)
                    * pressingInterpolatedZ.getSmooth() * (1.0f - effectivePower);
        }

        velocityX += forward[0] * thrust;
        velocityY += forward[1] * thrust;
        velocityZ += forward[2] * thrust;
    }

    private float computeVehicleGravity(double[] forward) {
        double lift = liftEfficiency(forward, 1.0 - Math.abs(forward[1]));
        return (float) ((1.0 - lift) * BASE_GRAVITY);
    }

    private double liftEfficiency(double[] forward, double speedFactor) {
        double speed = speedBlocksPerTick();
        if (speed <= 1.0E-7) {
            return 0.0;
        }
        double dot = forward[0] * velocityX + forward[1] * velocityY + forward[2] * velocityZ;
        double forwardSpeed = Math.max(0.0, dot);
        double alignment = Math.max(0.0, Math.min(1.0, dot / speed));
        return Math.min(1.0, forwardSpeed * properties.get(VehicleStat.LIFT) * 10.0 * speedFactor) * alignment;
    }

    private float computeGroundDecay(float gravity) {
        float gNorm = Math.max(0.0f, Math.min(1.0f, gravity / -0.04f));
        float upgrade = Math.min(1.0f, properties.get(VehicleStat.ACCELERATION) * 0.5f);
        return (properties.get(VehicleStat.GROUND_FRICTION) * gNorm + (1.0f - gNorm)) * (1.0f - upgrade) + upgrade;
    }

    /**
     * Exact match of IA {@code VehicleEntity.getForwardDirection()} via {@code getVehicleNormalTransform()}.
     */
    public double[] forwardDirection() {
        double yawRad = Math.toRadians(yaw);
        double pitchRad = Math.toRadians(pitch);
        double cosPitch = Math.cos(pitchRad);
        return new double[] {
                -Math.sin(yawRad) * cosPitch,
                -Math.sin(pitchRad),
                Math.cos(yawRad) * cosPitch
        };
    }

    private static double cosNoise(double time, int layers) {
        double value = 0.0;
        for (int i = 0; i < layers; i++) {
            value += Math.cos(time);
            time *= 1.3;
        }
        return value;
    }

    public boolean isPowered() {
        boolean healthOk = minDurability <= 0f ? health > 0f : health > minDurability;
        return healthOk && (!fuelEnabled || fuel > 0f);
    }

    public void addFuel(float amount) {
        if (amount > 0f) {
            fuel = Math.min(fuelCapacity, fuel + amount);
        }
    }

    public void setFuel(float value) {
        fuel = clamp(value, 0f, fuelCapacity);
    }

    public void setHealth(float value) {
        health = clamp(value, 0f, maxHealth);
    }

    public void setPosition(double x, double y, double z) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.lastY = y;
        this.lastYInitialized = true;
    }

    public void setMaxAltitudeY(double maxAltitudeY) {
        this.maxAltitudeY = maxAltitudeY;
    }

    public void stop() {
        velocityX = 0.0;
        velocityY = 0.0;
        velocityZ = 0.0;
    }

    public double x() {
        return x;
    }

    public double y() {
        return y;
    }

    public double z() {
        return z;
    }

    public double vx() {
        return velocityX;
    }

    public double vy() {
        return velocityY;
    }

    public double vz() {
        return velocityZ;
    }

    public double speedBlocksPerTick() {
        return Math.sqrt(velocityX * velocityX + velocityY * velocityY + velocityZ * velocityZ);
    }

    public double speedMetersPerSecond() {
        return speedBlocksPerTick() * 20.0;
    }

    public float yaw() {
        return yaw;
    }

    public float pitch() {
        return pitch;
    }

    public float roll() {
        return roll;
    }

    public float enginePower() {
        return enginePower.getSmooth();
    }

    public float engineTarget() {
        return engineTarget;
    }

    public float engineRotation() {
        return engineRotation.getValue();
    }

    public float pressingX() {
        return pressingInterpolatedX.getSmooth();
    }

    public float pressingY() {
        return pressingInterpolatedY.getSmooth();
    }

    public float pressingZ() {
        return pressingInterpolatedZ.getSmooth();
    }

    public boolean onGround() {
        return onGround;
    }

    public float fuel() {
        return fuel;
    }

    public float maxFuel() {
        return fuelCapacity;
    }

    public float health() {
        return health;
    }

    public double maxAltitudeY() {
        return maxAltitudeY;
    }

    public VehicleState snapshot() {
        return new VehicleState(x, y, z, yaw, pitch, roll, speedMetersPerSecond(),
                fuel, health, fuelCapacity, maxHealth, isPowered());
    }

    private static float clamp(float value, float min, float max) {
        if (Float.isNaN(value)) {
            return min;
        }
        return Math.max(min, Math.min(max, value));
    }

    private static float wrapDegrees(float value) {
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
