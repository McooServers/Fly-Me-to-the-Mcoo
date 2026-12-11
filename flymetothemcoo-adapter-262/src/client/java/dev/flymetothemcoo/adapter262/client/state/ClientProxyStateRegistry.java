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
    /** Velocity dead-reckoning is capped so packet loss can never fly far away. */
    private static final int POSITION_LEAD_CAP = 4;
    private static final int POSITION_TELEMETRY_TICK_CAP = 6;
    /** Error below this many blocks converges smoothly; above it is treated as a teleport. */
    private static final double POSITION_SNAP_DISTANCE_SQ = 36.0;
    /** Per-tick fraction of the remaining error folded in on top of the constant-velocity step. */
    private static final double POSITION_CORRECTION = 0.20;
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
        state.serverX = payload.x();
        state.serverY = payload.y();
        state.serverZ = payload.z();
        state.ticksSinceTelemetry = 0;
        if (!state.posInitialized) {
            state.posX = state.prevPosX = state.serverX;
            state.posY = state.prevPosY = state.serverY;
            state.posZ = state.prevPosZ = state.serverZ;
            state.posInitialized = true;
        }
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
                advancePosition(state);
                advanceAttitudeInterpolation(state);
                state.engineRotation.update((state.engineRotation.getValue() + state.enginePower) % 1000.0f);
                state.pressingInterpolatedX.update(state.targetPressingX);
                state.pressingInterpolatedY.update(state.targetPressingY);
                state.pressingInterpolatedZ.update(state.targetPressingZ);
                // The only writer of the entity pose: never race un-smoothed raw telemetry in.
                // Position is written before ClientLevel ticks entities, so positionRider and the
                // camera see the smoothed pose for this tick.
                if (state.posInitialized) {
                    entity.xo = state.prevPosX;
                    entity.yo = state.prevPosY;
                    entity.zo = state.prevPosZ;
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

    /**
     * Constant-velocity position advance with gentle error convergence.
     *
     * <p>The previous approach had no position smoothing at all: vanilla's 3-tick HappyGhast
     * tracker + packet jitter produced a rhythmic fast-slow pulse for both the pilot and
     * spectators. Each tick now steps by the authoritative velocity and folds in only a fraction
     * of the prediction error, so per-tick displacement is uniform instead of sawtoothing.</p>
     */
    static void advancePosition(ClientProxyState state) {
        state.prevPosX = state.posX;
        state.prevPosY = state.posY;
        state.prevPosZ = state.posZ;
        if (!state.posInitialized) {
            return;
        }
        if (state.ticksSinceTelemetry < POSITION_TELEMETRY_TICK_CAP) {
            state.ticksSinceTelemetry++;
        }
        int lead = Math.min(state.ticksSinceTelemetry, POSITION_LEAD_CAP);
        double expectedX = state.serverX + state.vx * lead;
        double expectedY = state.serverY + state.vy * lead;
        double expectedZ = state.serverZ + state.vz * lead;
        double nextX = state.posX + state.vx;
        double nextY = state.posY + state.vy;
        double nextZ = state.posZ + state.vz;
        double errorX = expectedX - nextX;
        double errorY = expectedY - nextY;
        double errorZ = expectedZ - nextZ;
        if (errorX * errorX + errorY * errorY + errorZ * errorZ > POSITION_SNAP_DISTANCE_SQ) {
            // Teleport / dimension transition: snap instead of rubber-banding across the world.
            state.posX = expectedX;
            state.posY = expectedY;
            state.posZ = expectedZ;
        } else {
            state.posX = nextX + errorX * POSITION_CORRECTION;
            state.posY = nextY + errorY * POSITION_CORRECTION;
            state.posZ = nextZ + errorZ * POSITION_CORRECTION;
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
        public boolean attitudeInitialized;
        public int missingTicks;
        /** Last logged LOD side; null until the first render. */
        public Boolean lastLodFar;

        /** Set true on the first telemetry packet; before that vanilla tracking is untouched. */
        public boolean posInitialized;
        public double posX;
        public double posY;
        public double posZ;
        public double prevPosX;
        public double prevPosY;
        public double prevPosZ;
        /** Latest authoritative server position from {@code ProxyTelemetryPayload}. */
        public double serverX;
        public double serverY;
        public double serverZ;
        /** Ticks since the last telemetry packet, capped for bounded dead-reckoning. */
        public int ticksSinceTelemetry;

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
