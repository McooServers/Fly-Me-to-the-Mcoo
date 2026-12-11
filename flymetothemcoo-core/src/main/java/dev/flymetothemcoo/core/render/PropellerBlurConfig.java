package dev.flymetothemcoo.core.render;

import java.util.Locale;

/**
 * Data-driven propeller motion-blur declaration. The client fades a dedicated blur bone in between
 * {@code blurStart} and {@code blurFull} normalized power without any vehicle-specific branch.
 */
public record PropellerBlurConfig(
        String bladeBone,
        String blurBone,
        float blurStart,
        float blurFull) {

    public static final float DEFAULT_BLUR_START = 0.35f;
    public static final float DEFAULT_BLUR_FULL = 0.75f;

    public PropellerBlurConfig {
        bladeBone = normalizeBone(bladeBone, "blade_bone");
        blurBone = normalizeBone(blurBone, "blur_bone");
        if (!Float.isFinite(blurStart)) {
            blurStart = DEFAULT_BLUR_START;
        }
        if (!Float.isFinite(blurFull)) {
            blurFull = DEFAULT_BLUR_FULL;
        }
        if (blurStart < 0f || blurFull > 1f || blurStart >= blurFull) {
            throw new IllegalArgumentException(
                    "RENDER_INVALID: blur_start/blur_full must satisfy 0 <= start < full <= 1");
        }
    }

    private static String normalizeBone(String raw, String field) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("RENDER_INVALID: " + field + " must not be blank");
        }
        String value = raw.trim();
        if (value.length() > 128 || value.contains("..")) {
            throw new IllegalArgumentException("RENDER_INVALID: " + field + " is invalid: " + raw);
        }
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c < 0x20 || c == 0x7F) {
                throw new IllegalArgumentException(
                        "RENDER_INVALID: " + field + " contains control characters");
            }
        }
        return value.toLowerCase(Locale.ROOT);
    }
}