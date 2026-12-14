package dev.flymetothemcoo.core.ia;

import dev.flymetothemcoo.core.pack.PackSecurity;
import java.util.List;

/**
 * Model, external texture, LOD, preview, orientation and animation settings
 * ({@code VEHICLE_PACK_SPEC.md} §4.3).
 *
 * <p>{@code yawOffset} and {@code originOffset} let pack authors correct community models whose
 * nose points at {@code -Z} without destructively baking a rotation into every vertex.
 * {@code animationName}/{@code animationSpeed} select and time-scale one authored animation.</p>
 */
public record ModelConfig(
        String file,
        List<ModelTexture> textures,
        float scale,
        float lodDistance,
        float previewScale,
        PreviewOffset previewOffset,
        float yawOffset,
        OriginOffset originOffset,
        String animationName,
        float animationSpeed) {

    /** Maximum absolute yaw correction in degrees accepted from a pack. */
    public static final float MAX_YAW_OFFSET = 360.0f;
    /** Maximum absolute per-axis origin correction in blocks accepted from a pack. */
    public static final float MAX_ORIGIN_OFFSET = 16.0f;
    /** Minimum accepted animation time multiplier. */
    public static final float MIN_ANIMATION_SPEED = 0.1f;
    /** Maximum accepted animation time multiplier. */
    public static final float MAX_ANIMATION_SPEED = 10.0f;
    /** Maximum authored animation-name length kept in memory and on the wire. */
    public static final int MAX_ANIMATION_NAME_LENGTH = 128;

    public ModelConfig {
        file = file == null || file.isBlank() ? "" : PackSecurity.sanitizeFileName(file);
        textures = textures == null ? List.of() : List.copyOf(textures);
        scale = clampScale(scale);
        previewScale = clampScale(previewScale);
        if (!Float.isFinite(lodDistance) || lodDistance < 0f) {
            lodDistance = 48.0f;
        } else if (lodDistance > 0f) {
            lodDistance = Math.max(8.0f, Math.min(256.0f, lodDistance));
        }
        previewOffset = previewOffset == null ? PreviewOffset.ZERO : previewOffset;
        yawOffset = !Float.isFinite(yawOffset) ? 0.0f
                : Math.max(-MAX_YAW_OFFSET, Math.min(MAX_YAW_OFFSET, yawOffset));
        originOffset = originOffset == null ? OriginOffset.ZERO : originOffset;
        animationName = animationName == null ? "" : animationName.trim();
        if (animationName.length() > MAX_ANIMATION_NAME_LENGTH) {
            animationName = animationName.substring(0, MAX_ANIMATION_NAME_LENGTH);
        }
        animationSpeed = !Float.isFinite(animationSpeed) ? 1.0f
                : Math.max(MIN_ANIMATION_SPEED, Math.min(MAX_ANIMATION_SPEED, animationSpeed));
    }

    /** Backwards-compatible constructor for models without orientation/animation overrides. */
    public ModelConfig(String file, List<ModelTexture> textures, float scale, float lodDistance,
                       float previewScale, PreviewOffset previewOffset) {
        this(file, textures, scale, lodDistance, previewScale, previewOffset,
                0.0f, OriginOffset.ZERO, "", 1.0f);
    }

    public static ModelConfig legacy(String modelFile, String textureFile) {
        List<ModelTexture> textures = textureFile == null || textureFile.isBlank()
                ? List.of()
                : List.of(new ModelTexture(textureFile, textureFile));
        return new ModelConfig(modelFile == null ? "" : modelFile, textures, 1.0f, 48.0f, 1.0f, PreviewOffset.ZERO);
    }

    private static float clampScale(float value) {
        if (!Float.isFinite(value) || value <= 0f) {
            return 1.0f;
        }
        return Math.max(0.05f, Math.min(16.0f, value));
    }

    public record ModelTexture(String name, String file) {
        public ModelTexture {
            file = file == null || file.isBlank() ? "" : PackSecurity.sanitizeFileName(file);
            name = name == null || name.isBlank() ? file : name;
        }
    }

    public record PreviewOffset(float x, float y, float z) {
        public static final PreviewOffset ZERO = new PreviewOffset(0f, 0f, 0f);

        public PreviewOffset {
            x = Float.isFinite(x) ? x : 0f;
            y = Float.isFinite(y) ? y : 0f;
            z = Float.isFinite(z) ? z : 0f;
        }
    }

    /** Block-space translation applied before the model yaw correction and scaling. */
    public record OriginOffset(float x, float y, float z) {
        public static final OriginOffset ZERO = new OriginOffset(0f, 0f, 0f);

        public OriginOffset {
            x = clampComponent(x);
            y = clampComponent(y);
            z = clampComponent(z);
        }

        private static float clampComponent(float value) {
            if (!Float.isFinite(value)) {
                return 0.0f;
            }
            return Math.max(-MAX_ORIGIN_OFFSET, Math.min(MAX_ORIGIN_OFFSET, value));
        }
    }
}
