package dev.flymetothemcoo.adapter262.server;

import dev.flymetothemcoo.adapter262.net.VehicleProtocol;
import dev.flymetothemcoo.core.InstanceState;
import dev.flymetothemcoo.core.VehicleDefinition;
import dev.flymetothemcoo.core.VehicleInput;
import dev.flymetothemcoo.core.VehicleInstance;
import dev.flymetothemcoo.core.VehicleType;
import dev.flymetothemcoo.core.ia.VehicleProperties;
import dev.flymetothemcoo.core.ia.VehicleStat;
import dev.flymetothemcoo.core.physics.AdvancedControls;
import java.util.UUID;

/** One transient, server-thread input stream shared by all control payloads of a runtime. */
final class VehicleControlBuffer {
    enum Result { ACCEPTED, NO_SESSION, NOT_PILOT, WRONG_INSTANCE, UNSUPPORTED, INVALID_AXES, STALE }

    private static final int INPUT_TIMEOUT_TICKS = 4;
    private static final VehicleInput EMPTY = VehicleInput.idle(-1);

    private final VehicleInstance instance;
    private final boolean supportsAxes;
    private final boolean flightSimulatorSupported;
    private final boolean helicopter;
    private final boolean spaceship;
    private VehicleInput latest = EMPTY;
    private int remaining;
    boolean drift;
    boolean shipBoost;
    dev.flymetothemcoo.api.ShipProgram program = dev.flymetothemcoo.api.ShipProgram.IDLE;
    int shipProcedureTicks;
    NativeShipProcedure.Mode nativeShipMode = NativeShipProcedure.Mode.NONE;
    float pressure;

    VehicleControlBuffer(VehicleInstance instance, VehicleDefinition definition) {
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

    Result submit(UUID sender, boolean pilot, int features, UUID target, VehicleInput input) {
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
                    || (features & VehicleProtocol.FEATURE_CONTROL_AXES) == 0) {
                return Result.UNSUPPORTED;
            }
            if (input.rotorAxes() && (!helicopter || (features & VehicleProtocol.FEATURE_ROTOR_AXES) == 0)) {
                return Result.UNSUPPORTED;
            }
            if (spaceship != input.spaceshipAxes()
                    || (spaceship && (features & VehicleProtocol.FEATURE_SPACESHIP_AXES) == 0)) {
                return Result.UNSUPPORTED;
            }
        }
        if (!axis(input.throttle()) || !axis(input.steer()) || !axis(input.pitch())
                || !axis(input.yaw()) || !axis(input.roll()) || !axis(input.lateral()) || !axis(input.longitudinal())) {
            return Result.INVALID_AXES;
        }
        if (input.seq() <= latest.seq()) {
            return Result.STALE;
        }
        latest = (features & VehicleProtocol.FEATURE_BODY_AXES) != 0 ? input.withBodyAxes() : input;
        // Apply the first sample immediately, then tolerate up to four missing client ticks.
        remaining = 1 + INPUT_TIMEOUT_TICKS;
        return Result.ACCEPTED;
    }

    VehicleInput next(int pilotFeatures) {
        if (pilotFeatures == 0 || !active()) {
            reset();
        } else if (remaining == 0
                || (latest.advanced() && (pilotFeatures & VehicleProtocol.FEATURE_CONTROL_AXES) == 0)
                || ((latest.bodyAxes() || latest.spaceshipAxes()) && (pilotFeatures & bodyFeature(latest)) == 0)) {
            // Expiry and renegotiation neutralize the controls but keep the replay boundary.
            drift = false;
            shipBoost = false;
            program = dev.flymetothemcoo.api.ShipProgram.IDLE;
            shipProcedureTicks = 0;
            nativeShipMode = NativeShipProcedure.Mode.NONE;
            pressure = 0;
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
        if (input.spaceshipAxes()) return VehicleProtocol.FEATURE_SPACESHIP_AXES;
        return input.rotorAxes() ? VehicleProtocol.FEATURE_ROTOR_AXES : VehicleProtocol.FEATURE_BODY_AXES;
    }

    void reset() {
        shipBoost = false;
        program = dev.flymetothemcoo.api.ShipProgram.IDLE;
        shipProcedureTicks = 0;
        nativeShipMode = NativeShipProcedure.Mode.NONE;
        drift = false;
        pressure = 0;
        latest = EMPTY;
        remaining = 0;
    }

    boolean advanced() {
        return latest.advanced();
    }

    private boolean active() {
        return instance.state() == InstanceState.ACTIVE || instance.state() == InstanceState.ACTIVE_DISABLED;
    }

    private static boolean axis(float value) {
        return Float.isFinite(value) && Math.abs(value) <= VehicleInput.MAX_AXIS;
    }
}
