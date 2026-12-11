package dev.flymetothemcoo.core.pack;

/**
 * Pure-Java descriptor of an asset distributed from a vehicle pack.
 */
public record PackAssetRef(
        String definitionId,
        String kind,
        String fileName,
        String sha256,
        int sizeBytes) {

    public static final String KIND_MODEL = "model";
    public static final String KIND_TEXTURE = "texture";
    public static final String KIND_LANG = "lang";
    public static final String KIND_SOUND = "sound";
    public static final String KIND_LIGHTS = "lights";

    public PackAssetRef {
        if (definitionId == null || definitionId.isBlank()) {
            throw new IllegalArgumentException("definitionId must not be blank");
        }
        if (!KIND_MODEL.equals(kind) && !KIND_TEXTURE.equals(kind) && !KIND_LANG.equals(kind)
                && !KIND_SOUND.equals(kind) && !KIND_LIGHTS.equals(kind)) {
            throw new IllegalArgumentException("Unsupported asset kind: " + kind);
        }
        fileName = PackSecurity.sanitizeFileName(fileName);
        if (!PackSecurity.isValidSha256(sha256)) {
            throw new IllegalArgumentException("Invalid SHA-256 hash: " + sha256);
        }
        if (sizeBytes < 0) {
            throw new IllegalArgumentException("sizeBytes must be >= 0");
        }
    }
}
