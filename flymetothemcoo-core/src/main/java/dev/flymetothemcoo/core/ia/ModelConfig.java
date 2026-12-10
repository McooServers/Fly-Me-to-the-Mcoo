package dev.flymetothemcoo.core.ia;

import dev.flymetothemcoo.core.pack.PackSecurity;
import java.util.List;

/**
 * Model, external texture, LOD and preview settings ({@code VEHICLE_PACK_SPEC.md} §4.3).
 */
public record ModelConfig(
        String file,
        List<ModelTexture> textures,
        float scale,
        float lodDistance,
        float previewScale,
        PreviewOffset previewOffset) {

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
}