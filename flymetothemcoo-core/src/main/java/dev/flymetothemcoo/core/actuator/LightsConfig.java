package dev.flymetothemcoo.core.actuator;

import dev.flymetothemcoo.core.pack.PackSecurity;
import java.util.Locale;

/**
 * Data-driven light system declaration. The optional lights JSON is a pack asset and is validated
 * when {@link #enabled()} is true and {@link #definitionFile()} is non-blank.
 */
public record LightsConfig(
        boolean enabled,
        boolean defaultOn,
        String definitionFile,
        float lodDistance) {

    public static final float DEFAULT_LOD_DISTANCE = 96.0f;

    public LightsConfig {
        definitionFile = definitionFile == null ? "" : definitionFile.trim().toLowerCase(Locale.ROOT);
        if (!definitionFile.isEmpty()) {
            definitionFile = PackSecurity.normalizePackAssetPath(definitionFile, "lights/", ".json");
        }
        if (!Float.isFinite(lodDistance)) {
            lodDistance = DEFAULT_LOD_DISTANCE;
        }
        if (lodDistance < 0f) {
            throw new IllegalArgumentException("LIGHTS_INVALID: lod_distance must be >= 0");
        }
    }

    public static LightsConfig disabled() {
        return new LightsConfig(false, false, "", DEFAULT_LOD_DISTANCE);
    }
}