package dev.flymetothemcoo.core.pack;

/**
 * Globally unique, content-addressed asset index entry ({@code VEHICLE_PACK_SPEC.md} §6.4).
 *
 * <p>A {@code sha256} appears at most once in a manifest regardless of how many definitions
 * reference the same bytes. {@code fileName} is only a cache/log display name; the payload and
 * client cache are keyed strictly by hash.</p>
 */
public record AssetIndexEntry(
        String sha256,
        String kind,
        String fileName,
        int sizeBytes) {

    public AssetIndexEntry {
        if (!PackSecurity.isValidSha256(sha256)) {
            throw new IllegalArgumentException("Invalid SHA-256 hash: " + sha256);
        }
        if (!PackAssetRef.KIND_MODEL.equals(kind)
                && !PackAssetRef.KIND_TEXTURE.equals(kind)
                && !PackAssetRef.KIND_LANG.equals(kind)
                && !PackAssetRef.KIND_SOUND.equals(kind)
                && !PackAssetRef.KIND_LIGHTS.equals(kind)) {
            throw new IllegalArgumentException("Unsupported asset kind: " + kind);
        }
        fileName = PackSecurity.sanitizeFileName(fileName);
        if (sizeBytes < 0) {
            throw new IllegalArgumentException("sizeBytes must be >= 0");
        }
    }

    public static AssetIndexEntry of(PackAssetRef ref) {
        return new AssetIndexEntry(ref.sha256(), ref.kind(), ref.fileName(), ref.sizeBytes());
    }
}