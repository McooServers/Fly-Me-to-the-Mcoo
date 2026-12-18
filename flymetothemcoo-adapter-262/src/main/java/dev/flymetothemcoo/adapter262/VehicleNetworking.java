package dev.flymetothemcoo.adapter262;

import dev.flymetothemcoo.adapter262.net.ProtocolStrings;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import dev.flymetothemcoo.api.ShipProgram;
import dev.flymetothemcoo.api.RotorStatus;
import dev.flymetothemcoo.core.VehicleInput;
import dev.flymetothemcoo.core.actuator.ActuatorConfig;
import dev.flymetothemcoo.core.actuator.DoorConfig;
import dev.flymetothemcoo.core.actuator.DoorHitbox;
import dev.flymetothemcoo.core.actuator.LandingGearConfig;
import dev.flymetothemcoo.core.actuator.LightsConfig;
import dev.flymetothemcoo.core.ia.LoopSoundProfile;
import dev.flymetothemcoo.core.ia.ModelConfig;
import dev.flymetothemcoo.core.ia.RpmBand;
import dev.flymetothemcoo.core.ia.TrailEmitterConfig;
import dev.flymetothemcoo.core.pack.PackSecurity;
import dev.flymetothemcoo.core.render.PropellerBlurConfig;
import dev.flymetothemcoo.core.render.RenderConfig;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Fabric payload types for the vehicle control, HUD, proxy config, and flight telemetry channels.
 * All S2C payloads are gated by {@code ServerPlayNetworking.canSend} so vanilla clients never
 * receive custom vehicle packets.
 */
public final class VehicleNetworking {
    private VehicleNetworking() {
    }

    public static void register() {
        PayloadTypeRegistry.serverboundPlay().register(ControlPayload.TYPE, ControlPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(ControlAxesPayload.TYPE, ControlAxesPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(ControlRotorAxesPayload.TYPE, ControlRotorAxesPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(CollectiveControl.TYPE, CollectiveControl.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(RotorTelemetry.TYPE, RotorTelemetry.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(ControlSpaceshipAxesPayload.TYPE, ControlSpaceshipAxesPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(ShipBoostPayload.TYPE, ShipBoostPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(ProgramControl.TYPE, ProgramControl.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(ProgramState.TYPE, ProgramState.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(DismountPayload.TYPE, DismountPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(ActuatorActionPayload.TYPE,
                ActuatorActionPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(ControlGroundPayload.TYPE,
                ControlGroundPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(HornPayload.TYPE, HornPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(WheelSteeringPayload.TYPE, WheelSteeringPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(DriftPayload.TYPE, DriftPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(PedalPayload.TYPE, PedalPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(HudPayload.TYPE, HudPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(ShipThrottleCut.TYPE, ShipThrottleCut.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(ProxyGroundTelemetryPayload.TYPE,
                ProxyGroundTelemetryPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(ProxyGroundConfigPayload.TYPE,
                ProxyGroundConfigPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(PilotTelemetryPayload.TYPE, PilotTelemetryPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(ProxyFlightLimitsPayload.TYPE, ProxyFlightLimitsPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(ProxyConfigPayload.TYPE, ProxyConfigPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(ProxyModelRenderPayload.TYPE,
                ProxyModelRenderPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(ProxySoundRevPayload.TYPE,
                ProxySoundRevPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(ProxyTelemetryPayload.TYPE, ProxyTelemetryPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(ProxyRemovePayload.TYPE, ProxyRemovePayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(ProxyFlightParamsPayload.TYPE,
                ProxyFlightParamsPayload.CODEC);
    }

    /** Door/light/gear action request; every field is validated server-side. */
    public record ActuatorActionPayload(int entityId, int action, int targetIndex, int requestId)
            implements CustomPacketPayload {
        public static final int ACTION_TOGGLE_DOOR = 0;
        public static final int ACTION_CLOSE_ALL_DOORS = 1;
        public static final int ACTION_TOGGLE_LIGHTS = 2;
        public static final int ACTION_TOGGLE_GEAR = 3;
        public static final int MAX_ACTION = ACTION_TOGGLE_GEAR;

        public static final Type<ActuatorActionPayload> TYPE = new Type<>(
                VehicleProtocol.v4("actuator_action"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ActuatorActionPayload> CODEC =
                StreamCodec.of(
                        (buffer, payload) -> {
                            buffer.writeVarInt(payload.entityId);
                            buffer.writeVarInt(payload.action);
                            buffer.writeVarInt(payload.targetIndex);
                            buffer.writeVarInt(payload.requestId);
                        },
                        buffer -> new ActuatorActionPayload(buffer.readVarInt(), buffer.readVarInt(),
                                buffer.readVarInt(), buffer.readVarInt()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Compact door config synchronized to every tracking client. */
    public record DoorSync(String id, String variable, int moveTicks, float reach,
                           DoorHitbox closedHitbox, DoorHitbox openHitbox,
                           boolean autoCloseOnMount, boolean autoCloseOnEngineStart,
                           String openSound, String closeSound) {
        public static DoorSync from(DoorConfig door) {
            return new DoorSync(door.id(), door.variable(), door.moveTicks(), door.reach(),
                    door.closedHitbox(), door.openHitbox(), door.autoCloseOnMount(),
                    door.autoCloseOnEngineStart(), door.openSound(), door.closeSound());
        }

        public DoorConfig toConfig() {
            return new DoorConfig(id, variable, moveTicks, reach, closedHitbox, openHitbox,
                    autoCloseOnMount, autoCloseOnEngineStart, openSound, closeSound);
        }
    }

    public record LightsSync(boolean enabled, boolean defaultOn, String lightsSha256,
                             float lodDistance) {
        public static final LightsSync NONE =
                new LightsSync(false, false, "", LightsConfig.DEFAULT_LOD_DISTANCE);
    }

    public record GearSync(boolean enabled, boolean deployedByDefault, String gearVariable,
                           String hatchVariable, int moveTicks) {
        public static final GearSync NONE = new GearSync(false, true,
                LandingGearConfig.DEFAULT_GEAR_VARIABLE, LandingGearConfig.DEFAULT_HATCH_VARIABLE,
                LandingGearConfig.DEFAULT_MOVE_TICKS);
    }

    public record ActuatorSync(List<DoorSync> doors, LightsSync lights, GearSync landingGear) {
        public static final ActuatorSync NONE = new ActuatorSync(List.of(), LightsSync.NONE,
                GearSync.NONE);

        public ActuatorSync {
            List<DoorSync> normalized = new ArrayList<>();
            if (doors != null) {
                for (DoorSync door : doors) {
                    if (normalized.size() >= PackSecurity.MAX_DOORS) {
                        break;
                    }
                    if (door != null) {
                        normalized.add(door);
                    }
                }
            }
            doors = List.copyOf(normalized);
            lights = lights == null ? LightsSync.NONE : lights;
            landingGear = landingGear == null ? GearSync.NONE : landingGear;
        }

        public static ActuatorSync from(ActuatorConfig config, String lightsSha256) {
            ActuatorConfig normalized = config == null ? ActuatorConfig.NONE : config;
            List<DoorSync> doors = new ArrayList<>();
            for (DoorConfig door : normalized.doors()) {
                doors.add(DoorSync.from(door));
            }
            LightsConfig lights = normalized.lights();
            GearSync gear = new GearSync(normalized.landingGear().enabled(),
                    normalized.landingGear().deployedByDefault(),
                    normalized.landingGear().gearVariable(),
                    normalized.landingGear().hatchVariable(),
                    normalized.landingGear().moveTicks());
            return new ActuatorSync(doors,
                    new LightsSync(lights.enabled(), lights.defaultOn(),
                            lightsSha256 == null ? "" : lightsSha256, lights.lodDistance()),
                    gear);
        }
    }

    public record PropellerBlurSync(String bladeBone, String blurBone, float blurStart,
                                    float blurFull) {
        public static PropellerBlurSync from(PropellerBlurConfig config) {
            return new PropellerBlurSync(config.bladeBone(), config.blurBone(),
                    config.blurStart(), config.blurFull());
        }
    }

    public record RenderSync(List<String> translucentParts,
                             List<PropellerBlurSync> propellerBlurs) {
        public static final RenderSync DEFAULT = new RenderSync(List.of(), List.of());

        public RenderSync {
            translucentParts = translucentParts == null ? List.of()
                    : List.copyOf(translucentParts.subList(0,
                    Math.min(translucentParts.size(), PackSecurity.MAX_TRANSLUCENT_PARTS)));
            List<PropellerBlurSync> blurs = new ArrayList<>();
            if (propellerBlurs != null) {
                for (PropellerBlurSync blur : propellerBlurs) {
                    if (blurs.size() >= PackSecurity.MAX_PROPELLER_BLURS) {
                        break;
                    }
                    if (blur != null) {
                        blurs.add(blur);
                    }
                }
            }
            propellerBlurs = List.copyOf(blurs);
        }

        public static RenderSync from(RenderConfig config) {
            RenderConfig normalized = config == null ? RenderConfig.DEFAULT : config;
            List<PropellerBlurSync> blurs = new ArrayList<>();
            for (PropellerBlurConfig blur : normalized.propellerBlurs()) {
                blurs.add(PropellerBlurSync.from(blur));
            }
            return new RenderSync(normalized.translucentParts(), blurs);
        }
    }

    public record ControlPayload(int seq, float throttle, float steer, float pitch, boolean brake)
            implements CustomPacketPayload {
        public static final Type<ControlPayload> TYPE = new Type<>(
                VehicleProtocol.v4("control"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ControlPayload> CODEC =
                StreamCodec.of(
                        (buffer, payload) -> {
                            buffer.writeVarInt(payload.seq);
                            buffer.writeFloat(payload.throttle);
                            buffer.writeFloat(payload.steer);
                            buffer.writeFloat(payload.pitch);
                            buffer.writeBoolean(payload.brake);
                        },
                        buffer -> new ControlPayload(buffer.readVarInt(), buffer.readFloat(),
                                buffer.readFloat(), buffer.readFloat(), buffer.readBoolean()));

        public VehicleInput toInput() {
            return new VehicleInput(seq, throttle, steer, pitch, brake);
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Ground-only control sample. Kept in its own payload so older v4 servers that only know
     * {@code control} still accept a ground client's legacy fallback, while new servers receive the
     * explicit handbrake bit. Every float is clamped to the shared axis range on construction and
     * again by {@link VehicleInput#clamped()} on the server.
     */
    public record ControlGroundPayload(int seq, UUID instanceId, float throttle, float steer,
                                       boolean brake, boolean handbrake)
            implements CustomPacketPayload {
        public static final Type<ControlGroundPayload> TYPE = new Type<>(
                VehicleProtocol.v4("control_ground"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ControlGroundPayload> CODEC =
                StreamCodec.of(
                        (buffer, payload) -> {
                            buffer.writeVarInt(payload.seq);
                            buffer.writeUUID(payload.instanceId);
                            buffer.writeFloat(payload.throttle);
                            buffer.writeFloat(payload.steer);
                            buffer.writeBoolean(payload.brake);
                            buffer.writeBoolean(payload.handbrake);
                        },
                        buffer -> new ControlGroundPayload(buffer.readVarInt(), buffer.readUUID(),
                                buffer.readFloat(), buffer.readFloat(), buffer.readBoolean(),
                                buffer.readBoolean()));

        public ControlGroundPayload {
            instanceId = instanceId == null ? new UUID(0L, 0L) : instanceId;
            throttle = clampAxis(throttle);
            steer = clampAxis(steer);
        }

        public VehicleInput toInput() {
            return new VehicleInput(seq, throttle, steer, 0f, brake, handbrake);
        }

        private static float clampAxis(float value) {
            return Float.isFinite(value) ? Math.max(-1f, Math.min(1f, value)) : 0f;
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record PedalPayload(ControlGroundPayload frame, float pressure) implements CustomPacketPayload {
        public static final Type<PedalPayload> TYPE = new Type<>(VehicleProtocol.v4("control_drift_pedals"));
        public static final StreamCodec<RegistryFriendlyByteBuf, PedalPayload> CODEC = StreamCodec.of(
                (buf, p) -> {
                    ControlGroundPayload.CODEC.encode(buf, p.frame);
                    buf.writeFloat(p.pressure);
                }, buf -> new PedalPayload(ControlGroundPayload.CODEC.decode(buf), buf.readFloat()));
        @Override public Type<PedalPayload> type() { return TYPE; }
    }

    public record DriftPayload(ControlGroundPayload frame) implements CustomPacketPayload {
        public static final Type<DriftPayload> TYPE = new Type<>(VehicleProtocol.v4("control_drift"));
        public static final StreamCodec<RegistryFriendlyByteBuf, DriftPayload> CODEC =
                ControlGroundPayload.CODEC.map(DriftPayload::new, DriftPayload::frame);
        @Override public Type<DriftPayload> type() { return TYPE; }
    }

    public record WheelSteeringPayload(boolean enabled) implements CustomPacketPayload {
        public static final Type<WheelSteeringPayload> TYPE = new Type<>(VehicleProtocol.v4("wheel_steering"));
        public static final StreamCodec<RegistryFriendlyByteBuf, WheelSteeringPayload> CODEC = StreamCodec.of(
                (buffer, value) -> buffer.writeBoolean(value.enabled()),
                buffer -> new WheelSteeringPayload(buffer.readBoolean()));

        @Override public Type<WheelSteeringPayload> type() { return TYPE; }
    }

    /** Ground horn request; the server validates the pilot and applies an 8-tick cooldown. */
    public record HornPayload(int seq) implements CustomPacketPayload {
        public static final Type<HornPayload> TYPE = new Type<>(VehicleProtocol.v4("horn"));
        public static final StreamCodec<RegistryFriendlyByteBuf, HornPayload> CODEC =
                StreamCodec.of(
                        (buffer, payload) -> buffer.writeVarInt(payload.seq),
                        buffer -> new HornPayload(buffer.readVarInt()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Negotiated alternative to control. The server resolves the pilot and profile independently. */
    public record ControlAxesPayload(int seq, UUID instanceId, float throttle, float yaw,
                                     float pitch, float roll, boolean brake)
            implements CustomPacketPayload {
        public static final Type<ControlAxesPayload> TYPE = new Type<>(
                VehicleProtocol.v4("control_axes"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ControlAxesPayload> CODEC =
                StreamCodec.of(
                        (buffer, payload) -> {
                            buffer.writeVarInt(payload.seq);
                            buffer.writeUUID(payload.instanceId);
                            buffer.writeFloat(payload.throttle);
                            buffer.writeFloat(payload.yaw);
                            buffer.writeFloat(payload.pitch);
                            buffer.writeFloat(payload.roll);
                            buffer.writeBoolean(payload.brake);
                        },
                        buffer -> new ControlAxesPayload(buffer.readVarInt(), buffer.readUUID(),
                                buffer.readFloat(), buffer.readFloat(), buffer.readFloat(),
                                buffer.readFloat(), buffer.readBoolean()));

        public VehicleInput toInput() {
            return VehicleInput.axes(seq, throttle, yaw, pitch, roll, brake);
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Absolute-collective helicopter frame. It reuses the regular axes wire layout: the first
     * float is an unsigned {@code 0..1} collective (not the legacy signed throttle), followed by
     * normalized yaw, pitch and roll in {@code [-1, 1]}. The server validates every field at the
     * channel boundary before it reaches the control buffer.
     */
    public record CollectiveControl(ControlAxesPayload axes) implements CustomPacketPayload {
        public static final Type<CollectiveControl> TYPE = new Type<>(VehicleProtocol.v4("control_rotor_collective"));
        public static final StreamCodec<RegistryFriendlyByteBuf,CollectiveControl> CODEC =
                ControlAxesPayload.CODEC.map(CollectiveControl::new,CollectiveControl::axes);

        /**
         * {@return whether this frame carries a usable instance id and in-range finite axes}
         */
        public boolean hasValidAxes() {
            if (axes == null || axes.instanceId() == null) return false;
            return unit(axes.throttle()) && signedUnit(axes.yaw())
                    && signedUnit(axes.pitch()) && signedUnit(axes.roll());
        }

        private static boolean unit(float value) {
            return Float.isFinite(value) && value >= 0f && value <= 1f;
        }

        private static boolean signedUnit(float value) {
            return Float.isFinite(value) && value >= -1f && value <= 1f;
        }

        @Override public Type<CollectiveControl> type() { return TYPE; }
    }

    /**
     * Optional downlink carrying the normalized rotor snapshot for one nearby instance. A
     * {@code null} status is the explicit clear frame sent when the rotor stops.
     */
    public record RotorTelemetry(int entityId, UUID instanceId, RotorStatus status) implements CustomPacketPayload {
        public static final Type<RotorTelemetry> TYPE = new Type<>(VehicleProtocol.v4("rotor_status"));
        public static final StreamCodec<RegistryFriendlyByteBuf,RotorTelemetry> CODEC = StreamCodec.of((buf,p) -> {
            buf.writeVarInt(p.entityId);
            buf.writeUUID(p.instanceId);
            RotorStatus s = p.status;
            buf.writeBoolean(s != null);
            if (s == null) return;
            buf.writeFloat(s.rotorRpm()).writeFloat(s.collective()).writeFloat(s.engineLoad()).writeFloat(s.torque());
            buf.writeFloat(s.hoverCollective()).writeFloat(s.translationalLift()).writeFloat(s.groundEffect()).writeFloat(s.vortexRing());
            buf.writeBoolean(s.governorActive()).writeBoolean(s.autorotation());
        },buf -> new RotorTelemetry(buf.readVarInt(),buf.readUUID(),buf.readBoolean() ? new RotorStatus(
                buf.readFloat(),buf.readFloat(),buf.readFloat(),buf.readFloat(),buf.readFloat(),buf.readFloat(),
                buf.readFloat(),buf.readFloat(),buf.readBoolean(),buf.readBoolean()) : null));
        @Override public Type<RotorTelemetry> type() { return TYPE; }
    }

    public record ControlRotorAxesPayload(ControlAxesPayload axes, float lateral) implements CustomPacketPayload {
        public static final Type<ControlRotorAxesPayload> TYPE = new Type<>(VehicleProtocol.v4("control_rotor_axes"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ControlRotorAxesPayload> CODEC =
                StreamCodec.of((buffer, payload) -> {
                    ControlAxesPayload.CODEC.encode(buffer, payload.axes);
                    buffer.writeFloat(payload.lateral);
                }, buffer -> new ControlRotorAxesPayload(ControlAxesPayload.CODEC.decode(buffer), buffer.readFloat()));

        public VehicleInput toInput() {
            return VehicleInput.rotor(axes.seq(), axes.throttle(), axes.yaw(), axes.pitch(), axes.roll(), lateral);
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    private static void writeProgram(RegistryFriendlyByteBuf buf, ShipProgram program) {
        buf.writeByte(program.phase().ordinal());
        buf.writeByte(Math.round(program.progress()*100));
    }

    private static ShipProgram readProgram(RegistryFriendlyByteBuf buf) {
        return ShipProgram.decode(buf.readUnsignedByte(),buf.readUnsignedByte());
    }

    public record ProgramControl(ControlSpaceshipAxesPayload frame, boolean boost, ShipProgram program) implements CustomPacketPayload {
        public static final Type<ProgramControl> TYPE = new Type<>(VehicleProtocol.v4("control_ship_program"));
        public static final StreamCodec<RegistryFriendlyByteBuf,ProgramControl> CODEC = StreamCodec.of(
                (buf,p) -> {
                    ControlSpaceshipAxesPayload.CODEC.encode(buf,p.frame);
                    buf.writeBoolean(p.boost);
                    writeProgram(buf,p.program);
                },buf -> new ProgramControl(ControlSpaceshipAxesPayload.CODEC.decode(buf),buf.readBoolean(),readProgram(buf)));
        @Override public Type<ProgramControl> type() { return TYPE; }
    }

    public record ProgramState(int entityId, UUID instanceId, ShipProgram program) implements CustomPacketPayload {
        public static final Type<ProgramState> TYPE = new Type<>(VehicleProtocol.v4("ship_program"));
        public static final StreamCodec<RegistryFriendlyByteBuf,ProgramState> CODEC = StreamCodec.of(
                (buf,p) -> {
                    buf.writeVarInt(p.entityId);
                    buf.writeUUID(p.instanceId);
                    writeProgram(buf,p.program);
                },buf -> new ProgramState(buf.readVarInt(),buf.readUUID(),readProgram(buf)));
        @Override public Type<ProgramState> type() { return TYPE; }
    }

    public record ShipThrottleCut(UUID instanceId, boolean forward) implements CustomPacketPayload {
        public static final Type<ShipThrottleCut> TYPE = new Type<>(VehicleProtocol.v4("ship_throttle_cut"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ShipThrottleCut> CODEC = StreamCodec.of(
                (buf,p) -> { buf.writeUUID(p.instanceId); buf.writeBoolean(p.forward); },
                buf -> new ShipThrottleCut(buf.readUUID(),buf.readBoolean()));
        @Override public Type<ShipThrottleCut> type() { return TYPE; }
    }

    public record ShipBoostPayload(ControlSpaceshipAxesPayload frame) implements CustomPacketPayload {
        public static final Type<ShipBoostPayload> TYPE = new Type<>(VehicleProtocol.v4("control_spaceship_boost"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ShipBoostPayload> CODEC =
                ControlSpaceshipAxesPayload.CODEC.map(ShipBoostPayload::new, ShipBoostPayload::frame);
        @Override public Type<ShipBoostPayload> type() { return TYPE; }
    }

    public record ControlSpaceshipAxesPayload(ControlAxesPayload axes, float longitudinal, float strafe, boolean bodyAxes)
            implements CustomPacketPayload {
        public static final Type<ControlSpaceshipAxesPayload> TYPE =
                new Type<>(VehicleProtocol.v4("control_spaceship_axes"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ControlSpaceshipAxesPayload> CODEC =
                StreamCodec.of((buffer, payload) -> {
                    ControlAxesPayload.CODEC.encode(buffer, payload.axes);
                    buffer.writeFloat(payload.longitudinal);
                    buffer.writeFloat(payload.strafe);
                    buffer.writeBoolean(payload.bodyAxes);
                }, buffer -> new ControlSpaceshipAxesPayload(ControlAxesPayload.CODEC.decode(buffer),
                        buffer.readFloat(), buffer.readFloat(), buffer.readBoolean()));

        public VehicleInput toInput() {
            var input = VehicleInput.spaceship(axes.seq(), axes.throttle(), axes.yaw(), axes.pitch(), axes.roll(),
                    longitudinal, strafe, bodyAxes);
            return bodyAxes && axes.brake() ? input.retainShipFlight() : input;
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Dedicated dismount request; the server validates the ridden proxy and its owner. */
    public record DismountPayload(int seq) implements CustomPacketPayload {
        public static final Type<DismountPayload> TYPE = new Type<>(
                VehicleProtocol.v4("dismount"));
        public static final StreamCodec<RegistryFriendlyByteBuf, DismountPayload> CODEC =
                StreamCodec.of(
                        (buffer, payload) -> buffer.writeVarInt(payload.seq),
                        buffer -> new DismountPayload(buffer.readVarInt()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Lightweight 10 Hz HUD state. {@code afterburner} is raw solver state; the low-fuel/health
     * alerts already include the owner's per-instance alert toggles. The legacy
     * {@code flightSimulator} flag never gates API 1.2 providers.
     */
    public record HudPayload(float speed, float fuel, float maxFuel, float health, float maxHealth,
                             boolean powered, boolean afterburner, boolean lowFuelAlert,
                             boolean lowHealthAlert, boolean flightSimulator, float throttle,
                             float altitude)
            implements CustomPacketPayload {
        public HudPayload {
            throttle = Float.isFinite(throttle) ? Math.max(0f, Math.min(1f, throttle)) : 0f;
            altitude = Float.isFinite(altitude) ? altitude : 0f;
        }

        /** Compatibility constructor for pre-throttle call sites. */
        public HudPayload(float speed, float fuel, float maxFuel, float health, float maxHealth,
                          boolean powered, boolean afterburner, boolean lowFuelAlert,
                          boolean lowHealthAlert, boolean flightSimulator) {
            this(speed, fuel, maxFuel, health, maxHealth, powered, afterburner, lowFuelAlert,
                    lowHealthAlert, flightSimulator, 0f, 0f);
        }

        public static final Type<HudPayload> TYPE = new Type<>(
                VehicleProtocol.v4("hud"));
        public static final StreamCodec<RegistryFriendlyByteBuf, HudPayload> CODEC =
                StreamCodec.of(
                        (buffer, payload) -> {
                            buffer.writeFloat(payload.speed);
                            buffer.writeFloat(payload.fuel);
                            buffer.writeFloat(payload.maxFuel);
                            buffer.writeFloat(payload.health);
                            buffer.writeFloat(payload.maxHealth);
                            buffer.writeBoolean(payload.powered);
                            buffer.writeBoolean(payload.afterburner);
                            buffer.writeBoolean(payload.lowFuelAlert);
                            buffer.writeBoolean(payload.lowHealthAlert);
                            buffer.writeBoolean(payload.flightSimulator);
                            buffer.writeFloat(payload.throttle);
                            buffer.writeFloat(payload.altitude);
                        },
                        buffer -> new HudPayload(buffer.readFloat(), buffer.readFloat(),
                                buffer.readFloat(), buffer.readFloat(), buffer.readFloat(),
                                buffer.readBoolean(), buffer.readBoolean(), buffer.readBoolean(),
                                buffer.readBoolean(), buffer.readBoolean(),
                                buffer.readFloat(), buffer.readFloat()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Pilot-only 10 Hz envelope. Reusing the existing codecs preserves both old channels and
     * binds HUD data to an exact vehicle and server tick without relying on arrival order.
     */
    public record PilotTelemetryPayload(UUID instanceId, ProxyTelemetryPayload telemetry,
                                        HudPayload hud) implements CustomPacketPayload {
        public static final Type<PilotTelemetryPayload> TYPE = new Type<>(
                VehicleProtocol.v4("pilot_telemetry"));
        public static final StreamCodec<RegistryFriendlyByteBuf, PilotTelemetryPayload> CODEC =
                StreamCodec.of((buffer, payload) -> {
                    buffer.writeUUID(payload.instanceId);
                    ProxyTelemetryPayload.CODEC.encode(buffer, payload.telemetry);
                    HudPayload.CODEC.encode(buffer, payload.hud);
                }, buffer -> new PilotTelemetryPayload(buffer.readUUID(),
                        ProxyTelemetryPayload.CODEC.decode(buffer), HudPayload.CODEC.decode(buffer)));

        @Override
        public Type<PilotTelemetryPayload> type() {
            return TYPE;
        }
    }

    /** Static pack envelope. Speeds are m/s, pitch and roll are degrees, altitude is world Y. */
    public record ProxyFlightLimitsPayload(int entityId, UUID instanceId, float stallSpeed,
            float maxSpeed, double maxAltitude, float maxPitch, float maxRoll,
            float collisionSafeSpeed, float groundTaxiSpeed) implements CustomPacketPayload {
        public static final Type<ProxyFlightLimitsPayload> TYPE = new Type<>(
                VehicleProtocol.v4("proxy_flight_limits"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ProxyFlightLimitsPayload> CODEC =
                StreamCodec.of((buffer, payload) -> {
                    buffer.writeVarInt(payload.entityId);
                    buffer.writeUUID(payload.instanceId);
                    buffer.writeFloat(payload.stallSpeed);
                    buffer.writeFloat(payload.maxSpeed);
                    buffer.writeDouble(payload.maxAltitude);
                    buffer.writeFloat(payload.maxPitch);
                    buffer.writeFloat(payload.maxRoll);
                    buffer.writeFloat(payload.collisionSafeSpeed);
                    buffer.writeFloat(payload.groundTaxiSpeed);
                }, buffer -> new ProxyFlightLimitsPayload(buffer.readVarInt(), buffer.readUUID(),
                        buffer.readFloat(), buffer.readFloat(), buffer.readDouble(), buffer.readFloat(),
                        buffer.readFloat(), buffer.readFloat(), buffer.readFloat()));

        @Override
        public Type<ProxyFlightLimitsPayload> type() {
            return TYPE;
        }
    }

    public record ProxyConfigPayload(
            int entityId,
            String definitionId,
            String modelFile,
            float hitboxWidth,
            float hitboxHeight,
            float seatX,
            float seatY,
            float seatZ,
            float camOffsetX,
            float camOffsetY,
            float camOffsetZ,
            float thirdPersonDistance,
            float yawSpeed,
            float pitchSpeed,
            float modelScale,
            float lodDistance,
            float eyeHeight,
            float thirdPersonYOffset,
            float thirdPersonPitchOffset,
            boolean mouseFlightEnabled,
            float mouseFlightSensitivity,
            float mouseFlightDeadzone,
            boolean airplane,
            String instanceId,
            boolean flightSimulatorSupported,
            boolean flightSimulatorToggle,
            List<TrailEmitterConfig> trails,
            String engineSound,
            String engineStartSound,
            float soundVolume,
            float soundPitch,
            ActuatorSync actuators,
            RenderSync render,
            LoopSoundProfile loopProfile,
            Map<String, String> soundAssetSha256) implements CustomPacketPayload {
        public ProxyConfigPayload {
            trails = trails == null || trails.isEmpty()
                    ? List.of() : List.copyOf(trails.subList(0,
                    Math.min(trails.size(), TrailEmitterConfig.MAX_TRAILS)));
            engineSound = engineSound == null ? "" : engineSound.trim();
            engineStartSound = engineStartSound == null ? "" : engineStartSound.trim();
            soundVolume = Float.isFinite(soundVolume)
                    ? Math.max(0f, Math.min(2f, soundVolume)) : 0.35f;
            soundPitch = Float.isFinite(soundPitch)
                    ? Math.max(0.25f, Math.min(2f, soundPitch)) : 1.0f;
            actuators = actuators == null ? ActuatorSync.NONE : actuators;
            render = render == null ? RenderSync.DEFAULT : render;
            loopProfile = loopProfile == null ? LoopSoundProfile.NONE : loopProfile;
            Map<String, String> normalizedSounds = new LinkedHashMap<>();
            if (soundAssetSha256 != null) {
                for (Map.Entry<String, String> entry : soundAssetSha256.entrySet()) {
                    if (normalizedSounds.size() >= PackSecurity.MAX_SOUND_ASSETS) {
                        break;
                    }
                    String key = entry.getKey() == null ? "" : entry.getKey().trim();
                    String hash = entry.getValue();
                    if (key.isEmpty() || key.length() > 64 || !PackSecurity.isValidSha256(hash)) {
                        continue;
                    }
                    normalizedSounds.put(key, hash);
                }
            }
            soundAssetSha256 = Collections.unmodifiableMap(new LinkedHashMap<>(normalizedSounds));
        }

        /**
         * Compatibility constructor for call sites predating pack-configurable engine audio.
         * Legacy call sites stay silent; the server always supplies the pack's sound block.
         */
        public ProxyConfigPayload(int entityId, String definitionId, String modelFile,
                                  float hitboxWidth, float hitboxHeight, float seatX, float seatY,
                                  float seatZ, float camOffsetX, float camOffsetY, float camOffsetZ,
                                  float thirdPersonDistance, float yawSpeed, float pitchSpeed,
                                  float modelScale, float lodDistance, float eyeHeight,
                                  float thirdPersonYOffset, float thirdPersonPitchOffset,
                                  boolean mouseFlightEnabled, float mouseFlightSensitivity,
                                  float mouseFlightDeadzone, boolean airplane, String instanceId,
                                  boolean flightSimulatorSupported,
                                  boolean flightSimulatorToggle,
                                  List<TrailEmitterConfig> trails) {
            this(entityId, definitionId, modelFile, hitboxWidth, hitboxHeight, seatX, seatY,
                    seatZ, camOffsetX, camOffsetY, camOffsetZ, thirdPersonDistance, yawSpeed,
                    pitchSpeed, modelScale, lodDistance, eyeHeight, thirdPersonYOffset,
                    thirdPersonPitchOffset, mouseFlightEnabled, mouseFlightSensitivity,
                    mouseFlightDeadzone, airplane, instanceId, flightSimulatorSupported,
                    flightSimulatorToggle, trails, "", "", 0.35f, 1.0f,
                    ActuatorSync.NONE, RenderSync.DEFAULT, LoopSoundProfile.NONE, Map.of());
        }

        /** Compatibility constructor for pre-actuator call sites with legacy audio fields. */
        public ProxyConfigPayload(int entityId, String definitionId, String modelFile,
                                  float hitboxWidth, float hitboxHeight, float seatX, float seatY,
                                  float seatZ, float camOffsetX, float camOffsetY, float camOffsetZ,
                                  float thirdPersonDistance, float yawSpeed, float pitchSpeed,
                                  float modelScale, float lodDistance, float eyeHeight,
                                  float thirdPersonYOffset, float thirdPersonPitchOffset,
                                  boolean mouseFlightEnabled, float mouseFlightSensitivity,
                                  float mouseFlightDeadzone, boolean airplane, String instanceId,
                                  boolean flightSimulatorSupported,
                                  boolean flightSimulatorToggle,
                                  List<TrailEmitterConfig> trails, String engineSound,
                                  String engineStartSound, float soundVolume, float soundPitch) {
            this(entityId, definitionId, modelFile, hitboxWidth, hitboxHeight, seatX, seatY,
                    seatZ, camOffsetX, camOffsetY, camOffsetZ, thirdPersonDistance, yawSpeed,
                    pitchSpeed, modelScale, lodDistance, eyeHeight, thirdPersonYOffset,
                    thirdPersonPitchOffset, mouseFlightEnabled, mouseFlightSensitivity,
                    mouseFlightDeadzone, airplane, instanceId, flightSimulatorSupported,
                    flightSimulatorToggle, trails, engineSound, engineStartSound, soundVolume,
                    soundPitch, ActuatorSync.NONE, RenderSync.DEFAULT, LoopSoundProfile.NONE,
                    Map.of());
        }

        public static final Type<ProxyConfigPayload> TYPE = new Type<>(
                VehicleProtocol.v4("proxy_config"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ProxyConfigPayload> CODEC =
                StreamCodec.of(
                        (buffer, p) -> {
                            buffer.writeVarInt(p.entityId);
                            buffer.writeUtf(p.definitionId == null ? "" : p.definitionId,
                                    VehicleProtocol.MAX_DEFINITION_ID_CHARS);
                            buffer.writeUtf(p.modelFile == null ? "" : p.modelFile,
                                    VehicleProtocol.MAX_DEFINITION_ID_CHARS);
                            buffer.writeFloat(p.hitboxWidth);
                            buffer.writeFloat(p.hitboxHeight);
                            buffer.writeFloat(p.seatX);
                            buffer.writeFloat(p.seatY);
                            buffer.writeFloat(p.seatZ);
                            buffer.writeFloat(p.camOffsetX);
                            buffer.writeFloat(p.camOffsetY);
                            buffer.writeFloat(p.camOffsetZ);
                            buffer.writeFloat(p.thirdPersonDistance);
                            buffer.writeFloat(p.yawSpeed);
                            buffer.writeFloat(p.pitchSpeed);
                            buffer.writeFloat(p.modelScale);
                            buffer.writeFloat(p.lodDistance);
                            buffer.writeFloat(p.eyeHeight);
                            buffer.writeFloat(p.thirdPersonYOffset);
                            buffer.writeFloat(p.thirdPersonPitchOffset);
                            buffer.writeBoolean(p.mouseFlightEnabled);
                            buffer.writeFloat(p.mouseFlightSensitivity);
                            buffer.writeFloat(p.mouseFlightDeadzone);
                            buffer.writeBoolean(p.airplane);
                            buffer.writeUtf(p.instanceId == null ? "" : p.instanceId,
                                    VehicleProtocol.MAX_INSTANCE_ID_CHARS);
                            buffer.writeBoolean(p.flightSimulatorSupported);
                            buffer.writeBoolean(p.flightSimulatorToggle);
                            List<TrailEmitterConfig> trails = p.trails();
                            buffer.writeVarInt(trails.size());
                            for (TrailEmitterConfig emitter : trails) {
                                buffer.writeFloat(emitter.x());
                                buffer.writeFloat(emitter.y());
                                buffer.writeFloat(emitter.z());
                                buffer.writeFloat(emitter.minSpeed());
                                buffer.writeVarInt(emitter.interval());
                                buffer.writeVarInt(emitter.lifetime());
                                buffer.writeFloat(emitter.spread());
                            }
                            buffer.writeUtf(p.engineSound == null ? "" : p.engineSound,
                                    VehicleProtocol.MAX_ITEM_ID_CHARS);
                            buffer.writeUtf(p.engineStartSound == null ? "" : p.engineStartSound,
                                    VehicleProtocol.MAX_ITEM_ID_CHARS);
                            buffer.writeFloat(p.soundVolume);
                            buffer.writeFloat(p.soundPitch);
                            boolean extended = hasExtendedConfig(p);
                            buffer.writeBoolean(extended);
                            if (extended) {
                                writeActuatorSync(buffer, p.actuators);
                                writeRenderSync(buffer, p.render);
                                writeLoopProfile(buffer, p.loopProfile);
                                buffer.writeVarInt(p.soundAssetSha256.size());
                                for (Map.Entry<String, String> entry
                                        : p.soundAssetSha256.entrySet()) {
                                    buffer.writeUtf(entry.getKey(), 64);
                                    buffer.writeUtf(entry.getValue(), 64);
                                }
                            }
                        },
                        buffer -> {
                            int entityId = buffer.readVarInt();
                            String definitionId = ProtocolStrings.readBounded(buffer,
                                    VehicleProtocol.MAX_DEFINITION_ID_CHARS);
                            String modelFile = ProtocolStrings.readBounded(buffer,
                                    VehicleProtocol.MAX_DEFINITION_ID_CHARS);
                            float hitboxWidth = buffer.readFloat();
                            float hitboxHeight = buffer.readFloat();
                            float seatX = buffer.readFloat();
                            float seatY = buffer.readFloat();
                            float seatZ = buffer.readFloat();
                            float camOffsetX = buffer.readFloat();
                            float camOffsetY = buffer.readFloat();
                            float camOffsetZ = buffer.readFloat();
                            float thirdPersonDistance = buffer.readFloat();
                            float yawSpeed = buffer.readFloat();
                            float pitchSpeed = buffer.readFloat();
                            float modelScale = buffer.readFloat();
                            float lodDistance = buffer.readFloat();
                            float eyeHeight = buffer.readFloat();
                            float thirdPersonYOffset = buffer.readFloat();
                            float thirdPersonPitchOffset = buffer.readFloat();
                            boolean mouseFlightEnabled = buffer.readBoolean();
                            float mouseFlightSensitivity = buffer.readFloat();
                            float mouseFlightDeadzone = buffer.readFloat();
                            boolean airplane = buffer.readBoolean();
                            String instanceId = ProtocolStrings.readBounded(buffer,
                                    VehicleProtocol.MAX_INSTANCE_ID_CHARS);
                            boolean flightSimulatorSupported = buffer.readBoolean();
                            boolean flightSimulatorToggle = buffer.readBoolean();
                            int trailCount = Math.min(TrailEmitterConfig.MAX_TRAILS,
                                    Math.max(0, buffer.readVarInt()));
                            List<TrailEmitterConfig> trails = new ArrayList<>(trailCount);
                            for (int i = 0; i < trailCount; i++) {
                                trails.add(new TrailEmitterConfig(
                                        buffer.readFloat(), buffer.readFloat(),
                                        buffer.readFloat(), buffer.readFloat(),
                                        buffer.readVarInt(), buffer.readVarInt(),
                                        buffer.readFloat()));
                            }
                            String engineSound = ProtocolStrings.readBounded(buffer,
                                    VehicleProtocol.MAX_ITEM_ID_CHARS);
                            String engineStartSound = ProtocolStrings.readBounded(buffer,
                                    VehicleProtocol.MAX_ITEM_ID_CHARS);
                            float soundVolume = buffer.readFloat();
                            float soundPitch = buffer.readFloat();
                            boolean extended = buffer.readBoolean();
                            ActuatorSync actuators = ActuatorSync.NONE;
                            RenderSync render = RenderSync.DEFAULT;
                            LoopSoundProfile loopProfile = LoopSoundProfile.NONE;
                            Map<String, String> soundAssets = Map.of();
                            if (extended) {
                                actuators = readActuatorSync(buffer);
                                render = readRenderSync(buffer);
                                loopProfile = readLoopProfile(buffer);
                                int soundCount = Math.min(PackSecurity.MAX_SOUND_ASSETS,
                                        Math.max(0, buffer.readVarInt()));
                                Map<String, String> decodedSounds = new LinkedHashMap<>();
                                for (int i = 0; i < soundCount; i++) {
                                    decodedSounds.put(buffer.readUtf(64), buffer.readUtf(64));
                                }
                                soundAssets = decodedSounds;
                            }
                            return new ProxyConfigPayload(entityId, definitionId, modelFile,
                                    hitboxWidth, hitboxHeight, seatX, seatY, seatZ, camOffsetX,
                                    camOffsetY, camOffsetZ, thirdPersonDistance, yawSpeed,
                                    pitchSpeed, modelScale, lodDistance, eyeHeight,
                                    thirdPersonYOffset, thirdPersonPitchOffset,
                                    mouseFlightEnabled, mouseFlightSensitivity,
                                    mouseFlightDeadzone, airplane, instanceId,
                                    flightSimulatorSupported, flightSimulatorToggle, trails,
                                    engineSound, engineStartSound, soundVolume, soundPitch,
                                    actuators, render, loopProfile, soundAssets);
                        });

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Orientation/animation overrides kept in a dedicated payload so adding them never changes the
     * strict {@code proxy_config} frame that older v4 clients already decode byte-for-byte.
     */
    public record ProxyModelRenderPayload(
            int entityId,
            float yawOffset,
            float originX,
            float originY,
            float originZ,
            String animationName,
            float animationSpeed) implements CustomPacketPayload {
        public static final int MAX_ANIMATION_NAME_CHARS = ModelConfig.MAX_ANIMATION_NAME_LENGTH;
        public static final ProxyModelRenderPayload DEFAULT =
                new ProxyModelRenderPayload(0, 0f, 0f, 0f, 0f, "", 1f);

        public ProxyModelRenderPayload {
            yawOffset = Float.isFinite(yawOffset)
                    ? Math.max(-ModelConfig.MAX_YAW_OFFSET,
                    Math.min(ModelConfig.MAX_YAW_OFFSET, yawOffset)) : 0f;
            originX = clampOrigin(originX);
            originY = clampOrigin(originY);
            originZ = clampOrigin(originZ);
            animationName = animationName == null ? "" : animationName.trim();
            if (animationName.length() > MAX_ANIMATION_NAME_CHARS) {
                animationName = animationName.substring(0, MAX_ANIMATION_NAME_CHARS);
            }
            animationSpeed = Float.isFinite(animationSpeed)
                    ? Math.max(ModelConfig.MIN_ANIMATION_SPEED,
                    Math.min(ModelConfig.MAX_ANIMATION_SPEED, animationSpeed)) : 1f;
        }

        private static float clampOrigin(float value) {
            if (!Float.isFinite(value)) {
                return 0f;
            }
            return Math.max(-ModelConfig.MAX_ORIGIN_OFFSET,
                    Math.min(ModelConfig.MAX_ORIGIN_OFFSET, value));
        }

        public static final Type<ProxyModelRenderPayload> TYPE = new Type<>(
                VehicleProtocol.v4("proxy_model_render"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ProxyModelRenderPayload> CODEC =
                StreamCodec.of(
                        (buffer, payload) -> {
                            buffer.writeVarInt(payload.entityId);
                            buffer.writeFloat(payload.yawOffset);
                            buffer.writeFloat(payload.originX);
                            buffer.writeFloat(payload.originY);
                            buffer.writeFloat(payload.originZ);
                            buffer.writeUtf(payload.animationName == null ? "" : payload.animationName,
                                    MAX_ANIMATION_NAME_CHARS);
                            buffer.writeFloat(payload.animationSpeed);
                        },
                        buffer -> new ProxyModelRenderPayload(
                                buffer.readVarInt(), buffer.readFloat(), buffer.readFloat(),
                                buffer.readFloat(), buffer.readFloat(),
                                ProtocolStrings.readBounded(buffer, MAX_ANIMATION_NAME_CHARS),
                                buffer.readFloat()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Ground-only throttle-blip configuration (P6-5 batch 11, issue 6).
     *
     * <p>Kept out of {@code ProxyConfigPayload} exactly like the model-render overlay: older v4
     * clients decode that frame strictly, so a trailing rev key would disconnect them. The asset
     * itself rides the existing content-addressed {@code sound.assets} map; this payload only
     * names the key plus the optional volume/cooldown. An empty key means "Space is a normal,
     * silent throttle" (the Jurassic Jeep contract).</p>
     */
    public record ProxySoundRevPayload(
            int entityId,
            String revKey,
            float revVolume,
            int revCooldownTicks) implements CustomPacketPayload {
        public static final int MAX_REV_KEY_CHARS = 64;
        public static final ProxySoundRevPayload NONE =
                new ProxySoundRevPayload(0, "", 1f, LoopSoundProfile.DEFAULT_REV_COOLDOWN_TICKS);

        public ProxySoundRevPayload {
            revKey = revKey == null ? "" : revKey.trim().toLowerCase(java.util.Locale.ROOT);
            if (revKey.length() > MAX_REV_KEY_CHARS) {
                revKey = revKey.substring(0, MAX_REV_KEY_CHARS);
            }
            if (!revKey.isEmpty() && !revKey.matches("^[a-z0-9_.-]+$")) {
                revKey = "";
            }
            revVolume = Float.isFinite(revVolume) ? Math.max(0f, Math.min(2f, revVolume)) : 1f;
            revCooldownTicks = revCooldownTicks <= 0
                    ? LoopSoundProfile.DEFAULT_REV_COOLDOWN_TICKS
                    : Math.min(revCooldownTicks, LoopSoundProfile.MAX_REV_COOLDOWN_TICKS);
        }

        public boolean enabled() {
            return !revKey.isEmpty();
        }

        public static final Type<ProxySoundRevPayload> TYPE = new Type<>(
                VehicleProtocol.v4("proxy_sound_rev"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ProxySoundRevPayload> CODEC =
                StreamCodec.of(
                        (buffer, payload) -> {
                            buffer.writeVarInt(payload.entityId);
                            buffer.writeUtf(payload.revKey, MAX_REV_KEY_CHARS);
                            buffer.writeFloat(payload.revVolume);
                            buffer.writeVarInt(payload.revCooldownTicks);
                        },
                        buffer -> new ProxySoundRevPayload(
                                buffer.readVarInt(), buffer.readUtf(MAX_REV_KEY_CHARS),
                                buffer.readFloat(), buffer.readVarInt()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Read-only flight parameters synchronized once per proxy config/toggle broadcast. Kept in a
     * separate payload instead of appending bytes to {@code proxy_config}: older v4 clients decode
     * the existing config frame strictly, so any trailing field there would disconnect them.
     * Every float is normalized to {@code 0f} when non-finite; the profile is capped at 32 chars.
     */
    public record ProxyFlightParamsPayload(
            int entityId,
            String flightProfile,
            float engineSpeed,
            float yawSpeed,
            float pitchSpeed,
            float lift,
            float glideFactor,
            float rollFactor,
            float mass) implements CustomPacketPayload {
        public static final int MAX_PROFILE_LENGTH = 32;

        public ProxyFlightParamsPayload {
            flightProfile = normalizeProfile(flightProfile);
            engineSpeed = finiteOrZero(engineSpeed);
            yawSpeed = finiteOrZero(yawSpeed);
            pitchSpeed = finiteOrZero(pitchSpeed);
            lift = finiteOrZero(lift);
            glideFactor = finiteOrZero(glideFactor);
            rollFactor = finiteOrZero(rollFactor);
            mass = finiteOrZero(mass);
        }

        public static final Type<ProxyFlightParamsPayload> TYPE = new Type<>(
                VehicleProtocol.v4("proxy_flight_params"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ProxyFlightParamsPayload> CODEC =
                StreamCodec.of(
                        (buffer, payload) -> {
                            buffer.writeVarInt(payload.entityId);
                            buffer.writeUtf(payload.flightProfile, MAX_PROFILE_LENGTH);
                            buffer.writeFloat(payload.engineSpeed);
                            buffer.writeFloat(payload.yawSpeed);
                            buffer.writeFloat(payload.pitchSpeed);
                            buffer.writeFloat(payload.lift);
                            buffer.writeFloat(payload.glideFactor);
                            buffer.writeFloat(payload.rollFactor);
                            buffer.writeFloat(payload.mass);
                        },
                        buffer -> new ProxyFlightParamsPayload(buffer.readVarInt(),
                                buffer.readUtf(MAX_PROFILE_LENGTH),
                                buffer.readFloat(), buffer.readFloat(), buffer.readFloat(),
                                buffer.readFloat(), buffer.readFloat(), buffer.readFloat(),
                                buffer.readFloat()));

        private static String normalizeProfile(String value) {
            if (value == null) {
                return "";
            }
            String trimmed = value.trim();
            return trimmed.length() <= MAX_PROFILE_LENGTH
                    ? trimmed : trimmed.substring(0, MAX_PROFILE_LENGTH);
        }

        private static float finiteOrZero(float value) {
            return Float.isFinite(value) ? value : 0f;
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record ProxyRemovePayload(int entityId, int reason) implements CustomPacketPayload {
        public static final int REASON_DESPAWN = 0;
        public static final int REASON_STORE = 1;
        public static final int REASON_D13 = 2;
        public static final int REASON_TRACKING = 3;

        public static final Type<ProxyRemovePayload> TYPE = new Type<>(
                VehicleProtocol.v4("proxy_remove"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ProxyRemovePayload> CODEC =
                StreamCodec.of(
                        (buffer, p) -> {
                            buffer.writeVarInt(p.entityId);
                            buffer.writeVarInt(p.reason);
                        },
                        buffer -> new ProxyRemovePayload(buffer.readVarInt(), buffer.readVarInt()));

        public ProxyRemovePayload(int entityId) {
            this(entityId, REASON_DESPAWN);
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Ground-only physics envelope and profile parameters, read by the public API 1.3 query bridge
     * ({@link dev.flymetothemcoo.api.GroundVehicleParams}). Sent through its own optional channel so
     * the strict {@code proxy_config} frame stays byte-identical for older v4 clients. Only vehicles
     * whose {@code VehicleType} is {@code GROUND} ever build this payload, and every send is gated by
     * {@code ServerPlayNetworking.canSend}.
     *
     * @param entityId            proxy entity id
     * @param groundProfile       resolved profile ({@code STREET}, {@code RACE} or {@code OFFROAD})
     * @param maxForwardSpeed     forward speed ceiling in m/s
     * @param maxReverseSpeed     reverse speed ceiling in m/s
     * @param stepHeight          maximum step height in blocks
     * @param wheelRadius         wheel radius in blocks
     * @param wheelbase           axle distance in blocks
     * @param trackWidth          left/right track width in blocks
     * @param collisionSafeSpeed  collision damage threshold in m/s
     * @param launchControlEnabled whether launch control is available
     * @param launchChargeSeconds full launch-charge duration in seconds
     * @param launchSpeedRatio    launch-release speed ratio
     * @param revSoundSupported   whether the pack declares a rev loop key
     */
    public record ProxyGroundConfigPayload(
            int entityId,
            String groundProfile,
            float maxForwardSpeed,
            float maxReverseSpeed,
            float stepHeight,
            float wheelRadius,
            float wheelbase,
            float trackWidth,
            float collisionSafeSpeed,
            boolean launchControlEnabled,
            float launchChargeSeconds,
            float launchSpeedRatio,
            boolean revSoundSupported) implements CustomPacketPayload {
        /** Longest accepted profile token ({@code OFFROAD}). */
        public static final int MAX_PROFILE_CHARS = 16;

        public ProxyGroundConfigPayload {
            groundProfile = normalizeProfile(groundProfile);
            maxForwardSpeed = finiteOrZero(maxForwardSpeed);
            maxReverseSpeed = finiteOrZero(maxReverseSpeed);
            stepHeight = finiteOrZero(stepHeight);
            wheelRadius = finiteOrZero(wheelRadius);
            wheelbase = finiteOrZero(wheelbase);
            trackWidth = finiteOrZero(trackWidth);
            collisionSafeSpeed = finiteOrZero(collisionSafeSpeed);
            launchChargeSeconds = finiteOrZero(launchChargeSeconds);
            launchSpeedRatio = finiteOrZero(launchSpeedRatio);
        }

        private static String normalizeProfile(String value) {
            if (value == null) {
                return "";
            }
            String normalized = value.trim().toUpperCase(java.util.Locale.ROOT);
            return switch (normalized) {
                case "STREET", "RACE", "OFFROAD" -> normalized;
                default -> "";
            };
        }

        private static float finiteOrZero(float value) {
            return Float.isFinite(value) ? value : 0f;
        }

        public static final Type<ProxyGroundConfigPayload> TYPE = new Type<>(
                VehicleProtocol.v4("proxy_ground_config"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ProxyGroundConfigPayload> CODEC =
                StreamCodec.of(
                        (buffer, payload) -> {
                            buffer.writeVarInt(payload.entityId);
                            buffer.writeUtf(payload.groundProfile, MAX_PROFILE_CHARS);
                            buffer.writeFloat(payload.maxForwardSpeed);
                            buffer.writeFloat(payload.maxReverseSpeed);
                            buffer.writeFloat(payload.stepHeight);
                            buffer.writeFloat(payload.wheelRadius);
                            buffer.writeFloat(payload.wheelbase);
                            buffer.writeFloat(payload.trackWidth);
                            buffer.writeFloat(payload.collisionSafeSpeed);
                            buffer.writeBoolean(payload.launchControlEnabled);
                            buffer.writeFloat(payload.launchChargeSeconds);
                            buffer.writeFloat(payload.launchSpeedRatio);
                            buffer.writeBoolean(payload.revSoundSupported);
                        },
                        buffer -> new ProxyGroundConfigPayload(
                                buffer.readVarInt(),
                                buffer.readUtf(MAX_PROFILE_CHARS),
                                buffer.readFloat(), buffer.readFloat(), buffer.readFloat(),
                                buffer.readFloat(), buffer.readFloat(), buffer.readFloat(),
                                buffer.readFloat(), buffer.readBoolean(), buffer.readFloat(),
                                buffer.readFloat(), buffer.readBoolean()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Ground-only 10 Hz telemetry consumed by the client animation writer, light renderer, HUD and
     * ground effects. Sent exclusively to modded clients that can decode the payload and only for
     * {@code VehicleType.GROUND}; the airborne {@link ProxyTelemetryPayload} frame stays untouched.
     *
     * <p>{@code flags} carries the five legacy bits ({@link #FLAG_BRAKING}, {@link #FLAG_REVERSING},
     * {@link #FLAG_HANDBRAKING}, {@link #FLAG_DRIFTING}, {@link #FLAG_ON_GROUND}) plus the 8-bit
     * {@code launchCharge} in bits 5..12 and the three automatic signal bits in 13..15. The wire
     * layout is unchanged so older clients still decode the frame and simply ignore the new high
     * bits.</p>
     */
    public record ProxyGroundTelemetryPayload(
            int entityId,
            float wheelSpinDeg,
            float wheelSteerDeg,
            float steeringWheelNorm,
            float forwardSpeedMps,
            float driftAngleDeg,
            float bodyPitchDynDeg,
            float bodyRollDynDeg,
            float suspensionFl,
            float suspensionFr,
            float suspensionRl,
            float suspensionRr,
            int flags) implements CustomPacketPayload {
        public static final int FLAG_BRAKING = 1;
        public static final int FLAG_REVERSING = 2;
        public static final int FLAG_HANDBRAKING = 4;
        public static final int FLAG_DRIFTING = 8;
        public static final int FLAG_ON_GROUND = 16;
        public static final int FLAG_MASK = FLAG_BRAKING | FLAG_REVERSING | FLAG_HANDBRAKING
                | FLAG_DRIFTING | FLAG_ON_GROUND;
        /** Launch charge quantised into 8 bits above the legacy flag mask (old clients ignore). */
        public static final int LAUNCH_SHIFT = 5;
        public static final int LAUNCH_MAX = 0xFF;
        public static final int FLAG_LAUNCH_MASK = LAUNCH_MAX << LAUNCH_SHIFT;
        /**
         * Automatic signal bits above the launch-charge byte (P6-8 batch 14). Bits 13..15 stay
         * inside the existing varint {@code flags} field, so the v4 wire layout is unchanged and
         * older modded clients simply ignore the unknown high bits.
         */
        public static final int FLAG_TURN_LEFT = 1 << 13;
        public static final int FLAG_TURN_RIGHT = 1 << 14;
        public static final int FLAG_HAZARD = 1 << 15;
        public static final int FLAG_SIGNAL_MASK = FLAG_TURN_LEFT | FLAG_TURN_RIGHT | FLAG_HAZARD;
        public static final int FLAG_ALL_MASK = FLAG_MASK | FLAG_LAUNCH_MASK | FLAG_SIGNAL_MASK;

        public ProxyGroundTelemetryPayload {
            // Wheel angle is monotonic and may exceed one revolution, so it is only made finite.
            wheelSpinDeg = finiteOrZero(wheelSpinDeg);
            wheelSteerDeg = finiteOrZero(wheelSteerDeg);
            steeringWheelNorm = clampUnit(steeringWheelNorm);
            forwardSpeedMps = finiteOrZero(forwardSpeedMps);
            driftAngleDeg = finiteOrZero(driftAngleDeg);
            bodyPitchDynDeg = finiteOrZero(bodyPitchDynDeg);
            bodyRollDynDeg = finiteOrZero(bodyRollDynDeg);
            suspensionFl = finiteOrZero(suspensionFl);
            suspensionFr = finiteOrZero(suspensionFr);
            suspensionRl = finiteOrZero(suspensionRl);
            suspensionRr = finiteOrZero(suspensionRr);
            flags &= FLAG_ALL_MASK;
        }

        public boolean braking() {
            return (flags & FLAG_BRAKING) != 0;
        }

        public boolean reversing() {
            return (flags & FLAG_REVERSING) != 0;
        }

        public boolean handbraking() {
            return (flags & FLAG_HANDBRAKING) != 0;
        }

        public boolean drifting() {
            return (flags & FLAG_DRIFTING) != 0;
        }

        public boolean onGround() {
            return (flags & FLAG_ON_GROUND) != 0;
        }

        /** Automatic left indicator or hazard state. */
        public boolean turnLeft() {
            return (flags & FLAG_TURN_LEFT) != 0;
        }

        /** Automatic right indicator or hazard state. */
        public boolean turnRight() {
            return (flags & FLAG_TURN_RIGHT) != 0;
        }

        /** Automatic hazard state from durability below 20%. */
        public boolean hazard() {
            return (flags & FLAG_HAZARD) != 0;
        }

        /**
         * Launch-control charge decoded from the upper flag bits. Packing it into the existing
         * {@code flags} int keeps the legacy {@code proxy_ground_telemetry} wire layout byte-for-byte
         * compatible: older modded clients still read 11 floats plus one varint and ignore the
         * unknown high bits.
         */
        public float launchCharge() {
            return ((flags >>> LAUNCH_SHIFT) & LAUNCH_MAX) / (float) LAUNCH_MAX;
        }

        /** Encodes a 0..1 charge into the flag word for the existing telemetry frame. */
        public static int encodeLaunchCharge(float charge) {
            float clamped = Float.isFinite(charge) ? Math.max(0f, Math.min(1f, charge)) : 0f;
            return Math.round(clamped * LAUNCH_MAX) << LAUNCH_SHIFT;
        }

        /** Reconstructs the scalar total speed from the signed forward speed and slip angle. */
        public float speedMps() {
            double radians = Math.toRadians(driftAngleDeg);
            double cosine = Math.max(0.5, Math.cos(radians));
            return (float) Math.min(Short.MAX_VALUE, Math.abs(forwardSpeedMps) / cosine);
        }

        public static final Type<ProxyGroundTelemetryPayload> TYPE = new Type<>(
                VehicleProtocol.v4("proxy_ground_telemetry"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ProxyGroundTelemetryPayload> CODEC =
                StreamCodec.of(
                        (buffer, payload) -> {
                            buffer.writeVarInt(payload.entityId);
                            buffer.writeFloat(payload.wheelSpinDeg);
                            buffer.writeFloat(payload.wheelSteerDeg);
                            buffer.writeFloat(payload.steeringWheelNorm);
                            buffer.writeFloat(payload.forwardSpeedMps);
                            buffer.writeFloat(payload.driftAngleDeg);
                            buffer.writeFloat(payload.bodyPitchDynDeg);
                            buffer.writeFloat(payload.bodyRollDynDeg);
                            buffer.writeFloat(payload.suspensionFl);
                            buffer.writeFloat(payload.suspensionFr);
                            buffer.writeFloat(payload.suspensionRl);
                            buffer.writeFloat(payload.suspensionRr);
                            buffer.writeVarInt(payload.flags);
                        },
                        buffer -> new ProxyGroundTelemetryPayload(
                                buffer.readVarInt(),
                                buffer.readFloat(), buffer.readFloat(), buffer.readFloat(),
                                buffer.readFloat(), buffer.readFloat(), buffer.readFloat(),
                                buffer.readFloat(), buffer.readFloat(), buffer.readFloat(),
                                buffer.readFloat(), buffer.readFloat(), buffer.readVarInt()));

        private static float clampUnit(float value) {
            return Float.isFinite(value) ? Math.max(-1f, Math.min(1f, value)) : 0f;
        }


        private static float finiteOrZero(float value) {
            return Float.isFinite(value) ? value : 0f;
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record ProxyTelemetryPayload(
            int entityId,
            int serverTick,
            double x,
            double y,
            double z,
            float yaw,
            float pitch,
            float roll,
            float enginePower,
            float engineTarget,
            float pressingX,
            float pressingY,
            float pressingZ,
            float vx,
            float vy,
            float vz,
            boolean onGround,
            boolean afterburner,
            boolean lowFuelAlert,
            boolean lowHealthAlert,
            boolean flightSimulator,
            int actuatorFlags) implements CustomPacketPayload {
        /** Compatibility constructor for call sites predating actuator state sync. */
        public ProxyTelemetryPayload(int entityId, int serverTick, double x, double y, double z,
                                     float yaw, float pitch, float roll, float enginePower,
                                     float engineTarget, float pressingX, float pressingY,
                                     float pressingZ, float vx, float vy, float vz,
                                     boolean onGround, boolean afterburner, boolean lowFuelAlert,
                                     boolean lowHealthAlert, boolean flightSimulator) {
            this(entityId, serverTick, x, y, z, yaw, pitch, roll, enginePower, engineTarget,
                    pressingX, pressingY, pressingZ, vx, vy, vz, onGround, afterburner,
                    lowFuelAlert, lowHealthAlert, flightSimulator, 0);
        }

        /** Compatibility constructor for call sites predating authoritative server-tick stamps. */
        public ProxyTelemetryPayload(int entityId, double x, double y, double z, float yaw,
                                     float pitch, float roll, float enginePower,
                                     float engineTarget, float pressingX, float pressingY,
                                     float pressingZ, float vx, float vy, float vz,
                                     boolean onGround, boolean afterburner, boolean lowFuelAlert,
                                     boolean lowHealthAlert, boolean flightSimulator) {
            this(entityId, 0, x, y, z, yaw, pitch, roll, enginePower, engineTarget, pressingX,
                    pressingY, pressingZ, vx, vy, vz, onGround, afterburner, lowFuelAlert,
                    lowHealthAlert, flightSimulator);
        }

        public static final Type<ProxyTelemetryPayload> TYPE = new Type<>(
                VehicleProtocol.v4("proxy_telemetry"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ProxyTelemetryPayload> CODEC =
                StreamCodec.of(
                        (buffer, p) -> {
                            buffer.writeVarInt(p.entityId);
                            buffer.writeVarInt(p.serverTick);
                            buffer.writeDouble(p.x);
                            buffer.writeDouble(p.y);
                            buffer.writeDouble(p.z);
                            buffer.writeFloat(p.yaw);
                            buffer.writeFloat(p.pitch);
                            buffer.writeFloat(p.roll);
                            buffer.writeFloat(p.enginePower);
                            buffer.writeFloat(p.engineTarget);
                            buffer.writeFloat(p.pressingX);
                            buffer.writeFloat(p.pressingY);
                            buffer.writeFloat(p.pressingZ);
                            buffer.writeFloat(p.vx);
                            buffer.writeFloat(p.vy);
                            buffer.writeFloat(p.vz);
                            buffer.writeBoolean(p.onGround);
                            buffer.writeBoolean(p.afterburner);
                            buffer.writeBoolean(p.lowFuelAlert);
                            buffer.writeBoolean(p.lowHealthAlert);
                            buffer.writeBoolean(p.flightSimulator);
                            buffer.writeVarInt(p.actuatorFlags);
                        },
                        buffer -> new ProxyTelemetryPayload(
                                buffer.readVarInt(),
                                buffer.readVarInt(),
                                buffer.readDouble(),
                                buffer.readDouble(),
                                buffer.readDouble(),
                                buffer.readFloat(),
                                buffer.readFloat(),
                                buffer.readFloat(),
                                buffer.readFloat(),
                                buffer.readFloat(),
                                buffer.readFloat(),
                                buffer.readFloat(),
                                buffer.readFloat(),
                                buffer.readFloat(),
                                buffer.readFloat(),
                                buffer.readFloat(),
                                buffer.readBoolean(),
                                buffer.readBoolean(),
                                buffer.readBoolean(),
                                buffer.readBoolean(),
                                buffer.readBoolean(),
                                buffer.readVarInt()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    private static boolean hasExtendedConfig(ProxyConfigPayload payload) {
        return !payload.actuators().doors().isEmpty()
                || payload.actuators().lights().enabled()
                || payload.actuators().landingGear().enabled()
                || !payload.render().translucentParts().isEmpty()
                || !payload.render().propellerBlurs().isEmpty()
                || !payload.loopProfile().silent()
                || !payload.soundAssetSha256().isEmpty();
    }

    private static void writeActuatorSync(RegistryFriendlyByteBuf buffer, ActuatorSync sync) {
        ActuatorSync value = sync == null ? ActuatorSync.NONE : sync;
        buffer.writeVarInt(value.doors().size());
        for (DoorSync door : value.doors()) {
            buffer.writeUtf(door.id(), 64);
            buffer.writeUtf(door.variable(), 64);
            buffer.writeVarInt(door.moveTicks());
            buffer.writeFloat(door.reach());
            writeDoorHitbox(buffer, door.closedHitbox());
            writeDoorHitbox(buffer, door.openHitbox());
            buffer.writeBoolean(door.autoCloseOnMount());
            buffer.writeBoolean(door.autoCloseOnEngineStart());
            buffer.writeUtf(door.openSound() == null ? "" : door.openSound(), 128);
            buffer.writeUtf(door.closeSound() == null ? "" : door.closeSound(), 128);
        }
        LightsSync lights = value.lights();
        buffer.writeBoolean(lights.enabled());
        buffer.writeBoolean(lights.defaultOn());
        buffer.writeUtf(lights.lightsSha256() == null ? "" : lights.lightsSha256(), 64);
        buffer.writeFloat(lights.lodDistance());
        GearSync gear = value.landingGear();
        buffer.writeBoolean(gear.enabled());
        buffer.writeBoolean(gear.deployedByDefault());
        buffer.writeUtf(gear.gearVariable(), 64);
        buffer.writeUtf(gear.hatchVariable(), 64);
        buffer.writeVarInt(gear.moveTicks());
    }

    private static ActuatorSync readActuatorSync(RegistryFriendlyByteBuf buffer) {
        int doorCount = Math.min(PackSecurity.MAX_DOORS, Math.max(0, buffer.readVarInt()));
        List<DoorSync> doors = new ArrayList<>(doorCount);
        for (int i = 0; i < doorCount; i++) {
            doors.add(new DoorSync(buffer.readUtf(64), buffer.readUtf(64), buffer.readVarInt(),
                    buffer.readFloat(), readDoorHitbox(buffer), readDoorHitbox(buffer),
                    buffer.readBoolean(), buffer.readBoolean(),
                    buffer.readUtf(128), buffer.readUtf(128)));
        }
        LightsSync lights = new LightsSync(buffer.readBoolean(), buffer.readBoolean(),
                buffer.readUtf(64), buffer.readFloat());
        GearSync gear = new GearSync(buffer.readBoolean(), buffer.readBoolean(),
                buffer.readUtf(64), buffer.readUtf(64), buffer.readVarInt());
        return new ActuatorSync(doors, lights, gear);
    }

    private static void writeDoorHitbox(RegistryFriendlyByteBuf buffer, DoorHitbox hitbox) {
        DoorHitbox value = hitbox == null ? DoorHitbox.DEFAULT : hitbox;
        buffer.writeFloat(value.centerX());
        buffer.writeFloat(value.centerY());
        buffer.writeFloat(value.centerZ());
        buffer.writeFloat(value.halfX());
        buffer.writeFloat(value.halfY());
        buffer.writeFloat(value.halfZ());
    }

    private static DoorHitbox readDoorHitbox(RegistryFriendlyByteBuf buffer) {
        return new DoorHitbox(buffer.readFloat(), buffer.readFloat(), buffer.readFloat(),
                buffer.readFloat(), buffer.readFloat(), buffer.readFloat());
    }

    private static void writeRenderSync(RegistryFriendlyByteBuf buffer, RenderSync sync) {
        RenderSync value = sync == null ? RenderSync.DEFAULT : sync;
        buffer.writeVarInt(value.translucentParts().size());
        for (String part : value.translucentParts()) {
            buffer.writeUtf(part, 128);
        }
        buffer.writeVarInt(value.propellerBlurs().size());
        for (PropellerBlurSync blur : value.propellerBlurs()) {
            buffer.writeUtf(blur.bladeBone(), 128);
            buffer.writeUtf(blur.blurBone(), 128);
            buffer.writeFloat(blur.blurStart());
            buffer.writeFloat(blur.blurFull());
        }
    }

    private static RenderSync readRenderSync(RegistryFriendlyByteBuf buffer) {
        int partCount = Math.min(PackSecurity.MAX_TRANSLUCENT_PARTS,
                Math.max(0, buffer.readVarInt()));
        List<String> parts = new ArrayList<>(partCount);
        for (int i = 0; i < partCount; i++) {
            parts.add(buffer.readUtf(128));
        }
        int blurCount = Math.min(PackSecurity.MAX_PROPELLER_BLURS,
                Math.max(0, buffer.readVarInt()));
        List<PropellerBlurSync> blurs = new ArrayList<>(blurCount);
        for (int i = 0; i < blurCount; i++) {
            blurs.add(new PropellerBlurSync(buffer.readUtf(128), buffer.readUtf(128),
                    buffer.readFloat(), buffer.readFloat()));
        }
        return new RenderSync(parts, blurs);
    }

    private static void writeLoopProfile(RegistryFriendlyByteBuf buffer, LoopSoundProfile profile) {
        LoopSoundProfile value = profile == null ? LoopSoundProfile.NONE : profile;
        buffer.writeUtf(value.startKey(), 64);
        buffer.writeUtf(value.stopKey(), 64);
        buffer.writeUtf(value.sputterKey(), 64);
        buffer.writeUtf(value.crankKey(), 64);
        buffer.writeUtf(value.crankInsideKey(), 64);
        buffer.writeVarInt(value.bands().size());
        for (RpmBand band : value.bands()) {
            buffer.writeUtf(band.exteriorKey(), 64);
            buffer.writeUtf(band.interiorKey(), 64);
            buffer.writeUtf(band.distantKey(), 64);
            buffer.writeUtf(band.farDistantKey(), 64);
            buffer.writeFloat(band.center());
            buffer.writeFloat(band.width());
            buffer.writeFloat(band.pitchMin());
            buffer.writeFloat(band.pitchMax());
            buffer.writeFloat(band.volume());
        }
        buffer.writeFloat(value.distantStart());
        buffer.writeFloat(value.farDistantStart());
        buffer.writeFloat(value.maxDistance());
        buffer.writeFloat(value.interiorMix());
        buffer.writeFloat(value.exteriorMix());
    }

    private static LoopSoundProfile readLoopProfile(RegistryFriendlyByteBuf buffer) {
        String start = buffer.readUtf(64);
        String stop = buffer.readUtf(64);
        String sputter = buffer.readUtf(64);
        String crank = buffer.readUtf(64);
        String crankInside = buffer.readUtf(64);
        int bandCount = Math.min(LoopSoundProfile.MAX_BANDS, Math.max(0, buffer.readVarInt()));
        List<RpmBand> bands = new ArrayList<>(bandCount);
        for (int i = 0; i < bandCount; i++) {
            bands.add(new RpmBand(buffer.readUtf(64), buffer.readUtf(64), buffer.readUtf(64),
                    buffer.readUtf(64), buffer.readFloat(), buffer.readFloat(),
                    buffer.readFloat(), buffer.readFloat(), buffer.readFloat()));
        }
        return new LoopSoundProfile(start, stop, sputter, crank, crankInside, bands,
                buffer.readFloat(), buffer.readFloat(), buffer.readFloat(),
                buffer.readFloat(), buffer.readFloat());
    }
}
