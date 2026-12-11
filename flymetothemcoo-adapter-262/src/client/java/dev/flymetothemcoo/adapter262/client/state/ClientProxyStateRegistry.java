package dev.flymetothemcoo.adapter262.client.state;

import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyConfigPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyRemovePayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyTelemetryPayload;
import dev.flymetothemcoo.adapter262.client.net.ClientModelCache;
import dev.flymetothemcoo.adapter262.client.net.T5TrafficProbe;
import dev.flymetothemcoo.adapter262.client.render.bbmodel.BBModelLoader;
import dev.flymetothemcoo.adapter262.proxy.EntityProxyAccess;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import dev.flymetothemcoo.core.ProxyModelRegistry;
import dev.flymetothemcoo.core.ia.InterpolatedFloat;
import dev.flymetothemcoo.core.net.VehiclePoseBuffer;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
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

    private ClientProxyStateRegistry() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(ProxyConfigPayload.TYPE,
                (payload, context) -> context.client().execute(() -> onConfig(context.client(), payload)));
        ClientPlayNetworking.registerGlobalReceiver(ProxyTelemetryPayload.TYPE,
                (payload, context) -> context.client().execute(() -> onTelemetry(context.client(), payload)));
        ClientPlayNetworking.registerGlobalReceiver(ProxyRemovePayload.TYPE,
                (payload, context) -> context.client().execute(() -> remove(payload.entityId())));
        ClientTickEvents.START_CLIENT_TICK.register(ClientProxyStateRegistry::tickClient);
        ClientTickEvents.END_CLIENT_TICK.register(ClientProxyStateRegistry::tickEffects);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            STATES.clear();
            MODEL_REGISTRY.clear();
            ClientModelCache.clear(client);
            BBModelLoader.clearMissing();
            VehicleEngineSoundController.stopAll(client);
            VehicleTrailController.clear();
            VehicleMountSoundController.reset();
        });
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

    private static void remove(int entityId) {
        STATES.remove(entityId);
        MODEL_REGISTRY.unbind(entityId);
    }

    private static void onConfig(Minecraft client, ProxyConfigPayload payload) {
        ClientProxyState state = STATES.computeIfAbsent(payload.entityId(), id -> new ClientProxyState());
        state.config = payload;
        state.prevEnginePower = 0f;
        state.engineSpinUpStrength = 0f;
        state.engineSoundTimer = 0f;
        state.wasEngineActive = false;
        MODEL_REGISTRY.bind(payload.entityId(), payload.definitionId(), payload.modelFile());
        if (client.level != null) {
            Entity entity = client.level.getEntity(payload.entityId());
            if (entity != null) {
                applyConfigToEntity(entity, payload);
            }
        }
    }

    private static void onTelemetry(Minecraft client, ProxyTelemetryPayload payload) {
        T5TrafficProbe.onTelemetryReceived();
        ClientProxyState state = STATES.computeIfAbsent(payload.entityId(), id -> new ClientProxyState());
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
        state.hasTelemetry = true;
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

    private static void tickClient(Minecraft client) {
        if (client.level == null) {
            STATES.clear();
            MODEL_REGISTRY.clear();
            return;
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

            if (state.config != null && !((EntityProxyAccess) entity).flyme$hasCustomDimensions()) {
                applyConfigToEntity(entity, state.config);
            }

            if (state.hasTelemetry) {
                // Replay the authoritative pose timeline; prevYaw/pitch/roll come from the buffer
                // so partial-tick lerp stays correct across jittered packet arrivals.
                state.poseBuffer.stepClientTick();
                syncPose(state);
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

    /** Particle trails, engine audio and saddle transitions; runs after entity ticks. */
    private static void tickEffects(Minecraft client) {
        if (client.level == null) {
            VehicleEngineSoundController.stopAll(client);
            VehicleTrailController.clear();
            VehicleMountSoundController.reset();
            return;
        }
        VehicleTrailController.tick(client, STATES);
        VehicleEngineSoundController.tick(client, STATES);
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

    public static final class ClientProxyState {
        public ProxyConfigPayload config;
        public boolean hasTelemetry;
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
        public float targetPressingX;
        public float targetPressingY;
        public float targetPressingZ;
        public float vx;
        public float vy;
        public float vz;
        public boolean onGround = true;
        public boolean afterburner;
        public boolean lowFuelAlert;
        public boolean lowHealthAlert;
        public boolean flightSimulator;

        public final InterpolatedFloat engineRotation = new InterpolatedFloat(5.0f);
        public final InterpolatedFloat pressingInterpolatedX = new InterpolatedFloat(6.0f);
        public final InterpolatedFloat pressingInterpolatedY = new InterpolatedFloat(6.0f);
        public final InterpolatedFloat pressingInterpolatedZ = new InterpolatedFloat(6.0f);

        public float yaw(float partialTicks) {
            return prevYaw + Mth.wrapDegrees(yaw - prevYaw) * partialTicks;
        }

        public float pitch(float partialTicks) {
            return Mth.lerp(partialTicks, prevPitch, pitch);
        }

        public float roll(float partialTicks) {
            return Mth.lerp(partialTicks, prevRoll, roll);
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
    }
}
