package dev.flymetothemcoo.core.render;

/**
 * Propeller blade/blur-disc cross-fade. Power at or below {@code blurStart} keeps blades fully
 * opaque; from {@code blurFull} onward the blur disc replaces them entirely.
 */
public final class PropellerBlurMath {
    private PropellerBlurMath() {
    }

    public static float bladeAlpha(float power, float blurStart, float blurFull) {
        float normalized = clamp01(power);
        float start = Float.isFinite(blurStart) ? clamp01(blurStart) : 0f;
        float full = Float.isFinite(blurFull) ? clamp01(blurFull) : 1f;
        if (full <= start + 1.0E-6f) {
            return normalized >= full ? 0f : 1f;
        }
        if (normalized <= start) {
            return 1f;
        }
        if (normalized >= full) {
            return 0f;
        }
        return 1f - (normalized - start) / (full - start);
    }

    public static float blurAlpha(float power, float blurStart, float blurFull) {
        return 1f - bladeAlpha(power, blurStart, blurFull);
    }

    private static float clamp01(float value) {
        if (!Float.isFinite(value)) {
            return 0f;
        }
        return Math.max(0f, Math.min(1f, value));
    }
}