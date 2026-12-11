package dev.flymetothemcoo.adapter262.client.state;

import dev.flymetothemcoo.adapter262.VehicleNetworking.DoorSync;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyConfigPayload;
import dev.flymetothemcoo.adapter262.client.audio.DynamicOggSoundEngine;
import dev.flymetothemcoo.adapter262.client.audio.DynamicOggSoundInstance;
import dev.flymetothemcoo.adapter262.client.net.ClientModelCache;
import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry.ClientProxyState;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import dev.flymetothemcoo.core.ia.LoopSoundProfile;
import dev.flymetothemcoo.core.ia.RpmBand;
import dev.flymetothemcoo.core.ia.RpmMixer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Client-only engine audio.
 *
 * <p>Two paths coexist without double-playing:</p>
 * <ol>
 *   <li><b>Pack loop profile</b>: content-addressed OGG blobs are streamed through vanilla's
 *       OpenAL engine via {@link DynamicOggSoundEngine}. RPM bands are mixed with triangular
 *       weights and only the strongest four layers per vehicle stay active.</li>
 *   <li><b>Legacy IA pulse</b>: the original unregistered preset events, used whenever a pack has
 *       no loop profile or any referenced OGG has not arrived yet. Existing packs therefore behave
 *       exactly as before.</li>
 * </ol>
 * Door sounds are one-shots resolved from the same content-addressed sound map.
 */
final class VehicleEngineSoundController {
    private static final Logger LOGGER = LoggerFactory.getLogger(
            FlyMeToTheMcoo.MOD_ID + "/engine_audio");
    private static final float ACTIVE_THRESHOLD = 0.02f;
    private static final double MAX_AUDIBLE_DISTANCE = 48.0;
    private static final int MAX_ACTIVE_LAYERS = 4;
    private static final int SPUTTER_COOLDOWN_TICKS = 40;
    private static final Map<String, SoundEvent> EVENTS = new HashMap<>();
    private static final Map<Integer, LoopEngineSession> SESSIONS = new HashMap<>();

    private VehicleEngineSoundController() {
    }

    static void tick(Minecraft client, Map<Integer, ClientProxyState> states) {
        if (client.level == null) {
            stopAll(client);
            return;
        }
        Entity listener = client.player != null ? client.player : client.getCameraEntity();
        if (listener == null) {
            return;
        }
        for (Map.Entry<Integer, ClientProxyState> entry : states.entrySet()) {
            ClientProxyState state = entry.getValue();
            if (!state.hasTelemetry || state.config == null) {
                continue;
            }
            Entity entity = client.level.getEntity(entry.getKey());
            if (entity == null || entity.isRemoved()) {
                continue;
            }
            ProxyConfigPayload config = state.config;
            LoopSoundProfile profile = config.loopProfile();
            boolean dynamic = canUseLoopProfile(config, profile);
            if (dynamic) {
                tickLoopProfile(client, listener, state, config, profile, entity);
            } else {
                stopSession(entry.getKey());
                tickLegacy(client, listener, state, config);
            }
            consumeDoorSounds(client, state, config, entity);
        }
        pruneMissingSessions(states);
    }

    // ---- Pack loop profile ----------------------------------------------------------------

    private static boolean canUseLoopProfile(ProxyConfigPayload config, LoopSoundProfile profile) {
        if (profile == null || profile.silent() || profile.bands().isEmpty()) {
            return false;
        }
        for (String key : requiredKeys(profile)) {
            if (!key.isEmpty() && hashOf(config, key) == null) {
                return false;
            }
        }
        return true;
    }

    private static List<String> requiredKeys(LoopSoundProfile profile) {
        List<String> keys = new ArrayList<>(5 + profile.bands().size() * 4);
        addKey(keys, profile.startKey());
        addKey(keys, profile.stopKey());
        addKey(keys, profile.sputterKey());
        addKey(keys, profile.crankKey());
        addKey(keys, profile.crankInsideKey());
        for (RpmBand band : profile.bands()) {
            addKey(keys, band.exteriorKey());
            addKey(keys, band.interiorKey());
            addKey(keys, band.distantKey());
            addKey(keys, band.farDistantKey());
        }
        return keys;
    }

    private static void addKey(List<String> keys, String key) {
        if (key != null && !key.isEmpty()) {
            keys.add(key);
        }
    }

    private static String hashOf(ProxyConfigPayload config, String key) {
        if (key == null || key.isEmpty()) {
            return null;
        }
        String hash = config.soundAssetSha256().get(key);
        return hash == null || ClientModelCache.soundBlob(hash) == null ? null : hash;
    }

    private static void tickLoopProfile(Minecraft client, Entity listener, ClientProxyState state,
                                        ProxyConfigPayload config, LoopSoundProfile profile,
                                        Entity entity) {
        LoopEngineSession session = SESSIONS.computeIfAbsent(entity.getId(),
                id -> new LoopEngineSession());
        session.tick++;
        float power = Mth.clamp(state.enginePower, 0f, 1f);
        float previous = session.initialized ? session.prevPower : power;
        boolean riding = listener.getVehicle() == entity;
        float listenerMix = riding ? profile.interiorMix() : profile.exteriorMix();
        double dx = state.posX - listener.getX();
        double dy = state.posY - listener.getY();
        double dz = state.posZ - listener.getZ();
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        double y = state.posY + config.hitboxHeight() * 0.5;

        if (session.initialized) {
            if (previous < ACTIVE_THRESHOLD && power >= ACTIVE_THRESHOLD
                    && state.engineTarget > 0.01f) {
                playOneShot(config, profile.startKey(), state.posX, y, state.posZ, 1f);
            }
            if (state.engineTarget <= 0.01f && previous > ACTIVE_THRESHOLD
                    && power <= ACTIVE_THRESHOLD) {
                playOneShot(config, profile.stopKey(), state.posX, y, state.posZ, 0.9f);
            }
        }
        session.prevPower = power;
        session.initialized = true;

        // A four-band piston profile has a full-weight band centred at throttle zero. Without this
        // explicit gate an unmanned aircraft keeps its idle layer at maximum volume forever, which
        // is exactly the "engine still roaring after dismount" symptom. Stop layers as soon as the
        // authoritative engine power returns to idle; the one-shot stop cue above still fires.
        if (power <= ACTIVE_THRESHOLD) {
            stopLayers(session);
            return;
        }

        if (state.lowFuelAlert && power > 0.05f) {
            if (session.sputterCooldown-- <= 0) {
                playOneShot(config, profile.sputterKey(), state.posX, y, state.posZ, 0.7f);
                session.sputterCooldown = SPUTTER_COOLDOWN_TICKS;
            }
        } else {
            session.sputterCooldown = Math.max(0, session.sputterCooldown - 1);
        }

        if (distance >= profile.maxDistance()) {
            stopLayers(session);
            return;
        }

        // Select up to MAX_ACTIVE_LAYERS weighted bands; identical keys merge by max weight.
        session.clearCandidates();
        for (RpmBand band : profile.bands()) {
            float weight = RpmMixer.bandWeight(power, band);
            if (weight <= 0.01f) {
                continue;
            }
            String key = selectLayerKey(profile, band, riding, distance);
            if (key.isEmpty()) {
                continue;
            }
            session.addCandidate(key, weight, RpmMixer.volume(band, weight) * listenerMix,
                    RpmMixer.pitch(band, power) * config.soundPitch());
        }

        for (int i = 0; i < session.candidateCount; i++) {
            String key = session.candidateKeys[i];
            float weight = session.candidateWeights[i];
            float volume = session.candidateVolumes[i];
            float pitch = session.candidatePitches[i];
            String hash = hashOf(config, key);
            if (hash == null) {
                continue;
            }
            Layer layer = session.layers.get(key);
            if (layer == null || layer.instance == null) {
                DynamicOggSoundInstance instance = DynamicOggSoundEngine.playLoop(hash,
                        state.posX, y, state.posZ,
                        volume * config.soundVolume(),
                        pitch * config.soundPitch(),
                        Math.round(profile.maxDistance()));
                if (instance == null) {
                    continue;
                }
                layer = new Layer(instance);
                session.layers.put(key, layer);
            } else {
                layer.instance.updatePosition(state.posX, y, state.posZ,
                        volume * config.soundVolume(),
                        pitch * config.soundPitch());
            }
            layer.lastUsedTick = session.tick;
        }

        Iterator<Map.Entry<String, Layer>> iterator = session.layers.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, Layer> layerEntry = iterator.next();
            Layer layer = layerEntry.getValue();
            if (layer.lastUsedTick != session.tick) {
                DynamicOggSoundEngine.stop(layer.instance);
                iterator.remove();
            }
        }
    }

    /**
     * Layer priority mirrors the pack contract: interior while riding, then exterior/distant/far
     * bands by observer distance, each falling back toward the exterior track when unspecified.
     */
    private static String selectLayerKey(LoopSoundProfile profile, RpmBand band, boolean riding,
                                         double distance) {
        if (riding) {
            return band.interiorKey().isEmpty() ? band.exteriorKey() : band.interiorKey();
        }
        if (distance < profile.distantStart()) {
            return band.exteriorKey();
        }
        if (distance < profile.farDistantStart()) {
            if (!band.distantKey().isEmpty()) {
                return band.distantKey();
            }
            return band.exteriorKey();
        }
        if (!band.farDistantKey().isEmpty()) {
            return band.farDistantKey();
        }
        if (!band.distantKey().isEmpty()) {
            return band.distantKey();
        }
        return band.exteriorKey();
    }

    private static void playOneShot(ProxyConfigPayload config, String key, double x, double y,
                                    double z, float gain) {
        String hash = hashOf(config, key);
        if (hash == null) {
            return;
        }
        DynamicOggSoundEngine.playOnce(hash, x, y, z,
                config.soundVolume() * gain, config.soundPitch(),
                Math.round(config.loopProfile().maxDistance()));
    }

    private static void stopLayers(LoopEngineSession session) {
        for (Layer layer : session.layers.values()) {
            DynamicOggSoundEngine.stop(layer.instance);
        }
        session.layers.clear();
    }

    private static void stopSession(int entityId) {
        LoopEngineSession session = SESSIONS.remove(entityId);
        if (session != null) {
            stopLayers(session);
        }
    }

    private static void pruneMissingSessions(Map<Integer, ClientProxyState> states) {
        Iterator<Map.Entry<Integer, LoopEngineSession>> iterator = SESSIONS.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Integer, LoopEngineSession> entry = iterator.next();
            if (!states.containsKey(entry.getKey())) {
                stopLayers(entry.getValue());
                iterator.remove();
            }
        }
    }

    private static final class LoopEngineSession {
        private final Map<String, Layer> layers = new HashMap<>();
        private final String[] candidateKeys = new String[MAX_ACTIVE_LAYERS];
        private final float[] candidateWeights = new float[MAX_ACTIVE_LAYERS];
        private final float[] candidateVolumes = new float[MAX_ACTIVE_LAYERS];
        private final float[] candidatePitches = new float[MAX_ACTIVE_LAYERS];
        private int candidateCount;
        private float prevPower;
        private boolean initialized;
        private int sputterCooldown;
        private int tick;

        private void clearCandidates() {
            candidateCount = 0;
        }

        private void addCandidate(String key, float weight, float volume, float pitch) {
            for (int i = 0; i < candidateCount; i++) {
                if (candidateKeys[i].equals(key)) {
                    if (weight > candidateWeights[i]) {
                        candidateWeights[i] = weight;
                        candidateVolumes[i] = volume;
                        candidatePitches[i] = pitch;
                    }
                    return;
                }
            }
            if (candidateCount < MAX_ACTIVE_LAYERS) {
                candidateKeys[candidateCount] = key;
                candidateWeights[candidateCount] = weight;
                candidateVolumes[candidateCount] = volume;
                candidatePitches[candidateCount] = pitch;
                candidateCount++;
                return;
            }
            int weakest = 0;
            for (int i = 1; i < candidateCount; i++) {
                if (candidateWeights[i] < candidateWeights[weakest]) {
                    weakest = i;
                }
            }
            if (weight > candidateWeights[weakest]) {
                candidateKeys[weakest] = key;
                candidateWeights[weakest] = weight;
                candidateVolumes[weakest] = volume;
                candidatePitches[weakest] = pitch;
            }
        }
    }

    private static final class Layer {
        private final DynamicOggSoundInstance instance;
        private int lastUsedTick;

        private Layer(DynamicOggSoundInstance instance) {
            this.instance = instance;
        }
    }

    // ---- Legacy IA pulse fallback ---------------------------------------------------------

    private static void tickLegacy(Minecraft client, Entity listener, ClientProxyState state,
                                   ProxyConfigPayload config) {
        boolean audible = isAudible(state, listener);
        float halfHeight = config.hitboxHeight() * 0.5f;

        boolean engineActive = state.engineTarget > 0.01f;
        if (engineActive && !state.wasEngineActive && audible) {
            SoundEvent startSound = event(config.engineStartSound());
            if (startSound != null) {
                client.level.playLocalSound(state.posX, state.posY + halfHeight, state.posZ,
                        startSound, SoundSource.NEUTRAL,
                        Math.min(1.0f, config.soundVolume() * 1.2f),
                        config.soundPitch(), false);
            }
        }
        state.wasEngineActive = engineActive;

        float powerDiff = Math.max(0f, state.enginePower - state.prevEnginePower);
        state.prevEnginePower = state.enginePower;
        state.engineSpinUpStrength = Math.max(0.0f,
                state.engineSpinUpStrength + powerDiff - 0.01f);
        if (state.enginePower <= ACTIVE_THRESHOLD) {
            state.engineSoundTimer = 0f;
            return;
        }
        if (!audible) {
            // Do not let the pulse accumulator grow while far away; otherwise returning
            // inside range would replay a long backlog of pulses.
            state.engineSoundTimer = 0f;
            return;
        }

        float throttle = Mth.clamp(state.enginePower, 0f, 1f);
        state.engineSoundTimer += throttle * (state.afterburner ? 0.30f : 0.25f);
        if (state.engineSoundTimer <= 1.0f) {
            return;
        }
        state.engineSoundTimer -= 1.0f;
        if (state.lowFuelAlert) {
            // Low fuel makes the engine sputter: occasionally skip a pulse, like IA.
            state.engineSoundTimer -= client.level.getRandom().nextInt(2);
        }
        SoundEvent engineSound = event(config.engineSound());
        if (engineSound == null) {
            return;
        }
        float volume = Mth.clamp(config.soundVolume() * (0.35f + 0.65f * throttle)
                + state.engineSpinUpStrength, 0.02f, 1.0f);
        if (state.afterburner) {
            volume = Math.min(1.0f, volume * 1.15f);
        }
        float pitch = (client.level.getRandom().nextFloat() * 0.1f + 0.95f)
                * config.soundPitch()
                * (0.85f + 0.25f * throttle)
                * (state.afterburner ? 1.10f : 1.0f);
        client.level.playLocalSound(state.posX, state.posY + halfHeight, state.posZ,
                engineSound, SoundSource.NEUTRAL, volume, pitch, false);
    }

    private static boolean isAudible(ClientProxyState state, Entity listener) {
        double dx = state.posX - listener.getX();
        double dy = state.posY - listener.getY();
        double dz = state.posZ - listener.getZ();
        return dx * dx + dy * dy + dz * dz <= MAX_AUDIBLE_DISTANCE * MAX_AUDIBLE_DISTANCE;
    }

    /** Unregistered local-only event; {@code sounds.json} supplies the actual .ogg. */
    private static SoundEvent event(String preset) {
        if (preset == null || preset.isBlank()) {
            return null;
        }
        return EVENTS.computeIfAbsent(preset, key -> SoundEvent.createVariableRangeEvent(
                Identifier.fromNamespaceAndPath(FlyMeToTheMcoo.MOD_ID, key)));
    }

    // ---- Door audio -----------------------------------------------------------------------

    private static void consumeDoorSounds(Minecraft client, ClientProxyState state,
                                          ProxyConfigPayload config, Entity entity) {
        List<DoorSync> doors = config.actuators().doors();
        for (int i = 0; i < state.doorSoundEvents.length; i++) {
            int direction = state.doorSoundEvents[i];
            if (direction == 0) {
                continue;
            }
            state.doorSoundEvents[i] = 0;
            if (i >= doors.size()) {
                continue;
            }
            DoorSync door = doors.get(i);
            String key = direction == 1 ? door.openSound() : door.closeSound();
            playOneShot(config, key, state.posX,
                    state.posY + config.hitboxHeight() * 0.5f, state.posZ, 0.9f);
        }
    }

    /** Stops every session layer; called on disconnect/reload. */
    static void stopAll(Minecraft client) {
        for (LoopEngineSession session : SESSIONS.values()) {
            stopLayers(session);
        }
        SESSIONS.clear();
        EVENTS.clear();
        DynamicOggSoundEngine.stopAll(client);
    }

    static void stopEntity(int entityId) {
        stopSession(entityId);
    }

    /** Test/diagnostic hook: number of live pack loop layers across all vehicles. */
    static int activeLoopLayerCount() {
        int count = 0;
        for (LoopEngineSession session : SESSIONS.values()) {
            count += session.layers.size();
        }
        return count;
    }

    /** Test/diagnostic hook: true when the pack loop profile is fully downloaded and usable. */
    static boolean loopProfileReady(ProxyConfigPayload config) {
        return config != null && canUseLoopProfile(config, config.loopProfile());
    }
}