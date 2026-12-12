package dev.flymetothemcoo.api;

import java.util.Objects;

/**
 * Immutable, read-only snapshot of a client-side vehicle's interpolated attitude and motion.
 *
 * <p>Values come from the same authoritative telemetry timeline used by the vehicle model and the
 * first-person camera; they are interpolated with the current render partial tick. The platform
 * never gates this snapshot behind a stunt or flight-simulation toggle: ordinary turns already
 * produce non-zero {@link #roll()} from automatic banking.</p>
 *
 * <h2>Coordinate system and units</h2>
 * <ul>
 *   <li>Positions are absolute world coordinates in blocks; velocities are blocks per client
 *       tick.</li>
 *   <li>All angles are degrees.</li>
 *   <li>{@code yaw} follows the Minecraft convention: {@code 0°} faces {@code +Z} (south),
 *       {@code +90°} faces {@code -X} (west), wrapped to {@code [-180, 180)}.</li>
 *   <li>{@code pitch} uses the same sign as Minecraft's {@code xRot} and
 *       {@code AirPhysicsSolver}: a positive value points the nose downward
 *       ({@code AirPhysicsSolver} computes {@code forwardY = -sin(pitch)}).</li>
 *   <li>{@code roll} is the value of {@code AirPhysicsSolver#roll} in degrees. The renderer and
 *       the camera apply it directly as {@code Axis.ZP.rotationDegrees(roll)} (local Z, along the
 *       vehicle nose). A positive roll follows the right-hand rule around that local axis: the
 *       left wing rises and the right wing drops (a right bank). Simple steering banks
 *       automatically. An {@link AdvancedVehicleInputSink} can command roll independently.</li>
 * </ul>
 *
 * <p>This class is a {@code final class} rather than a record so future minor versions can add
 * accessors without breaking binary compatibility.</p>
 */
public final class VehicleAttitude {
    private final String instanceId;
    private final String definitionId;
    private final String flightProfile;
    private final double x;
    private final double y;
    private final double z;
    private final double velocityX;
    private final double velocityY;
    private final double velocityZ;
    private final float yaw;
    private final float pitch;
    private final float roll;
    private final boolean onGround;
    private final boolean hasPilot;
    private final boolean localPlayerPiloting;
    private final float partialTick;

    /**
     * Creates an immutable snapshot.
     *
     * @param instanceId         server-issued instance UUID string; {@code null} becomes {@code ""}
     * @param definitionId       vehicle pack definition id; {@code null} becomes {@code ""}
     * @param flightProfile      resolved flight profile; {@code null} becomes {@code ""}
     * @param x                  world X
     * @param y                  world Y
     * @param z                  world Z
     * @param velocityX          X velocity in blocks/tick
     * @param velocityY          Y velocity in blocks/tick
     * @param velocityZ          Z velocity in blocks/tick
     * @param yaw                yaw in degrees
     * @param pitch              pitch in degrees, positive nose-down
     * @param roll               roll in degrees
     * @param onGround           authoritative solver ground contact flag
     * @param hasPilot           whether the proxy currently carries a player passenger
     * @param localPlayerPiloting whether the local client player is that passenger
     * @param partialTick        interpolation fraction used for this snapshot
     */
    public VehicleAttitude(String instanceId, String definitionId, String flightProfile,
                           double x, double y, double z,
                           double velocityX, double velocityY, double velocityZ,
                           float yaw, float pitch, float roll, boolean onGround,
                           boolean hasPilot, boolean localPlayerPiloting, float partialTick) {
        this.instanceId = instanceId == null ? "" : instanceId;
        this.definitionId = definitionId == null ? "" : definitionId;
        this.flightProfile = flightProfile == null ? "" : flightProfile;
        this.x = x;
        this.y = y;
        this.z = z;
        this.velocityX = velocityX;
        this.velocityY = velocityY;
        this.velocityZ = velocityZ;
        this.yaw = yaw;
        this.pitch = pitch;
        this.roll = roll;
        this.onGround = onGround;
        this.hasPilot = hasPilot;
        this.localPlayerPiloting = localPlayerPiloting;
        this.partialTick = partialTick;
    }

    /** {@return server-issued vehicle instance id, never {@code null}} */
    public String instanceId() {
        return instanceId;
    }

    /** {@return vehicle pack definition id, never {@code null}} */
    public String definitionId() {
        return definitionId;
    }

    /** {@return resolved flight profile ({@code AIRPLANE}, {@code HELICOPTER}, ...) or {@code ""}} */
    public String flightProfile() {
        return flightProfile;
    }

    /** {@return interpolated world X in blocks} */
    public double x() {
        return x;
    }

    /** {@return interpolated world Y in blocks} */
    public double y() {
        return y;
    }

    /** {@return interpolated world Z in blocks} */
    public double z() {
        return z;
    }

    /** {@return interpolated X velocity in blocks per client tick} */
    public double velocityX() {
        return velocityX;
    }

    /** {@return interpolated Y velocity in blocks per client tick} */
    public double velocityY() {
        return velocityY;
    }

    /** {@return interpolated Z velocity in blocks per client tick} */
    public double velocityZ() {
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

    /** {@return authoritative solver ground-contact flag} */
    public boolean onGround() {
        return onGround;
    }

    /** {@return true when the proxy currently carries any player passenger} */
    public boolean hasPilot() {
        return hasPilot;
    }

    /** {@return true when the local client player is the passenger} */
    public boolean localPlayerPiloting() {
        return localPlayerPiloting;
    }

    /** {@return render partial tick used to interpolate this snapshot} */
    public float partialTick() {
        return partialTick;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof VehicleAttitude that)) {
            return false;
        }
        return instanceId.equals(that.instanceId)
                && definitionId.equals(that.definitionId)
                && flightProfile.equals(that.flightProfile)
                && Double.compare(x, that.x) == 0
                && Double.compare(y, that.y) == 0
                && Double.compare(z, that.z) == 0
                && Double.compare(velocityX, that.velocityX) == 0
                && Double.compare(velocityY, that.velocityY) == 0
                && Double.compare(velocityZ, that.velocityZ) == 0
                && Float.compare(yaw, that.yaw) == 0
                && Float.compare(pitch, that.pitch) == 0
                && Float.compare(roll, that.roll) == 0
                && onGround == that.onGround
                && hasPilot == that.hasPilot
                && localPlayerPiloting == that.localPlayerPiloting
                && Float.compare(partialTick, that.partialTick) == 0;
    }

    @Override
    public int hashCode() {
        return Objects.hash(instanceId, definitionId, flightProfile, x, y, z, velocityX,
                velocityY, velocityZ, yaw, pitch, roll, onGround, hasPilot, localPlayerPiloting,
                partialTick);
    }

    @Override
    public String toString() {
        return "VehicleAttitude{instanceId='" + instanceId + "', definitionId='" + definitionId
                + "', flightProfile='" + flightProfile + "', x=" + x + ", y=" + y + ", z=" + z
                + ", velocity=(" + velocityX + ", " + velocityY + ", " + velocityZ
                + "), yaw=" + yaw + ", pitch=" + pitch + ", roll=" + roll
                + ", onGround=" + onGround + ", hasPilot=" + hasPilot
                + ", localPlayerPiloting=" + localPlayerPiloting
                + ", partialTick=" + partialTick + "}";
    }
}
