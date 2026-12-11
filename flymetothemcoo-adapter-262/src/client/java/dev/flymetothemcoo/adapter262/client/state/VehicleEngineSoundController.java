package dev.flymetothemcoo.adapter262.client.state;

import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyConfigPayload;
import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry.ClientProxyState;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

/**
 * Authentic Immersive Aircraft engine audio, ported client-side only.
 *
 * <p>The old five-layer vanilla loop is replaced by IA's propeller/woosh recordings. No
 * {@code SoundEvent} is ever registered in {@code BuiltInRegistries.SOUND_EVENT}: each preset is an
 * unregistered variable-range event whose {@code assets/flymetothemcoo/sounds.json} entry resolves
 * locally, so vanilla clients stay silent and no synced registry is polluted. Volume, pulse rate
 * and pitch all follow the authoritative throttle, and the startup cue fires once per spin-up.</p>
 */
final class VehicleEngineSoundController {
    private static final float ACTIVE_THRESHOLD = 0.02f;
    private static final double MAX_AUDIBLE_DISTANCE = 48.0;
    private static final Map<String, SoundEvent> EVENTS = new HashMap<>();

    private VehicleEngineSoundController() {
    }

    static void tick(Minecraft client, Map<Integer, ClientProxyState> states) {
        if (client.level == null) {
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
                continue;
            }
            if (!audible) {
                // Do not let the pulse accumulator grow while far away; otherwise returning
                // inside range would replay a long backlog of pulses.
                state.engineSoundTimer = 0f;
                continue;
            }

            float throttle = Mth.clamp(state.enginePower, 0f, 1f);
            state.engineSoundTimer += throttle * (state.afterburner ? 0.30f : 0.25f);
            if (state.engineSoundTimer <= 1.0f) {
                continue;
            }
            state.engineSoundTimer -= 1.0f;
            if (state.lowFuelAlert) {
                // Low fuel makes the engine sputter: occasionally skip a pulse, like IA.
                state.engineSoundTimer -= client.level.getRandom().nextInt(2);
            }
            SoundEvent engineSound = event(config.engineSound());
            if (engineSound == null) {
                continue;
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

    /** No looping instances survive disconnect, so only the small preset cache is dropped. */
    static void stopAll(Minecraft client) {
        EVENTS.clear();
    }
}