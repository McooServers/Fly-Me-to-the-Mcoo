package dev.flymetothemcoo.core.ia;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Fully data-driven multi-layer loop sound profile.
 *
 * <p>It can describe a 4-band jet (PW610F), a turboshaft (Allison 250), a 4-band piston
 * (Lycoming O-360) or any future pack without naming a single vehicle.</p>
 */
public record LoopSoundProfile(
        String startKey,
        String stopKey,
        String sputterKey,
        String crankKey,
        String crankInsideKey,
        List<RpmBand> bands,
        float distantStart,
        float farDistantStart,
        float maxDistance,
        float interiorMix,
        float exteriorMix,
        String revKey,
        float revVolume,
        int revCooldownTicks) {

    public static final int MAX_BANDS = 16;
    public static final float DEFAULT_DISTANT_START = 24.0f;
    public static final float DEFAULT_FAR_DISTANT_START = 64.0f;
    public static final float DEFAULT_MAX_DISTANCE = 140.0f;
    public static final float MAX_DISTANCE_LIMIT = 512.0f;
    public static final float DEFAULT_REV_VOLUME = 1.0f;
    public static final int DEFAULT_REV_COOLDOWN_TICKS = 24;
    public static final int MAX_REV_COOLDOWN_TICKS = 200;
    public static final LoopSoundProfile NONE = new LoopSoundProfile(
            "", "", "", "", "", List.of(), DEFAULT_DISTANT_START,
            DEFAULT_FAR_DISTANT_START, DEFAULT_MAX_DISTANCE, 1f, 1f, "", DEFAULT_REV_VOLUME,
            DEFAULT_REV_COOLDOWN_TICKS);

    private static final Pattern KEY_PATTERN = Pattern.compile("^[a-z0-9_.-]+$");

    public LoopSoundProfile {
        startKey = normalizeKey(startKey);
        stopKey = normalizeKey(stopKey);
        sputterKey = normalizeKey(sputterKey);
        crankKey = normalizeKey(crankKey);
        crankInsideKey = normalizeKey(crankInsideKey);
        List<RpmBand> normalized = new ArrayList<>();
        if (bands != null) {
            int limit = Math.min(bands.size(), MAX_BANDS);
            for (int i = 0; i < limit; i++) {
                RpmBand band = bands.get(i);
                if (band != null) {
                    normalized.add(band);
                }
            }
        }
        bands = List.copyOf(normalized);
        distantStart = normalizeDistance(distantStart, DEFAULT_DISTANT_START, "distant_start");
        farDistantStart = normalizeDistance(farDistantStart, DEFAULT_FAR_DISTANT_START,
                "far_distant_start");
        maxDistance = normalizeDistance(maxDistance, DEFAULT_MAX_DISTANCE, "max_distance");
        if (farDistantStart < distantStart) {
            farDistantStart = distantStart;
        }
        if (maxDistance < farDistantStart) {
            maxDistance = farDistantStart;
        }
        interiorMix = normalizeMix(interiorMix, "interior_mix");
        exteriorMix = normalizeMix(exteriorMix, "exterior_mix");
        revKey = normalizeKey(revKey);
        revVolume = normalizeMix(revVolume, "rev_volume");
        if (!Float.isFinite(revVolume)) {
            revVolume = DEFAULT_REV_VOLUME;
        }
        revCooldownTicks = revCooldownTicks <= 0
                ? DEFAULT_REV_COOLDOWN_TICKS : Math.min(revCooldownTicks, MAX_REV_COOLDOWN_TICKS);
    }

    /**
     * Source-compatible constructor for packs/protocol tests that predate the rev one-shot.
     */
    public LoopSoundProfile(String startKey, String stopKey, String sputterKey, String crankKey,
                            String crankInsideKey, List<RpmBand> bands, float distantStart,
                            float farDistantStart, float maxDistance, float interiorMix,
                            float exteriorMix) {
        this(startKey, stopKey, sputterKey, crankKey, crankInsideKey, bands, distantStart,
                farDistantStart, maxDistance, interiorMix, exteriorMix, "",
                DEFAULT_REV_VOLUME, DEFAULT_REV_COOLDOWN_TICKS);
    }

    /**
     * Source-compatible constructor for packs/protocol tests that predate per-listener gains.
     * Civilian Aviation tracks quiet cockpits (Lycoming 0.1 vs 0.5 outside), so the runtime needs
     * both factors instead of baking one vehicle family's mix into the client.
     */
    public LoopSoundProfile(String startKey, String stopKey, String sputterKey, String crankKey,
                            String crankInsideKey, List<RpmBand> bands, float distantStart,
                            float farDistantStart, float maxDistance) {
        this(startKey, stopKey, sputterKey, crankKey, crankInsideKey, bands, distantStart,
                farDistantStart, maxDistance, 1f, 1f);
    }

    private static float normalizeMix(float value, String field) {
        if (!Float.isFinite(value)) {
            return 1f;
        }
        if (value < 0f || value > 2f) {
            throw new IllegalArgumentException(
                    "SOUND_INVALID: " + field + " must be within [0, 2]");
        }
        return value;
    }

    public boolean silent() {
        return bands.isEmpty() && startKey.isEmpty() && stopKey.isEmpty()
                && sputterKey.isEmpty() && crankKey.isEmpty() && crankInsideKey.isEmpty()
                && revKey.isEmpty();
    }

    /** True when the pack opted into a Space-key throttle blip. */
    public boolean hasRev() {
        return !revKey.isEmpty();
    }

    private static String normalizeKey(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String value = raw.trim().toLowerCase(Locale.ROOT);
        if (value.length() > SoundAssetBinding.MAX_KEY_LENGTH
                || !KEY_PATTERN.matcher(value).matches()) {
            throw new IllegalArgumentException(
                    "SOUND_INVALID: loop key must match ^[a-z0-9_.-]+$: " + raw);
        }
        return value;
    }

    private static float normalizeDistance(float value, float fallback, String field) {
        if (!Float.isFinite(value)) {
            return fallback;
        }
        if (value < 0f || value > MAX_DISTANCE_LIMIT) {
            throw new IllegalArgumentException(
                    "SOUND_INVALID: " + field + " must be within [0, " + MAX_DISTANCE_LIMIT + "]");
        }
        return value;
    }
}