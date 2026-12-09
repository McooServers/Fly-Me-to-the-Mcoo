package dev.flymetothemcoo.core.ia;

import java.util.List;

/**
 * Hitbox descriptor ported from ImmersiveAircraft 26.2 {@code BoundingBoxDescriptor} (GPL-3.0)
 * together with unified proxy dimension computation.
 */
public record BoundingBoxDescriptor(float width, float height, float x, float y, float z) {
    private static final float MIN_DIMENSION = 0.5f;
    private static final float MAX_DIMENSION = 4.0f;

    public record UnifiedHitbox(float width, float height, float eyeHeight) {
        public UnifiedHitbox {
            width = clampDim(width);
            height = clampDim(height);
            eyeHeight = eyeHeight > 0f ? Math.min(height, eyeHeight) : height * 0.85f;
        }

        public static UnifiedHitbox of(float width, float height) {
            return new UnifiedHitbox(width, height, height * 0.85f);
        }
    }

    public static UnifiedHitbox computeUnified(
            List<BoundingBoxDescriptor> boxes,
            float explicitWidth,
            float explicitHeight,
            float fallbackWidth,
            float fallbackHeight) {
        if (explicitWidth > 0f && explicitHeight > 0f) {
            return UnifiedHitbox.of(explicitWidth, explicitHeight);
        }
        if (boxes != null && !boxes.isEmpty()) {
            float maxHalfSpan = 0f;
            float maxTop = 0f;
            float minBottom = 0f;
            for (BoundingBoxDescriptor box : boxes) {
                if (box == null) {
                    continue;
                }
                float halfW = Math.max(0.1f, box.width() * 0.5f);
                float halfH = Math.max(0.1f, box.height() * 0.5f);
                maxHalfSpan = Math.max(maxHalfSpan, Math.max(Math.abs(box.x()) + halfW, Math.abs(box.z()) + halfW));
                maxTop = Math.max(maxTop, box.y() + halfH);
                minBottom = Math.min(minBottom, box.y() - halfH);
            }
            if (maxHalfSpan > 0f && maxTop > minBottom) {
                return UnifiedHitbox.of(maxHalfSpan * 2.0f, maxTop - Math.min(0f, minBottom));
            }
        }
        return UnifiedHitbox.of(fallbackWidth, fallbackHeight);
    }

    private static float clampDim(float value) {
        if (Float.isNaN(value) || value <= 0f) {
            return MIN_DIMENSION;
        }
        return Math.max(MIN_DIMENSION, Math.min(MAX_DIMENSION, value));
    }
}
