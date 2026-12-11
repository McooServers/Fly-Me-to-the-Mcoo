package dev.flymetothemcoo.core.ia;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * One normalized RPM/throttle band of a layered loop sound. Layer keys are optional; a missing
 * interior/distant profile falls back to the exterior track at runtime.
 */
public record RpmBand(
        String exteriorKey,
        String interiorKey,
        String distantKey,
        String farDistantKey,
        float center,
        float width,
        float pitchMin,
        float pitchMax,
        float volume) {

    public static final float DEFAULT_CENTER = 0.5f;
    public static final float DEFAULT_WIDTH = 0.5f;
    public static final float DEFAULT_PITCH_MIN = 1.0f;
    public static final float DEFAULT_PITCH_MAX = 1.0f;
    public static final float DEFAULT_VOLUME = 1.0f;
    public static final float MIN_PITCH = 0.01f;
    public static final float MAX_PITCH = 8.0f;
    public static final float MAX_VOLUME = 4.0f;

    private static final Pattern KEY_PATTERN = Pattern.compile("^[a-z0-9_.-]+$");

    public RpmBand {
        exteriorKey = normalizeKey(exteriorKey);
        interiorKey = normalizeKey(interiorKey);
        distantKey = normalizeKey(distantKey);
        farDistantKey = normalizeKey(farDistantKey);
        center = normalizeUnit(center, DEFAULT_CENTER, "center");
        width = normalizeUnit(width, DEFAULT_WIDTH, "width");
        if (width <= 0f) {
            width = DEFAULT_WIDTH;
        }
        pitchMin = normalizePitch(pitchMin, DEFAULT_PITCH_MIN);
        pitchMax = normalizePitch(pitchMax, DEFAULT_PITCH_MAX);
        if (pitchMax < pitchMin) {
            float swap = pitchMin;
            pitchMin = pitchMax;
            pitchMax = swap;
        }
        if (!Float.isFinite(volume) || volume < 0f || volume > MAX_VOLUME) {
            throw new IllegalArgumentException("SOUND_INVALID: band volume must be within [0, "
                    + MAX_VOLUME + "]");
        }
    }

    public boolean isEmpty() {
        return exteriorKey.isEmpty() && interiorKey.isEmpty()
                && distantKey.isEmpty() && farDistantKey.isEmpty();
    }

    private static String normalizeKey(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String value = raw.trim().toLowerCase(Locale.ROOT);
        if (value.length() > SoundAssetBinding.MAX_KEY_LENGTH
                || !KEY_PATTERN.matcher(value).matches()) {
            throw new IllegalArgumentException(
                    "SOUND_INVALID: band layer key must match ^[a-z0-9_.-]+$: " + raw);
        }
        return value;
    }

    private static float normalizeUnit(float value, float fallback, String field) {
        if (!Float.isFinite(value)) {
            return fallback;
        }
        if (value < 0f || value > 1f) {
            throw new IllegalArgumentException(
                    "SOUND_INVALID: band " + field + " must be within [0, 1]");
        }
        return value;
    }

    private static float normalizePitch(float value, float fallback) {
        if (!Float.isFinite(value)) {
            return fallback;
        }
        if (value < MIN_PITCH || value > MAX_PITCH) {
            throw new IllegalArgumentException(
                    "SOUND_INVALID: band pitch must be within [" + MIN_PITCH + ", " + MAX_PITCH + "]");
        }
        return value;
    }
}