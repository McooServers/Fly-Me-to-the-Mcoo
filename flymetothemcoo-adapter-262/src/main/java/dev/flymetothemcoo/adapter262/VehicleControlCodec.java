package dev.flymetothemcoo.adapter262;

import dev.flymetothemcoo.adapter262.VehicleNetworking.ActuatorActionPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.CollectiveControl;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ControlAxesPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ControlGroundPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ControlPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ControlRotorAxesPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ControlSpaceshipAxesPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.DismountPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.DriftPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.GroundTuningPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.HornPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.PedalPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ProgramControl;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ShipBoostPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.WheelSteeringPayload;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

/**
 * Binary codecs for every client-to-server control channel.
 *
 * <p>Extracted verbatim from {@link VehicleNetworking}; field order, numeric widths and boolean
 * framing are unchanged. Composite frames delegate to the same private writers instead of reading
 * another record's {@code CODEC} static field, which avoids class-initialization cycles.</p>
 */
final class VehicleControlCodec {
    private VehicleControlCodec() {
    }

    static final StreamCodec<RegistryFriendlyByteBuf, ControlPayload> CONTROL =
            StreamCodec.of(VehicleControlCodec::writeControl, VehicleControlCodec::readControl);

    static final StreamCodec<RegistryFriendlyByteBuf, ControlGroundPayload> CONTROL_GROUND =
            StreamCodec.of(VehicleControlCodec::writeControlGround,
                    VehicleControlCodec::readControlGround);

    static final StreamCodec<RegistryFriendlyByteBuf, PedalPayload> PEDAL =
            StreamCodec.of(VehicleControlCodec::writePedal, VehicleControlCodec::readPedal);

    static final StreamCodec<RegistryFriendlyByteBuf, DriftPayload> DRIFT =
            StreamCodec.of(VehicleControlCodec::writeDrift, VehicleControlCodec::readDrift);

    static final StreamCodec<RegistryFriendlyByteBuf, GroundTuningPayload> GROUND_TUNING =
            StreamCodec.of(VehicleControlCodec::writeGroundTuning,
                    VehicleControlCodec::readGroundTuning);

    static final StreamCodec<RegistryFriendlyByteBuf, WheelSteeringPayload> WHEEL_STEERING =
            StreamCodec.of(VehicleControlCodec::writeWheelSteering,
                    VehicleControlCodec::readWheelSteering);

    static final StreamCodec<RegistryFriendlyByteBuf, HornPayload> HORN =
            StreamCodec.of(VehicleControlCodec::writeHorn, VehicleControlCodec::readHorn);

    static final StreamCodec<RegistryFriendlyByteBuf, ControlAxesPayload> CONTROL_AXES =
            StreamCodec.of(VehicleControlCodec::writeControlAxes,
                    VehicleControlCodec::readControlAxes);

    static final StreamCodec<RegistryFriendlyByteBuf, CollectiveControl> COLLECTIVE =
            StreamCodec.of(VehicleControlCodec::writeCollective,
                    VehicleControlCodec::readCollective);

    static final StreamCodec<RegistryFriendlyByteBuf, ControlRotorAxesPayload>
            CONTROL_ROTOR_AXES = StreamCodec.of(VehicleControlCodec::writeControlRotorAxes,
                    VehicleControlCodec::readControlRotorAxes);

    static final StreamCodec<RegistryFriendlyByteBuf, ProgramControl> PROGRAM_CONTROL =
            StreamCodec.of(VehicleControlCodec::writeProgramControl,
                    VehicleControlCodec::readProgramControl);

    static final StreamCodec<RegistryFriendlyByteBuf, ShipBoostPayload> SHIP_BOOST =
            StreamCodec.of(VehicleControlCodec::writeShipBoost,
                    VehicleControlCodec::readShipBoost);

    static final StreamCodec<RegistryFriendlyByteBuf, ControlSpaceshipAxesPayload>
            CONTROL_SPACESHIP_AXES = StreamCodec.of(
                    VehicleControlCodec::writeControlSpaceshipAxes,
                    VehicleControlCodec::readControlSpaceshipAxes);

    static final StreamCodec<RegistryFriendlyByteBuf, DismountPayload> DISMOUNT =
            StreamCodec.of(VehicleControlCodec::writeDismount,
                    VehicleControlCodec::readDismount);

    static final StreamCodec<RegistryFriendlyByteBuf, ActuatorActionPayload> ACTUATOR_ACTION =
            StreamCodec.of(VehicleControlCodec::writeActuatorAction,
                    VehicleControlCodec::readActuatorAction);

    private static void writeControl(RegistryFriendlyByteBuf buffer, ControlPayload payload) {
        buffer.writeVarInt(payload.seq());
        buffer.writeFloat(payload.throttle());
        buffer.writeFloat(payload.steer());
        buffer.writeFloat(payload.pitch());
        buffer.writeBoolean(payload.brake());
    }

    private static ControlPayload readControl(RegistryFriendlyByteBuf buffer) {
        return new ControlPayload(buffer.readVarInt(), buffer.readFloat(),
                buffer.readFloat(), buffer.readFloat(), buffer.readBoolean());
    }

    private static void writeControlGround(RegistryFriendlyByteBuf buffer,
                                           ControlGroundPayload payload) {
        buffer.writeVarInt(payload.seq());
        buffer.writeUUID(payload.instanceId());
        buffer.writeFloat(payload.throttle());
        buffer.writeFloat(payload.steer());
        buffer.writeBoolean(payload.brake());
        buffer.writeBoolean(payload.handbrake());
    }

    private static ControlGroundPayload readControlGround(RegistryFriendlyByteBuf buffer) {
        return new ControlGroundPayload(buffer.readVarInt(), buffer.readUUID(),
                buffer.readFloat(), buffer.readFloat(), buffer.readBoolean(),
                buffer.readBoolean());
    }

    private static void writePedal(RegistryFriendlyByteBuf buf, PedalPayload p) {
        writeControlGround(buf, p.frame());
        buf.writeFloat(p.pressure());
    }

    private static PedalPayload readPedal(RegistryFriendlyByteBuf buf) {
        return new PedalPayload(readControlGround(buf), buf.readFloat());
    }

    private static void writeDrift(RegistryFriendlyByteBuf buf, DriftPayload p) {
        writeControlGround(buf, p.frame());
    }

    private static DriftPayload readDrift(RegistryFriendlyByteBuf buf) {
        return new DriftPayload(readControlGround(buf));
    }

    private static void writeGroundTuning(RegistryFriendlyByteBuf buf, GroundTuningPayload p) {
        buf.writeUUID(p.instanceId());
        buf.writeFloat(p.gearRatio());
        buf.writeFloat(p.driftBalance());
        buf.writeFloat(p.brakeBias());
        buf.writeFloat(p.suspension());
        buf.writeFloat(p.steeringRatio());
    }

    private static GroundTuningPayload readGroundTuning(RegistryFriendlyByteBuf buf) {
        return new GroundTuningPayload(buf.readUUID(), buf.readFloat(), buf.readFloat(),
                buf.readFloat(), buf.readFloat(), buf.readFloat());
    }

    private static void writeWheelSteering(RegistryFriendlyByteBuf buffer,
                                           WheelSteeringPayload value) {
        buffer.writeBoolean(value.enabled());
    }

    private static WheelSteeringPayload readWheelSteering(RegistryFriendlyByteBuf buffer) {
        return new WheelSteeringPayload(buffer.readBoolean());
    }

    private static void writeHorn(RegistryFriendlyByteBuf buffer, HornPayload payload) {
        buffer.writeVarInt(payload.seq());
    }

    private static HornPayload readHorn(RegistryFriendlyByteBuf buffer) {
        return new HornPayload(buffer.readVarInt());
    }

    private static void writeControlAxes(RegistryFriendlyByteBuf buffer,
                                         ControlAxesPayload payload) {
        buffer.writeVarInt(payload.seq());
        buffer.writeUUID(payload.instanceId());
        buffer.writeFloat(payload.throttle());
        buffer.writeFloat(payload.yaw());
        buffer.writeFloat(payload.pitch());
        buffer.writeFloat(payload.roll());
        buffer.writeBoolean(payload.brake());
    }

    private static ControlAxesPayload readControlAxes(RegistryFriendlyByteBuf buffer) {
        return new ControlAxesPayload(buffer.readVarInt(), buffer.readUUID(),
                buffer.readFloat(), buffer.readFloat(), buffer.readFloat(),
                buffer.readFloat(), buffer.readBoolean());
    }

    private static void writeCollective(RegistryFriendlyByteBuf buffer, CollectiveControl value) {
        writeControlAxes(buffer, value.axes());
    }

    private static CollectiveControl readCollective(RegistryFriendlyByteBuf buffer) {
        return new CollectiveControl(readControlAxes(buffer));
    }

    private static void writeControlRotorAxes(RegistryFriendlyByteBuf buffer,
                                              ControlRotorAxesPayload payload) {
        writeControlAxes(buffer, payload.axes());
        buffer.writeFloat(payload.lateral());
    }

    private static ControlRotorAxesPayload readControlRotorAxes(RegistryFriendlyByteBuf buffer) {
        return new ControlRotorAxesPayload(readControlAxes(buffer), buffer.readFloat());
    }

    private static void writeProgramControl(RegistryFriendlyByteBuf buf, ProgramControl p) {
        writeControlSpaceshipAxes(buf, p.frame());
        buf.writeBoolean(p.boost());
        writeProgram(buf, p.program());
    }

    private static ProgramControl readProgramControl(RegistryFriendlyByteBuf buf) {
        return new ProgramControl(readControlSpaceshipAxes(buf), buf.readBoolean(),
                readProgram(buf));
    }

    private static void writeShipBoost(RegistryFriendlyByteBuf buf, ShipBoostPayload p) {
        writeControlSpaceshipAxes(buf, p.frame());
    }

    private static ShipBoostPayload readShipBoost(RegistryFriendlyByteBuf buf) {
        return new ShipBoostPayload(readControlSpaceshipAxes(buf));
    }

    private static void writeControlSpaceshipAxes(RegistryFriendlyByteBuf buffer,
                                                  ControlSpaceshipAxesPayload payload) {
        writeControlAxes(buffer, payload.axes());
        buffer.writeFloat(payload.longitudinal());
        buffer.writeFloat(payload.strafe());
        buffer.writeBoolean(payload.bodyAxes());
    }

    private static ControlSpaceshipAxesPayload readControlSpaceshipAxes(
            RegistryFriendlyByteBuf buffer) {
        return new ControlSpaceshipAxesPayload(readControlAxes(buffer),
                buffer.readFloat(), buffer.readFloat(), buffer.readBoolean());
    }

    private static void writeDismount(RegistryFriendlyByteBuf buffer, DismountPayload payload) {
        buffer.writeVarInt(payload.seq());
    }

    private static DismountPayload readDismount(RegistryFriendlyByteBuf buffer) {
        return new DismountPayload(buffer.readVarInt());
    }

    private static void writeActuatorAction(RegistryFriendlyByteBuf buffer,
                                            ActuatorActionPayload payload) {
        buffer.writeVarInt(payload.entityId());
        buffer.writeVarInt(payload.action());
        buffer.writeVarInt(payload.targetIndex());
        buffer.writeVarInt(payload.requestId());
    }

    private static ActuatorActionPayload readActuatorAction(RegistryFriendlyByteBuf buffer) {
        return new ActuatorActionPayload(buffer.readVarInt(), buffer.readVarInt(),
                buffer.readVarInt(), buffer.readVarInt());
    }

    private static void writeProgram(RegistryFriendlyByteBuf buf,
                                     dev.flymetothemcoo.api.ShipProgram program) {
        buf.writeByte(program.phase().ordinal());
        buf.writeByte(Math.round(program.progress() * 100));
    }

    private static dev.flymetothemcoo.api.ShipProgram readProgram(RegistryFriendlyByteBuf buf) {
        return dev.flymetothemcoo.api.ShipProgram.decode(buf.readUnsignedByte(),
                buf.readUnsignedByte());
    }
}
