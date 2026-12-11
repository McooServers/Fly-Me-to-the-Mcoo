package dev.flymetothemcoo.adapter262.client.state;

import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry.ClientProxyState;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

/**
 * Five-layer vanilla engine audio bound to the authoritative throttle.
 *
 * <p>Each layer is a looping {@link AbstractTickableSoundInstance} placed at the smoothed proxy
 * position. Volume tracks {@code enginePower}/{@code engineTarget} (afterburner boosts it) and
 * fades linearly within 32 blocks. Zero custom {@code SoundEvent} registration.</p>
 */
final class VehicleEngineSoundController {
    private static final double MAX_DISTANCE = 32.0;
    private static final float ACTIVE_THRESHOLD = 0.02f;
    private static final float AFTERBURNER_BOOST = 1.15f;

    private record Layer(SoundEvent event, float baseVolume, float basePitch) {
    }

    private static final List<Layer> LAYERS = List.of(
            new Layer(SoundEvents.MINECART_RIDING, 0.85f, 0.50f),
            new Layer(SoundEvents.MINECART_INSIDE, 0.65f, 0.70f),
            new Layer(SoundEvents.ELYTRA_FLYING, 0.55f, 0.85f),
            new Layer(SoundEvents.BREEZE_IDLE_AIR, 0.35f, 0.65f),
            new Layer(SoundEvents.BLASTFURNACE_FIRE_CRACKLE, 0.20f, 0.50f));

    private static final Map<Integer, List<EngineLayerSound>> ACTIVE = new HashMap<>();

    private VehicleEngineSoundController() {
    }

    static void tick(Minecraft client, Map<Integer, ClientProxyState> states) {
        SoundManager soundManager = client.getSoundManager();
        if (client.level == null || soundManager == null) {
            stopAll(client);
            return;
        }
        Entity listener = client.player != null ? client.player : client.getCameraEntity();
        if (listener == null) {
            stopAll(client);
            return;
        }
        for (Map.Entry<Integer, ClientProxyState> entry : states.entrySet()) {
            int entityId = entry.getKey();
            ClientProxyState state = entry.getValue();
            Entity entity = client.level.getEntity(entityId);
            if (entity == null || entity.isRemoved() || !state.hasTelemetry) {
                stopEntity(soundManager, entityId);
                continue;
            }
            float throttle = throttleFactor(state);
            double dx = state.posX - listener.getX();
            double dy = state.posY - listener.getY();
            double dz = state.posZ - listener.getZ();
            boolean audible = throttle >= ACTIVE_THRESHOLD
                    && dx * dx + dy * dy + dz * dz <= MAX_DISTANCE * MAX_DISTANCE;
            if (!audible) {
                stopEntity(soundManager, entityId);
                continue;
            }
            if (ACTIVE.containsKey(entityId)) {
                boolean anyAlive = false;
                for (EngineLayerSound sound : ACTIVE.get(entityId)) {
                    if (!sound.isStopped()) {
                        anyAlive = true;
                        break;
                    }
                }
                if (anyAlive) {
                    continue;
                }
                // All layers were stopped by the sound engine (distance/throttle race):
                // drop the dead list so the five layers can start cleanly again.
                ACTIVE.remove(entityId);
            }
            List<EngineLayerSound> layers = new ArrayList<>(LAYERS.size());
            for (Layer layer : LAYERS) {
                EngineLayerSound sound = new EngineLayerSound(layer, entityId, state);
                soundManager.play(sound);
                layers.add(sound);
            }
            ACTIVE.put(entityId, layers);
        }
        // Drop entries whose state vanished without passing through the entity-removal branch.
        ACTIVE.keySet().removeIf(id -> {
            if (states.containsKey(id)) {
                return false;
            }
            List<EngineLayerSound> layers = ACTIVE.get(id);
            if (layers != null) {
                for (EngineLayerSound sound : layers) {
                    soundManager.stop(sound);
                }
            }
            return true;
        });
    }

    static float throttleFactor(ClientProxyState state) {
        float throttle = Math.max(state.enginePower, state.engineTarget * 0.85f);
        throttle = Mth.clamp(throttle, 0f, 1f) * (state.afterburner ? AFTERBURNER_BOOST : 1f);
        return Mth.clamp(throttle, 0f, 1.15f);
    }

    static void stopAll(Minecraft client) {
        SoundManager soundManager = client.getSoundManager();
        if (soundManager != null) {
            for (List<EngineLayerSound> layers : ACTIVE.values()) {
                for (EngineLayerSound sound : layers) {
                    soundManager.stop(sound);
                }
            }
        }
        ACTIVE.clear();
    }

    private static void stopEntity(SoundManager soundManager, int entityId) {
        List<EngineLayerSound> layers = ACTIVE.remove(entityId);
        if (layers != null) {
            for (EngineLayerSound sound : layers) {
                soundManager.stop(sound);
            }
        }
    }

    /** One looping vanilla layer following a managed proxy's smoothed pose. */
    private static final class EngineLayerSound extends AbstractTickableSoundInstance {
        private final int entityId;
        private final float baseVolume;
        private final float basePitch;
        private ClientProxyState state;

        private EngineLayerSound(Layer layer, int entityId, ClientProxyState state) {
            super(layer.event(), SoundSource.NEUTRAL, SoundInstance.createUnseededRandom());
            this.entityId = entityId;
            this.baseVolume = layer.baseVolume();
            this.basePitch = layer.basePitch();
            this.state = state;
            this.looping = true;
            this.delay = 0;
            this.attenuation = SoundInstance.Attenuation.NONE;
            this.volume = baseVolume * 0.25f;
            this.pitch = basePitch;
            this.x = state.posX;
            this.y = state.posY;
            this.z = state.posZ;
        }

        @Override
        public void tick() {
            Minecraft client = Minecraft.getInstance();
            if (client.level == null) {
                stop();
                return;
            }
            ClientProxyState current = ClientProxyStateRegistry.activeStates().get(entityId);
            if (current == null || !current.hasTelemetry) {
                stop();
                return;
            }
            Entity entity = client.level.getEntity(entityId);
            if (entity == null || entity.isRemoved()) {
                stop();
                return;
            }
            float throttle = throttleFactor(current);
            if (throttle < ACTIVE_THRESHOLD) {
                stop();
                return;
            }
            Entity listener = client.player != null ? client.player : client.getCameraEntity();
            if (listener == null) {
                stop();
                return;
            }
            this.state = current;
            this.x = current.posX;
            this.y = current.posY;
            this.z = current.posZ;
            double dx = current.posX - listener.getX();
            double dy = current.posY - listener.getY();
            double dz = current.posZ - listener.getZ();
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (distance > MAX_DISTANCE) {
                stop();
                return;
            }
            float distanceFactor = Mth.clamp(1.0f - (float) (distance / MAX_DISTANCE), 0f, 1f);
            this.volume = Mth.clamp(baseVolume * throttle * distanceFactor, 0.001f, 1.5f);
            this.pitch = Mth.clamp(
                    basePitch * (0.85f + 0.30f * throttle) * (current.afterburner ? 1.08f : 1f),
                    0.1f, 2.0f);
        }
    }
}