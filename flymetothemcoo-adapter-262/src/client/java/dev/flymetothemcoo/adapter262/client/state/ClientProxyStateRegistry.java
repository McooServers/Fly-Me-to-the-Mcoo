package dev.flymetothemcoo.adapter262.client.state;

import dev.flymetothemcoo.core.physics.AircraftAttitude;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ActuatorSync;
import dev.flymetothemcoo.adapter262.VehicleNetworking.DoorSync;
import dev.flymetothemcoo.adapter262.VehicleNetworking.GearSync;
import dev.flymetothemcoo.adapter262.VehicleNetworking.PilotTelemetryPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.PropellerBlurSync;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyConfigPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyFlightLimitsPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyFlightParamsPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyGroundConfigPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyGroundTelemetryPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyModelRenderPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyRemovePayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxySoundRevPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyTelemetryPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.RenderSync;
import dev.flymetothemcoo.adapter262.client.audio.DynamicOggSoundEngine;
import dev.flymetothemcoo.adapter262.client.compat.McooFlightSimCompat;
import dev.flymetothemcoo.adapter262.client.hud.VehicleHudState;
import dev.flymetothemcoo.adapter262.client.net.ClientHandshake;
import dev.flymetothemcoo.adapter262.client.net.ClientModelCache;
import dev.flymetothemcoo.adapter262.client.net.T5TrafficProbe;
import dev.flymetothemcoo.adapter262.client.render.bbmodel.BBModelLoader;
import dev.flymetothemcoo.adapter262.client.render.bbmodel.ExhaustPort;
import dev.flymetothemcoo.api.EngineStatus;
import dev.flymetothemcoo.adapter262.client.render.WingWake;
import dev.flymetothemcoo.adapter262.proxy.EntityProxyAccess;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import dev.flymetothemcoo.core.ProxyModelRegistry;
import dev.flymetothemcoo.core.net.GroundTelemetrySmoother;
import dev.flymetothemcoo.core.physics.GroundProfile;
import dev.flymetothemcoo.core.physics.GroundStateSnapshot;
import dev.flymetothemcoo.core.physics.GroundVisualSuspension;
import dev.flymetothemcoo.core.actuator.ActuatorConfig;
import dev.flymetothemcoo.core.actuator.ActuatorFlags;
import dev.flymetothemcoo.core.actuator.DoorAnimator;
import dev.flymetothemcoo.core.actuator.DoorConfig;
import dev.flymetothemcoo.core.actuator.LandingGearAnimator;
import dev.flymetothemcoo.core.actuator.LandingGearConfig;
import dev.flymetothemcoo.core.actuator.LightsConfig;
import dev.flymetothemcoo.core.ia.InterpolatedFloat;
import dev.flymetothemcoo.core.ia.GroundEngineSoundState;
import dev.flymetothemcoo.core.net.VehiclePoseBuffer;
import dev.flymetothemcoo.core.render.PropellerBlurConfig;
import dev.flymetothemcoo.core.render.RenderConfig;
import dev.flymetothemcoo.api.GroundVehicleParams;
import dev.flymetothemcoo.api.GroundVehicleStatus;
import dev.flymetothemcoo.api.VehicleAttitude;
import dev.flymetothemcoo.api.VehicleFlightParams;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLevelEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Client-side mirror of active proxy configuration, entity-to-definition model bindings, and
 * smoothed flight telemetry. Populated strictly from server payloads; never exists on vanilla clients.
 */
public final class ClientProxyStateRegistry {
    private static final Logger LOGGER = LoggerFactory.getLogger(FlyMeToTheMcoo.MOD_ID + "/proxy_state");
    private static final Map<Integer, ClientProxyState> STATES = new ConcurrentHashMap<>();
    private static final ProxyModelRegistry MODEL_REGISTRY = new ProxyModelRegistry();
    /** Bounded downward terrain probe budget for read-only flight-parameter queries. */
    private static final int MAX_GROUND_SCAN_BLOCKS = 256;
    private static final double GROUND_CONTACT_MARGIN = 0.25;
    /** Reused per calling thread; API queries may run on the client thread or a HUD thread. */
    private static final ThreadLocal<BlockPos.MutableBlockPos> GROUND_CURSOR =
            ThreadLocal.withInitial(BlockPos.MutableBlockPos::new);
    /** Detect dimension/world swaps so loop audio never survives into the next level. */
    private static net.minecraft.world.level.Level lastLevel;
    private static int clientTick;

    private ClientProxyStateRegistry() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(dev.flymetothemcoo.adapter262.VehicleNetworking.RotorTelemetry.TYPE,
                (p,context) -> context.client().execute(() -> {
                    var s = STATES.get(p.entityId());
                    if (s != null && s.config != null && p.instanceId().toString().equals(s.config.instanceId())) {
                        s.rotor = p.status();
                        s.rotorTick = clientTick;
                    }
                }));
        ClientPlayNetworking.registerGlobalReceiver(ProxyConfigPayload.TYPE,
                (payload, context) -> context.client().execute(() -> onConfig(context.client(), payload)));
        ClientPlayNetworking.registerGlobalReceiver(dev.flymetothemcoo.adapter262.VehicleNetworking.ProgramState.TYPE,
                (p,context) -> context.client().execute(() -> {
                    var s = STATES.get(p.entityId());
                    if (s != null && s.config != null && p.instanceId().toString().equals(s.config.instanceId())) {
                        s.program = p.program();
                        s.programAnimation.accept(s.program,clientTick+(double)partialTick(context.client()));
                    }
                }));
        ClientPlayNetworking.registerGlobalReceiver(ProxyTelemetryPayload.TYPE,
                (payload, context) -> context.client().execute(() -> onTelemetry(context.client(), payload)));
        ClientPlayNetworking.registerGlobalReceiver(ProxyGroundTelemetryPayload.TYPE,
                (payload, context) -> context.client().execute(() -> onGroundTelemetry(payload)));
        ClientPlayNetworking.registerGlobalReceiver(ProxyGroundConfigPayload.TYPE,
                (payload, context) -> context.client().execute(() -> onGroundConfig(payload)));
        ClientPlayNetworking.registerGlobalReceiver(PilotTelemetryPayload.TYPE,
                (payload, context) -> context.client().execute(() -> onPilotTelemetry(context.client(), payload)));
        ClientPlayNetworking.registerGlobalReceiver(ProxyFlightLimitsPayload.TYPE,
                (payload, context) -> context.client().execute(() -> {
                    ClientProxyState state = STATES.get(payload.entityId());
                    if (state != null && payload.instanceId().equals(state.controlId)) {
                        state.flightLimits = payload;
                    }
                }));
        ClientPlayNetworking.registerGlobalReceiver(ProxyFlightParamsPayload.TYPE,
                (payload, context) -> context.client().execute(() -> onFlightParams(payload)));
        ClientPlayNetworking.registerGlobalReceiver(ProxyModelRenderPayload.TYPE,
                (payload, context) -> context.client().execute(() -> onModelRender(payload)));
        ClientPlayNetworking.registerGlobalReceiver(ProxySoundRevPayload.TYPE,
                (payload, context) -> context.client().execute(() -> onSoundRev(payload)));
        ClientPlayNetworking.registerGlobalReceiver(ProxyRemovePayload.TYPE,
                (payload, context) -> context.client().execute(() -> remove(payload.entityId())));
        ClientTickEvents.START_CLIENT_TICK.register(ClientProxyStateRegistry::tickClient);
        ClientTickEvents.END_CLIENT_TICK.register(ClientProxyStateRegistry::tickEffects);
        ClientLevelEvents.AFTER_CLIENT_LEVEL_CHANGE.register((client, level) -> clearLevel());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            clearLevel();
            ClientModelCache.clear(client);
            BBModelLoader.clearMissing();
            VehicleEngineSoundController.stopAll(client);
            DynamicOggSoundEngine.stopAll(client);
            VehicleTrailController.clear();
            VehicleMountSoundController.reset();
        });
    }

    static void clearLevel() {
        STATES.clear();
        MODEL_REGISTRY.clear();
        VehicleHudState.clear();
        McooFlightSimCompat.reset();
        dev.flymetothemcoo.adapter262.client.compat.GroundControlProviderBridge.reset();
    }

    public static ClientProxyState get(Entity entity) {
        if (entity == null || STATES.isEmpty()) {
            return null;
        }
        Integer id = safeEntityId(entity);
        return id == null ? null : STATES.get(id);
    }

    public static boolean isManagedProxy(Entity entity) {
        if (entity == null || STATES.isEmpty()) {
            return false;
        }
        Integer id = safeEntityId(entity);
        return id != null && STATES.containsKey(id);
    }

    /** True once a managed proxy received its first authoritative position telemetry. */
    public static boolean isPositionManaged(Entity entity) {
        ClientProxyState state = get(entity);
        return state != null && state.posInitialized;
    }

    public static Optional<Identifier> resolveModelId(Entity entity) {
        Integer id = safeEntityId(entity);
        if (id == null) {
            return Optional.empty();
        }
        return MODEL_REGISTRY.resolveModelFile(
                        id,
                        ClientModelCache::modelFileOf,
                        file -> BBModelLoader.isAvailable(ClientModelCache.resolveIdentifier(file)))
                .map(ClientModelCache::resolveIdentifier);
    }

    public static Optional<String> definitionOf(Entity entity) {
        Integer id = safeEntityId(entity);
        return id == null ? Optional.empty() : MODEL_REGISTRY.definitionOf(id);
    }

    /**
     * MC 26.2 throws {@link IllegalStateException} when {@code Entity#getId()} is called during
     * {@code recreateFromPacket -> snapTo -> setOldPosAndRot} before the entity ID is assigned.
     */
    private static Integer safeEntityId(Entity entity) {
        if (entity == null) {
            return null;
        }
        try {
            return entity.getId();
        } catch (IllegalStateException unassigned) {
            return null;
        }
    }

    public static int boundModelCount() {
        return MODEL_REGISTRY.size();
    }

    public static Map<Integer, ProxyModelRegistry.Binding> modelBindingsSnapshot() {
        return MODEL_REGISTRY.snapshot();
    }

    /** Immutable view for the opt-in Phase 3 probe; never used on the render hot path. */
    public static Map<Integer, ClientProxyState> stateSnapshot() {
        return Map.copyOf(STATES);
    }

    /** Shared gate for local status, attitude and flight parameters, independent of providers. */
    public static ClientProxyState currentPilot() {
        Minecraft client = Minecraft.getInstance();
        if (!ClientHandshake.isOperational() || client.player == null || client.level == null) {
            return null;
        }
        Entity vehicle = client.player.getVehicle();
        if (vehicle == null || vehicle.isRemoved() || vehicle.level() != client.level
                || vehicle.getFirstPassenger() != client.player) {
            return null;
        }
        ClientProxyState state = get(vehicle);
        return state != null && state.config != null && state.hasLiveTelemetry() ? state : null;
    }

    public static Optional<VehicleAttitude> currentVehicleAttitude() {
        ClientProxyState state = currentPilot();
        if (state == null) {
            return Optional.empty();
        }
        Minecraft client = Minecraft.getInstance();
        return Optional.of(attitudeOf(client, client.player.getVehicle(), state, partialTick(client)));
    }

    /**
     * Read-only API bridge: interpolated attitude of a tracked instance.
     *
     * @param instanceId server-issued instance UUID string
     */
    public static Optional<VehicleAttitude> vehicleAttitude(String instanceId) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || instanceId == null || instanceId.isBlank()) {
            return Optional.empty();
        }
        float partialTick = partialTick(client);
        for (Map.Entry<Integer, ClientProxyState> entry : STATES.entrySet()) {
            ClientProxyState state = entry.getValue();
            if (!state.hasTelemetry || state.config == null
                    || !instanceId.equals(state.config.instanceId())) {
                continue;
            }
            Entity vehicle = client.level.getEntity(entry.getKey());
            if (vehicle != null && !vehicle.isRemoved()) {
                return Optional.of(attitudeOf(client, vehicle, state, partialTick));
            }
        }
        return Optional.empty();
    }

    /**
     * Read-only API bridge: flight parameters of the vehicle currently ridden by the local player.
     * Terrain is probed locally from the interpolated position (bounded to 256 blocks downward).
     */
    public static Optional<VehicleFlightParams> currentVehicleFlightParams() {
        ClientProxyState state = currentPilot();
        if (state == null) {
            return Optional.empty();
        }
        Minecraft client = Minecraft.getInstance();
        return flightParamsOf(client, state, partialTick(client));
    }

    /**
     * Read-only API bridge: flight parameters of a tracked instance.
     *
     * @param instanceId server-issued instance UUID string
     */
    public static Optional<VehicleFlightParams> vehicleFlightParams(String instanceId) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || instanceId == null || instanceId.isBlank()) {
            return Optional.empty();
        }
        for (Map.Entry<Integer, ClientProxyState> entry : STATES.entrySet()) {
            ClientProxyState state = entry.getValue();
            if (!state.hasTelemetry || state.config == null
                    || !instanceId.equals(state.config.instanceId())) {
                continue;
            }
            Entity vehicle = client.level.getEntity(entry.getKey());
            if (vehicle != null && !vehicle.isRemoved()) {
                return flightParamsOf(client, state, partialTick(client));
            }
        }
        return Optional.empty();
    }

    private static float partialTick(Minecraft client) {
        return client.getDeltaTracker().getGameTimeDeltaPartialTick(true);
    }

    /**
     * Read-only API bridge: ground telemetry of the vehicle currently ridden by the local player.
     *
     * @return ground snapshot, or empty for AIR vehicles or before the first ground sample
     */
    public static Optional<GroundVehicleStatus> currentGroundStatus() {
        ClientProxyState state = currentPilot();
        if (state == null || !state.hasLiveGroundTelemetry()) {
            return Optional.empty();
        }
        return groundStatusOf(state, partialTick(Minecraft.getInstance()));
    }

    /**
     * Read-only API bridge: ground telemetry of any tracked instance that received the optional
     * ground telemetry channel. The local player does not have to be the pilot.
     *
     * @param instanceId server-issued instance UUID string
     */
    public static Optional<GroundVehicleStatus> groundStatus(String instanceId) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || instanceId == null || instanceId.isBlank()) {
            return Optional.empty();
        }
        float partialTick = partialTick(client);
        for (Map.Entry<Integer, ClientProxyState> entry : STATES.entrySet()) {
            ClientProxyState state = entry.getValue();
            if (!state.hasTelemetry || state.config == null
                    || !instanceId.equals(state.config.instanceId())
                    || !state.hasLiveTelemetry() || !state.hasLiveGroundTelemetry()) {
                continue;
            }
            Entity vehicle = client.level.getEntity(entry.getKey());
            if (vehicle != null && !vehicle.isRemoved()) {
                Optional<GroundVehicleStatus> status = groundStatusOf(state, partialTick);
                if (status.isPresent()) {
                    return status;
                }
            }
        }
        return Optional.empty();
    }

    /**
     * Read-only API bridge: ground envelope parameters of the vehicle currently ridden by the local
     * player.
     *
     * @return ground parameters, or empty for AIR vehicles or before the config arrives
     */
    public static Optional<GroundVehicleParams> currentGroundParams() {
        return groundParamsOf(currentPilot());
    }

    /**
     * Read-only API bridge: ground envelope parameters of any tracked GROUND instance that
     * received the optional {@code proxy_ground_config} channel.
     *
     * @param instanceId server-issued instance UUID string
     */
    public static Optional<GroundVehicleParams> groundParams(String instanceId) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || instanceId == null || instanceId.isBlank()) {
            return Optional.empty();
        }
        for (Map.Entry<Integer, ClientProxyState> entry : STATES.entrySet()) {
            ClientProxyState state = entry.getValue();
            if (!state.hasTelemetry || state.config == null
                    || !instanceId.equals(state.config.instanceId())) {
                continue;
            }
            Entity vehicle = client.level.getEntity(entry.getKey());
            if (vehicle != null && !vehicle.isRemoved()) {
                Optional<GroundVehicleParams> params = groundParamsOf(state);
                if (params.isPresent()) {
                    return params;
                }
            }
        }
        return Optional.empty();
    }

    /**
     * Pure construction seam for unit tests: builds the API snapshot from one tracked ground
     * state. Never reads global client state beyond the supplied state.
     */
    static Optional<GroundVehicleStatus> groundStatusOf(ClientProxyState state, float partialTick) {
        if (state == null || state.config == null || state.config.airplane()
                || !state.hasGroundTelemetry) {
            return Optional.empty();
        }
        int serverTick = state.poseBuffer.isInitialized()
                ? state.poseBuffer.latestServerTick() : 0;
        var ground = state.groundTelemetry;
        return Optional.of(new GroundVehicleStatus(
                state.config.instanceId(),
                state.config.definitionId(),
                serverTick,
                partialTick,
                ground.forwardSpeedMps(partialTick),
                ground.wheelSpinDeg(partialTick),
                ground.wheelSteerDeg(partialTick),
                ground.steeringWheelNorm(partialTick),
                ground.driftAngleDeg(partialTick),
                ground.bodyPitchDynDeg(partialTick),
                ground.bodyRollDynDeg(partialTick),
                ground.suspensionFl(partialTick),
                ground.suspensionFr(partialTick),
                ground.suspensionRl(partialTick),
                ground.suspensionRr(partialTick),
                state.groundBraking,
                state.groundReversing,
                state.groundHandbraking,
                state.groundDrifting,
                state.groundOnGround,
                state.groundTurnLeft,
                state.groundTurnRight,
                state.groundHazard,
                ground.launchCharge(partialTick)));
    }

    /** Pure construction seam for unit tests: builds ground parameters or empty for AIR. */
    static Optional<GroundVehicleParams> groundParamsOf(ClientProxyState state) {
        if (state == null || state.config == null || state.config.airplane()
                || state.groundConfig == null) {
            return Optional.empty();
        }
        ProxyGroundConfigPayload params = state.groundConfig;
        return Optional.of(new GroundVehicleParams(
                state.config.instanceId(),
                state.config.definitionId(),
                params.groundProfile(),
                params.maxForwardSpeed(),
                params.maxReverseSpeed(),
                params.stepHeight(),
                params.wheelRadius(),
                params.wheelbase(),
                params.trackWidth(),
                params.collisionSafeSpeed(),
                params.launchControlEnabled(),
                params.launchChargeSeconds(),
                params.launchSpeedRatio(),
                params.revSoundSupported()));
    }

    public static Optional<dev.flymetothemcoo.api.RotorStatus> rotorStatus(String id) {
        var level = Minecraft.getInstance().level;
        if (level == null) return Optional.empty();
        for (var entry : STATES.entrySet()) {
            var s = entry.getValue();
            if (s.config == null || !id.equals(s.config.instanceId()) || !s.hasLiveTelemetry()
                    || clientTick-s.rotorTick > 10 || !"HELICOPTER".equals(flightProfileOf(s))) continue;
            var entity = level.getEntity(entry.getKey());
            if (entity != null && !entity.isRemoved()) return Optional.ofNullable(s.rotor);
        }
        return Optional.empty();
    }

    public static Optional<dev.flymetothemcoo.api.ShipProgram> shipProgram(String id) {
        var level = Minecraft.getInstance().level;
        if (level == null) return Optional.empty();
        for (var entry : STATES.entrySet()) {
            var s = entry.getValue();
            if (s.config == null || !id.equals(s.config.instanceId()) || !s.hasLiveTelemetry()
                    || !"SPACESHIP".equals(flightProfileOf(s))) continue;
            var entity = level.getEntity(entry.getKey());
            if (entity != null && !entity.isRemoved()) return Optional.of(s.shipProgram());
        }
        return Optional.empty();
    }

    public static Optional<EngineStatus> engineStatus(String id) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) return Optional.empty();
        for (var entry : STATES.entrySet()) {
            var s = entry.getValue();
            if (s.config == null || !id.equals(s.config.instanceId()) || !s.hasLiveTelemetry()) continue;
            var entity = client.level.getEntity(entry.getKey());
            if (entity == null || entity.isRemoved()) return Optional.empty();
            var model = resolveModelId(entity).map(BBModelLoader::get).orElse(null);
            return Optional.of(ExhaustPort.snapshot(s, model == null ? java.util.List.of() : model.exhausts,
                    partialTick(client)));
        }
        return Optional.empty();
    }

    private static VehicleAttitude attitudeOf(Minecraft client, Entity vehicle,
                                              ClientProxyState state, float partialTick) {
        ProxyConfigPayload config = state.config;
        Entity firstPassenger = vehicle.getFirstPassenger();
        return new VehicleAttitude(
                config.instanceId(),
                config.definitionId(),
                flightProfileOf(state),
                state.posX(partialTick),
                state.posY(partialTick),
                state.posZ(partialTick),
                state.vx,
                state.vy,
                state.vz,
                state.yaw(partialTick),
                state.pitch(partialTick),
                state.roll(partialTick),
                state.onGround,
                firstPassenger != null,
                firstPassenger != null && firstPassenger == client.player,
                partialTick);
    }

    private static Optional<VehicleFlightParams> flightParamsOf(Minecraft client,
                                                                 ClientProxyState state,
                                                                 float partialTick) {
        ProxyFlightParamsPayload params = state.flightParams;
        if (params == null) {
            return Optional.empty();
        }
        double y = state.posY(partialTick);
        double groundY = scanGroundY(client,
                state.posX(partialTick), y, state.posZ(partialTick));
        double agl = Double.isFinite(groundY) ? y - groundY : Double.NaN;
        ProxyFlightLimitsPayload limits = state.flightLimits;
        return Optional.of(new VehicleFlightParams(
                state.config.instanceId(),
                state.config.definitionId(),
                params.flightProfile(),
                params.engineSpeed(),
                params.yawSpeed(),
                params.pitchSpeed(),
                params.lift(),
                params.glideFactor(),
                params.rollFactor(),
                params.mass(),
                groundY,
                agl,
                limits == null ? Float.NaN : limits.stallSpeed(),
                limits == null ? Float.NaN : limits.maxSpeed(),
                limits == null ? Double.NaN : limits.maxAltitude(),
                limits == null ? Float.NaN : limits.maxPitch(),
                limits == null ? Float.NaN : limits.maxRoll(),
                limits == null ? Float.NaN : limits.collisionSafeSpeed(),
                limits == null ? Float.NaN : limits.groundTaxiSpeed()));
    }

    private static String flightProfileOf(ClientProxyState state) {
        return state.flightParams == null ? "" : state.flightParams.flightProfile();
    }

    /**
     * Finds the highest collision top at or below {@code y} (with a small contact margin), using a
     * reusable mutable cursor and a hard 256-block budget. Returns NaN when the box is unknown.
     */
    private static double scanGroundY(Minecraft client, double x, double y, double z) {
        if (client.level == null
                || !Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
            return Double.NaN;
        }
        int blockX = (int) Math.floor(x);
        int blockZ = (int) Math.floor(z);
        int startY = (int) Math.floor(y);
        int lowestY = Math.max(client.level.getMinY(), startY - MAX_GROUND_SCAN_BLOCKS + 1);
        BlockPos.MutableBlockPos cursor = GROUND_CURSOR.get();
        for (int blockY = startY; blockY >= lowestY; blockY--) {
            cursor.set(blockX, blockY, blockZ);
            var shape = client.level.getBlockState(cursor)
                    .getCollisionShape(client.level, cursor);
            if (!shape.isEmpty()) {
                double top = blockY + shape.max(Direction.Axis.Y);
                if (top <= y + GROUND_CONTACT_MARGIN) {
                    return top;
                }
            }
        }
        return Double.NaN;
    }

    /**
     * Logs near→far / far→near LOD transitions once per change (never per frame). Called by the
     * world renderer with the pack's synced {@code lod_distance}.
     */
    public static void noteLodState(Entity entity, boolean far, double distanceToCameraSq,
                                    float lodDistance) {
        ClientProxyState state = get(entity);
        if (state == null) {
            return;
        }
        Boolean previous = state.lastLodFar;
        if (previous != null && previous == far) {
            return;
        }
        state.lastLodFar = far;
        LOGGER.info("[lod] entityId={} def={} far={} distance={} threshold={}",
                entity.getId(), MODEL_REGISTRY.definitionOf(entity.getId()).orElse("?"), far,
                String.format(java.util.Locale.ROOT, "%.2f", Math.sqrt(distanceToCameraSq)),
                String.format(java.util.Locale.ROOT, "%.2f", lodDistance));
    }

    static void remove(int entityId) {
        ClientProxyState removed = STATES.remove(entityId);
        if (removed != null) {
            VehicleHudState.clearInstance(entityId, removed.controlId);
        }
        MODEL_REGISTRY.unbind(entityId);
        VehicleEngineSoundController.stopEntity(entityId);
    }

    static void onConfig(Minecraft client, ProxyConfigPayload payload) {
        ClientProxyState state = STATES.computeIfAbsent(payload.entityId(), id -> new ClientProxyState());
        if (state.config != null && !state.config.instanceId().equals(payload.instanceId())) {
            VehicleHudState.clearInstance(payload.entityId(), state.controlId);
            state = new ClientProxyState();
            STATES.put(payload.entityId(), state);
        }
        applyConfig(state, payload);
        MODEL_REGISTRY.bind(payload.entityId(), payload.definitionId(), payload.modelFile());
        if (client != null && client.level != null) {
            Entity entity = client.level.getEntity(payload.entityId());
            if (entity != null) {
                applyConfigToEntity(entity, payload);
            }
        }
    }

    /** Pure config application seam; global entity/model bookkeeping stays in {@link #onConfig}. */
    static void applyConfig(ClientProxyState state, ProxyConfigPayload payload) {
        if (state.config != null && !state.config.trails().equals(payload.trails())) {
            state.wingWake = null;
        }
        state.config = payload;
        state.flightLimits = null;
        try {
            state.controlId = UUID.fromString(payload.instanceId());
        } catch (IllegalArgumentException invalid) {
            state.controlId = null;
        }
        state.actuatorConfig = toActuatorConfig(payload.actuators());
        state.renderConfig = toRenderConfig(payload.render());
        state.prevEnginePower = 0f;
        state.engineSpinUpStrength = 0f;
        state.engineSoundTimer = 0f;
        state.wasEngineActive = false;
    }

    private static void onPilotTelemetry(Minecraft client, PilotTelemetryPayload frame) {
        ProxyTelemetryPayload pose = frame.telemetry();
        ClientProxyState state = STATES.get(pose.entityId());
        if (state == null || !frame.instanceId().equals(state.controlId)
                || pose.serverTick() < state.poseBuffer.latestServerTick()) {
            return;
        }
        onTelemetry(client, pose);
        if (state == currentPilot()) {
            T5TrafficProbe.onHudReceived();
            VehicleHudState.acceptPilot(state, frame);
        }
    }

    static void onTelemetry(Minecraft client, ProxyTelemetryPayload payload) {
        T5TrafficProbe.onTelemetryReceived();
        ClientProxyState state = STATES.computeIfAbsent(payload.entityId(), id -> new ClientProxyState());
        applyTelemetry(state, payload);
    }

    /** Pure telemetry application seam shared by the network handler and regression tests. */
    static void applyTelemetry(ClientProxyState state, ProxyTelemetryPayload payload) {
        state.enginePower = payload.enginePower();
        state.engineTarget = payload.engineTarget();
        state.targetPressingX = payload.pressingX();
        state.targetPressingY = payload.pressingY();
        state.targetPressingZ = payload.pressingZ();
        state.vx = payload.vx();
        state.vy = payload.vy();
        state.vz = payload.vz();
        int serverTick = payload.serverTick();
        if (serverTick <= 0) {
            // Compatibility constructor (no authoritative stamp): keep a monotonic 10 Hz timeline.
            serverTick = state.poseBuffer.isInitialized()
                    ? state.poseBuffer.latestServerTick() + 2 : 1;
        }
        state.poseBuffer.push(serverTick, payload.x(), payload.y(), payload.z(),
                payload.vx(), payload.vy(), payload.vz(),
                payload.yaw(), payload.pitch(), payload.roll());
        syncPose(state);
        state.onGround = payload.onGround();
        state.afterburner = payload.afterburner();
        state.lowFuelAlert = payload.lowFuelAlert();
        state.lowHealthAlert = payload.lowHealthAlert();
        state.flightSimulator = payload.flightSimulator();
        int previousFlags = state.actuatorFlags;
        boolean firstActuatorSample = !state.actuatorInitialized;
        state.actuatorFlags = payload.actuatorFlags();
        if (firstActuatorSample) {
            snapActuatorProgress(state);
        } else {
            noteDoorDirectionChanges(state, previousFlags);
        }
        state.hasTelemetry = true;
        state.telemetryTick = clientTick;
    }

    /**
     * Accepts one 10 Hz ground telemetry frame. Flags take effect immediately (lamp/HUD state),
     * while continuous channels are smoothed by {@link GroundTelemetrySmoother}; wheel spin is
     * extrapolated from its measured angular velocity so 10 Hz packets never stutter the wheels.
     */
    static void onGroundTelemetry(ProxyGroundTelemetryPayload payload) {
        ClientProxyState state = STATES.get(payload.entityId());
        if (state == null) {
            return;
        }
        applyGroundTelemetry(state, payload);
    }

    /** Pure ground-frame application seam shared by the network handler and regression tests. */
    static void applyGroundTelemetry(ClientProxyState state, ProxyGroundTelemetryPayload payload) {
        state.hasGroundTelemetry = true;
        state.groundTelemetryTick = clientTick;
        state.groundBraking = payload.braking();
        state.groundHandbraking = payload.handbraking();
        state.groundReversing = payload.reversing();
        state.groundDrifting = payload.drifting();
        state.groundOnGround = payload.onGround();
        state.groundLaunchCharge = payload.launchCharge();
        state.groundTurnLeft = payload.turnLeft();
        state.groundTurnRight = payload.turnRight();
        state.groundHazard = payload.hazard();
        state.groundTelemetry.accept(new GroundStateSnapshot(
                payload.wheelSpinDeg(), payload.wheelSteerDeg(), payload.steeringWheelNorm(),
                payload.forwardSpeedMps(), payload.speedMps(), payload.driftAngleDeg(),
                payload.bodyPitchDynDeg(), payload.bodyRollDynDeg(),
                payload.suspensionFl(), payload.suspensionFr(), payload.suspensionRl(),
                payload.suspensionRr(), payload.braking(), payload.reversing(),
                payload.handbraking(), payload.drifting(), payload.onGround(),
                payload.launchCharge(), payload.turnLeft(), payload.turnRight(),
                payload.hazard()));
    }

    private static void onFlightParams(ProxyFlightParamsPayload payload) {
        ClientProxyState state = STATES.computeIfAbsent(payload.entityId(),
                id -> new ClientProxyState());
        state.flightParams = payload;
    }

    /** Optional GROUND-only envelope; AIR vehicles never receive this channel. */
    private static void onGroundConfig(ProxyGroundConfigPayload payload) {
        ClientProxyState state = STATES.computeIfAbsent(payload.entityId(),
                id -> new ClientProxyState());
        state.groundConfig = payload;
        // A definition/config switch starts a new heave timeline instead of replaying the old one.
        state.visualSuspension.reset();
    }

    private static void onModelRender(ProxyModelRenderPayload payload) {
        ClientProxyState state = STATES.computeIfAbsent(payload.entityId(),
                id -> new ClientProxyState());
        state.modelRender = payload;
    }

    private static void onSoundRev(ProxySoundRevPayload payload) {
        ClientProxyState state = STATES.computeIfAbsent(payload.entityId(),
                id -> new ClientProxyState());
        state.revConfig = payload;
    }

    /**
     * Mirrors the replay buffer's current/previous sample into the flat fields consumed by the
     * renderer, camera transform, trail, audio and input controllers. Runs once per client tick
     * (and once per packet) with no allocation.
     */
    static void syncPose(ClientProxyState state) {
        VehiclePoseBuffer buffer = state.poseBuffer;
        state.posInitialized = buffer.isInitialized();
        state.posX = buffer.posX();
        state.posY = buffer.posY();
        state.posZ = buffer.posZ();
        state.prevPosX = buffer.prevPosX();
        state.prevPosY = buffer.prevPosY();
        state.prevPosZ = buffer.prevPosZ();
        state.yaw = buffer.yaw();
        state.pitch = buffer.pitch();
        state.roll = buffer.roll();
        state.prevYaw = buffer.prevYaw();
        state.prevPitch = buffer.prevPitch();
        state.prevRoll = buffer.prevRoll();
    }

    /**
     * P6-14 follow-up: one client tick of the purely visual heave absorber. Only GROUND proxies
     * with live ground telemetry and a seeded replay pose participate; AIR vehicles reset the
     * absorber so a later ground definition can never inherit an old offset.
     */
    private static void updateGroundVisualSuspension(ClientProxyState state) {
        if (state.config == null || state.config.airplane()) {
            state.visualSuspension.reset();
            return;
        }
        if (!state.posInitialized || !state.hasGroundTelemetry
                || !state.groundTelemetry.isInitialized()) {
            return;
        }
        state.visualSuspension.update(state.posY, state.groundVisualProfile());
    }

    private static void tickClient(Minecraft client) {
        clientTick++;
        if (client.level == null) {
            lastLevel = null;
            clearLevel();
            return;
        }
        if (client.level != lastLevel) {
            lastLevel = client.level;
            VehicleEngineSoundController.stopAll(client);
            DynamicOggSoundEngine.stopAll(client);
        }
        Iterator<Map.Entry<Integer, ClientProxyState>> iterator = STATES.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Integer, ClientProxyState> entry = iterator.next();
            Entity entity = client.level.getEntity(entry.getKey());
            ClientProxyState state = entry.getValue();
            if (entity == null || entity.isRemoved()) {
                if (state.missingTicks++ > 40) {
                    iterator.remove();
                    MODEL_REGISTRY.unbind(entry.getKey());
                }
                continue;
            }
            state.missingTicks = 0;
            state.lightState.tick(client, entity);
            state.groundTelemetry.tick();

            if (state.config != null && !((EntityProxyAccess) entity).flyme$hasCustomDimensions()) {
                applyConfigToEntity(entity, state.config);
            }

            if (state.hasTelemetry) {
                tickActuatorProgress(state);
                // Replay the authoritative pose timeline; prevYaw/pitch/roll come from the buffer
                // so partial-tick lerp stays correct across jittered packet arrivals.
                state.poseBuffer.stepClientTick();
                syncPose(state);
                updateGroundVisualSuspension(state);
                state.engineRotation.update((state.engineRotation.getValue() + state.enginePower) % 1000.0f);
                state.pressingInterpolatedX.update(state.targetPressingX);
                state.pressingInterpolatedY.update(state.targetPressingY);
                state.pressingInterpolatedZ.update(state.targetPressingZ);
                // The only writer of the entity pose: never race un-smoothed raw telemetry in.
                // Position is written before ClientLevel ticks entities, so positionRider and the
                // camera see the smoothed pose for this tick.
                if (state.posInitialized) {
                    // Camera lerps xo/yo/zo; EntityRenderer.extractRenderState lerps xOld/yOld/zOld.
                    // MC 26.2 reads BOTH pairs, so restoring only xo made the model freeze at the
                    // new position every tick while the camera glided (visible 20 Hz tearing).
                    entity.xo = state.prevPosX;
                    entity.yo = state.prevPosY;
                    entity.zo = state.prevPosZ;
                    entity.xOld = state.prevPosX;
                    entity.yOld = state.prevPosY;
                    entity.zOld = state.prevPosZ;
                    entity.setPos(state.posX, state.posY, state.posZ);
                    entity.setDeltaMovement(0.0, 0.0, 0.0);
                    entity.setNoGravity(true);
                    if (entity.getInterpolation() != null
                            && entity.getInterpolation().hasActiveInterpolation()) {
                        // Vanilla tracks HappyGhast at 6.67 Hz; its 3-tick lerp would fight the
                        // authoritative 20 Hz smoothed position and re-introduce the stutter.
                        entity.getInterpolation().cancel();
                    }
                }
                entity.yRotO = state.prevYaw;
                entity.setYRot(state.yaw);
                entity.xRotO = state.prevPitch;
                entity.setXRot(state.pitch);
                ((EntityProxyAccess) entity).flyme$setFlightAttitude(state.yaw, state.pitch, state.roll);
            } else {
                state.yaw = entity.getYRot();
                state.pitch = entity.getXRot();
            }
        }
    }

    /** Vehicle trails, engine audio and saddle transitions; runs after entity ticks. */
    private static void tickEffects(Minecraft client) {
        if (client.level == null) {
            VehicleEngineSoundController.stopAll(client);
            DynamicOggSoundEngine.stopAll(client);
            VehicleTrailController.clear();
            VehicleMountSoundController.reset();
            return;
        }
        VehicleTrailController.tick(client, STATES);
        VehicleGroundEffectsController.tick(client, STATES);
        VehicleEngineSoundController.tick(client, STATES);
        DynamicOggSoundEngine.tick(client);
        VehicleMountSoundController.tick(client);
    }

    /** Package-private live view for the client effect controllers; never mutated by them. */
    static Map<Integer, ClientProxyState> activeStates() {
        return STATES;
    }

    private static void applyConfigToEntity(Entity entity, ProxyConfigPayload config) {
        EntityProxyAccess access = (EntityProxyAccess) entity;
        float eyeHeight = config.eyeHeight() > 0f ? config.eyeHeight() : config.hitboxHeight() * 0.85f;
        access.flyme$setCustomDimensions(config.hitboxWidth(), config.hitboxHeight(), eyeHeight);
        access.flyme$setSeatOffset(config.seatX(), config.seatY(), config.seatZ());
        entity.refreshDimensions();
        entity.blocksBuilding = true;
        entity.setNoGravity(true);
    }

    /** One-time conversion so render/tick paths never traverse the wire DTO. */
    private static ActuatorConfig toActuatorConfig(ActuatorSync sync) {
        if (sync == null) {
            return ActuatorConfig.NONE;
        }
        List<DoorConfig> doors = new ArrayList<>(sync.doors().size());
        for (DoorSync door : sync.doors()) {
            if (door != null) {
                doors.add(door.toConfig());
            }
        }
        LightsConfig lights = new LightsConfig(sync.lights().enabled(),
                sync.lights().defaultOn(), "", sync.lights().lodDistance());
        GearSync gear = sync.landingGear();
        LandingGearConfig landingGear = new LandingGearConfig(gear.enabled(),
                gear.deployedByDefault(), gear.gearVariable(), gear.hatchVariable(),
                gear.moveTicks());
        return new ActuatorConfig(doors, lights, landingGear);
    }

    private static RenderConfig toRenderConfig(RenderSync sync) {
        if (sync == null) {
            return RenderConfig.DEFAULT;
        }
        List<PropellerBlurConfig> blurs = new ArrayList<>(sync.propellerBlurs().size());
        for (PropellerBlurSync blur : sync.propellerBlurs()) {
            if (blur != null) {
                blurs.add(new PropellerBlurConfig(blur.bladeBone(), blur.blurBone(),
                        blur.blurStart(), blur.blurFull()));
            }
        }
        return new RenderConfig(sync.translucentParts(), blurs);
    }

    /**
     * Seeds animation progress from the first authoritative flag sample. Doors already open and
     * retracted gear therefore appear in their settled pose instead of replaying the transition.
     */
    static void snapActuatorProgress(ClientProxyState state) {
        state.actuatorInitialized = true;
        for (int i = 0; i < ActuatorFlags.DOOR_COUNT; i++) {
            float progress = state.isDoorOpen(i) ? 1f : 0f;
            state.doorProgress[i] = progress;
            state.prevDoorProgress[i] = progress;
        }
        state.gearAnimation.snap(state.gearDeployed());
        state.prevGearProgress = state.gearAnimation.gear;
        state.prevHatchProgress = state.gearAnimation.hatch;
        state.gearMoving = false;
    }

    /** Emits at most one opening/closing event per door when the authoritative bit flips. */
    private static void noteDoorDirectionChanges(ClientProxyState state, int previousFlags) {
        for (int i = 0; i < ActuatorFlags.DOOR_COUNT; i++) {
            boolean wasOpen = ActuatorFlags.isDoorOpen(previousFlags, i);
            boolean isOpen = state.isDoorOpen(i);
            int direction = DoorAnimator.directionChange(wasOpen, isOpen, true);
            if (direction != DoorAnimator.NONE) {
                state.doorSoundEvents[i] = direction;
            }
        }
    }

    /** Per-tick smoothing; previous progress is preserved for partial-tick interpolation. */
    static void tickActuatorProgress(ClientProxyState state) {
        if (state.config == null) {
            // Wait for the authoritative config before advancing; otherwise an already-open door
            // would be forced back to 0 and replay its opening animation on first sight.
            return;
        }
        System.arraycopy(state.doorProgress, 0, state.prevDoorProgress, 0,
                ActuatorFlags.DOOR_COUNT);
        int doorCount = Math.min(ActuatorFlags.DOOR_COUNT, state.actuatorConfig.doorCount());
        for (int i = 0; i < doorCount; i++) {
            DoorConfig door = state.actuatorConfig.door(i);
            if (door != null) {
                state.doorProgress[i] = DoorAnimator.approach(state.doorProgress[i],
                        state.isDoorOpen(i), door.moveTicks());
            }
        }
        for (int i = doorCount; i < ActuatorFlags.DOOR_COUNT; i++) {
            state.doorProgress[i] = 0f;
        }

        state.prevGearProgress = state.gearAnimation.gear;
        state.prevHatchProgress = state.gearAnimation.hatch;
        LandingGearConfig gear = state.actuatorConfig.landingGear();
        if (gear.enabled()) {
            state.gearAnimation.advance(state.gearDeployed(), 1f / gear.moveTicks());
        }
        state.gearMoving = state.gearAnimation.moving;
    }

    public static final class ClientProxyState {
        public ProxyConfigPayload config;
        public WingWake wingWake;
        public boolean hasTelemetry;
        public UUID controlId;
        private int telemetryTick;

        /** Allow jitter in the 10 Hz feed, never fly indefinitely on a frozen pose. */
        public boolean hasLiveTelemetry() {
            return controlId != null && hasTelemetry && clientTick - telemetryTick <= 10;
        }

        /** Ground telemetry shares the same jitter window but has its own 10 Hz arrival counter. */
        public boolean hasLiveGroundTelemetry() {
            return hasGroundTelemetry && clientTick - groundTelemetryTick <= 10;
        }

        public boolean hasLiveProfile() {
            return hasLiveTelemetry() && flightParams != null && !flightParams.flightProfile().isBlank();
        }
        public int missingTicks;
        /** Last logged LOD side; null until the first render. */
        public Boolean lastLodFar;

        /** Authoritative server-tick pose timeline with jitter-tolerant replay scheduling. */
        public final VehiclePoseBuffer poseBuffer = new VehiclePoseBuffer();

        /** Mirrors {@link #poseBuffer}; set true on the first telemetry packet. */
        public boolean posInitialized;
        public double posX;
        public double posY;
        public double posZ;
        public double prevPosX;
        public double prevPosY;
        public double prevPosZ;

        public float yaw;
        public float prevYaw;
        public float pitch;
        public float prevPitch;
        public float roll;
        public float prevRoll;

        public float enginePower;
        public float engineTarget;
        /** Previous-tick smoothed power; drives the authentic spin-up volume swell. */
        public float prevEnginePower;
        /** Decaying turbo-spin swell; increases only while power rises. */
        public float engineSpinUpStrength;
        /** Accumulator that turns throttle into IA's pleasant 4-5 pulse-per-second rhythm. */
        public float engineSoundTimer;
        /** True after the startup cue fired; reset once the target drops back to idle. */
        public boolean wasEngineActive;
        /** Latch that keeps a ground engine running between throttle taps (P6-4). */
        public final GroundEngineSoundState groundEngineSound = new GroundEngineSoundState();
        public float targetPressingX;
        public float targetPressingY;
        public float targetPressingZ;
        private dev.flymetothemcoo.api.RotorStatus rotor;
        private int rotorTick;
        public dev.flymetothemcoo.api.RotorStatus liveRotor() {
            return rotor != null && hasLiveTelemetry() && clientTick-rotorTick <= 10
                    && "HELICOPTER".equals(flightProfileOf(this)) ? rotor : null;
        }
        public dev.flymetothemcoo.api.ShipProgram program = dev.flymetothemcoo.api.ShipProgram.IDLE;
        private final ShipProgramAnimation programAnimation = new ShipProgramAnimation();
        public float programProgress(float partialTick) {
            return programAnimation.sample(clientTick+(double)partialTick);
        }
        public dev.flymetothemcoo.api.ShipProgram shipProgram() {
            return "SPACESHIP".equals(flightProfileOf(this)) ? program.resolved(onGround)
                    : dev.flymetothemcoo.api.ShipProgram.IDLE;
        }
        public float vx;
        public float vy;
        public float vz;
        public boolean onGround = true;
        public boolean afterburner;
        public boolean lowFuelAlert;
        public boolean lowHealthAlert;
        public boolean flightSimulator;
        public int actuatorFlags;
        /** Latest ground state flags; false/true defaults match an unloaded ground vehicle. */
        public boolean hasGroundTelemetry;
        /** Client tick of the latest ground telemetry frame, for the 10-tick freshness gate. */
        public int groundTelemetryTick;
        public boolean groundBraking;
        public boolean groundHandbraking;
        public boolean groundReversing;
        public boolean groundDrifting;
        public boolean groundOnGround = true;
        /** Server-authoritative launch-control charge 0..1 (P6-7 batch 13). */
        public float groundLaunchCharge;
        /** API 1.3 ground provider's rev request for the current client tick. */
        public boolean groundProviderRevving;
        /** Automatic turn/hazard signal bits (P6-8 batch 14). */
        public boolean groundTurnLeft;
        public boolean groundTurnRight;
        public boolean groundHazard;
        /** Continuous 10 Hz ground channels with wheel-spin angular extrapolation. */
        public final GroundTelemetrySmoother groundTelemetry = new GroundTelemetrySmoother();
        /** P6-14: purely visual heave absorber; never writes the authoritative entity pose. */
        public final GroundVisualSuspension visualSuspension = new GroundVisualSuspension();
        /** Read-only flight parameters synchronized by {@code proxy_flight_params}. */
        public ProxyFlightParamsPayload flightParams;
        /** Read-only ground envelope synchronized by {@code proxy_ground_config} (GROUND only). */
        public ProxyGroundConfigPayload groundConfig;
        /** Orientation/animation overrides; defaults keep legacy packs untouched. */
        public ProxyModelRenderPayload modelRender = ProxyModelRenderPayload.DEFAULT;
        /** Optional Space throttle-blip (P6-5 batch 11); empty disables it per pack. */
        public ProxySoundRevPayload revConfig = ProxySoundRevPayload.NONE;
        /** Tap/hold rev state machine (P6-7 batch 13); one per tracked vehicle. */
        public final dev.flymetothemcoo.core.ia.GroundRevTrigger revTrigger =
                new dev.flymetothemcoo.core.ia.GroundRevTrigger();
        private ProxyFlightLimitsPayload flightLimits;
        /** Parsed actuator/render declarations; rebuilt only when a new config payload arrives. */
        public ActuatorConfig actuatorConfig = ActuatorConfig.NONE;
        public RenderConfig renderConfig = RenderConfig.DEFAULT;

        public boolean actuatorInitialized;
        public final float[] doorProgress = new float[ActuatorFlags.DOOR_COUNT];
        public final float[] prevDoorProgress = new float[ActuatorFlags.DOOR_COUNT];
        /** 0 = none, {@link DoorAnimator#OPENING}/{@link DoorAnimator#CLOSING} for audio. */
        public final int[] doorSoundEvents = new int[ActuatorFlags.DOOR_COUNT];
        public final LandingGearAnimator.State gearAnimation = new LandingGearAnimator.State();
        public float prevGearProgress;
        public float prevHatchProgress;
        public boolean gearMoving;

        /** Terrain/near-ground context for taxi and landing lights. */
        public final ClientLightState lightState = new ClientLightState();

        /** First authoritative sample seeds feedback without showing a bogus toggle message. */
        public boolean actuatorFeedbackInitialized;
        public int lastFeedbackFlags;

        public boolean isDoorOpen(int index) {
            return ActuatorFlags.isDoorOpen(actuatorFlags, index);
        }

        public boolean lightsOn() {
            return ActuatorFlags.lightsOn(actuatorFlags);
        }

        public boolean gearDeployed() {
            return ActuatorFlags.gearDeployed(actuatorFlags);
        }

        public final InterpolatedFloat engineRotation = new InterpolatedFloat(5.0f);
        public final InterpolatedFloat pressingInterpolatedX = new InterpolatedFloat(6.0f);
        public final InterpolatedFloat pressingInterpolatedY = new InterpolatedFloat(6.0f);
        public final InterpolatedFloat pressingInterpolatedZ = new InterpolatedFloat(6.0f);

        public float yaw(float partialTicks) {
            var pose = blendNearPole(partialTicks);
            if (pose != null) return pose.yaw();
            return Mth.wrapDegrees(Mth.rotLerp(partialTicks, prevYaw, yaw));
        }

        public float pitch(float partialTicks) {
            var pose = blendNearPole(partialTicks);
            if (pose != null) return pose.pitch();
            return Mth.wrapDegrees(Mth.rotLerp(partialTicks, prevPitch, pitch));
        }

        public float roll(float partialTicks) {
            var pose = blendNearPole(partialTicks);
            if (pose != null) return pose.roll();
            // Shortest arc, matching the replay buffer: a bank crossing +-180 degrees must not
            // spin 360 degrees through zero between two ticks.
            return Mth.wrapDegrees(Mth.rotLerp(partialTicks, prevRoll, roll));
        }

        private AircraftAttitude.Angles blendNearPole(float t) {
            return AircraftAttitude.nearEulerPole(prevYaw, prevPitch, prevRoll, yaw, pitch, roll)
                    ? AircraftAttitude.blend(prevYaw, prevPitch, prevRoll, yaw, pitch, roll, t) : null;
        }

        public double posX(float partialTicks) {
            return Mth.lerp(partialTicks, prevPosX, posX);
        }

        public double posY(float partialTicks) {
            return Mth.lerp(partialTicks, prevPosY, posY);
        }

        public double posZ(float partialTicks) {
            return Mth.lerp(partialTicks, prevPosZ, posZ);
        }

        /**
         * P6-14: rendered/camera heave offset. AIR vehicles, missing telemetry and the first
         * ground frame return zero, so a flying model or a player standing near a proxy is never
         * affected and flat ground renders exactly on the authoritative feet.
         */
        public float visualSuspensionOffset(float partialTick) {
            if (config == null || config.airplane() || !hasGroundTelemetry
                    || !groundTelemetry.isInitialized()) {
                return 0f;
            }
            return visualSuspension.offset(partialTick);
        }

        /** Profile personality for the visual absorber; missing config uses the STREET fallback. */
        private GroundProfile groundVisualProfile() {
            if (groundConfig == null) {
                return GroundProfile.STREET;
            }
            return switch (groundConfig.groundProfile()) {
                case "OFFROAD" -> GroundProfile.OFFROAD;
                case "RACE" -> GroundProfile.RACE;
                default -> GroundProfile.STREET;
            };
        }
    }
}
