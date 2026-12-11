package dev.flymetothemcoo.core.ia;

import dev.flymetothemcoo.core.VehicleDefinition;
import dev.flymetothemcoo.core.VehicleType;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Pack-configurable, client-only engine audio preset.
 *
 * <p>The platform never registers a {@code SoundEvent} in a synced registry: the client maps these
 * preset keys to unregistered variable-range events whose {@code assets/flymetothemcoo/sounds.json}
 * entries reference the GPL-3.0 Immersive Aircraft recordings. Empty preset strings are silent.</p>
 */
public record SoundConfig(String engineSound, String engineStartSound, float volume, float pitch) {
    public static final String PRESET_PROPELLER = "propeller";
    public static final String PRESET_PROPELLER_BAMBOO_HOPPER = "propeller_bamboo_hopper";
    public static final String PRESET_PROPELLER_SMALL = "propeller_small";
    public static final String PRESET_PROPELLER_TINY = "propeller_tiny";
    public static final String PRESET_WOOSH = "woosh";
    public static final String PRESET_WARSHIP = "warship";
    public static final String PRESET_ENGINE_START = "engine_start";
    public static final String PRESET_ENGINE_START_BAMBOO_HOPPER = "engine_start_bamboo_hopper";
    public static final String PRESET_ENGINE_START_WARSHIP = "engine_start_warship";

    public static final List<String> PRESETS = List.of(
            PRESET_PROPELLER, PRESET_PROPELLER_BAMBOO_HOPPER, PRESET_PROPELLER_SMALL,
            PRESET_PROPELLER_TINY, PRESET_WOOSH, PRESET_WARSHIP, PRESET_ENGINE_START,
            PRESET_ENGINE_START_BAMBOO_HOPPER, PRESET_ENGINE_START_WARSHIP);

    private static final Set<String> PRESET_SET = Set.copyOf(PRESETS);
    private static final float MIN_VOLUME = 0f;
    private static final float MAX_VOLUME = 2f;
    private static final float MIN_PITCH = 0.25f;
    private static final float MAX_PITCH = 2f;

    public SoundConfig {
        engineSound = normalizePreset(engineSound, "engine");
        engineStartSound = normalizePreset(engineStartSound, "engine_start");
        volume = Float.isFinite(volume) ? clamp(volume, MIN_VOLUME, MAX_VOLUME) : 0.35f;
        pitch = Float.isFinite(pitch) ? clamp(pitch, MIN_PITCH, MAX_PITCH) : 1.0f;
    }

    /** True when neither the loop nor the startup cue should play. */
    public boolean silent() {
        return engineSound.isEmpty() && engineStartSound.isEmpty();
    }

    public static boolean isAllowedPreset(String preset) {
        return preset != null && PRESET_SET.contains(preset.toLowerCase(Locale.ROOT));
    }

    /**
     * Defaults derived from the pack's {@code flight_profile}. No vehicle id is ever consulted;
     * an unknown profile safely falls back by vehicle type.
     */
    public static SoundConfig defaultsFor(String flightProfile, VehicleType type) {
        String profile = flightProfile == null ? "" : flightProfile;
        return switch (profile) {
            case VehicleDefinition.FLIGHT_PROFILE_AIRPLANE ->
                    new SoundConfig(PRESET_PROPELLER, PRESET_ENGINE_START, 0.35f, 1.0f);
            case VehicleDefinition.FLIGHT_PROFILE_AIRSHIP ->
                    new SoundConfig(PRESET_PROPELLER_SMALL, PRESET_ENGINE_START, 0.35f, 1.0f);
            case VehicleDefinition.FLIGHT_PROFILE_ROTORCRAFT ->
                    new SoundConfig(PRESET_WOOSH, PRESET_WOOSH, 0.35f, 1.0f);
            case VehicleDefinition.FLIGHT_PROFILE_QUADCOPTER ->
                    new SoundConfig(PRESET_PROPELLER_TINY, PRESET_ENGINE_START, 0.35f, 1.0f);
            case VehicleDefinition.FLIGHT_PROFILE_GROUND_BASIC ->
                    new SoundConfig(PRESET_PROPELLER_SMALL, PRESET_ENGINE_START, 0.30f, 0.85f);
            default -> type == VehicleType.GROUND
                    ? new SoundConfig(PRESET_PROPELLER_SMALL, PRESET_ENGINE_START, 0.30f, 0.85f)
                    : new SoundConfig(PRESET_PROPELLER, PRESET_ENGINE_START, 0.35f, 1.0f);
        };
    }

    private static String normalizePreset(String value, String field) {
        if (value == null || value.isBlank()) {
            return "";
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        if (!PRESET_SET.contains(normalized)) {
            throw new IllegalArgumentException("SOUND_INVALID: " + field
                    + " must be one of " + PRESETS + " or empty, got: " + value);
        }
        return normalized;
    }

    private static float clamp(float value, float minimum, float maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }
}