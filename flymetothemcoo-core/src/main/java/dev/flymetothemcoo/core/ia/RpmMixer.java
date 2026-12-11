package dev.flymetothemcoo.core.ia;

/**
 * Immersive-Aircraft-style multi-band engine mixing math, kept pure for unit tests.
 *
 * <p>Each band contributes a triangular weight around its centre; pitch is interpolated across the
 * band's own min/max so a four-band piston, a turboshaft and a jet all use the same runtime.</p>
 */
public final class RpmMixer {
    private RpmMixer() {
    }

    /** Triangular band weight: {@code max(0, 1 - |rpm - center| / width)}. */
    public static float weight(float rpm, float center, float width) {
        float normalized = clamp01(rpm);
        float safeCenter = clamp01(center);
        float safeWidth = Float.isFinite(width) && width > 0f ? width : 1f;
        return Math.max(0f, 1f - Math.abs(normalized - safeCenter) / safeWidth);
    }

    public static float bandWeight(float rpm, RpmBand band) {
        return band == null ? 0f : weight(rpm, band.center(), band.width());
    }

    public static float pitch(RpmBand band, float rpm) {
        if (band == null) {
            return 1f;
        }
        float t = clamp01(rpm);
        return band.pitchMin() + (band.pitchMax() - band.pitchMin()) * t;
    }

    public static float volume(RpmBand band, float weight) {
        if (band == null) {
            return 0f;
        }
        return Math.max(0f, weight) * band.volume();
    }

    private static float clamp01(float value) {
        if (!Float.isFinite(value)) {
            return 0f;
        }
        return Math.max(0f, Math.min(1f, value));
    }
}