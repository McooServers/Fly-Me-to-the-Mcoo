package dev.flymetothemcoo.core.pack;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Server-wide SHA-256 asset index builder. Deduplicates {@code MODEL}, {@code TEXTURE}, and
 * {@code LANG} assets across all loaded definitions so a shared texture is listed and transferred
 * exactly once ({@code VEHICLE_PACK_SPEC.md} §6.4).
 */
public final class GlobalAssetIndex {
    private GlobalAssetIndex() {
    }

    /**
     * Returns deterministic, hash-sorted unique entries. If one hash is referenced with conflicting
     * metadata (kind or size), the first deterministic entry wins and the conflict is ignored:
     * content-addressed transfer stays safe and a malformed pack can never crash manifest assembly.
     */
    public static List<AssetIndexEntry> build(Collection<PackAssetRef> serverAssets) {
        if (serverAssets == null || serverAssets.isEmpty()) {
            return List.of();
        }
        Map<String, AssetIndexEntry> bySha = new TreeMap<>();
        for (PackAssetRef ref : serverAssets) {
            if (ref == null) {
                continue;
            }
            AssetIndexEntry candidate = AssetIndexEntry.of(ref);
            AssetIndexEntry existing = bySha.get(candidate.sha256());
            if (existing == null) {
                bySha.put(candidate.sha256(), candidate);
                continue;
            }
            if (!existing.kind().equals(candidate.kind())
                    || existing.sizeBytes() != candidate.sizeBytes()) {
                // Pathological same-content/different-kind packs keep the first entry; the client
                // applies exactly one kind and safely falls back for the conflicting alias.
                continue;
            }
            // Keep the lexicographically smallest display filename for deterministic output.
            if (candidate.fileName().compareTo(existing.fileName()) < 0) {
                bySha.put(candidate.sha256(), candidate);
            }
        }
        return Collections.unmodifiableList(new ArrayList<>(bySha.values()));
    }
}