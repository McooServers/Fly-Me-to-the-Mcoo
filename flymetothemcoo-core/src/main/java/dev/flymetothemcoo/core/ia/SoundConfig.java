package dev.flymetothemcoo.core.ia;

import dev.flymetothemcoo.core.VehicleDefinition;
import dev.flymetothemcoo.core.VehicleType;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Pack-configurable, client-only engine audio declaration.
 *
 * <p>The platform never registers a {@code SoundEvent} in a synced registry. The legacy four-field
 * constructor stays source compatible with the nine IA presets; the optional loop profile and
 * content-addressed sound assets extend it without changing existing packs.</p>
 */
public final class SoundConfig {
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

    private final String engineSound;
    private final String engineStartSound;
    private final float volume;
    private final float pitch;
    private final LoopSoundProfile loopProfile;
    private final List<SoundAssetBinding> assets;

    public SoundConfig(String engineSound, String engineStartSound, float volume, float pitch) {
        this(engineSound, engineStartSound, volume, pitch, LoopSoundProfile.NONE, List.of());
    }

    public SoundConfig(String engineSound, String engineStartSound, float volume, float pitch,
                       LoopSoundProfile loopProfile, List<SoundAssetBinding> assets) {
        this.engineSound = normalizePreset(engineSound, "engine");
        this.engineStartSound = normalizePreset(engineStartSound, "engine_start");
        this.volume = Float.isFinite(volume) ? clamp(volume, MIN_VOLUME, MAX_VOLUME) : 0.35f;
        this.pitch = Float.isFinite(pitch) ? clamp(pitch, MIN_PITCH, MAX_PITCH) : 1.0f;
        this.loopProfile = loopProfile == null ? LoopSoundProfile.NONE : loopProfile;
        Map<String, SoundAssetBinding> unique = new LinkedHashMap<>();
        if (assets != null) {
            for (SoundAssetBinding binding : assets) {
                if (binding != null && unique.size() < dev.flymetothemcoo.core.pack.PackSecurity.MAX_SOUND_ASSETS) {
                    unique.putIfAbsent(binding.key(), binding);
                }
            }
        }
        this.assets = List.copyOf(unique.values());
    }

    public String engineSound() {
        return engineSound;
    }

    public String engineStartSound() {
        return engineStartSound;
    }

    public float volume() {
        return volume;
    }

    public float pitch() {
        return pitch;
    }

    public LoopSoundProfile loopProfile() {
        return loopProfile;
    }

    public List<SoundAssetBinding> assets() {
        return assets;
    }

    /** True when no legacy preset, loop profile or pack asset should play. */
    public boolean silent() {
        return engineSound.isEmpty() && engineStartSound.isEmpty() && loopProfile.silent()
                && assets.isEmpty();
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
            case VehicleDefinition.FLIGHT_PROFILE_HELICOPTER ->
                    new SoundConfig(PRESET_WOOSH, PRESET_ENGINE_START, 0.40f, 1.0f);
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

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof SoundConfig that)) {
            return false;
        }
        return Float.compare(volume, that.volume) == 0
                && Float.compare(pitch, that.pitch) == 0
                && engineSound.equals(that.engineSound)
                && engineStartSound.equals(that.engineStartSound)
                && loopProfile.equals(that.loopProfile)
                && assets.equals(that.assets);
    }

    @Override
    public int hashCode() {
        return Objects.hash(engineSound, engineStartSound, volume, pitch, loopProfile, assets);
    }

    @Override
    public String toString() {
        return "SoundConfig[engineSound=" + engineSound + ", engineStartSound=" + engineStartSound
                + ", volume=" + volume + ", pitch=" + pitch + ", bands="
                + loopProfile.bands().size() + ", assets=" + assets.size() + "]";
    }

    /** Convenience copy with additional asset bindings (used by pack loaders and tests). */
    public SoundConfig withAssets(List<SoundAssetBinding> extra) {
        List<SoundAssetBinding> merged = new ArrayList<>(assets);
        if (extra != null) {
            merged.addAll(extra);
        }
        return new SoundConfig(engineSound, engineStartSound, volume, pitch, loopProfile, merged);
    }
}