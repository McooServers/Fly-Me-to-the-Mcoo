package dev.flymetothemcoo.core.control;

import dev.flymetothemcoo.core.InstanceState;
import dev.flymetothemcoo.core.VehicleDefinition;
import dev.flymetothemcoo.core.VehicleInput;
import dev.flymetothemcoo.core.VehicleInstance;
import dev.flymetothemcoo.core.VehicleType;
import dev.flymetothemcoo.core.ia.VehicleProperties;
import dev.flymetothemcoo.core.ia.VehicleStat;
import dev.flymetothemcoo.core.net.ProtocolConstants;
import dev.flymetothemcoo.core.physics.AdvancedControls;
import java.util.UUID;

/**
 * One transient, server-thread input stream shared by all control payloads of a runtime.
 *
 * <p>Pure core logic: sequence monotonicity, the four-tick input timeout and axis validation live
 * here so every future {@code adapter-<ver>} shares the same behaviour. The adapter keeps the
 * public {@code ShipProgram} snapshot beside this buffer and resets it when
 * {@link #consumeNeutralized()} reports an expiry/renegotiation/reset.</p>
 */
public final class VehicleControlBuffer {
    /** Structured outcome of one control sample submission. */
    public enum Result {
        ACCEPTED,
        NO_SESSION,
        NOT_PILOT,
        WRONG_INSTANCE,
        UNSUPPORTED,
        INVALID_AXES,
        STALE
    }

    private static final int INPUT_TIMEOUT_TICKS = 4;
    private static final VehicleInput EMPTY = VehicleInput.idle(-1);

    private final VehicleInstance instance;
    private final boolean supportsAxes;
    private final boolean flightSimulatorSupported;
    private final boolean helicopter;
    private final boolean spaceship;
    private VehicleInput latest = EMPTY;
    private int remaining;
    private boolean drift;
    private boolean shipBoost;
    private int shipProcedureTicks;
    private NativeShipProcedureCore.Mode nativeShipMode = NativeShipProcedureCore.Mode.NONE;
    private float pressure;
    private boolean neutralized;

    public VehicleControlBuffer(VehicleInstance instance, VehicleDefinition definition) {
        this.instance = instance;
        VehicleProperties properties = definition.iaProperties();
        helicopter = VehicleDefinition.FLIGHT_PROFILE_HELICOPTER.equals(definition.flightProfile());
        spaceship = VehicleDefinition.FLIGHT_PROFILE_SPACESHIP.equals(definition.flightProfile());
        flightSimulatorSupported = definition.flightSimulator().supported();
        supportsAxes = definition.type() == VehicleType.AIR
                && AdvancedControls.supported(definition.flightProfile(),
                properties.get(VehicleStat.YAW_SPEED), properties.get(VehicleStat.PITCH_SPEED),
                properties.get(VehicleStat.ROLL_FACTOR));
    }

    public Result submit(UUID sender, boolean pilot, int features, UUID target, VehicleInput input) {
        if (features == 0) {
            return Result.NO_SESSION;
        }
        if (!pilot || !instance.owner().equals(sender) || !active()) {
            return Result.NOT_PILOT;
        }
        // Instance-tagged channels (axes, ground) must match the mounted instance even when the
        // frame is not an advanced-axes sample. Legacy control carries no target and stays valid.
        if (target != null && !instance.instanceId().equals(target)) {
            return Result.WRONG_INSTANCE;
        }
        if (input.advanced()) {
            boolean nativeSpaceshipFrame = spaceship && input.spaceshipAxes() && !input.bodyAxes();
            if (!supportsAxes || (!flightSimulatorSupported && !nativeSpaceshipFrame)
                    || (features & ProtocolConstants.FEATURE_CONTROL_AXES) == 0) {
                return Result.UNSUPPORTED;
            }
            if (input.rotorAxes() && (!helicopter
                    || (features & ProtocolConstants.FEATURE_ROTOR_AXES) == 0)) {
                return Result.UNSUPPORTED;
            }
            if (spaceship != input.spaceshipAxes()
                    || (spaceship && (features & ProtocolConstants.FEATURE_SPACESHIP_AXES) == 0)) {
                return Result.UNSUPPORTED;
            }
        }
        if (!axis(input.throttle()) || !axis(input.steer()) || !axis(input.pitch())
                || !axis(input.yaw()) || !axis(input.roll()) || !axis(input.lateral())
                || !axis(input.longitudinal())) {
            return Result.INVALID_AXES;
        }
        if (input.seq() <= latest.seq()) {
            return Result.STALE;
        }
        latest = (features & ProtocolConstants.FEATURE_BODY_AXES) != 0 ? input.withBodyAxes() : input;
        // Apply the first sample immediately, then tolerate up to four missing client ticks.
        remaining = 1 + INPUT_TIMEOUT_TICKS;
        return Result.ACCEPTED;
    }

    public VehicleInput next(int pilotFeatures) {
        if (pilotFeatures == 0 || !active()) {
            reset();
        } else if (remaining == 0
                || (latest.advanced()
                && (pilotFeatures & ProtocolConstants.FEATURE_CONTROL_AXES) == 0)
                || ((latest.bodyAxes() || latest.spaceshipAxes())
                && (pilotFeatures & bodyFeature(latest)) == 0)) {
            // Expiry and renegotiation neutralize the controls but keep the replay boundary.
            drift = false;
            shipBoost = false;
            shipProcedureTicks = 0;
            nativeShipMode = NativeShipProcedureCore.Mode.NONE;
            pressure = 0;
            neutralized = true;
            if (latest.advanced() || !latest.isIdle()) {
                latest = VehicleInput.idle(latest.seq());
            }
            remaining = 0;
        } else {
            remaining--;
        }
        return latest;
    }

    private static int bodyFeature(VehicleInput input) {
        if (input.spaceshipAxes()) return ProtocolConstants.FEATURE_SPACESHIP_AXES;
        return input.rotorAxes() ? ProtocolConstants.FEATURE_ROTOR_AXES
                : ProtocolConstants.FEATURE_BODY_AXES;
    }

    /** Clears every transient control flag; the adapter also resets its public program snapshot. */
    public void reset() {
        shipBoost = false;
        shipProcedureTicks = 0;
        nativeShipMode = NativeShipProcedureCore.Mode.NONE;
        drift = false;
        pressure = 0;
        latest = EMPTY;
        remaining = 0;
        neutralized = true;
    }

    public boolean advanced() {
        return latest.advanced();
    }

    /** @return true once when an expiry/renegotiation/reset just cleared the control session */
    public boolean consumeNeutralized() {
        if (!neutralized) {
            return false;
        }
        neutralized = false;
        return true;
    }

    public boolean drift() {
        return drift;
    }

    public void setDrift(boolean drift) {
        this.drift = drift;
    }

    public boolean shipBoost() {
        return shipBoost;
    }

    public void setShipBoost(boolean shipBoost) {
        this.shipBoost = shipBoost;
    }

    public int shipProcedureTicks() {
        return shipProcedureTicks;
    }

    public void setShipProcedureTicks(int shipProcedureTicks) {
        this.shipProcedureTicks = shipProcedureTicks;
    }

    public NativeShipProcedureCore.Mode nativeShipMode() {
        return nativeShipMode;
    }

    public void setNativeShipMode(NativeShipProcedureCore.Mode nativeShipMode) {
        this.nativeShipMode = nativeShipMode;
    }

    public float pressure() {
        return pressure;
    }

    public void setPressure(float pressure) {
        this.pressure = pressure;
    }

    private boolean active() {
        return instance.state() == InstanceState.ACTIVE
                || instance.state() == InstanceState.ACTIVE_DISABLED;
    }

    private static boolean axis(float value) {
        return Float.isFinite(value) && Math.abs(value) <= VehicleInput.MAX_AXIS;
    }
}
