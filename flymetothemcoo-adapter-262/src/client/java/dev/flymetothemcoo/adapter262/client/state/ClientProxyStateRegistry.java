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
    /** Server telemetry is 10 Hz (every 2 ticks); interpolate each update over exactly two ticks. */
    private static final int TELEMETRY_INTERP_STEPS = 2;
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
        ClientTickEvents.END_CLIENT_TICK.register(ClientProxyStateRegistry::tickClient);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            STATES.clear();
            MODEL_REGISTRY.clear();
            ClientModelCache.clear(client);
            BBModelLoader.clearMissing();
        });
    }

    public static ClientProxyState get(Entity entity) {
        return entity == null ? null : STATES.get(entity.getId());
    }

    public static boolean isManagedProxy(Entity entity) {
        return entity != null && STATES.containsKey(entity.getId());
    }

    public static Optional<Identifier> resolveModelId(Entity entity) {
        if (entity == null) {
            return Optional.empty();
        }
        return MODEL_REGISTRY.resolveModelFile(
                        entity.getId(),
                        ClientModelCache::modelFileOf,
                        file -> BBModelLoader.isAvailable(ClientModelCache.resolveIdentifier(file)))
                .map(ClientModelCache::resolveIdentifier);
    }

    public static Optional<String> definitionOf(Entity entity) {
        return entity == null ? Optional.empty() : MODEL_REGISTRY.definitionOf(entity.getId());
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
        if (entity == null) {
            return;
        }
        ClientProxyState state = STATES.get(entity.getId());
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
        state.targetYaw = payload.yaw();
        state.targetPitch = payload.pitch();
        state.targetRoll = payload.roll();
        state.enginePower = payload.enginePower();
        state.engineTarget = payload.engineTarget();
        state.targetPressingX = payload.pressingX();
        state.targetPressingY = payload.pressingY();
        state.targetPressingZ = payload.pressingZ();
        state.vx = payload.vx();
        state.vy = payload.vy();
        state.vz = payload.vz();
        state.onGround = payload.onGround();
        state.afterburner = payload.afterburner();
        state.lowFuelAlert = payload.lowFuelAlert();
        state.lowHealthAlert = payload.lowHealthAlert();
        state.flightSimulator = payload.flightSimulator();
        state.hasTelemetry = true;
        beginAttitudeInterpolation(state, payload.yaw(), payload.pitch(), payload.roll());
    }

    /** Starts a fixed number of equal interpolation slices towards the latest telemetry pose. */
    static void beginAttitudeInterpolation(ClientProxyState state, float yaw, float pitch,
                                           float roll) {
        state.targetYaw = yaw;
        state.targetPitch = pitch;
        state.targetRoll = roll;
        if (!state.attitudeInitialized) {
            state.prevYaw = yaw;
            state.yaw = yaw;
            state.prevPitch = pitch;
            state.pitch = pitch;
            state.prevRoll = roll;
            state.roll = roll;
            state.attitudeInitialized = true;
            state.interpStepsRemaining = 0;
            return;
        }
        // Fixed-step linear interpolation: exactly two equal slices per 10 Hz telemetry packet,
        // so per-tick angular velocity is constant instead of the 2.2:1 exponential sawtooth.
        state.stepYaw = Mth.wrapDegrees(yaw - state.yaw) / TELEMETRY_INTERP_STEPS;
        state.stepPitch = (pitch - state.pitch) / TELEMETRY_INTERP_STEPS;
        state.stepRoll = (roll - state.roll) / TELEMETRY_INTERP_STEPS;
        state.interpStepsRemaining = TELEMETRY_INTERP_STEPS;
    }

    /** Advances exactly one fixed slice; callers store the previous pose for partial-tick lerp. */
    static void advanceAttitudeInterpolation(ClientProxyState state) {
        if (state.interpStepsRemaining > 0) {
            state.yaw = Mth.wrapDegrees(state.yaw + state.stepYaw);
            state.pitch += state.stepPitch;
            state.roll += state.stepRoll;
            state.interpStepsRemaining--;
            if (state.interpStepsRemaining == 0) {
                state.yaw = state.targetYaw;
                state.pitch = state.targetPitch;
                state.roll = state.targetRoll;
            }
        } else {
            state.yaw = state.targetYaw;
            state.pitch = state.targetPitch;
            state.roll = state.targetRoll;
        }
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

            state.prevYaw = state.yaw;
            state.prevPitch = state.pitch;
            state.prevRoll = state.roll;

            if (state.hasTelemetry) {
                advanceAttitudeInterpolation(state);
                state.engineRotation.update((state.engineRotation.getValue() + state.enginePower) % 1000.0f);
                state.pressingInterpolatedX.update(state.targetPressingX);
                state.pressingInterpolatedY.update(state.targetPressingY);
                state.pressingInterpolatedZ.update(state.targetPressingZ);
                // The only writer of the entity attitude: never race un-smoothed raw telemetry in.
                ((EntityProxyAccess) entity).flyme$setFlightAttitude(state.yaw, state.pitch, state.roll);
            } else {
                state.yaw = entity.getYRot();
                state.pitch = entity.getXRot();
            }
        }
    }

    private static void applyConfigToEntity(Entity entity, ProxyConfigPayload config) {
        EntityProxyAccess access = (EntityProxyAccess) entity;
        float eyeHeight = config.eyeHeight() > 0f ? config.eyeHeight() : config.hitboxHeight() * 0.85f;
        access.flyme$setCustomDimensions(config.hitboxWidth(), config.hitboxHeight(), eyeHeight);
        access.flyme$setSeatOffset(config.seatX(), config.seatY(), config.seatZ());
        entity.refreshDimensions();
        entity.blocksBuilding = true;
    }

    public static final class ClientProxyState {
        public ProxyConfigPayload config;
        public boolean hasTelemetry;
        public boolean attitudeInitialized;
        public int missingTicks;
        /** Last logged LOD side; null until the first render. */
        public Boolean lastLodFar;

        public float yaw;
        public float prevYaw;
        public float pitch;
        public float prevPitch;
        public float roll;
        public float prevRoll;

        public float targetYaw;
        public float targetPitch;
        public float targetRoll;
        /** Remaining fixed 2-tick slices for the current telemetry target. */
        public int interpStepsRemaining;
        public float stepYaw;
        public float stepPitch;
        public float stepRoll;

        public float enginePower;
        public float engineTarget;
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
    }
}
