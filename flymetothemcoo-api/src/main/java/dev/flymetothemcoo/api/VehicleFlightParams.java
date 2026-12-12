package dev.flymetothemcoo.api;

import java.util.Objects;

/**
 * Immutable, read-only flight-physics parameters of a vehicle plus local terrain context.
 *
 * <p>Stat values are the server-authoritative {@code VehicleStat} values for the vehicle's pack,
 * synchronized when the client starts tracking the proxy. {@code groundY} and {@code agl} are
 * derived on the client from the same interpolated position exposed by
 * {@link VehicleAttitude}; they are terrain probes, not server state.</p>
 *
 * <p>{@code groundY} is the Y coordinate of the highest solid collision surface below the
 * vehicle, limited to a 256-block downward scan. {@code agl} is
 * {@code vehicleY - groundY}. Both are {@link Double#NaN} when no ground can be determined (no
 * loaded client level, no supporting block, or the search budget was exhausted).</p>
 *
 * <p>This class is a {@code final class} rather than a record so future minor versions can add
 * accessors without breaking binary compatibility.</p>
 */
public final class VehicleFlightParams {
    private final String instanceId;
    private final String definitionId;
    private final String flightProfile;
    private final float engineSpeed;
    private final float yawSpeed;
    private final float pitchSpeed;
    private final float lift;
    private final float glideFactor;
    private final float rollFactor;
    private final float mass;
    private final double groundY;
    private final double agl;

    /**
     * Creates an immutable parameter snapshot.
     *
     * @param instanceId   server-issued instance UUID string; {@code null} becomes {@code ""}
     * @param definitionId vehicle pack definition id; {@code null} becomes {@code ""}
     * @param flightProfile resolved flight profile; {@code null} becomes {@code ""}
     * @param engineSpeed  {@code VehicleStat.ENGINE_SPEED}
     * @param yawSpeed     {@code VehicleStat.YAW_SPEED}, degrees per tick
     * @param pitchSpeed   {@code VehicleStat.PITCH_SPEED}, degrees per tick
     * @param lift         {@code VehicleStat.LIFT}
     * @param glideFactor  {@code VehicleStat.GLIDE_FACTOR}
     * @param rollFactor   {@code VehicleStat.ROLL_FACTOR}, degrees at full lateral input
     * @param mass         {@code VehicleStat.MASS}
     * @param groundY      absolute Y of the supporting surface, or {@link Double#NaN}
     * @param agl          height above ground ({@code vehicleY - groundY}), or {@link Double#NaN}
     */
    public VehicleFlightParams(String instanceId, String definitionId, String flightProfile,
                               float engineSpeed, float yawSpeed, float pitchSpeed, float lift,
                               float glideFactor, float rollFactor, float mass, double groundY,
                               double agl) {
        this.instanceId = instanceId == null ? "" : instanceId;
        this.definitionId = definitionId == null ? "" : definitionId;
        this.flightProfile = flightProfile == null ? "" : flightProfile;
        this.engineSpeed = engineSpeed;
        this.yawSpeed = yawSpeed;
        this.pitchSpeed = pitchSpeed;
        this.lift = lift;
        this.glideFactor = glideFactor;
        this.rollFactor = rollFactor;
        this.mass = mass;
        this.groundY = groundY;
        this.agl = agl;
    }

    /** {@return server-issued vehicle instance id, never {@code null}} */
    public String instanceId() {
        return instanceId;
    }

    /** {@return vehicle pack definition id, never {@code null}} */
    public String definitionId() {
        return definitionId;
    }

    /** {@return resolved flight profile or {@code ""}} */
    public String flightProfile() {
        return flightProfile;
    }

    /** {@return {@code VehicleStat.ENGINE_SPEED}} */
    public float engineSpeed() {
        return engineSpeed;
    }

    /** {@return {@code VehicleStat.YAW_SPEED} in degrees per tick} */
    public float yawSpeed() {
        return yawSpeed;
    }

    /** {@return {@code VehicleStat.PITCH_SPEED} in degrees per tick} */
    public float pitchSpeed() {
        return pitchSpeed;
    }

    /** {@return {@code VehicleStat.LIFT}} */
    public float lift() {
        return lift;
    }

    /** {@return {@code VehicleStat.GLIDE_FACTOR}} */
    public float glideFactor() {
        return glideFactor;
    }

    /** {@return the pack's simple banking factor, distinct from {@link FlightControlCapabilities#rollRate()}} */
    public float rollFactor() {
        return rollFactor;
    }

    /** {@return {@code VehicleStat.MASS}} */
    public float mass() {
        return mass;
    }

    /** {@return supporting surface Y, or {@link Double#NaN} when unknown} */
    public double groundY() {
        return groundY;
    }

    /** {@return height above ground in blocks, or {@link Double#NaN} when unknown} */
    public double agl() {
        return agl;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof VehicleFlightParams that)) {
            return false;
        }
        return instanceId.equals(that.instanceId)
                && definitionId.equals(that.definitionId)
                && flightProfile.equals(that.flightProfile)
                && Float.compare(engineSpeed, that.engineSpeed) == 0
                && Float.compare(yawSpeed, that.yawSpeed) == 0
                && Float.compare(pitchSpeed, that.pitchSpeed) == 0
                && Float.compare(lift, that.lift) == 0
                && Float.compare(glideFactor, that.glideFactor) == 0
                && Float.compare(rollFactor, that.rollFactor) == 0
                && Float.compare(mass, that.mass) == 0
                && Double.compare(groundY, that.groundY) == 0
                && Double.compare(agl, that.agl) == 0;
    }

    @Override
    public int hashCode() {
        return Objects.hash(instanceId, definitionId, flightProfile, engineSpeed, yawSpeed,
                pitchSpeed, lift, glideFactor, rollFactor, mass, groundY, agl);
    }

    @Override
    public String toString() {
        return "VehicleFlightParams{instanceId='" + instanceId + "', definitionId='"
                + definitionId + "', flightProfile='" + flightProfile + "', engineSpeed="
                + engineSpeed + ", yawSpeed=" + yawSpeed + ", pitchSpeed=" + pitchSpeed
                + ", lift=" + lift + ", glideFactor=" + glideFactor + ", rollFactor="
                + rollFactor + ", mass=" + mass + ", groundY=" + groundY + ", agl=" + agl + "}";
    }
}
