package dev.flymetothemcoo.api;

import java.util.Objects;

/**
 * Read-only snapshot handed to a {@link GroundControlProvider} once per eligible client tick.
 *
 * <p>Positions are world coordinates in blocks, velocities are blocks per client tick, and angles
 * are degrees. The platform never lets a provider write any of these values: a provider may only
 * generate ground input through {@link GroundInputSink}, and the server's ground physics solver
 * remains authoritative.</p>
 *
 * <p>This class is a {@code final class} rather than a record so future minor versions can add
 * accessors without breaking binary compatibility.</p>
 *
 * @since 1.3
 */
public final class GroundControlContext {
    private final String instanceId;
    private final String definitionId;
    private final String groundProfile;
    private final double x;
    private final double y;
    private final double z;
    private final double velocityX;
    private final double velocityY;
    private final double velocityZ;
    private final float yaw;
    private final float pitch;
    private final float roll;
    private final float forwardSpeedMps;
    private final float driftAngleDeg;
    private final float steeringWheelNorm;
    private final boolean onGround;
    private final boolean braking;
    private final boolean reversing;
    private final boolean handbraking;
    private final boolean drifting;
    private final boolean turnLeft;
    private final boolean turnRight;
    private final boolean hazard;
    private final float launchCharge;
    private final float fuel;
    private final float maxFuel;
    private final float health;
    private final float maxHealth;
    private final boolean powerAvailable;
    private final boolean lightsOn;

    /**
     * Creates an immutable control-context snapshot.
     *
     * @param instanceId        server-issued instance UUID string; {@code null} becomes {@code ""}
     * @param definitionId      vehicle pack definition id; {@code null} becomes {@code ""}
     * @param groundProfile     resolved ground profile; {@code null} becomes {@code ""}
     * @param x                 world X in blocks
     * @param y                 world Y in blocks
     * @param z                 world Z in blocks
     * @param velocityX         X velocity in blocks per client tick
     * @param velocityY         Y velocity in blocks per client tick
     * @param velocityZ         Z velocity in blocks per client tick
     * @param yaw               yaw in degrees
     * @param pitch             pitch in degrees, positive nose-down
     * @param roll              roll in degrees
     * @param forwardSpeedMps   signed forward speed in m/s
     * @param driftAngleDeg     chassis slip angle in degrees
     * @param steeringWheelNorm steering-wheel position in {@code [-1, 1]} (left positive)
     * @param onGround          authoritative solver ground contact
     * @param braking           foot brake pedal engaged
     * @param reversing         reverse gear engaged
     * @param handbraking       handbrake engaged
     * @param drifting          drift state active
     * @param turnLeft          automatic left indicator or hazard state
     * @param turnRight         automatic right indicator or hazard state
     * @param hazard            automatic hazard state
     * @param launchCharge      launch-control charge in {@code [0, 1]}
     * @param fuel              remaining fuel
     * @param maxFuel           fuel capacity
     * @param health            remaining durability
     * @param maxHealth         maximum durability
     * @param powerAvailable    whether fuel and durability allow power
     * @param lightsOn          vehicle light switch
     */
    public GroundControlContext(String instanceId, String definitionId, String groundProfile,
                                double x, double y, double z, double velocityX, double velocityY,
                                double velocityZ, float yaw, float pitch, float roll,
                                float forwardSpeedMps, float driftAngleDeg,
                                float steeringWheelNorm, boolean onGround, boolean braking,
                                boolean reversing, boolean handbraking, boolean drifting,
                                boolean turnLeft, boolean turnRight, boolean hazard,
                                float launchCharge, float fuel, float maxFuel, float health,
                                float maxHealth, boolean powerAvailable, boolean lightsOn) {
        this.instanceId = instanceId == null ? "" : instanceId;
        this.definitionId = definitionId == null ? "" : definitionId;
        this.groundProfile = groundProfile == null ? "" : groundProfile;
        this.x = x;
        this.y = y;
        this.z = z;
        this.velocityX = velocityX;
        this.velocityY = velocityY;
        this.velocityZ = velocityZ;
        this.yaw = yaw;
        this.pitch = pitch;
        this.roll = roll;
        this.forwardSpeedMps = forwardSpeedMps;
        this.driftAngleDeg = driftAngleDeg;
        this.steeringWheelNorm = steeringWheelNorm;
        this.onGround = onGround;
        this.braking = braking;
        this.reversing = reversing;
        this.handbraking = handbraking;
        this.drifting = drifting;
        this.turnLeft = turnLeft;
        this.turnRight = turnRight;
        this.hazard = hazard;
        this.launchCharge = launchCharge;
        this.fuel = fuel;
        this.maxFuel = maxFuel;
        this.health = health;
        this.maxHealth = maxHealth;
        this.powerAvailable = powerAvailable;
        this.lightsOn = lightsOn;
    }

    /** {@return server-issued vehicle instance id, never {@code null}} */
    public String instanceId() {
        return instanceId;
    }

    /** {@return vehicle pack definition id, never {@code null}} */
    public String definitionId() {
        return definitionId;
    }

    /** {@return resolved ground profile, or {@code ""} when unknown} */
    public String groundProfile() {
        return groundProfile;
    }

    /** {@return world X in blocks} */
    public double x() {
        return x;
    }

    /** {@return world Y in blocks} */
    public double y() {
        return y;
    }

    /** {@return world Z in blocks} */
    public double z() {
        return z;
    }

    /** {@return X velocity in blocks per client tick} */
    public double vx() {
        return velocityX;
    }

    /** {@return Y velocity in blocks per client tick} */
    public double vy() {
        return velocityY;
    }

    /** {@return Z velocity in blocks per client tick} */
    public double vz() {
        return velocityZ;
    }

    /** {@return yaw in degrees; {@code 0°} south, {@code +90°} west} */
    public float yaw() {
        return yaw;
    }

    /** {@return pitch in degrees; positive means the nose points downward} */
    public float pitch() {
        return pitch;
    }

    /** {@return roll in degrees; positive raises the left wing around the local Z axis} */
    public float roll() {
        return roll;
    }

    /** {@return signed forward speed in m/s} */
    public float forwardSpeedMps() {
        return forwardSpeedMps;
    }

    /** {@return chassis slip angle in degrees} */
    public float driftAngleDeg() {
        return driftAngleDeg;
    }

    /** {@return steering-wheel position in [-1, 1] (left positive)} */
    public float steeringWheelNorm() {
        return steeringWheelNorm;
    }

    /** {@return authoritative solver ground contact} */
    public boolean onGround() {
        return onGround;
    }

    /** {@return whether the foot brake pedal is engaged} */
    public boolean braking() {
        return braking;
    }

    /** {@return whether reverse gear is engaged} */
    public boolean reversing() {
        return reversing;
    }

    /** {@return whether the handbrake is engaged} */
    public boolean handbraking() {
        return handbraking;
    }

    /** {@return whether the drift state is active} */
    public boolean drifting() {
        return drifting;
    }

    /** {@return automatic left indicator or hazard state} */
    public boolean turnLeft() {
        return turnLeft;
    }

    /** {@return automatic right indicator or hazard state} */
    public boolean turnRight() {
        return turnRight;
    }

    /** {@return automatic hazard state} */
    public boolean hazard() {
        return hazard;
    }

    /** {@return launch-control charge in [0, 1]} */
    public float launchCharge() {
        return launchCharge;
    }

    /** {@return remaining fuel} */
    public float fuel() {
        return fuel;
    }

    /** {@return fuel capacity} */
    public float maxFuel() {
        return maxFuel;
    }

    /** {@return remaining durability} */
    public float health() {
        return health;
    }

    /** {@return maximum durability} */
    public float maxHealth() {
        return maxHealth;
    }

    /** {@return whether fuel and durability allow power} */
    public boolean powerAvailable() {
        return powerAvailable;
    }

    /** {@return the vehicle light switch} */
    public boolean lightsOn() {
        return lightsOn;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof GroundControlContext that)) {
            return false;
        }
        return instanceId.equals(that.instanceId)
                && definitionId.equals(that.definitionId)
                && groundProfile.equals(that.groundProfile)
                && Double.compare(x, that.x) == 0
                && Double.compare(y, that.y) == 0
                && Double.compare(z, that.z) == 0
                && Double.compare(velocityX, that.velocityX) == 0
                && Double.compare(velocityY, that.velocityY) == 0
                && Double.compare(velocityZ, that.velocityZ) == 0
                && Float.compare(yaw, that.yaw) == 0
                && Float.compare(pitch, that.pitch) == 0
                && Float.compare(roll, that.roll) == 0
                && Float.compare(forwardSpeedMps, that.forwardSpeedMps) == 0
                && Float.compare(driftAngleDeg, that.driftAngleDeg) == 0
                && Float.compare(steeringWheelNorm, that.steeringWheelNorm) == 0
                && onGround == that.onGround
                && braking == that.braking
                && reversing == that.reversing
                && handbraking == that.handbraking
                && drifting == that.drifting
                && turnLeft == that.turnLeft
                && turnRight == that.turnRight
                && hazard == that.hazard
                && Float.compare(launchCharge, that.launchCharge) == 0
                && Float.compare(fuel, that.fuel) == 0
                && Float.compare(maxFuel, that.maxFuel) == 0
                && Float.compare(health, that.health) == 0
                && Float.compare(maxHealth, that.maxHealth) == 0
                && powerAvailable == that.powerAvailable
                && lightsOn == that.lightsOn;
    }

    @Override
    public int hashCode() {
        return Objects.hash(instanceId, definitionId, groundProfile, x, y, z, velocityX,
                velocityY, velocityZ, yaw, pitch, roll, forwardSpeedMps, driftAngleDeg,
                steeringWheelNorm, onGround, braking, reversing, handbraking, drifting, turnLeft,
                turnRight, hazard, launchCharge, fuel, maxFuel, health, maxHealth, powerAvailable,
                lightsOn);
    }

    @Override
    public String toString() {
        return "GroundControlContext{instanceId='" + instanceId + "', definitionId='"
                + definitionId + "', groundProfile='" + groundProfile + "', x=" + x + ", y=" + y
                + ", z=" + z + ", velocity=(" + velocityX + ", " + velocityY + ", " + velocityZ
                + "), yaw=" + yaw + ", pitch=" + pitch + ", roll=" + roll
                + ", forwardSpeedMps=" + forwardSpeedMps + ", driftAngleDeg=" + driftAngleDeg
                + ", steeringWheelNorm=" + steeringWheelNorm + ", onGround=" + onGround
                + ", braking=" + braking + ", reversing=" + reversing + ", handbraking="
                + handbraking + ", drifting=" + drifting + ", turnLeft=" + turnLeft
                + ", turnRight=" + turnRight + ", hazard=" + hazard + ", launchCharge="
                + launchCharge + ", fuel=" + fuel + ", maxFuel=" + maxFuel + ", health="
                + health + ", maxHealth=" + maxHealth + ", powerAvailable=" + powerAvailable
                + ", lightsOn=" + lightsOn + "}";
    }
}
