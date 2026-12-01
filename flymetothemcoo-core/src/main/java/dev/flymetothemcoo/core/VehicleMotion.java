package dev.flymetothemcoo.core;

/**
 * Platform-independent authoritative motion state. The adapter owns the world collision step and
 * applies {@link #position()} back to the proxy entity; this class only integrates velocity,
 * orientation and fuel.
 */
public final class VehicleMotion {
    public static final float MAX_PITCH_DEGREES = 45f;
    public static final float MAX_ROLL_DEGREES = 35f;
    private static final float MAX_DELTA_SECONDS = 0.1f;
    private static final float ROLL_RESPONSE = 5f;

    private final VehicleProfile profile;
    private double x;
    private double y;
    private double z;
    private double velocityX;
    private double velocityY;
    private double velocityZ;
    private float yaw;
    private float pitch;
    private float roll;
    private float fuel;
    private float health;

    public VehicleMotion(VehicleProfile profile) {
        this(profile, 0.0, 0.0, 0.0, 0f, 0f, 0f, 0.0, 0.0, 0.0,
                profile.fuelCapacity(), profile.maxHealth());
    }

    public VehicleMotion(VehicleProfile profile, double x, double y, double z,
                         float yaw, float pitch, float roll,
                         double velocityX, double velocityY, double velocityZ,
                         float fuel, float health) {
        this.profile = profile;
        this.x = x;
        this.y = y;
        this.z = z;
        this.yaw = yaw;
        this.pitch = clamp(pitch, -MAX_PITCH_DEGREES, MAX_PITCH_DEGREES);
        this.roll = clamp(roll, -MAX_ROLL_DEGREES, MAX_ROLL_DEGREES);
        this.velocityX = velocityX;
        this.velocityY = velocityY;
        this.velocityZ = velocityZ;
        this.fuel = clamp(fuel, 0f, profile.fuelCapacity());
        this.health = clamp(health, 0f, profile.maxHealth());
    }

    public void step(VehicleInput rawInput, float deltaSeconds) {
        VehicleInput input = rawInput.clamped();
        float dt = clamp(deltaSeconds, 0f, MAX_DELTA_SECONDS);
        if (dt == 0f) {
            return;
        }

        boolean powered = isPowered();
        float throttle = input.throttle();
        if (powered) {
            yaw = wrapDegrees(yaw + input.steer() * profile.yawRateDegrees() * dt);
            pitch = clamp(pitch + input.pitch() * profile.pitchRateDegrees() * dt,
                    -MAX_PITCH_DEGREES, MAX_PITCH_DEGREES);
        }
        float targetRoll = powered ? -input.steer() * profile.rollFactor() : 0f;
        roll += (clamp(targetRoll, -MAX_ROLL_DEGREES, MAX_ROLL_DEGREES) - roll)
                * Math.min(1f, ROLL_RESPONSE * dt);

        double yawRadians = Math.toRadians(yaw);
        double pitchRadians = Math.toRadians(pitch);
        double forwardX = -Math.sin(yawRadians) * Math.cos(pitchRadians);
        double forwardY = Math.sin(pitchRadians);
        double forwardZ = Math.cos(yawRadians) * Math.cos(pitchRadians);
        double acceleration = powered ? throttle * profile.engineAcceleration() : 0.0;

        velocityX += forwardX * acceleration * dt;
        velocityY += (forwardY * acceleration + (powered ? profile.lift() : 0.0)
                - profile.gravity()) * dt;
        velocityZ += forwardZ * acceleration * dt;

        double drag = input.brake() ? profile.brakeDrag()
                : powered ? profile.drag() : profile.glideDrag();
        double damp = Math.max(0.0, 1.0 - drag * dt);
        velocityX *= damp;
        velocityY *= damp;
        velocityZ *= damp;

        double speed = Math.sqrt(velocityX * velocityX + velocityY * velocityY
                + velocityZ * velocityZ);
        if (speed > profile.maxSpeed()) {
            double scale = profile.maxSpeed() / speed;
            velocityX *= scale;
            velocityY *= scale;
            velocityZ *= scale;
        }

        if (powered) {
            fuel = Math.max(0f, fuel - Math.abs(throttle) * profile.fuelPerSecond() * dt);
        }

        x += velocityX * dt;
        y += velocityY * dt;
        z += velocityZ * dt;
    }

    public boolean isPowered() {
        return fuel > 0f && health > 0f;
    }

    public void addFuel(float amount) {
        if (amount <= 0f) {
            return;
        }
        fuel = Math.min(profile.fuelCapacity(), fuel + amount);
    }

    public void setPosition(double x, double y, double z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public void stop() {
        velocityX = 0.0;
        velocityY = 0.0;
        velocityZ = 0.0;
    }

    /**
     * Adapter-side ground clamp. The core never reads the world; the server passes the terrain
     * height each tick so a glide ends on the surface instead of through it.
     */
    public void clampToGround(double groundY) {
        if (y < groundY) {
            y = groundY;
            if (velocityY < 0.0) {
                velocityY = 0.0;
            }
        }
    }

    public VehicleProfile profile() {
        return profile;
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

    public float yaw() {
        return yaw;
    }

    public float pitch() {
        return pitch;
    }

    public float roll() {
        return roll;
    }

    public double velocityX() {
        return velocityX;
    }

    public double velocityY() {
        return velocityY;
    }

    public double velocityZ() {
        return velocityZ;
    }

    public double speed() {
        return Math.sqrt(velocityX * velocityX + velocityY * velocityY
                + velocityZ * velocityZ);
    }

    public float fuel() {
        return fuel;
    }

    public float health() {
        return health;
    }

    public void setFuel(float value) {
        fuel = clamp(value, 0f, profile.fuelCapacity());
    }

    public void setHealth(float value) {
        health = clamp(value, 0f, profile.maxHealth());
    }

    public VehicleState snapshot() {
        return new VehicleState(x, y, z, yaw, pitch, roll, speed(), fuel, health,
                profile.fuelCapacity(), profile.maxHealth(), isPowered());
    }

    private static float clamp(float value, float min, float max) {
        if (Float.isNaN(value)) {
            return min;
        }
        return Math.max(min, Math.min(max, value));
    }

    private static float wrapDegrees(float value) {
        float wrapped = value % 360f;
        return wrapped < 0f ? wrapped + 360f : wrapped;
    }
}