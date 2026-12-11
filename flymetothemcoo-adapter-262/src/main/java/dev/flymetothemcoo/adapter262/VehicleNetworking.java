package dev.flymetothemcoo.adapter262;

import dev.flymetothemcoo.adapter262.net.VehicleProtocol;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import dev.flymetothemcoo.core.ia.TrailEmitterConfig;
import java.util.ArrayList;
import java.util.List;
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
        PayloadTypeRegistry.serverboundPlay().register(DismountPayload.TYPE, DismountPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(HudPayload.TYPE, HudPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(ProxyConfigPayload.TYPE, ProxyConfigPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(ProxyTelemetryPayload.TYPE, ProxyTelemetryPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(ProxyRemovePayload.TYPE, ProxyRemovePayload.CODEC);
    }

    public record ControlPayload(int seq, float throttle, float steer, float pitch, boolean brake)
            implements CustomPacketPayload {
        public static final Type<ControlPayload> TYPE = new Type<>(
                VehicleProtocol.v3("control"));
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

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Dedicated dismount request; the server validates the ridden proxy and its owner. */
    public record DismountPayload(int seq) implements CustomPacketPayload {
        public static final Type<DismountPayload> TYPE = new Type<>(
                VehicleProtocol.v3("dismount"));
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
     * alerts already include the owner's per-instance alert toggles. {@code flightSimulator} tells
     * the client that the external simulator may take over input generation for this instance.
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
                VehicleProtocol.v3("hud"));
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
            float soundPitch) implements CustomPacketPayload {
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
                    flightSimulatorToggle, trails, "", "", 0.35f, 1.0f);
        }

        public static final Type<ProxyConfigPayload> TYPE = new Type<>(
                VehicleProtocol.v3("proxy_config"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ProxyConfigPayload> CODEC =
                StreamCodec.of(
                        (buffer, p) -> {
                            buffer.writeVarInt(p.entityId);
                            buffer.writeUtf(p.definitionId == null ? "" : p.definitionId);
                            buffer.writeUtf(p.modelFile == null ? "" : p.modelFile);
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
                            buffer.writeUtf(p.instanceId == null ? "" : p.instanceId, 36);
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
                            buffer.writeUtf(p.engineSound == null ? "" : p.engineSound);
                            buffer.writeUtf(p.engineStartSound == null ? "" : p.engineStartSound);
                            buffer.writeFloat(p.soundVolume);
                            buffer.writeFloat(p.soundPitch);
                        },
                        buffer -> {
                            int entityId = buffer.readVarInt();
                            String definitionId = buffer.readUtf();
                            String modelFile = buffer.readUtf();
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
                            String instanceId = buffer.readUtf(36);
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
                            String engineSound = buffer.readUtf();
                            String engineStartSound = buffer.readUtf();
                            float soundVolume = buffer.readFloat();
                            float soundPitch = buffer.readFloat();
                            return new ProxyConfigPayload(entityId, definitionId, modelFile,
                                    hitboxWidth, hitboxHeight, seatX, seatY, seatZ, camOffsetX,
                                    camOffsetY, camOffsetZ, thirdPersonDistance, yawSpeed,
                                    pitchSpeed, modelScale, lodDistance, eyeHeight,
                                    thirdPersonYOffset, thirdPersonPitchOffset,
                                    mouseFlightEnabled, mouseFlightSensitivity,
                                    mouseFlightDeadzone, airplane, instanceId,
                                    flightSimulatorSupported, flightSimulatorToggle, trails,
                                    engineSound, engineStartSound, soundVolume, soundPitch);
                        });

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
                VehicleProtocol.v3("proxy_remove"));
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
            boolean flightSimulator) implements CustomPacketPayload {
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
                VehicleProtocol.v3("proxy_telemetry"));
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
                                buffer.readBoolean()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}